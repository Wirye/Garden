package com.example.garden.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Загрузки и таймкоды опенингов. Без миграции Room пересоздал бы базу, и карточки пропали бы. */
val MIGRATION_51_52 = object : Migration(51, 52) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `downloads` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`cardId` INTEGER NOT NULL, " +
                    "`elementType` TEXT NOT NULL, " +
                    "`link` TEXT NOT NULL, " +
                    "`target` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`state` TEXT NOT NULL, " +
                    "`error` TEXT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_cardId` ON `downloads` (`cardId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `skip_marks` (" +
                    "`source` TEXT NOT NULL, " +
                    "`openingStartMs` INTEGER, " +
                    "`openingEndMs` INTEGER, " +
                    "`endingStartMs` INTEGER, " +
                    "`endingEndMs` INTEGER, " +
                    "PRIMARY KEY(`source`))"
        )
    }
}

/** Ссылки на YouTube для треков без карточек и аватарки каналов. */
val MIGRATION_52_53 = object : Migration(52, 53) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `track_links` (" +
                    "`mbid` TEXT NOT NULL, " +
                    "`url` TEXT, " +
                    "`isManual` INTEGER NOT NULL, " +
                    "`savedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`mbid`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `artist_avatars` (" +
                    "`mbid` TEXT NOT NULL, " +
                    "`url` TEXT, " +
                    "`savedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`mbid`))"
        )
    }
}

val MIGRATION_53_54 = object : Migration(53, 54) {
    override fun migrate(db: SupportSQLiteDatabase) {}
}
