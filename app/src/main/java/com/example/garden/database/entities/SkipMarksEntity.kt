package com.example.garden.database.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Опенинг и эндинг локального видео. Строка без таймкодов значит, что видео проверено, а пропускать в нём нечего. */
@Entity(tableName = "skip_marks")
data class SkipMarksEntity(
    /** Адрес видео в том же виде, в каком он лежит в LinkData.Device */
    @PrimaryKey
    val source: String,
    val openingStartMs: Long? = null,
    val openingEndMs: Long? = null,
    val endingStartMs: Long? = null,
    val endingEndMs: Long? = null
)
