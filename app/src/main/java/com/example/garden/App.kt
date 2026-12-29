package com.example.garden

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.example.garden.appsettings.AuthManager
import com.example.garden.appsettings.SettingsManager
import com.example.garden.database.AppDatabase
import com.example.garden.musicplayer.MusicCache
import com.example.garden.repository.avatars.ArtistAvatarRepository
import com.example.garden.repository.avatars.ArtistAvatarRepositoryImpl
import com.example.garden.repository.downloads.DownloadFiles
import com.example.garden.repository.downloads.DownloadProcessor
import com.example.garden.repository.downloads.DownloadRepository
import com.example.garden.repository.downloads.DownloadRepositoryImpl
import com.example.garden.repository.downloads.DownloadWorker
import com.example.garden.repository.downloads.FileDownloader
import com.example.garden.repository.downloads.TrackExporter
import com.example.garden.repository.history.HistoryRepository
import com.example.garden.repository.history.HistoryRepositoryImpl
import com.example.garden.repository.lyrics.LyricsRepository
import com.example.garden.repository.lyrics.LyricsRepositoryImpl
import com.example.garden.repository.matching.MatchingRepository
import com.example.garden.repository.matching.MatchingRepositoryImpl
import com.example.garden.repository.music.MusicWebRepository
import com.example.garden.repository.music.MusicWebRepositoryImpl
import com.example.garden.repository.music.RequestRetry
import com.example.garden.repository.music.createLoggingHttpClient
import com.example.garden.repository.objects.ObjectRepository
import com.example.garden.repository.objects.ObjectRepositoryImpl
import com.example.garden.repository.queue.QueueRepository
import com.example.garden.repository.queue.QueueRepositoryImpl
import com.example.garden.repository.recommendations.RecommendationRepository
import com.example.garden.repository.recommendations.RecommendationRepositoryImpl
import com.example.garden.repository.saved.SavedCardsRepository
import com.example.garden.repository.saved.SavedCardsRepositoryImpl
import com.example.garden.repository.share.YouTubeImporter
import com.example.garden.repository.skipMarks.SkipMarksRepository
import com.example.garden.repository.skipMarks.SkipMarksRepositoryImpl
import com.example.garden.repository.skipMarks.getAniLibriaSkipMarks
import com.example.garden.repository.stream.StreamRepository
import com.example.garden.repository.stream.StreamRepositoryImpl
import com.example.garden.repository.stream.YouTubeCookies
import com.example.garden.repository.trackLinks.TrackLinkRepository
import com.example.garden.repository.trackLinks.TrackLinkRepositoryImpl
import com.example.garden.repository.webObjects.WebObjectsUpdater
import com.example.garden.utils.UserMessages
import com.example.garden.utils.getMediaDuration
import com.example.garden.utils.isOnline
import com.github.wirye.listenBrainzkt.ListenBrainzClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import io.ktor.client.HttpClient

private const val MAX_IMAGE_REQUESTS = 24
private const val IMAGE_CACHE_BYTES = 512L * 1024 * 1024

/** Здесь собрано то, что нужно и экрану, и MusicPlaybackService: сервис работает и без активити. */
class App : Application(), ImageLoaderFactory {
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

    val trackLinkRepository: TrackLinkRepository by lazy {
        TrackLinkRepositoryImpl(
            dao = database.trackLinkDao(),
            objectRepository = objectRepository,
            musicWebRepository = musicWebRepository,
            scope = applicationScope
        )
    }

    val artistAvatarRepository: ArtistAvatarRepository by lazy {
        ArtistAvatarRepositoryImpl(
            dao = database.artistAvatarDao(),
            musicWebRepository = musicWebRepository,
            streamRepository = streamRepository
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
        StreamRepositoryImpl(context = this, scope = applicationScope, cookies = youTubeCookies)
    }

    val musicCache by lazy { MusicCache(context = this) }

    val youTubeCookies by lazy { YouTubeCookies(context = this) }

    private val aniLibriaHttpClient by lazy { createLoggingHttpClient("AniLibria") ?: HttpClient() }
    private val aniLibriaRetry = RequestRetry("AniLibria")

    /** ИИ, который ищет опенинг и эндинг в файлах, подключается здесь: detector = ... */
    val skipMarksRepository: SkipMarksRepository by lazy {
        SkipMarksRepositoryImpl(
            dao = database.skipMarksDao(),
            scope = applicationScope,
            getWebMarks = { episodeId ->
                aniLibriaRetry.run("skipMarks $episodeId") { aniLibriaHttpClient.getAniLibriaSkipMarks(episodeId) }
            },
            detector = null
        )
    }

    val savedCardsRepository: SavedCardsRepository by lazy {
        SavedCardsRepositoryImpl(
            objectRepository = objectRepository,
            webObjectsUpdater = webObjectsUpdater,
            historyRepository = historyRepository,
            matchingRepository = matchingRepository,
            trackLinks = trackLinkRepository,
            artistAvatars = artistAvatarRepository,
            scope = applicationScope
        )
    }

    private val fileDownloader by lazy { FileDownloader(UserAgent) }

    val downloadRepository: DownloadRepository by lazy {
        val files = DownloadFiles(context = this)
        DownloadRepositoryImpl(
            dao = database.downloadDao(),
            objectRepository = objectRepository,
            processor = DownloadProcessor(
                files = files,
                downloader = fileDownloader,
                objectRepository = objectRepository,
                savedCardsRepository = savedCardsRepository,
                streamRepository = streamRepository,
                skipMarksRepository = skipMarksRepository,
                aniLibria = { AniLibriaClient },
                mangaDex = { MangaDexClient },
                getDurationMs = { path -> getMediaDuration(path) }
            ),
            files = files,
            startWorker = { DownloadWorker.start(this) },
            isOnline = { isOnline() }
        )
    }

    val trackExporter by lazy { TrackExporter(context = this) }

    val youTubeImporter by lazy {
        YouTubeImporter(
            streamRepository = streamRepository,
            savedCardsRepository = savedCardsRepository,
            downloadRepository = downloadRepository,
            downloader = fileDownloader,
            messages = messages
        )
    }

    val lyricsRepository: LyricsRepository by lazy {
        LyricsRepositoryImpl(objectRepository, settingsManager)
    }

    private val recommendationRepository: RecommendationRepository by lazy {
        RecommendationRepositoryImpl(objectRepository, musicWebRepository, historyRepository, trackLinkRepository)
    }

    val queueRepository: QueueRepository by lazy {
        QueueRepositoryImpl(
            context = this,
            scope = applicationScope,
            dao = database.webObjectDataDao(),
            updater = webObjectsUpdater,
            objectRepository = objectRepository,
            trackLinks = trackLinkRepository,
            recommendationRepository = recommendationRepository
        )
    }

    /**
     * Обложки лежат на archive.org: он отвечает медленно, а Cover Art Archive ещё и дважды переадресует.
     * По умолчанию к одному сайту идёт не больше 5 запросов сразу, и на экране с обложками собиралась очередь.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient {
            OkHttpClient.Builder()
                .dispatcher(
                    Dispatcher().apply {
                        maxRequests = MAX_IMAGE_REQUESTS
                        maxRequestsPerHost = MAX_IMAGE_REQUESTS
                    }
                )
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("image_cache"))
                .maxSizeBytes(IMAGE_CACHE_BYTES)
                .build()
        }
        // адрес картинки у всех источников меняется вместе с картинкой: перепроверять сохранённую незачем
        .respectCacheHeaders(false)
        .build()
}
