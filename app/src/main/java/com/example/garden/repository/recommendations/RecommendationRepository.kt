package com.example.garden.repository.recommendations

import com.example.garden.database.entities.MusicGenre
import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.ArtistRef
import kotlinx.coroutines.flow.Flow

data class RecommendationSeed(
    val artists: List<ArtistRef>,
    val genres: List<MusicGenre> = emptyList()
)

interface RecommendationRepository {
    /**
     * Треки, которые точно можно проиграть. Локальные приходят сразу, веб-кандидаты по мере проверки ссылок.
     * Поток сам не ограничивает количество: лишнее отсекает take().
     *
     * @param exclude то, что уже стоит в очереди
     * @param withPopular когда похожее закончится, продолжить тем, что слушают чаще всего: сам пользователь и все
     */
    fun recommend(
        seed: RecommendationSeed,
        exclude: List<ObjectData.Card.Music>,
        withPopular: Boolean = true
    ): Flow<ObjectData.Card.Music>
}
