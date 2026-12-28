package com.example.garden.utils

import android.os.LocaleList

/** Языки системы по порядку, в виде кодов: "pt-br", "ru". */
fun systemLanguages(): List<String> {
    val locales = LocaleList.getDefault()
    return (0 until locales.size()).map { locales[it].toLanguageTag().lowercase() }
}

/**
 * Самый подходящий код из [available]: сначала точное совпадение с языком системы (pt-br), затем тот же язык
 * без региона (pt), затем любой его вариант (es-la для es-mx). Если ничего не подошло, null.
 */
fun pickLanguage(available: Collection<String>, preferred: List<String> = systemLanguages()): String? {
    val byCode = available.associateBy { it.lowercase() }
    return preferred.firstNotNullOfOrNull { tag ->
        val language = tag.substringBefore('-')
        // у китайского письменность стоит перед регионом: zh-hant-tw
        val isTraditionalChinese = language == "zh" && listOf("-hant", "-tw", "-hk", "-mo").any { it in tag }
        byCode[tag]
            ?: (if (isTraditionalChinese) byCode["zh-hk"] else null)
            ?: byCode[language]
            ?: byCode.entries.firstOrNull { (code, _) -> code.substringBefore('-') == language }?.value
    }
}
