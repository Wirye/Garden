package com.example.garden.utils.matching

enum class TextScript { Latin, Cyrillic, Other }

/** Преобладающая письменность строки. Цифры и знаки не учитываются; строка без букв считается латинской. */
fun String.dominantScript(): TextScript {
    var latin = 0
    var cyrillic = 0
    var other = 0
    codePoints().forEach { cp ->
        if (Character.isLetter(cp)) {
            when (Character.UnicodeScript.of(cp)) {
                Character.UnicodeScript.LATIN -> latin++
                Character.UnicodeScript.CYRILLIC -> cyrillic++
                else -> other++
            }
        }
    }
    return when {
        other > 0 && other >= latin && other >= cyrillic -> TextScript.Other
        cyrillic > latin -> TextScript.Cyrillic
        else -> TextScript.Latin
    }
}

data class NameVariant(val name: String, val locale: String? = null)

/**
 * Имя, которое удобно прочитать: латиница и кириллица остаются как есть, для остальных письменностей
 * берётся английский вариант, затем русский, затем любой латинский или кириллический.
 *
 * @param sortName "Yonezu, Kenshi": у MusicBrainz почти всегда латиницей
 */
fun pickReadableName(name: String, aliases: List<NameVariant> = emptyList(), sortName: String? = null): String {
    if (name.dominantScript() != TextScript.Other) return name
    val readable = aliases.filter { it.name.isNotBlank() && it.name.dominantScript() != TextScript.Other }
    return readable.firstOrNull { it.locale.isLanguage("en") }?.name
        ?: readable.firstOrNull { it.locale.isLanguage("ru") }?.name
        ?: sortName?.takeIf { it.isNotBlank() && it.dominantScript() == TextScript.Latin }?.unsorted()
        ?: readable.firstOrNull { it.name.dominantScript() == TextScript.Latin }?.name
        ?: readable.firstOrNull()?.name
        ?: name
}

private fun String?.isLanguage(code: String): Boolean =
    this != null && (equals(code, ignoreCase = true) || startsWith("${code}_", ignoreCase = true) || startsWith("$code-", ignoreCase = true))

/** "Yonezu, Kenshi" -> "Kenshi Yonezu"; строки без ровно одной запятой не меняются. */
private fun String.unsorted(): String {
    val parts = split(", ")
    return if (parts.size == 2) "${parts[1]} ${parts[0]}" else this
}
