package com.example.garden.utils.matching

import com.example.garden.database.entities.ObjectData
import com.example.garden.musicplayer.artistRefs

/** Есть ли у карточек общий автор: по MBID или по имени. Если авторы не указаны с обеих сторон, спорить не о чем. */
fun ObjectData.Card.hasCommonAuthor(other: ObjectData.Card): Boolean {
    val own = artistRefs()
    val others = other.artistRefs()
    if (own.isEmpty() && others.isEmpty()) return true
    return own.any { a ->
        others.any { b ->
            (a.musicBrainzId != null && a.musicBrainzId == b.musicBrainzId) || a.name.matchesAny(listOf(b.name))
        }
    }
}

/**
 * Неглубокое сравнение двух карточек по тому, что уже известно, без запросов: id источника,
 * иначе название, автор и длительность (если она есть у обеих).
 */
fun ObjectData.Card.isSameAs(other: ObjectData.Card): Boolean {
    if (this::class != other::class) return false
    if (externalId != null && other.externalId != null) return externalId == other.externalId
    if (!name.matchesAny(listOf(other.name))) return false
    if (this is ObjectData.Card.Artist) return true
    // у аниме и манги автора в поиске часто нет
    if (this is ObjectData.Card.Anime || this is ObjectData.Card.Manga) {
        return artistRefs().isEmpty() || other.artistRefs().isEmpty() || hasCommonAuthor(other)
    }
    if (!hasCommonAuthor(other)) return false
    if (this is ObjectData.Card.Music && other is ObjectData.Card.Music) {
        val a = durationMs ?: 0L
        val b = other.durationMs ?: 0L
        return a <= 0L || b <= 0L || durationsMatch(a, b)
    }
    return true
}

/** Локальные карточки первыми, веб-версии тех же самых отбрасываются. */
fun <T : ObjectData.Card> mergeLocalAndWeb(local: List<T>, web: List<T>): List<T> {
    val result = local.toMutableList()
    web.forEach { card -> if (result.none { it.isSameAs(card) }) result += card }
    return result
}

/** Порядок берётся из [web], но вместо веб-версий стоят локальные; остальные локальные идут в конце. */
fun <T : ObjectData.Card> substituteLocal(local: List<T>, web: List<T>): List<T> {
    val rest = local.toMutableList()
    val merged = web.map { card ->
        val own = rest.firstOrNull { it.externalId != null && it.externalId == card.externalId }
            ?: rest.firstOrNull { it.isSameAs(card) }
        if (own != null) rest.remove(own)
        own ?: card
    }
    return merged + rest
}
