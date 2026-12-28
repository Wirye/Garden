package com.example.garden.database.converters

import androidx.room.TypeConverter
import com.example.garden.database.entities.DownloadState
import com.example.garden.database.entities.DownloadTarget
import kotlinx.serialization.json.Json

class DownloadConverters {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @TypeConverter
    fun fromDownloadState(value: DownloadState): String = value.name

    @TypeConverter
    fun toDownloadState(value: String): DownloadState = DownloadState.valueOf(value)

    @TypeConverter
    fun fromDownloadTarget(value: DownloadTarget): String =
        json.encodeToString(DownloadTarget.serializer(), value)

    @TypeConverter
    fun toDownloadTarget(value: String): DownloadTarget =
        json.decodeFromString(DownloadTarget.serializer(), value)
}
