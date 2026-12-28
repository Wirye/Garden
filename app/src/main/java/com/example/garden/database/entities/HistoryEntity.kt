package com.example.garden.database.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "history",
    indices = [
        Index(value = ["localId"]),
        Index(value = ["externalId"]),
        Index(value = ["lastPlayedAt"])
    ]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val elementType: ElementType,
    val localId: Long?,
    val externalId: String?,
    val name: String,
    val info: ObjectData,
    /** Прослушивания у треков, открытия у остальных карточек */
    val playCount: Int,
    val listenedMs: Long,
    val lastPlayedAt: Long
)
