package com.example.garden.utils

import java.util.UUID

/** UUID (MBID, id MangaDex) → стабильный положительный Long (для id вида "Web_<long>"). */
fun String.uuidToLongId(): Long =
    runCatching { UUID.fromString(this).mostSignificantBits and Long.MAX_VALUE }
        .getOrElse { hashCode().toLong() and Long.MAX_VALUE }
