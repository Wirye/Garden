package com.example.garden.repository.trackLinks

import com.example.garden.database.dao.TrackLinkDao
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.TrackLinkEntity
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.utils.isLocalId
import com.example.garden.utils.toLongId
import com.example.garden.utils.withLink
import com.example.garden.utils.youTubeUrl
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val LIFETIME = 7.days

class TrackLinkRepositoryImpl(
    private val dao: TrackLinkDao,
    private val objectRepository: ObjectRepository,
    private val musicWebRepository: MusicWebRepository,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis
) : TrackLinkRepository {

    private val oldest: Long get() = now() - LIFETIME.inWholeMilliseconds

    override val links: StateFlow<Map<String, TrackLinkEntity>> = dao.observeAll()
        .map { rows -> rows.filter { it.savedAt >= oldest }.associateBy { it.mbid } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    override suspend fun find(mbid: String): Result<String?> {
        dao.get(mbid, oldest)?.let { return Result.success(it.url) }
        // ошибка сети не значит, что ссылки нет: такой ответ не запоминаем
        return musicWebRepository.findYouTubeUrl(mbid).onSuccess { url ->
            dao.saveFound(TrackLinkEntity(mbid = mbid, url = url, isManual = false, savedAt = now()), since = oldest)
        }
    }

    override suspend fun withKnownLink(card: ObjectData.Card.Music): ObjectData.Card.Music =
        card.withLink(card.externalId?.let { dao.get(it, oldest) })

    override suspend fun setLink(card: ObjectData.Card.Music, videoId: String): ObjectData.Card.Music {
        val link = LinkData.Url(youTubeUrl(videoId))
        val localId = card.id.takeIf { it.isLocalId() }?.toLongId()?.takeIf { it > 0L }
            ?: card.externalId?.let { objectRepository.getByExternalId(it, ElementType.MusicCard) }?.id
        val externalId = card.externalId
        if (localId != null) {
            objectRepository.updateInfo(localId) { (it as? ObjectData.Card.Music)?.copy(song = link) }
        } else if (externalId != null) {
            dao.upsert(TrackLinkEntity(mbid = externalId, url = link.url, isManual = true, savedAt = now()))
        }
        return card.copy(song = link)
    }

    override suspend fun forget(mbid: String) = dao.delete(mbid)

    override suspend fun deleteOld() = dao.deleteOld(before = oldest)
}
