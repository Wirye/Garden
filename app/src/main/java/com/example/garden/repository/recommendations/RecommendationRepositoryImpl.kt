package com.example.garden.repository.recommendations

import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.ui.utils.isNull
import com.example.garden.utils.isPlayable
import com.example.garden.utils.matching.isSameAs
import com.example.garden.utils.musicBrainzTag
import com.example.garden.utils.toMusicCard
import com.github.wirye.listenBrainzkt.model.RadioArtist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/** Локальные треки идут первыми, но не занимают всю порцию: иначе веб-рекомендаций не было бы видно. */
private const val LOCAL_PER_KIND = 5
private const val TRACKS_PER_ARTIST = 3
private const val LOCAL_TRACKS_PER_ARTIST = 2
private const val MAX_TAG_CHECKS = 25
private const val LOCAL_POPULAR = 10
private const val TOP_ARTISTS = 5
private const val MAX_POPULAR_CHECKS = 60

/** LB Radio по артисту и жанрам; ссылки на YouTube берутся из MusicBrainz. Без сети и без MBID остаются локальные. */
class RecommendationRepositoryImpl(
    private val objectRepository: ObjectRepository,
    private val musicWebRepository: MusicWebRepository,
    private val historyRepository: HistoryRepository,
    private val trackLinks: TrackLinkRepository
) : RecommendationRepository {

    override fun recommend(
        seed: RecommendationSeed,
        exclude: List<ObjectData.Card.Music>,
        withPopular: Boolean
    ): Flow<ObjectData.Card.Music> = flow {
        val used = exclude.toMutableList()

        val byArtist = seed.artists
            .flatMap { objectRepository.getCardsByArtist(it, ElementType.MusicCard) }
            .playableMusic().shuffled()
        val byGenre = if (seed.genres.isEmpty()) emptyList() else {
            objectRepository.getCardsByElementType(ElementType.MusicCard)
                .playableMusic()
                .filter { track -> track.genre.any { it in seed.genres } }
                .shuffled()
        }

        offerAll(byArtist.take(LOCAL_PER_KIND), used)
        offerAll(byGenre.take(LOCAL_PER_KIND), used)

        val mbid = seed.artists.firstNotNullOfOrNull { it.musicBrainzId }
            ?: seed.artists.firstNotNullOfOrNull { objectRepository.findArtist(it)?.externalId }
        if (mbid != null) {
            musicWebRepository.getArtistRadio(mbid).getOrNull().orEmpty()
                .shuffled()
                .sortedByDescending { it.mbid == mbid }
                .forEach { offerArtist(it, used) }
        }
        if (seed.genres.isNotEmpty()) offerByTags(seed.genres.map { it.musicBrainzTag }, used)

        offerAll(byArtist.drop(LOCAL_PER_KIND), used)
        offerAll(byGenre.drop(LOCAL_PER_KIND), used)

        if (withPopular) offerPopular(used)
    }

    /** Ничего похожего больше нет: сначала любимое пользователя, потом артисты из истории, потом популярное у всех. */
    private suspend fun FlowCollector<ObjectData.Card.Music>.offerPopular(used: MutableList<ObjectData.Card.Music>) {
        val local = objectRepository.getCardsByElementType(ElementType.MusicCard).playableMusic()
        offerAll(local.shuffled().sortedByDescending { it.favourite }.take(LOCAL_POPULAR), used)

        historyRepository.getTopArtists(TOP_ARTISTS).mapNotNull { it.musicBrainzId }.shuffled().forEach { mbid ->
            musicWebRepository.getArtistRadio(mbid).getOrNull().orEmpty().shuffled().forEach { offerArtist(it, used) }
        }

        // ссылка есть не у всех записей, поэтому проверяются по одной, пока не наберётся достаточно
        val popular = musicWebRepository.getPopularRecordings().getOrNull().orEmpty().shuffled()
        val artists = musicWebRepository.getRecordingArtists(
            popular.filter { it.artistMbids.size != 1 }.map { it.recordingMbid }
        )
        popular.map { it.toMusicCard(artists = artists[it.recordingMbid]) }
            .filter { card -> used.none { it.isSameAs(card) } }
            .take(MAX_POPULAR_CHECKS)
            .forEach { card ->
                val url = trackLinks.find(card.externalId.orEmpty()).getOrNull() ?: return@forEach
                offerAll(listOf(card.copy(song = LinkData.Url(url), isLinkChecked = true)), used)
            }

        offerAll(local.shuffled(), used)
    }

    /** Один запрос на артиста: MusicBrainz отдаёт сразу 100 записей вместе со ссылками */
    private suspend fun FlowCollector<ObjectData.Card.Music>.offerArtist(
        artist: RadioArtist,
        used: MutableList<ObjectData.Card.Music>
    ) {
        val local = objectRepository
            .getCardsByArtist(ArtistRef(artist.name.orEmpty(), artist.mbid), ElementType.MusicCard)
            .playableMusic()
        offerAll(local.shuffled().take(LOCAL_TRACKS_PER_ARTIST), used)

        val popular = artist.recordings.map { it.recordingMbid }.toSet()
        val web = musicWebRepository.getArtistRecordings(artist.mbid).getOrNull()?.items.orEmpty()
            .filter { it.video != true }
            .map { it.toMusicCard(linksLoaded = true) }
            .filter { it.isPlayable }
            .shuffled()
            .sortedByDescending { it.externalId in popular }
            .filter { card -> used.none { it.isSameAs(card) } }
            .take(TRACKS_PER_ARTIST)
        if (web.isEmpty()) return

        val localVersions = objectRepository
            .getByExternalIds(web.mapNotNull { it.externalId }, ElementType.MusicCard)
            .associateBy { it.externalId }
        val covers = musicWebRepository.getRecordingCovers(
            web.filter { it.image.isNull() }.mapNotNull { it.externalId }
        )
        offerAll(
            web.map { card ->
                val own = localVersions[card.externalId]
                    ?.let { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Music }
                own?.takeIf { it.isPlayable } ?: card.copy(image = covers[card.externalId] ?: card.image)
            },
            used
        )
    }

    /** По тегам приходят только MBID, поэтому локальные находятся сразу, а остальные проверяются по одному */
    private suspend fun FlowCollector<ObjectData.Card.Music>.offerByTags(
        tags: List<String>,
        used: MutableList<ObjectData.Card.Music>
    ) {
        val mbids = musicWebRepository.getTagsRadio(tags).getOrNull().orEmpty()
            .map { it.recordingMbid }.distinct()
        if (mbids.isEmpty()) return

        val local = objectRepository.getByExternalIds(mbids, ElementType.MusicCard)
        offerAll(local.mapNotNull { it.info.injectLocalObjectEntityData(it) as? ObjectData.Card.Music }, used)

        val known = local.mapNotNull { it.externalId }.toSet()
        mbids.filter { it !in known }.take(MAX_TAG_CHECKS).forEach { mbid ->
            val card = musicWebRepository.getRecording(mbid).getOrNull()?.toMusicCard(linksLoaded = true)
            if (card != null) offerAll(listOf(card), used)
        }
    }

    private suspend fun FlowCollector<ObjectData.Card.Music>.offerAll(
        cards: List<ObjectData.Card.Music>,
        used: MutableList<ObjectData.Card.Music>
    ) = cards.forEach { card ->
        if (card.isPlayable && used.none { it.isSameAs(card) }) {
            used += card
            emit(card)
        }
    }

    private fun List<ObjectData.Card>.playableMusic(): List<ObjectData.Card.Music> =
        filterIsInstance<ObjectData.Card.Music>().filter { it.isPlayable }
}
