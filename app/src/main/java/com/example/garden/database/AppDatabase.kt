package com.example.garden.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.garden.database.converters.Converters
import com.example.garden.database.converters.DownloadConverters
import com.example.garden.database.converters.GridGenreConverters
import com.example.garden.database.converters.ImageDataConverter
import com.example.garden.database.converters.LinkDataConverter
import com.example.garden.database.converters.ObjectDataConverter
import com.example.garden.database.dao.ArtistAvatarDao
import com.example.garden.database.dao.DownloadDao
import com.example.garden.database.dao.HistoryDao
import com.example.garden.database.dao.ObjectDataDao
import com.example.garden.database.dao.ObjectLinkDao
import com.example.garden.database.dao.RecentQueriesDao
import com.example.garden.database.dao.SkipMarksDao
import com.example.garden.database.dao.TrackLinkDao
import com.example.garden.database.dao.WebObjectDataDao
import com.example.garden.database.entities.ArtistAvatarEntity
import com.example.garden.database.entities.DownloadEntity
import com.example.garden.database.entities.HistoryEntity
import com.example.garden.database.entities.ObjectEntity
import com.example.garden.database.entities.ObjectFtsEntity
import com.example.garden.database.entities.ObjectLinkEntity
import com.example.garden.database.entities.RecentQueriesEntity
import com.example.garden.database.entities.ResolvedObjectEntity
import com.example.garden.database.entities.SkipMarksEntity
import com.example.garden.database.entities.TrackLinkEntity
import com.example.garden.database.entities.WebObjectEntity

@Database(
    entities = [
        ObjectEntity::class,
        ObjectLinkEntity::class,
        ObjectFtsEntity::class,
        RecentQueriesEntity::class,
        WebObjectEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        SkipMarksEntity::class,
        TrackLinkEntity::class,
        ArtistAvatarEntity::class,
    ],
    views = [ResolvedObjectEntity::class],
    version = 53,
    exportSchema = false
)
@TypeConverters(
    Converters::class,
    ImageDataConverter::class,
    LinkDataConverter::class,
    ObjectDataConverter::class,
    GridGenreConverters::class,
    DownloadConverters::class,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun objectDataDao(): ObjectDataDao
    abstract fun objectLinkDao(): ObjectLinkDao
    abstract fun resentQueriesDao(): RecentQueriesDao
    abstract fun webObjectDataDao(): WebObjectDataDao
    abstract fun historyDao(): HistoryDao
    abstract fun downloadDao(): DownloadDao
    abstract fun skipMarksDao(): SkipMarksDao
    abstract fun trackLinkDao(): TrackLinkDao
    abstract fun artistAvatarDao(): ArtistAvatarDao

    companion object {
        @Volatile
        private var Instance: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return Instance ?: synchronized(this) {
                try {
                    buildDatabase(context)
                } catch (_: Exception) {
                    context.deleteDatabase("garden_beta.db")
                    context.deleteDatabase("garden_beta_v14.db")
                    buildDatabase(context)
                }
            }
        }

        private fun buildDatabase(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "garden_beta.db"
            )
                .addMigrations(MIGRATION_51_52, MIGRATION_52_53)
                .fallbackToDestructiveMigrationOnDowngrade(true)
                .fallbackToDestructiveMigration(true)
                .build()
                .also { Instance = it }
        }
    }
}
