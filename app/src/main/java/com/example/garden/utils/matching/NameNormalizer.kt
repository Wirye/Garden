package com.example.garden.utils.matching

import java.text.Normalizer

private val SPACES = Regex("""\s+""")
private val DASHES = Regex("""[\u2010-\u2015\u2212]""")
private val APOSTROPHES = Regex("""[\u2018\u2019\u02BC\u0060\u00B4]""")
private val QUOTES = Regex("""[\u201C\u201D\u201E\u00AB\u00BB]""")

/** Приводит название к виду для сравнения: регистр, ё/е, пробелы, полуширинные и «типографские» символы. */
fun String.normalizeForMatch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFKC)
        .lowercase()
        .replace('ё', 'е')
        .replace(DASHES, "-")
        .replace(APOSTROPHES, "'")
        .replace(QUOTES, "\"")
        .replace(SPACES, " ")
        .trim()

/** Совпадает ли имя хотя бы с одним из вариантов (названия, алиасы). */
fun String.matchesAny(variants: Iterable<String?>): Boolean {
    val own = normalizeForMatch()
    return own.isNotEmpty() && variants.any { it != null && it.normalizeForMatch() == own }
}
