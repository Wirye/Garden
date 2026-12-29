package com.example.garden.repository.webObjects

import android.util.Log
import androidx.room.withTransaction
import com.example.garden.AniLibriaClient
import com.example.garden.appsettings.AuthManager
import com.example.garden.database.AppDatabase
import com.example.garden.database.dao.HistoryDao
import com.example.garden.database.dao.ObjectDataDao
import com.example.garden.database.dao.WebObjectDataDao
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EntitySourceType
import com.example.garden.database.entities.HistoryEntity
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.WebObjectEntity
import com.example.garden.musicplayer.artistRefs
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.music.ARTIST_RADIO_CACHE
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.getElementType
import com.example.garden.utils.isLocalId
import com.example.garden.utils.matching.isSameAs
import com.example.garden.utils.matching.normalizeForMatch
import com.example.garden.utils.toLongId
import com.example.garden.utils.toObjectEntity
import com.example.garden.utils.webArtistCard
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val MAX_COLLECTION_SIZE = 200
private const val MAX_ARTISTS_FOR_YOU = 30
private const val TOP_ARTISTS = 5
private const val FAVOURITES_PAGE = 50
private const val MAX_FAVOURITE_PAGES = 40
private val SPEED_DIAL_PERIOD = 60.days

/**
 * Единственное место, где меняется таблица webObjectData.
 *
 * Каждый системный список собирает своя функция build...: она возвращает null, если источник недоступен,
 * и тогда прошлый снимок остаётся на месте. Чёрные списки пополняются только по действию пользователя.
 */
class WebObjectsUpdater(
    private val db: AppDatabase,
    private val dao: WebObjectDataDao,
    private val objectDao: ObjectDataDao,
    private val historyDao: HistoryDao,
    private val historyRepository: HistoryRepository,
    private val musicWebRepository: MusicWebRepository,
    private val authManager: AuthManager
) {
    private val locks = CollectionType.entries.associateWith { Mutex() }

    // ───────────────────────────── системные списки ─────────────────────────────

    suspend fun updateAll() = CollectionType.system.forEach { update(it) }

    /** Обновление по просьбе пользователя: похожие артисты запрашиваются заново, а не берутся из памяти */
    suspend fun refreshAll() {
        musicWebRepository.forget(ARTIST_RADIO_CACHE)
        updateAll()
    }

    /** Списки, которые зависят от истории */
    suspend fun onHistoryChanged() {
        update(CollectionType.Latest)
        update(CollectionType.SpeedDial)
    }

    suspend fun update(collectionType: CollectionType) = locks.getValue(collectionType).withLock {
        val items = try {
            when (collectionType) {
                CollectionType.Latest -> buildLatest()
                CollectionType.Favourites -> buildFavourites()
                CollectionType.SpeedDial -> buildSpeedDial()
                CollectionType.ArtistsForYou -> buildArtistsForYou()
                else -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("WebObjectsUpdater", "Не удалось собрать $collectionType: ${e.message}")
            null
        } ?: return@withLock

        val entities = items.take(MAX_COLLECTION_SIZE).mapIndexed { index, item ->
            item.copy(id = 0L, collectionType = collectionType, position = index)
        }
        // одинаковый список не перезаписываем, чтобы карусели лишний раз не перерисовывались
        if (dao.getAll(collectionType).map { it.copy(id = 0L) } != entities) dao.replace(collectionType, entities)
    }

    private suspend fun buildLatest(): List<WebObjectEntity> =
        historyDao.getLatest(MAX_COLLECTION_SIZE)
            .map { it.toWebObject() }
            .withoutBlacklisted(CollectionType.BlacklistLatest)

    private suspend fun buildSpeedDial(): List<WebObjectEntity> =
        historyDao.getMostPlayed(
            since = System.currentTimeMillis() - SPEED_DIAL_PERIOD.inWholeMilliseconds,
            limit = MAX_COLLECTION_SIZE
        )
            .map { it.toWebObject() }
            .withoutBlacklisted(CollectionType.BlacklistSpeedDial)

    /** Локальные «в избранном» и избранное аккаунта AniLibria, дубли склеены по externalId */
    private suspend fun buildFavourites(): List<WebObjectEntity> {
        val local = objectDao.getFavourites().mapNotNull { it.toWebObject() }

        val account: List<WebObjectEntity> = when {
            authManager.getToken().isBlank() -> emptyList()
            else -> loadAniLibriaFavourites()
                // сеть недоступна: локальная часть обновляется, а от аккаунта остаётся то, что было
                ?: dao.getAll(CollectionType.Favourites).filter { it.isFromAccount() }
        }

        val known = local.mapNotNull { it.externalId }.toSet()
        return local + account.filter { it.externalId !in known }
    }

    /** У карточек с anilibriaCardId лайк хранится в аккаунте, а не в поле favourite */
    private fun WebObjectEntity.isFromAccount(): Boolean =
        elementType == ElementType.AnimeCard && !info.favourite && (info as? ObjectData.Card.Anime)?.anilibriaCardId != null

    private suspend fun loadAniLibriaFavourites(): List<WebObjectEntity>? {
        val result = mutableListOf<WebObjectEntity>()
        for (page in 1..MAX_FAVOURITE_PAGES) {
            val titles = AniLibriaClient.account.favorites
                .getFavoriteReleases(page = page, limit = FAVOURITES_PAGE)
                .getOrElse { return null }
                .data
            titles.forEach { title ->
                val entity = title.toObjectEntity(position = result.size, sourceType = EntitySourceType.Web)
                val card = entity.info as? ObjectData.Card ?: return@forEach
                val localId = entity.externalId
                    ?.let { objectDao.getByExternalId(it, ElementType.AnimeCard) }?.id
                result += card.toWebObject(localId)
            }
            if (titles.size < FAVOURITES_PAGE) break
        }
        return result
    }

    /** Топ-5 артистов истории → похожие на них: локальные по жанрам треков и веб из LB Radio */
    private suspend fun buildArtistsForYou(): List<WebObjectEntity>? {
        val top = historyRepository.getTopArtists(TOP_ARTISTS)
        if (top.isEmpty()) return emptyList()

        val localArtists = objectDao.getOriginalsByElementType(ElementType.ArtistCard)
            .filter { (it.info as? ObjectData.Card.Artist)?.artistType == ArtistType.Music }
        val topNames = top.map { it.name.normalizeForMatch() }.toSet()

        val similarLocal = similarLocalArtists(topNames, localArtists)

        var failed = false
        val similarWeb = top.mapNotNull { ref ->
            val mbid = ref.musicBrainzId
                ?: localArtists.firstOrNull { it.name.normalizeForMatch() == ref.name.normalizeForMatch() }?.externalId
                ?: return@mapNotNull null
            musicWebRepository.getArtistRadio(mbid)
                .onFailure { failed = true }
                .getOrNull()
                ?.filter { it.mbid != mbid && it.name.orEmpty().normalizeForMatch() !in topNames }
        }
        // источник не ответил, а показать взамен нечего: оставляем прошлый снимок
        if (failed && similarWeb.isEmpty()) return null

        val web = similarWeb.interleave()
            .distinctBy { it.mbid }
            .map { artist ->
                val local = localArtists.firstOrNull { it.externalId == artist.mbid }
                    ?: localArtists.firstOrNull { it.name.normalizeForMatch() == artist.name.orEmpty().normalizeForMatch() }
                local?.toWebObject() ?: webArtistCard(artist.mbid, artist.name.orEmpty()).toWebObject(localId = null)
            }

        return listOf(similarLocal, web).interleave()
            .distinctBy { it.name.normalizeForMatch() }
            .take(MAX_ARTISTS_FOR_YOU)
            .map { it.withAvatar() }
    }

    private suspend fun similarLocalArtists(
        topNames: Set<String>,
        localArtists: List<ObjectEntity>
    ): List<WebObjectEntity> {
        val tracks = objectDao.getOriginalsByElementType(ElementType.MusicCard)
            .mapNotNull { it.info as? ObjectData.Card.Music }
        val topGenres = tracks
            .filter { track -> track.artistRefs().any { it.name.normalizeForMatch() in topNames } }
            .flatMap { it.genre }
            .toSet()
        if (topGenres.isEmpty()) return emptyList()

        val scores = HashMap<String, Int>()
        tracks.forEach { track ->
            val common = track.genre.count { it in topGenres }
            if (common > 0) track.artistRefs().forEach { scores.merge(it.name.normalizeForMatch(), common, Int::plus) }
        }
        return localArtists
            .filter { it.name.normalizeForMatch() !in topNames && it.name.normalizeForMatch() in scores }
            .sortedByDescending { scores[it.name.normalizeForMatch()] }
            .mapNotNull { it.toWebObject() }
    }

    private suspend fun WebObjectEntity.withAvatar(): WebObjectEntity {
        val artist = info as? ObjectData.Card.Artist ?: return this
        if (!artist.image.isNull()) return this
        val avatar = musicWebRepository.getArtistAvatar(artist.name) ?: return this
        return copy(info = artist.copy(image = avatar))
    }

    // ───────────────────────────── чёрные списки ─────────────────────────────

    /** Убрать карточку из «Недавнего» или «Быстрого выбора»: сама она туда больше не вернётся */
    suspend fun removeFromCollection(collectionType: CollectionType, card: ObjectData.Card) {
        val blacklist = when (collectionType) {
            CollectionType.Latest -> CollectionType.BlacklistLatest
            CollectionType.SpeedDial -> CollectionType.BlacklistSpeedDial
            else -> return
        }
        locks.getValue(blacklist).withLock {
            val position = (dao.getMaxPosition(blacklist) ?: -1) + 1
            dao.insertAll(
                listOf(card.toWebObject(card.localIdOrNull()).copy(collectionType = blacklist, position = position))
            )
        }
        update(collectionType)
    }

    private suspend fun List<WebObjectEntity>.withoutBlacklisted(blacklist: CollectionType): List<WebObjectEntity> {
        val banned = dao.getAll(blacklist)
        if (banned.isEmpty()) return this
        return filter { item -> banned.none { it.isSameAs(item) } }
    }

    private fun WebObjectEntity.isSameAs(other: WebObjectEntity): Boolean {
        if (elementType != other.elementType) return false
        if (localId != null && localId == other.localId) return true
        if (externalId != null && externalId == other.externalId) return true
        // у обеих карточек есть свои локальные версии, и они разные
        if (localId != null && other.localId != null) return false
        val own = info as? ObjectData.Card ?: return false
        val card = other.info as? ObjectData.Card ?: return false
        return own.isSameAs(card)
    }

    // ───────────────────────────── очередь ─────────────────────────────

    /** Заменить очередь целиком. Возвращает id строк в том же порядке */
    suspend fun replaceQueue(cards: List<ObjectData.Card.Music>): List<Long> =
        locks.getValue(CollectionType.Queue).withLock {
            dao.replace(CollectionType.Queue, cards.toQueueRows(startPosition = 0))
        }

    suspend fun appendToQueue(cards: List<ObjectData.Card.Music>): List<Long> =
        locks.getValue(CollectionType.Queue).withLock {
            db.withTransaction {
                val start = (dao.getMaxPosition(CollectionType.Queue) ?: -1) + 1
                dao.insertAll(cards.toQueueRows(start))
            }
        }

    /** Вставить сразу после строки [afterId]; если её нет, в начало */
    suspend fun insertIntoQueue(card: ObjectData.Card.Music, afterId: Long?): Long =
        locks.getValue(CollectionType.Queue).withLock {
            db.withTransaction {
                val rows = dao.getAll(CollectionType.Queue)
                val position = (rows.firstOrNull { it.id == afterId }?.position ?: -1) + 1
                dao.shiftPositions(CollectionType.Queue, from = position, offset = 1)
                dao.insertAll(listOf(card).toQueueRows(position)).first()
            }
        }

    /** Ссылку трека поменяли: очередь помнит ту, что была при запуске */
    suspend fun setLinkInQueue(externalId: String, link: LinkData) = locks.getValue(CollectionType.Queue).withLock {
        db.withTransaction {
            val rows = dao.getAll(CollectionType.Queue).filter { it.externalId == externalId }
            dao.update(rows.mapNotNull { row ->
                (row.info as? ObjectData.Card.Music)?.let { row.copy(info = it.copy(song = link)) }
            })
        }
    }

    suspend fun moveInQueue(id: Long, toIndex: Int) = locks.getValue(CollectionType.Queue).withLock {
        db.withTransaction {
            val ids = dao.getIds(CollectionType.Queue).toMutableList()
            if (!ids.remove(id)) return@withTransaction
            ids.add(toIndex.coerceIn(0, ids.size), id)
            ids.forEachIndexed { index, rowId -> dao.updatePosition(rowId, index) }
        }
    }

    suspend fun clearQueue() = locks.getValue(CollectionType.Queue).withLock {
        dao.deleteByCollectionType(CollectionType.Queue)
    }

    private fun List<ObjectData.Card.Music>.toQueueRows(startPosition: Int): List<WebObjectEntity> =
        mapIndexed { index, card ->
            card.toWebObject(card.localIdOrNull())
                .copy(collectionType = CollectionType.Queue, position = startPosition + index)
        }

    // ───────────────────────────── связи ─────────────────────────────

    /** Записали externalId локальной карточке: все строки с ним теперь показывают её */
    suspend fun linkLocal(externalId: String, elementType: ElementType, localId: Long) =
        dao.linkLocal(externalId, elementType, localId)

    suspend fun unlinkLocal(localId: Long, externalId: String) = dao.unlinkLocal(localId, externalId)

    suspend fun onLocalDeleted(localId: Long) {
        dao.deleteLocalOnly(localId)
        onHistoryChanged()
        update(CollectionType.Favourites)
    }

    // ───────────────────────────── преобразования ─────────────────────────────

    private fun ObjectData.Card.localIdOrNull(): Long? =
        id.takeIf { it.isLocalId() }?.toLongId()?.takeIf { it > 0L }

    /** collectionType и position проставляются при записи списка */
    private fun ObjectData.Card.toWebObject(localId: Long?): WebObjectEntity = WebObjectEntity(
        collectionType = CollectionType.None,
        position = 0,
        localId = localId,
        externalId = externalId,
        elementType = getElementType(),
        name = name,
        info = this
    )

    private fun ObjectEntity.toWebObject(): WebObjectEntity? =
        (info.injectLocalObjectEntityData(this) as? ObjectData.Card)?.toWebObject(id)

    private fun HistoryEntity.toWebObject(): WebObjectEntity = WebObjectEntity(
        collectionType = CollectionType.None,
        position = 0,
        localId = localId,
        externalId = externalId,
        elementType = elementType,
        name = name,
        info = info
    )
}

/** [a1, a2], [b1, b2] -> a1, b1, a2, b2: чтобы первый список не вытеснял остальные. */
private fun <T> List<List<T>>.interleave(): List<T> {
    val longest = maxOfOrNull { it.size } ?: return emptyList()
    return (0 until longest).flatMap { index -> mapNotNull { it.getOrNull(index) } }
}
