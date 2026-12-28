package com.example.garden.repository.downloads

import java.net.URI

data class HlsVariant(val url: String, val height: Int?, val bandwidth: Long)

/** Ключ AES-128. [iv] в плейлисте может не быть: тогда им служит номер сегмента */
data class HlsKey(val url: String, val iv: ByteArray)

data class HlsPart(
    val url: String,
    /** Кусок файла, если несколько сегментов лежат в одном */
    val range: LongRange? = null,
    val key: HlsKey? = null
)

data class HlsSegment(val part: HlsPart, val duration: String, val isDiscontinuity: Boolean)

data class HlsMedia(
    val segments: List<HlsSegment>,
    /** Начало файла fMP4. У сегментов MPEG-TS его нет */
    val init: HlsPart?,
    val targetDuration: String?
) {
    /** Время в сегментах идёт подряд: их можно просто склеить в один файл */
    val isJoinable: Boolean get() = segments.drop(1).none { it.isDiscontinuity }
}

class HlsUnsupportedException(message: String) : Exception(message)

fun isHlsMaster(text: String): Boolean = "#EXT-X-STREAM-INF" in text

/** Варианты качества из главного плейлиста. */
fun parseHlsMaster(text: String, baseUrl: String): List<HlsVariant> {
    val lines = text.lines().map { it.trim() }
    if (lines.any { it.startsWith("#EXT-X-MEDIA:") && "TYPE=AUDIO" in it && "URI=" in it }) {
        throw HlsUnsupportedException("звук лежит отдельно от видео")
    }
    return lines.mapIndexedNotNull { index, line ->
        if (!line.startsWith("#EXT-X-STREAM-INF:")) return@mapIndexedNotNull null
        val url = lines.drop(index + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return@mapIndexedNotNull null
        val attributes = line.hlsAttributes()
        HlsVariant(
            url = resolveUrl(baseUrl, url),
            height = attributes["RESOLUTION"]?.substringAfter('x', "")?.toIntOrNull(),
            bandwidth = attributes["BANDWIDTH"]?.toLongOrNull() ?: 0L
        )
    }
}

fun parseHlsMedia(text: String, baseUrl: String): HlsMedia {
    val segments = mutableListOf<HlsSegment>()
    var init: HlsPart? = null
    var targetDuration: String? = null
    var sequence = 0L
    var keyUrl: String? = null
    var keyIv: ByteArray? = null
    var duration = "0"
    var isDiscontinuity = false
    var range: LongRange? = null
    var previousEnd = 0L

    fun key(): HlsKey? = keyUrl?.let { HlsKey(it, keyIv ?: sequence.toIv()) }

    text.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
        when {
            line.startsWith("#EXT-X-TARGETDURATION:") -> targetDuration = line.substringAfter(':')
            line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> sequence = line.substringAfter(':').toLongOrNull() ?: 0L
            line.startsWith("#EXTINF:") -> duration = line.substringAfter(':').substringBefore(',')
            line == "#EXT-X-DISCONTINUITY" -> isDiscontinuity = true

            line.startsWith("#EXT-X-BYTERANGE:") -> {
                range = parseRange(line.substringAfter(':'), previousEnd)
            }

            line.startsWith("#EXT-X-KEY:") -> {
                val attributes = line.hlsAttributes()
                when (val method = attributes["METHOD"]) {
                    "NONE" -> {
                        keyUrl = null
                        keyIv = null
                    }

                    "AES-128" -> {
                        keyUrl = resolveUrl(baseUrl, attributes["URI"].orEmpty())
                        keyIv = attributes["IV"]?.hexToIv()
                    }

                    else -> throw HlsUnsupportedException("неизвестное шифрование $method")
                }
            }

            line.startsWith("#EXT-X-MAP:") -> {
                val attributes = line.hlsAttributes()
                if (init != null) throw HlsUnsupportedException("видео из нескольких частей")
                init = HlsPart(
                    url = resolveUrl(baseUrl, attributes["URI"].orEmpty()),
                    range = attributes["BYTERANGE"]?.let { parseRange(it, 0L) },
                    key = key()
                )
            }

            !line.startsWith("#") -> {
                segments += HlsSegment(HlsPart(resolveUrl(baseUrl, line), range, key()), duration, isDiscontinuity)
                previousEnd = range?.let { it.last + 1 } ?: 0L
                range = null
                isDiscontinuity = false
                sequence++
            }
        }
    }
    if (segments.isEmpty()) throw HlsUnsupportedException("в плейлисте нет видео")
    return HlsMedia(segments, init, targetDuration)
}

/** Плейлист для уже скачанных и расшифрованных файлов, лежащих рядом с ним. */
fun HlsMedia.toLocalPlaylist(initName: String?, segmentName: (Int) -> String): String = buildString {
    appendLine("#EXTM3U")
    appendLine("#EXT-X-VERSION:7")
    appendLine("#EXT-X-PLAYLIST-TYPE:VOD")
    targetDuration?.let { appendLine("#EXT-X-TARGETDURATION:$it") }
    initName?.let { appendLine("#EXT-X-MAP:URI=\"$it\"") }
    segments.forEachIndexed { index, segment ->
        if (segment.isDiscontinuity) appendLine("#EXT-X-DISCONTINUITY")
        appendLine("#EXTINF:${segment.duration},")
        appendLine(segmentName(index))
    }
    appendLine("#EXT-X-ENDLIST")
}

private fun resolveUrl(baseUrl: String, url: String): String = URI(baseUrl).resolve(url).toString()

/** "длина@начало"; без начала кусок идёт сразу за предыдущим */
private fun parseRange(value: String, previousEnd: Long): LongRange {
    val length = value.substringBefore('@').toLong()
    val start = value.substringAfter('@', "").toLongOrNull() ?: previousEnd
    return start until start + length
}

private val ATTRIBUTE = Regex("""([A-Z0-9-]+)=("[^"]*"|[^,]*)""")

private fun String.hlsAttributes(): Map<String, String> =
    ATTRIBUTE.findAll(substringAfter(':')).associate { it.groupValues[1] to it.groupValues[2].trim('"') }

private fun String.hexToIv(): ByteArray =
    removePrefix("0x").removePrefix("0X").padStart(32, '0').chunked(2).map { it.toInt(16).toByte() }.toByteArray()

private fun Long.toIv(): ByteArray = ByteArray(16) { index ->
    if (index < 8) 0 else (this ushr (8 * (15 - index))).toByte()
}
