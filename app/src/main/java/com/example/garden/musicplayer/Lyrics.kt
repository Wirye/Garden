package com.example.garden.musicplayer

data class SyncedLine(val timeMs: Long, val text: String)

sealed interface ParsedLyrics {
    data class Plain(val lines: List<String>) : ParsedLyrics
    data class Synced(val lines: List<SyncedLine>) : ParsedLyrics
}

// Теги времени в начале строки: [mm:ss], [mm:ss.x], [mm:ss.xx], [mm:ss.xxx]; их может быть несколько.
private val LEADING_TAGS = Regex("""^\s*((?:\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?])+)""")
private val SINGLE_TAG = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
private val LINE_BREAK = Regex("""\r\n|\n|\r""")

/** Никогда не бросает исключений: синхронизированный текст разбирается по меткам, остальное считается обычным. */
fun parseLyrics(raw: String): ParsedLyrics {
    val lines = raw.split(LINE_BREAK)
    val synced = ArrayList<SyncedLine>()

    for (line in lines) {
        val head = LEADING_TAGS.find(line) ?: continue // метаданные [ar:], [ti:] и обычные строки пропускаем
        val text = line.substring(head.range.last + 1).trim()
        for (m in SINGLE_TAG.findAll(head.groupValues[1])) {
            val (mm, ss, frac) = m.destructured
            val ms = mm.toLong() * 60_000L + ss.toLong() * 1_000L + frac.padEnd(3, '0').toLong()
            synced += SyncedLine(ms, text) // пустой text — инструментальный фрагмент, в UI рисуем ♪
        }
    }

    if (synced.isNotEmpty()) return ParsedLyrics.Synced(synced.sortedBy { it.timeMs })

    val plain = lines.map { it.trimEnd() }
        .dropWhile { it.isBlank() }
        .dropLastWhile { it.isBlank() }
    return ParsedLyrics.Plain(plain)
}

/** Индекс активной строки для позиции (последняя строка с timeMs <= positionMs) или -1. Бинарный поиск. */
fun List<SyncedLine>.activeIndexAt(positionMs: Long): Int {
    var lo = 0
    var hi = lastIndex
    var result = -1
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (this[mid].timeMs <= positionMs) { result = mid; lo = mid + 1 } else hi = mid - 1
    }
    return result
}
