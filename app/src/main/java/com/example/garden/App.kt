package com.example.garden

import android.app.Application
import com.example.garden.appsettings.AuthManager
import com.example.garden.appsettings.SettingsManager
import com.example.garden.database.AppDatabase
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.history.HistoryRepositoryImpl
import com.example.garden.repository.lyrics.LyricsRepository
import com.example.garden.repository.lyrics.LyricsRepositoryImpl
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.matching.MatchingRepositoryImpl
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.music.createLoggingHttpClient
import com.example.garden.repository.music.MusicWebRepositoryImpl
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.objects.ObjectRepositoryImpl
import com.example.garden.repository.queue.QueueRepository
import com.example.garden.repository.queue.QueueRepositoryImpl
import com.example.garden.repository.recommendations.RecommendationRepository
import com.example.garden.repository.recommendations.RecommendationRepositoryImpl
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.repository.stream.StreamRepositoryImpl
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.utils.UserMessages
import com.github.wirye.listenBrainzkt.ListenBrainzClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Здесь собрано то, что нужно и экрану, и MusicPlaybackService: сервис работает и без активити. */
class App: Application() {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val messages = UserMessages()

    val database: AppDatabase by lazy { AppDatabase.getDatabase(this) }

    val authManager by lazy { AuthManager(context = this) }

    val settingsManager by lazy { SettingsManager(context = this) }

    private val listenBrainzClient by lazy {
        ListenBrainzClient(
            userAgent = UserAgent,
            customHttpClient = createLoggingHttpClient("ListenBrainz"),
            tokenProvider = { authManager.getListenBrainzToken() }
        )
    }

    val objectRepository: ObjectRepository by lazy {
        ObjectRepositoryImpl(database, database.objectDataDao())
    }

    val musicWebRepository: MusicWebRepository by lazy {
        MusicWebRepositoryImpl(
            musicBrainz = { MusicBrainzClient },
            listenBrainz = { listenBrainzClient },
            messages = messages
        )
    }

    val historyRepository: HistoryRepository by lazy {
        HistoryRepositoryImpl(database, database.historyDao())
    }

    val webObjectsUpdater by lazy {
        WebObjectsUpdater(
            db = database,
            dao = database.webObjectDataDao(),
            objectDao = database.objectDataDao(),
            historyDao = database.historyDao(),
            historyRepository = historyRepository,
            musicWebRepository = musicWebRepository,
            authManager = authManager
        )
    }

    val matchingRepository: MatchingRepository by lazy {
        MatchingRepositoryImpl(
            db = database,
            dao = database.objectDataDao(),
            musicWebRepository = musicWebRepository,
            historyRepository = historyRepository,
            updater = webObjectsUpdater
        )
    }

    val streamRepository: StreamRepository by lazy {
        StreamRepositoryImpl(context = this, scope = applicationScope)
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepositoryImpl(objectRepository, settingsManager)
    }

    private val recommendationRepository: RecommendationRepository by lazy {
        RecommendationRepositoryImpl(objectRepository, musicWebRepository)
    }

    val queueRepository: QueueRepository by lazy {
        QueueRepositoryImpl(
            context = this,
            scope = applicationScope,
            dao = database.webObjectDataDao(),
            updater = webObjectsUpdater,
            objectRepository = objectRepository,
            musicWebRepository = musicWebRepository,
            recommendationRepository = recommendationRepository
        )
    }
}
