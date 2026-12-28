package com.example.garden.repository.history

import androidx.room.withTransaction
import com.example.garden.database.AppDatabase
import com.example.garden.database.dao.HistoryDao
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.HistoryEntity
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.musicplayer.artistRefs
import com.example.garden.utils.getElementType
import com.example.garden.utils.isLocalId
import com.example.garden.utils.matching.isSameAs
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.toLongId

private const val TOP_SAMPLE = 200

class HistoryRepositoryImpl(
    private val db: AppDatabase,
    private val dao: HistoryDao
) : HistoryRepository {

    override suspend fun registerOpen(card: ObjectData.Card) {
        register(card, listenedMs = 0L)
    }

    override suspend fun registerPlay(card: ObjectData.Card.Music, listenedMs: Long): Long =
        register(card, listenedMs)

    override suspend fun addListened(id: Long, listenedMs: Long) {
        if (listenedMs > 0) dao.addListened(id, listenedMs)
    }

    private suspend fun register(card: ObjectData.Card, listenedMs: Long): Long = db.withTransaction {
        val type = card.getElementType()
        val localId = card.id.takeIf { it.isLocalId() }?.toLongId()?.takeIf { it > 0L }
        val externalId = card.externalId

        val byLocal = localId?.let { dao.getByLocalId(it, type) }
        val byExternal = externalId?.let { dao.getByExternalId(it, type) }
        val existing = byLocal ?: byExternal ?: dao.getByName(card.name, type).firstOrNull { row ->
            val saved = row.info as? ObjectData.Card
            // у записей с разными локальными карточками общего только название
            (row.localId == null || localId == null) && saved != null && saved.isSameAs(card)
        }

        // Веб-версию и локальную слушали по отдельности, а теперь известно, что это одно и то же
        val duplicate = byExternal?.takeIf { byLocal != null && it.id != byLocal.id }
        duplicate?.let { dao.deleteById(it.id) }

        val entity = HistoryEntity(
            id = existing?.id ?: 0L,
            elementType = type,
            localId = localId ?: existing?.localId,
            externalId = externalId ?: existing?.externalId ?: duplicate?.externalId,
            name = if (localId != null || existing == null) card.name else existing.name,
            // снимок локальной версии веб-версией не перезаписываем
            info = if (localId != null || existing?.localId == null) card else existing.info,
            playCount = (existing?.playCount ?: 0) + (duplicate?.playCount ?: 0) + 1,
            listenedMs = (existing?.listenedMs ?: 0L) + (duplicate?.listenedMs ?: 0L) + listenedMs,
            lastPlayedAt = System.currentTimeMillis()
        )
        val inserted = dao.upsert(entity)
        if (inserted > 0L) inserted else entity.id
    }

    override suspend fun getTopArtists(limit: Int): List<ArtistRef> {
        val scores = LinkedHashMap<String, Pair<ArtistRef, Int>>()
        fun add(ref: ArtistRef, plays: Int) {
            val key = ref.name.normalizeForMatch()
            if (key.isEmpty()) return
            val (known, score) = scores[key] ?: (ref to 0)
            scores[key] = (if (known.musicBrainzId == null) ref else known) to score + plays
        }

        dao.getTop(ElementType.MusicCard, TOP_SAMPLE).forEach { row ->
            (row.info as? ObjectData.Card)?.artistRefs()?.forEach { add(it, row.playCount) }
        }
        dao.getTop(ElementType.ArtistCard, TOP_SAMPLE).forEach { row ->
            add(ArtistRef(row.name, row.externalId), row.playCount)
        }
        return scores.values.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    override suspend fun onLinked(localId: Long, externalId: String?) = dao.updateExternalId(localId, externalId)

    override suspend fun onLocalDeleted(localId: Long) = db.withTransaction {
        dao.deleteOrphans(localId)
        dao.clearLocalId(localId)
    }
}
