package com.example.garden.repository.skipMarks

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import java.io.IOException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val EPISODES_URL = "https://anilibria.top/api/v1/anime/releases/episodes/"

@Serializable
private data class EpisodeMarks(val opening: MarkRange? = null, val ending: MarkRange? = null)

/** В секундах. Конец отрезка называется stop: anilibria-kt ждёт end, поэтому в её ответах таймкодов нет */
@Serializable
private data class MarkRange(val start: Double? = null, val stop: Double? = null, val end: Double? = null)

private val json = Json { ignoreUnknownKeys = true }

/** Таймкоды серии из ответа AniLibria. */
fun parseAniLibriaSkipMarks(response: String): SkipMarks {
    val marks = json.decodeFromString(EpisodeMarks.serializer(), response)
    return SkipMarks(opening = marks.opening?.toSkipRange(), ending = marks.ending?.toSkipRange())
}

private fun MarkRange.toSkipRange(): SkipRange? {
    val from = start ?: return null
    val to = stop ?: end ?: return null
    return if (to > from) SkipRange((from * 1000).toLong(), (to * 1000).toLong()) else null
}

suspend fun HttpClient.getAniLibriaSkipMarks(episodeId: String): Result<SkipMarks> = runCatching {
    val response = get(EPISODES_URL + episodeId)
    if (response.status.value != 200) throw IOException("HTTP ${response.status.value}")
    parseAniLibriaSkipMarks(response.bodyAsText())
}
