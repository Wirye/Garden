package com.example.garden.database.entities

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Одна строка = одна карточка в одном списке. */
@Entity(
    tableName = "webObjectData",
    indices = [
        Index(value = ["collectionType", "position"]),
        Index(value = ["externalId"]),
        Index(value = ["localId"])
    ]
)
data class WebObjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** В каком списке лежит */
    val collectionType: CollectionType,
    val position: Int,
    /** Локальная версия */
    val localId: Long? = null,
    val externalId: String? = null,
    val elementType: ElementType,
    val name: String,
    /** Снимок веб-версии */
    val info: ObjectData
)

/** Строка списка вместе с локальной версией, если она есть: показывать и играть нужно её. */
data class WebObjectWithLocal(
    @Embedded
    val web: WebObjectEntity,
    @Embedded(prefix = "local_")
    val local: ObjectEntity?
)

fun WebObjectWithLocal.toCard(): ObjectData.Card? =
    (local?.let { it.info.injectLocalObjectEntityData(it) }
        ?: web.info.injectWebObjectEntityData(web)) as? ObjectData.Card
