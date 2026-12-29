package com.example.garden.repository.saved

import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PageType
import com.example.garden.repository.avatars.ArtistAvatarRepository
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.getElementType
import com.example.garden.utils.isLocalId
import com.example.garden.utils.toLongId
import com.example.garden.utils.youTubeVideoId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** id карусели «Сохранённое», см. MainViewModel.insertSavedCarousel */
const val SAVED_CAROUSEL_ID = 1L

private const val NEW_CARD_ID = "Local_0"

class SavedCardsRepositoryImpl(
    private val objectRepository: ObjectRepository,
    private val webObjectsUpdater: WebObjectsUpdater,
    private val historyRepository: HistoryRepository,
    private val matchingRepository: MatchingRepository,
    private val trackLinks: TrackLinkRepository,
    private val artistAvatars: ArtistAvatarRepository,
    private val scope: CoroutineScope
) : SavedCardsRepository {

    /** Одну карточку могут сохранить дважды: кнопкой и загрузкой */
    private val mutex = Mutex()

    override suspend fun findLocal(card: ObjectData.Card): ObjectData.Card? {
        if (card.id.isLocalId() && card.id.toLongId() > 0L) {
            return objectRepository.getRootObjectById(card.id.toLongId()) as? ObjectData.Card
        }
        val sameLink = (card as? ObjectData.Card.Music)?.takeIf { it.externalId == null }?.song?.youTubeVideoId()
        val entity = when {
            card is ObjectData.Card.Anime && card.anilibriaCardId != null ->
                objectRepository.getCardByAniLibriaCardId(card.anilibriaCardId)

            card is ObjectData.Card.Manga && card.mangadexCardId != null ->
                objectRepository.getCardByMangaDexCardId(card.mangadexCardId)

            else -> null
        } ?: card.externalId?.let { objectRepository.getByExternalId(it, card.getElementType()) }

        return entity?.let { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card }
            ?: sameLink?.let { videoId ->
                objectRepository.getCardsByElementType(ElementType.MusicCard).firstOrNull {
                    it is ObjectData.Card.Music &&
                            (it.song.youTubeVideoId() == videoId || it.sourceLink.youTubeVideoId() == videoId)
                }
            }
    }

    override suspend fun save(card: ObjectData.Card): Long = mutex.withLock {
        findLocal(card)?.let { return@withLock it.id.toLongId() }

        val position = (objectRepository.getMaxChildPosition(SAVED_CAROUSEL_ID) ?: -1) + 1
        val id = objectRepository.saveObject(
            data = card.withKnownData().toNewLocalCard(position),
            page = PageType.Unspecified,
            parentId = SAVED_CAROUSEL_ID
        )
        card.externalId?.let { externalId ->
            webObjectsUpdater.linkLocal(externalId, card.getElementType(), id)
            historyRepository.onLinked(id, externalId)
            // ссылка теперь в самой карточке и больше не устареет
            if (card is ObjectData.Card.Music) trackLinks.forget(externalId)
        }
        id
    }

    /** То, что хранится отдельно, пока карточка не сохранена: ссылка трека и аватарка артиста */
    private suspend fun ObjectData.Card.withKnownData(): ObjectData.Card = when (this) {
        is ObjectData.Card.Music -> trackLinks.withKnownLink(this)
        is ObjectData.Card.Artist ->
            if (image.isNull()) externalId?.let { artistAvatars.getKnown(it) }?.let { copy(image = it) } ?: this else this

        else -> this
    }

    override fun match(id: Long) {
        scope.launch { matchingRepository.match(id) }
    }

    /** Связь с источником известна точно, поэтому записывается как указанная вручную: искать её заново не нужно. */
    private fun ObjectData.Card.toNewLocalCard(position: Int): ObjectData.Card = when (this) {
        is ObjectData.Card.Anime -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true,
            anilibriaCardId = anilibriaCardId ?: externalId?.toLongOrNull()
        )

        is ObjectData.Card.Manga -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true,
            mangadexCardId = mangadexCardId ?: externalId
        )

        is ObjectData.Card.Music -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true,
            musicBrainzCardId = musicBrainzCardId ?: externalId
        )

        is ObjectData.Card.Album -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true,
            musicBrainzCardId = musicBrainzCardId ?: externalId
        )

        is ObjectData.Card.Artist -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true,
            musicBrainzCardId = musicBrainzCardId ?: externalId
        )

        is ObjectData.Card.Playlist -> copy(
            id = NEW_CARD_ID, position = position, link = LinkData.Self, isUserCreated = true
        )
    }
}
