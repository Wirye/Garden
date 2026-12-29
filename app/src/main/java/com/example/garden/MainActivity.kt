package com.example.garden

import android.content.Intent
import android.os.Bundle
import android.os.Parcelable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.garden.appsettings.AuthManager
import com.example.garden.database.AppDatabase
import com.example.garden.database.entities.ArtistType
import com.example.garden.database.entities.CardSize
import com.example.garden.database.entities.CarouselType
import com.example.garden.database.entities.ChapterInfo
import com.example.garden.database.entities.CollectionType
import com.example.garden.database.entities.ElementType
import com.example.garden.database.entities.EpisodeInfo
import com.example.garden.database.entities.GridGenreItem
import com.example.garden.database.entities.ImageData
import com.example.garden.database.entities.LayoutType
import com.example.garden.database.entities.LinkData
import com.example.garden.database.entities.ObjectData
import com.example.garden.database.entities.PageType
import com.example.garden.database.entities.PlayListType
import com.example.garden.database.entities.SizeType
import com.example.garden.repository.artists.ArtistsRepository
import com.example.garden.repository.artists.ArtistsRepositoryImpl
import com.example.garden.repository.auth.AuthRepositoryImpl
import com.example.garden.repository.downloads.DownloadPlanner
import com.example.garden.repository.music.createMusicBrainzHttpClient
import com.example.garden.repository.objectLinks.ObjectLinksRepositoryImpl
import com.example.garden.repository.objects.ObjectRepositoryImpl
import com.example.garden.repository.recentQueries.RecentQueriesRepositoryImpl
import com.example.garden.repository.uiRepository.UiRepositoryImpl
import com.example.garden.repository.webObjects.WebObjectsRepositoryImpl
import com.example.garden.ui.screens.AnimePageUiState
import com.example.garden.ui.screens.MainScreen
import com.example.garden.ui.screens.MangaPageUiState
import com.example.garden.ui.screens.PageWithSearchInput
import com.example.garden.ui.theme.GardenTheme
import com.example.garden.utils.getValidLayerId
import com.example.garden.viewmodel.AuthViewModel
import com.example.garden.viewmodel.DownloadsViewModel
import com.example.garden.viewmodel.LayersViewModel
import com.example.garden.viewmodel.MainViewModel
import com.example.garden.viewmodel.MusicPagesViewModel
import com.example.garden.viewmodel.MusicPlayerViewModel
import com.example.garden.viewmodel.MusicSettingsViewModel
import com.example.garden.viewmodel.ObjectLinksViewModel
import com.example.garden.viewmodel.RecentQueriesViewModel
import com.example.garden.viewmodel.ResultSenderViewModel
import com.example.garden.viewmodel.SearchViewModel
import com.example.garden.viewmodel.WatchAllSource
import com.example.garden.viewmodel.utils.customViewModelFactory
import com.github.wirye.anilibriakt.AniLibriaClient
import com.github.wirye.lrclibkt.LrclibClient
import com.github.wirye.mangaDexKt.MangaDexClient
import com.github.wirye.musicBrainzkt.MusicBrainzClient
import java.io.IOException
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.launch
import kotlinx.parcelize.Parcelize

sealed class Layer(
    val id: Long = getValidLayerId(),
    var firstElementPosition: Int = 0
) : Parcelable {

    @Parcelize
    data class AnimePage(
        val card: ObjectData.Card.Anime,
        var uiState: AnimePageUiState,
    ) : Layer()

    @Parcelize
    data class MainPage(
        val page: PageType,
        val scrollPositionCarousels: MutableMap<String, Int>,
        var mainRecyclerScrollPosition: Int
    ) : Layer()

    @Parcelize
    data class OverLay(
        val info: OverLayLayer,
    ) : Layer()

    @Parcelize
    data class VideoPlayer(
        val resultKey: String,
        var episodesList: List<EpisodeInfo>,
        var titleName: String,
        var cardId: Long,
        var anilibriaCardId: Long?,
        var startEpisodePosition: Int? = null,
        var lastVoiceName: String? = null,
    ) : Layer()

    @Parcelize
    data class CreateCardPage(
        val parentId: Long,
        val cardId: String? = null,
        val cardPosition: Int = -1,
        var name: String,
        var image: ImageData? = null,
        var description: String,
        var authorsList: List<String>,
        var artistType: ArtistType? = null,
        var genreList: List<GridGenreItem>,
        var episodesList: List<EpisodeInfo>,
        var cardType: ElementType,
        var chaptersList: List<ChapterInfo>,
        var cardsList: List<Long>,
        var horizontalVideo: LinkData? = null,
        var song: LinkData? = null,
        /** Откуда скачан трек. Не редактируется */
        val sourceLink: LinkData? = null,
        var carouselType: CarouselType,
        var playlistType: PlayListType,
        var anilibriaCardId: Long? = null,
        var musicBrainzCardId: String? = null,
        var mangadexCardId: String? = null,
        var linkTargetObjId: Long? = null,
        var lyrics: String? = null,
    ) : Layer()

    @Parcelize
    data class CreateCarouselPage(
        val localLayer: MainPage = MainPage(PageType.Home, mutableMapOf(), 0),
        var name: String,
        val page: PageType,
        var childsCornerRadius: SizeType,
        var childsShowName: Boolean,
        var childsNamePosition: Int,
        var layoutType: LayoutType,
        var objectsInOneLine: Int?,
        var maxLines: Int?,
        var dovodchik: Boolean,
        var showDovodchikDots: Boolean,
        var carouselType: CarouselType,
        var carouselCollectionType: CollectionType,
        var showIco: Boolean = false,
        var ico: ImageData? = null,
        var adaptiveGridSize: Boolean = false,
        var maxObjectsInOneLineForAdaptiveSize: Int? = null,
        var maxLinesForAdaptiveSize: Int? = null,
        var childsSize: CardSize = CardSize.MEDIUM,
        var childsShowAuthor: Boolean = false,
        val carouselId: String? = null,
        val carouselPosition: Int = -1
    ) : Layer()

    @Parcelize
    data class PageWithSearch(
        var startsInfo: PageWithSearchInput,
        val key: String
    ) : Layer()

    @Parcelize
    data class UnspecifiedPage(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class AppSettings(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class AboutAppPage(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class AniLibertyLoginPage(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class Downloads(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class YouTubeLoginPage(
        val nothing: Int = 0
    ) : Layer()

    @Parcelize
    data class MangaReader(
        val resultKey: String,
        var chapters: List<ChapterInfo>,
        var title: String,
        var cardId: Long,
        var mangaDexCardId: String?,
        var startChapterPosition: Int? = null,
        var lastTranslation: String? = null,
    ) : Layer()

    @Parcelize
    data class MangaPage(
        val card: ObjectData.Card.Manga,
        val uiState: MangaPageUiState = MangaPageUiState.Chapters
    ) : Layer()
    @Parcelize
    data class MusicPlayer(
        val card: ObjectData.Card.Music,
    ) : Layer()

    @Parcelize
    data class ArtistPage(
        val card: ObjectData.Card.Artist
    ) : Layer()

    @Parcelize
    data class AlbumPage(
        val card: ObjectData.Card.Album
    ) : Layer()

    @Parcelize
    data class PlaylistPage(
        val card: ObjectData.Card.Playlist
    ) : Layer()

    @Parcelize
    data class WatchAll(
        val title: String,
        val source: WatchAllSource
    ) : Layer()

    @Parcelize
    data class LyricsEditor(
        val resultKey: String,
        val lyrics: String? = null,
        val name: String,
        val authors: List<String> = emptyList(),
        val fileUri: String?
    ) : Layer()
}

@Parcelize
enum class GlobalSearchState : Parcelable {
    Searching, Found
}

@Parcelize
sealed class OverLayLayer : Parcelable {
    @Parcelize
    data class GlobalSearch(
        var state: GlobalSearchState
    ) : OverLayLayer()
}

object ResultKeys {
    var lastPageWithSearchId = 0L
    fun getPageWithSearchKey(): String {
        val res = lastPageWithSearchId
        lastPageWithSearchId += 1L
        return "PAGE_WITH_SEARCH_${res}"
    }

    var lastPageWithSearchEditId = 0L
    fun getPageWithEditSearchKey(): String {
        val res = lastPageWithSearchEditId
        lastPageWithSearchEditId += 1L
        return "PAGE_WITH_SEARCH_EDIT_${res}"
    }

    var lastEpisodesPlayerClosedId = 0L
    fun getEpisodesPlayerClosedKey(): String {
        val res = lastEpisodesPlayerClosedId
        lastEpisodesPlayerClosedId += 1L
        return "EPISODES_PLAYER_CLOSED_$res"
    }

    var lastLyricsEditorEditId = 0L
    fun getLyricsEditorEditKey(): String {
        val res = lastLyricsEditorEditId
        lastLyricsEditorEditId += 1L
        return "LYRICS_EDITOR_EDIT_$res"
    }

    const val NO_DATA = "NO_DATA"

    const val GLOBAL_SEARCH_STATE_CHANGED_TO_SEARCHING = "GLOBAL_SEARCH_STATE_CHANGED_TO_SEARCHING"
}

@Immutable
data class CustomColors(
    val closeButton: Color = Color(0xffdb4242),
    val onCloseButton: Color = Color(0xffffffff),
    val placeholder: Color = Color(0x59AFAFAF),
)

val LocalCustomColors = staticCompositionLocalOf { CustomColors() }

const val UserAgent = "Garden/1.0 ( https://github.com/Wirye/Garden )"

var AniLibriaClient: AniLibriaClient =
    AniLibriaClient(UserAgent)

val MusicBrainzClient: MusicBrainzClient =
    MusicBrainzClient(UserAgent, customHttpClient = createMusicBrainzHttpClient())

val LrclibClient: LrclibClient =
    LrclibClient(UserAgent)

val MangaDexClient: MangaDexClient =
    MangaDexClient(UserAgent)

class MainActivity : ComponentActivity() {
    private val app by lazy { application as App }

    private val db by lazy { app.database }

    private val repository by lazy { app.objectRepository }

    private val recentQueriesRepository by lazy {
        RecentQueriesRepositoryImpl(db.resentQueriesDao())
    }

    private val authManager by lazy { app.authManager }

    private val authRepository by lazy {
        AuthRepositoryImpl(authManager = authManager)
    }

    private val webObjectsRepository by lazy {
        WebObjectsRepositoryImpl(db.webObjectDataDao())
    }

    private val uiRepository by lazy {
        UiRepositoryImpl(objectRepository = repository, webObjectsRepository = webObjectsRepository)
    }

    private val viewModel: MainViewModel by viewModels {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(
                    repository = repository,
                    uiRepository = uiRepository,
                    objectLinksRepository = objectLinksRepository,
                    matchingRepository = app.matchingRepository,
                    historyRepository = app.historyRepository,
                    webObjectsUpdater = app.webObjectsUpdater,
                    downloadRepository = app.downloadRepository,
                    skipMarksRepository = app.skipMarksRepository,
                    applicationScope = app.applicationScope
                ) as T
            }
        }
    }
    private val layersViewModel: LayersViewModel by viewModels()
    private val resultSenderViewModel: ResultSenderViewModel by viewModels()

    private val authViewModel: AuthViewModel by viewModels {
        customViewModelFactory {
            AuthViewModel(authRepository = authRepository)
        }
    }

    private val recentQueriesViewModel: RecentQueriesViewModel by viewModels {
        customViewModelFactory {
            RecentQueriesViewModel(repository = recentQueriesRepository)
        }
    }

    private val artistRepository: ArtistsRepository by lazy {
        ArtistsRepositoryImpl(dao = db.objectDataDao())
    }

    private val searchViewModel: SearchViewModel by lazy {
        SearchViewModel(
            objectRepository = repository,
            artistsRepository = artistRepository,
            musicWebRepository = app.musicWebRepository,
            trackLinks = app.trackLinkRepository
        )
    }

    private val objectLinksRepository by lazy {
        ObjectLinksRepositoryImpl(db.objectLinkDao())
    }

    private val objectLinksViewModel: ObjectLinksViewModel by viewModels {
        customViewModelFactory {
            ObjectLinksViewModel(objectLinksRepository)
        }
    }

    private val musicPlayerViewModel: MusicPlayerViewModel by viewModels()

    private val musicPagesViewModel: MusicPagesViewModel by viewModels {
        customViewModelFactory {
            MusicPagesViewModel(
                objectRepository = repository,
                webObjectsRepository = webObjectsRepository,
                musicWebRepository = app.musicWebRepository,
                matchingRepository = app.matchingRepository,
                trackLinks = app.trackLinkRepository,
                artistAvatars = app.artistAvatarRepository
            )
        }
    }

    private val musicSettingsViewModel: MusicSettingsViewModel by viewModels {
        customViewModelFactory {
            MusicSettingsViewModel(
                settingsManager = app.settingsManager,
                authManager = authManager,
                streamRepository = app.streamRepository,
                youTubeCookies = app.youTubeCookies,
                messages = app.messages
            )
        }
    }

    private val downloadsViewModel: DownloadsViewModel by viewModels {
        customViewModelFactory {
            DownloadsViewModel(
                repository = app.downloadRepository,
                savedCardsRepository = app.savedCardsRepository,
                exporter = app.trackExporter,
                planner = DownloadPlanner(
                    trackLinks = app.trackLinkRepository,
                    aniLibria = { AniLibriaClient },
                    mangaDex = { MangaDexClient },
                    getAlbumTracks = { album ->
                        val page = musicPagesViewModel.getAlbumPage(album).last()
                        if (page.isFailed) throw IOException("Не удалось загрузить альбом")
                        page.tracks
                    }
                ),
                messages = app.messages,
                applicationScope = app.applicationScope
            )
        }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        /* Important things */
        AniLibriaClient = AniLibriaClient(
            "Garden/1.0 ( https://github.com/Wirye/Garden )",
            tokenProvider = { authManager.getToken() }
        )

        viewModel.insertSavedCarousel()
        // при повороте экрана списки заново не собираем
        if (savedInstanceState == null) {
            app.applicationScope.launch { app.webObjectsUpdater.updateAll() }
            app.applicationScope.launch { app.downloadRepository.cleanUp() }
            app.applicationScope.launch {
                app.trackLinkRepository.deleteOld()
                app.artistAvatarRepository.deleteOld()
            }
            importShared(intent)
        }
        /**/

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = android.graphics.Color.TRANSPARENT,
                darkScrim = android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                lightScrim = android.graphics.Color.TRANSPARENT,
                darkScrim = android.graphics.Color.TRANSPARENT
            )
        )

        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            GardenTheme(windowSizeClass = windowSizeClass) {
                val customColors = remember { CustomColors() }
                CompositionLocalProvider(LocalCustomColors provides customColors) {

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        MainScreen(
                            layersViewModel = layersViewModel,
                            resultSenderViewModel = resultSenderViewModel,
                            authViewModel = authViewModel,
                            recentQueriesViewModel = recentQueriesViewModel,
                            searchViewModel = searchViewModel,
                            objectLinksViewModel = objectLinksViewModel,
                            musicPagesViewModel = musicPagesViewModel,
                            musicSettingsViewModel = musicSettingsViewModel,
                            downloadsViewModel = downloadsViewModel,
                            authManager = authManager,
                            messages = app.messages
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        importShared(intent)
    }

    /** «Поделиться» ссылкой на трек или альбом YouTube */
    private fun importShared(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        // приложение открыли из списка недавних: этой ссылкой уже делились раньше
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        app.applicationScope.launch { app.youTubeImporter.import(text) }
    }
}
