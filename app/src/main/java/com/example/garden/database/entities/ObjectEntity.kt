package com.example.garden.database.entities

import android.os.Parcelable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.room.ColumnInfo
import androidx.room.DatabaseView
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.garden.R
import com.example.garden.ui.components.icons.AccountIco
import com.example.garden.ui.components.icons.CloseIco
import com.example.garden.ui.components.icons.FavouriteIco
import com.example.garden.ui.components.icons.HeadphonesIco
import com.example.garden.ui.components.icons.HistoryIco
import com.example.garden.ui.components.icons.InfoIco
import com.example.garden.ui.components.icons.MusicIco
import com.example.garden.ui.components.icons.MusicNoteIco
import com.example.garden.ui.components.icons.SmartDisplayIco
import com.example.garden.ui.components.icons.SpeedIco
import com.example.garden.ui.components.icons.StarIco
import kotlinx.parcelize.IgnoredOnParcel
import kotlinx.parcelize.Parcelize
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Пресеты, которые в выборе лежат вместе под одним заголовком */
enum class CollectionGroup(val displayNameId: Int, val displayIco: ImageData) {
    PopularListenBrainz(R.string.collectionGroupPopular, ImageData.Resource(SavedIcons.POPULAR_ICO))
}

interface CollectionTypeInterface : Parcelable {
    val displayNameId: Int
    val displayIco: ImageData
    /** null: пресет стоит в списке сам по себе */
    val group: CollectionGroup? get() = null
    val overrideEnabled: Boolean get() = false
    val isAddCardEnable: Boolean
    val forCarouselType: List<CarouselType>?
    val overrideNameId: Int get() = R.string.spacer
    val overrideChildsCornerRadius: SizeType get() = SizeType.ESMALL
    val overrideChildsShowName: Boolean get() = false
    val overrideChildsNamePosition: Int get() = 0
    val overrideChildsShowAlreadyWatchedLine: Boolean get() = true
    val overrideLayoutType: LayoutType get() = LayoutType.DEFAULT
    val overrideObjectsInOneLine: Int? get() = null
    val overrideMaxLines: Int? get() = null
    val overrideDovodchik: Boolean get() = false
    val overrideShowDovodchikDots: Boolean get() = false
    val overrideAdaptiveGridSize: Boolean get() = false
    val overrideMaxObjectsInOneLineForAdaptiveSize: Int? get() = null
    val overrideMaxLinesForAdaptiveSize: Int? get() = null
    val overrideChildsSize: CardSize get() = CardSize.MEDIUM
    val overrideChildsShowAuthor: Boolean get() = false
    val overrideShowIco: Boolean get() = false
    val overrideIco: ImageData? get() = null
}

@Parcelize
@Serializable
enum class CollectionType : CollectionTypeInterface {
    None {
        override val displayNameId: Int = R.string.absent
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.CLOSE_ICO)
        override val overrideEnabled: Boolean = false
        override val isAddCardEnable: Boolean = true
        override val forCarouselType: List<CarouselType>? = null
        override val overrideNameId: Int = R.string.spacer
        override val overrideChildsCornerRadius: SizeType = SizeType.ESMALL
        override val overrideChildsShowName: Boolean = false
        override val overrideChildsNamePosition: Int = 0
        override val overrideChildsShowAlreadyWatchedLine: Boolean = true
        override val overrideLayoutType: LayoutType = LayoutType.DEFAULT
        override val overrideObjectsInOneLine: Int? = null
        override val overrideMaxLines: Int? = null
        override val overrideDovodchik: Boolean = false
        override val overrideShowDovodchikDots: Boolean = false
        override val overrideAdaptiveGridSize: Boolean = false
        override val overrideMaxObjectsInOneLineForAdaptiveSize: Int? = null
        override val overrideMaxLinesForAdaptiveSize: Int? = null
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
        override val overrideChildsShowAuthor: Boolean = false
        override val overrideShowIco: Boolean = false
        override val overrideIco: ImageData? = null
    },

    // Системные: содержимое собирает WebObjectsUpdater, вручную карточки не добавляются
    Latest {
        override val displayNameId: Int = R.string.collectionLatest
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.HISTORY_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = null
        override val overrideNameId: Int = R.string.collectionLatest
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = true
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    Favourites {
        override val displayNameId: Int = R.string.collectionFavourites
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.FAVOURITE_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = null
        override val overrideNameId: Int = R.string.collectionFavourites
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = true
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    SpeedDial {
        override val displayNameId: Int = R.string.collectionSpeedDial
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.SPEED_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = null
        override val overrideNameId: Int = R.string.collectionSpeedDial
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = false
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
        override val overrideLayoutType: LayoutType = LayoutType.CAROUSEL_FROM_GRID
        override val overrideObjectsInOneLine: Int = 3
        override val overrideMaxLines: Int = 3
        override val overrideDovodchik: Boolean = true
        override val overrideShowDovodchikDots: Boolean = true
    },
    ArtistsForYou {
        override val displayNameId: Int = R.string.collectionArtistsForYou
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.ACCOUNT_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Artist,
            CarouselType.ArtistNAlbum,
            CarouselType.ArtistNMusic,
            CarouselType.ArtistNMusicNAlbum
        )
        override val overrideNameId: Int = R.string.collectionArtistsForYou
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = false
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },

    NewEpisodes {
        override val displayNameId: Int = R.string.collectionNewEpisodes
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.NEW_EPISODES_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Anime,
            CarouselType.AnimeNManga
        )
        override val overrideNameId: Int = R.string.collectionNewEpisodesTitle
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = false
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    Recommendations {
        override val displayNameId: Int = R.string.collectionRecommendations
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.RECOMMENDATIONS_ICO)
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Music,
            CarouselType.Album,
            CarouselType.AlbumNMusic
        )
        override val overrideNameId: Int = R.string.collectionRecommendationsTitle
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = true
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    PopularArtists {
        override val displayNameId: Int = R.string.collectionPopularArtists
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.ACCOUNT_ICO)
        override val group: CollectionGroup = CollectionGroup.PopularListenBrainz
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Artist,
            CarouselType.ArtistNAlbum,
            CarouselType.ArtistNMusic,
            CarouselType.ArtistNMusicNAlbum
        )
        override val overrideNameId: Int = R.string.collectionPopularArtists
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = false
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    PopularTracks {
        override val displayNameId: Int = R.string.collectionPopularTracks
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.TRACK_ICO)
        override val group: CollectionGroup = CollectionGroup.PopularListenBrainz
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Music,
            CarouselType.AlbumNMusic,
            CarouselType.ArtistNMusic,
            CarouselType.ArtistNMusicNAlbum,
            CarouselType.PlaylistNMusic
        )
        override val overrideNameId: Int = R.string.collectionPopularTracks
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = true
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },
    PopularAlbums {
        override val displayNameId: Int = R.string.collectionPopularAlbums
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.ALBUM_ICO)
        override val group: CollectionGroup = CollectionGroup.PopularListenBrainz
        override val overrideEnabled: Boolean = true
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType>? = listOf(
            CarouselType.Album,
            CarouselType.AlbumNMusic,
            CarouselType.ArtistNAlbum,
            CarouselType.ArtistNMusicNAlbum
        )
        override val overrideNameId: Int = R.string.collectionPopularAlbums
        override val overrideChildsCornerRadius: SizeType = SizeType.MEDIUM
        override val overrideChildsShowName: Boolean = true
        override val overrideChildsShowAuthor: Boolean = true
        override val overrideChildsSize: CardSize = CardSize.MEDIUM
    },

    // Служебные: в выборе пресета их нет
    Queue {
        override val displayNameId: Int = R.string.spacer
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.INFO_ICO)
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType> = emptyList()
    },
    BlacklistLatest {
        override val displayNameId: Int = R.string.spacer
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.INFO_ICO)
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType> = emptyList()
    },
    BlacklistSpeedDial {
        override val displayNameId: Int = R.string.spacer
        override val displayIco: ImageData = ImageData.Resource(SavedIcons.INFO_ICO)
        override val isAddCardEnable: Boolean = false
        override val forCarouselType: List<CarouselType> = emptyList()
    };

    companion object {
        /** Списки, которые показываются в каруселях */
        val system: List<CollectionType> = listOf(
            Latest, Favourites, SpeedDial, ArtistsForYou,
            NewEpisodes, Recommendations, PopularArtists, PopularTracks, PopularAlbums
        )

        /** Целиком приходят из сети, поэтому собираются, только если есть карусель с таким пресетом */
        val onDemand: Set<CollectionType> = setOf(
            NewEpisodes, Recommendations, PopularArtists, PopularTracks, PopularAlbums
        )
    }
}

@Parcelize
@Serializable
enum class PageType : Parcelable {
    Home, Anime, Manga, Music, Unspecified
}

@Parcelize
@Serializable
enum class LayoutType : Parcelable {
    DEFAULT, CAROUSEL_GRID, CAROUSEL_FROM_GRID, CARD_GRID, CAROUSEL_FROM_FLAT_GRID, CARD_FLAT_GRID,
    FLAT_GRID_ITEM
}

interface CarouselTypeInterface : Parcelable {
    val displayNameId: Int
}

@Parcelize
@Serializable
enum class CarouselType : CarouselTypeInterface {
    Anime {
        override val displayNameId: Int = R.string.Anime
    },
    Manga {
        override val displayNameId: Int = R.string.Manga
    },
    Music {
        override val displayNameId: Int = R.string.Music
    },
    Playlist {
        override val displayNameId: Int = R.string.Playlist
    },
    Album {
        override val displayNameId: Int = R.string.Album
    },
    Artist {
        override val displayNameId: Int = R.string.Artist
    },
    ArtistNAlbum {
        override val displayNameId: Int = R.string.ArtistNAlbum
    },
    ArtistNMusic {
        override val displayNameId: Int = R.string.ArtistNMusic
    },
    ArtistNMusicNAlbum {
        override val displayNameId: Int = R.string.ArtistNMusicNAlbum
    },
    AlbumNMusic {
        override val displayNameId: Int = R.string.AlbumNMusic
    },
    AnimeNManga {
        override val displayNameId: Int = R.string.AnimeNManga
    },
    PlaylistNMusic {
        override val displayNameId: Int = R.string.PlaylistNMusic
    },
    All {
        override val displayNameId: Int = R.string.All
    }
}

@Parcelize
@Serializable
enum class SizeType : Parcelable {
    ESMALL, SMALL, MEDIUM, LARGE, XLARGE
}

@Serializable
sealed interface GridGenreItem : Parcelable {
    val displayNameId: Int
    val colorHex: String
}

@Serializable
sealed interface YearSezonInterface : Parcelable {
    val displayNameId: Int
}

@Serializable
sealed interface Genre : GridGenreItem {
    @Parcelize
    @Serializable
    data object Drama : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Drama

        @IgnoredOnParcel
        override val colorHex = "#37619F"
    }

    @Parcelize
    @Serializable
    data object Comedy : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Comedy

        @IgnoredOnParcel
        override val colorHex = "#FFD600"
    }

    @Parcelize
    @Serializable
    data object Romance : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Romance

        @IgnoredOnParcel
        override val colorHex = "#FF85A2"
    }

    @Parcelize
    @Serializable
    data object EverydayLife : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.EverydayLife

        @IgnoredOnParcel
        override val colorHex = "#A0E4B0"
    }

    @Parcelize
    @Serializable
    data object School : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.School

        @IgnoredOnParcel
        override val colorHex = "#A0E4B0"
    }

    @Parcelize
    @Serializable
    data object Psychological : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Psychological

        @IgnoredOnParcel
        override val colorHex = "#9D5CFF"
    }

    @Parcelize
    @Serializable
    data object Shonen : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Shonen

        @IgnoredOnParcel
        override val colorHex = "#FF9100"
    }

    @Parcelize
    @Serializable
    data object ActionMovie : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.ActionMovie

        @IgnoredOnParcel
        override val colorHex = "#FF4B4B"
    }

    @Parcelize
    @Serializable
    data object MartialArts : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.MartialArts

        @IgnoredOnParcel
        override val colorHex = "#FF4B4B"
    }

    @Parcelize
    @Serializable
    data object Action : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Action

        @IgnoredOnParcel
        override val colorHex = "#FF4B4B"
    }

    @Parcelize
    @Serializable
    data object Adventures : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Adventures

        @IgnoredOnParcel
        override val colorHex = "#4CAF50"
    }

    @Parcelize
    @Serializable
    data object Shoujo : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Shoujo

        @IgnoredOnParcel
        override val colorHex = "#F48FB1"
    }

    @Parcelize
    @Serializable
    data object Fantasy : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Fantasy

        @IgnoredOnParcel
        override val colorHex = "#1FA2FF"
    }

    @Parcelize
    @Serializable
    data object Magic: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Magic

        @IgnoredOnParcel
        override val colorHex = "#1FA2FF"
    }

    @Parcelize
    @Serializable
    data object GirlsLove: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.GirlsLove

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Demons: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Demons

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Superpower: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Superpower

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Seinen: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Seinen

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Music: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Genre_Music

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Games: Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Games

        @IgnoredOnParcel
        override val colorHex = "#FF1FAD"
    }

    @Parcelize
    @Serializable
    data object Isekai : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Isekai

        @IgnoredOnParcel
        override val colorHex = "#00E5FF"
    }

    @Parcelize
    @Serializable
    data object ScienceFiction : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.ScienceFiction

        @IgnoredOnParcel
        override val colorHex = "#2979FF"
    }

    @Parcelize
    @Serializable
    data object Cyberpunk : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Cyberpunk

        @IgnoredOnParcel
        override val colorHex = "#2979FF"
    }

    @Parcelize
    @Serializable
    data object Fantastic : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Fantastic

        @IgnoredOnParcel
        override val colorHex = "#2979FF"
    }

    @Parcelize
    @Serializable
    data object Supernatural : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Supernatural

        @IgnoredOnParcel
        override val colorHex = "#2979FF"
    }

    @Parcelize
    @Serializable
    data object PostApocalypse : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.PostApocalypse

        @IgnoredOnParcel
        override val colorHex = "#8D6E63"
    }

    @Parcelize
    @Serializable
    data object Detective : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Detective

        @IgnoredOnParcel
        override val colorHex = "#BDBDBD"
    }

    @Parcelize
    @Serializable
    data object Thriller : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Thriller

        @IgnoredOnParcel
        override val colorHex = "#D32F2F"
    }

    @Parcelize
    @Serializable
    data object Horrors : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Horrors

        @IgnoredOnParcel
        override val colorHex = "#D32F2F"
    }

    @Parcelize
    @Serializable
    data object Mysticism : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Mysticism

        @IgnoredOnParcel
        override val colorHex = "#7E57C2"
    }

    @Parcelize
    @Serializable
    data object Etty : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Etty

        @IgnoredOnParcel
        override val colorHex = "#F06292"
    }

    @Parcelize
    @Serializable
    data object Harem : Genre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Harem

        @IgnoredOnParcel
        override val colorHex = "#FFD54F"
    }

    companion object {
        val entries: List<Genre> by lazy {
            listOf(
                Drama, Comedy, Romance, EverydayLife, School, Psychological,
                Shonen, ActionMovie, MartialArts, Action, Adventures, Shoujo,
                Fantasy, Isekai, ScienceFiction, Cyberpunk, Fantastic,
                Supernatural, PostApocalypse, Detective, Thriller, Horrors,
                Mysticism, Etty, Harem, Magic, GirlsLove, Demons, Superpower, Seinen, Music, Games
            )
        }
    }
}

@Serializable
sealed interface YearSezon : YearSezonInterface {
    @Parcelize
    @Serializable
    data object WINTER : YearSezon {
        @IgnoredOnParcel
        override val displayNameId = R.string.Winter
    }

    @Parcelize
    @Serializable
    data object SUMMER : YearSezon {
        @IgnoredOnParcel
        override val displayNameId = R.string.Summer
    }

    @Parcelize
    @Serializable
    data object SPRING : YearSezon {
        @IgnoredOnParcel
        override val displayNameId = R.string.Spring
    }

    @Parcelize
    @Serializable
    data object AUTUMN : YearSezon {
        @IgnoredOnParcel
        override val displayNameId = R.string.Autumn
    }

    companion object {
        val entries: List<YearSezon> by lazy {
            listOf(WINTER, SUMMER, SPRING, AUTUMN)
        }
    }
}

@Parcelize
@Serializable
data class GenreSezon(
    override val displayNameId: Int = R.string.Sezon,
    override val colorHex: String = "#BFDFDFDF",
    val sezon: YearSezon? = null,
) : GridGenreItem

@Parcelize
@Serializable
data class GenreYear(
    override val displayNameId: Int = R.string.Year,
    override val colorHex: String = "#BFDFDFDF",
    var year: Int? = null,
) : GridGenreItem

@Parcelize
@Serializable
data class GenreAge(
    override val displayNameId: Int = R.string.Age,
    override val colorHex: String = "#BFDFDFDF",
    val age: Int? = null,
) : GridGenreItem

@Parcelize
@Serializable
data class GenreEpisodes(
    override val displayNameId: Int = R.string.EpisodesAnount,
    override val colorHex: String = "#BFDFDFDF",
) : GridGenreItem

@Serializable
sealed interface MusicGenre : GridGenreItem {
    @Parcelize
    @Serializable
    data object Rock : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Rock

        @IgnoredOnParcel
        override val colorHex = "#E53935"
    }

    @Parcelize
    @Serializable
    data object Jazz : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Jazz

        @IgnoredOnParcel
        override val colorHex = "#FFC107"
    }

    @Parcelize
    @Serializable
    data object LoFi : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.LoFi

        @IgnoredOnParcel
        override val colorHex = "#B39DDB"
    }

    @Parcelize
    @Serializable
    data object Pop : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Pop

        @IgnoredOnParcel
        override val colorHex = "#FF4081"
    }

    @Parcelize
    @Serializable
    data object Classical : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Classical

        @IgnoredOnParcel
        override val colorHex = "#F5F5DC"
    }

    @Parcelize
    @Serializable
    data object Metal : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Metal

        @IgnoredOnParcel
        override val colorHex = "#212121"
    }

    @Parcelize
    @Serializable
    data object Electronic : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Electronic

        @IgnoredOnParcel
        override val colorHex = "#00E5FF"
    }

    @Parcelize
    @Serializable
    data object HipHop : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.HipHop

        @IgnoredOnParcel
        override val colorHex = "#FB8C00"
    }

    @Parcelize
    @Serializable
    data object Country : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Country

        @IgnoredOnParcel
        override val colorHex = "#8D6E63"
    }

    @Parcelize
    @Serializable
    data object Ambient : MusicGenre {
        @IgnoredOnParcel
        override val displayNameId = R.string.Ambient

        @IgnoredOnParcel
        override val colorHex = "#1A237E"
    }

    companion object {
        val entries: List<MusicGenre> = listOf(
            Rock, Jazz, LoFi, Pop, Classical, Metal, Electronic, HipHop, Country, Ambient
        )
    }
}

interface ElementTypeInterface : Parcelable {
    val displayNameId: Int
}

@Parcelize
@Serializable
enum class ElementType : ElementTypeInterface {
    AnimeCard {
        override val displayNameId = R.string.Anime
    },
    MangaCard {
        override val displayNameId = R.string.Manga
    },
    MusicCard {
        override val displayNameId = R.string.Music
    },
    PlaylistCard {
        override val displayNameId = R.string.Playlist
    },
    ArtistCard {
        override val displayNameId = R.string.Artist
    },
    AlbumCard {
        override val displayNameId = R.string.Album
    },
    Carousel {
        override val displayNameId = R.string.Carousel
    },
}

@Parcelize
@Serializable
enum class CardSize : Parcelable {
    SMALL, MEDIUM, LARGE
}

@Parcelize
@Serializable
enum class SavedIcons : Parcelable {
    CLOSE_ICO, INFO_ICO, ACCOUNT_ICO, FAVOURITE_ICO, HISTORY_ICO, SPEED_ICO,
    NEW_EPISODES_ICO, RECOMMENDATIONS_ICO, POPULAR_ICO, TRACK_ICO, ALBUM_ICO;

    val imageVector: ImageVector
        get() = when (this) {
            CLOSE_ICO -> CloseIco
            INFO_ICO -> InfoIco
            ACCOUNT_ICO -> AccountIco
            FAVOURITE_ICO -> FavouriteIco
            HISTORY_ICO -> HistoryIco
            SPEED_ICO -> SpeedIco
            NEW_EPISODES_ICO -> SmartDisplayIco
            RECOMMENDATIONS_ICO -> HeadphonesIco
            POPULAR_ICO -> StarIco
            TRACK_ICO -> MusicNoteIco
            ALBUM_ICO -> MusicIco
        }
}

@Serializable
@Parcelize
sealed interface ImageData : Parcelable {

    @Parcelize
    @Serializable
    data class Resource(
        val ico: SavedIcons
    ) : ImageData

    @Parcelize
    @Serializable
    data class Device(
        val path: String
    ) : ImageData

    @Parcelize
    @Serializable
    data class Url(
        val url: String
    ) : ImageData
}

@Serializable
@Parcelize
sealed interface LinkData : Parcelable {

    @Parcelize
    @Serializable
    data class Insert(
        val targetId: Long
    ) : LinkData

    @Parcelize
    @Serializable
    data class Device(
        val path: String
    ) : LinkData

    @Parcelize
    @Serializable
    data class Url(
        val url: String
    ) : LinkData

    @Parcelize
    @Serializable
    data class AniLibriaEpisode(
        val id: String
    ) : LinkData

    @Parcelize
    @Serializable
    data class MangaDexChapter(
        val id: String
    ) : LinkData

    @Parcelize
    @Serializable
    object Self : LinkData

    @Parcelize
    @Serializable
    object None : LinkData
}


@Serializable
enum class EntitySourceType {
    Local, Web
}

@Entity(
    tableName = "objectData",
    indices = [
        Index(value = ["parentId", "position", "link"]),
        Index(value = ["elementType"]),
        Index(value = ["externalId"])
    ]
)
data class ObjectEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val parentId: Long? = null,

    val source: EntitySourceType,

    val page: PageType,
    val position: Int,

    val elementType: ElementType,

    val link: LinkData,

    val isUserCreated: Boolean,

    val name: String,

    /** id той же сущности в источнике: MBID, id релиза AniLibria или манги MangaDex */
    val externalId: String? = null,

    /** id, про которые пользователь сказал «это не тот» */
    @ColumnInfo(defaultValue = "[]")
    val dontMatchExternalIds: List<String> = emptyList(),

    val info: ObjectData
)

@Entity(tableName = "objectData_fts")
@Fts4(contentEntity = ObjectEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
data class ObjectFtsEntity(
    @PrimaryKey
    @ColumnInfo(name = "rowid")
    val rowid: Long,
    val name: String
)

@DatabaseView(
    viewName = "resolved_object_data",
    value = """
        SELECT 
            child.id AS id,
            child.page AS page,
            child.parentId AS parentId,
            child.position AS position,
            child.elementType AS elementType,
            child.link AS link,
            child.isUserCreated AS isUserCreated,
            child.source AS source,

            CASE 
                WHEN child.link LIKE 'insert:%' AND parent.id IS NOT NULL 
                THEN parent.externalId 
                ELSE child.externalId 
            END AS externalId,

            CASE 
                WHEN child.link LIKE 'insert:%' AND parent.id IS NOT NULL 
                THEN parent.dontMatchExternalIds 
                ELSE child.dontMatchExternalIds 
            END AS dontMatchExternalIds,
            
            CASE 
                WHEN child.link LIKE 'insert:%' AND parent.id IS NOT NULL 
                THEN parent.name 
                ELSE child.name 
            END AS name,
            
            CASE 
                WHEN child.link LIKE 'insert:%' AND parent.id IS NOT NULL 
                THEN parent.info 
                ELSE child.info 
            END AS info

        FROM objectData AS child
        LEFT JOIN objectData AS parent 
            ON child.link LIKE 'insert:%' 
           AND CAST(SUBSTR(child.link, 8) AS INTEGER) = parent.id
    """
)
data class ResolvedObjectEntity(
    val id: Long = 0,
    val parentId: Long? = null,
    val source: EntitySourceType,
    val page: PageType,
    val position: Int,
    val elementType: ElementType,
    val link: LinkData,
    val isUserCreated: Boolean,
    val name: String,
    val externalId: String? = null,
    val dontMatchExternalIds: List<String> = emptyList(),
    val info: ObjectData
)

@Serializable
@Parcelize
data class VoiceInfo(
    val name: String,              // "AniLibria", "Dream Cast", "Неизвестно"
    val isAniLibria: Boolean
) : Parcelable

@Serializable
@Parcelize
data class EpisodeVariant(
    val voice: VoiceInfo,
    val link: LinkData
) : Parcelable

@Serializable
@Parcelize
data class EpisodeInfo(
    val position: Int,
    val name: String,
    val preview: ImageData,
    val positionPr: Float = 0f,
    val watched: Boolean = false,
    val variants: List<EpisodeVariant>
) : Parcelable

@Serializable
@Parcelize
data class ChapterInfo(
    val position: Int,
    val name: String,
    val number: String? = null,
    val read: Boolean = false,
    val volume: String? = null,
    val positionPr: Float = 0f,
    val pages: List<ChapterPageInfo>,
    val variants: List<ChapterVariant> = emptyList()
) : Parcelable

@Serializable
@Parcelize
data class ChapterVariant(
    val language: String,  // "ru", "en"
    val group: String,     // команда перевода
    val link: LinkData     // LinkData.MangaDexChapter
) : Parcelable

@Serializable
@Parcelize
data class ChapterPageInfo(
    val position: Int,
    val variants: List<ChapterPageVariant>
) : Parcelable

@Serializable
@Parcelize
data class ChapterPageVariant(
    val language: String,
    val group: String,
    val content: ImageData
) : Parcelable

interface PlayListTypeInterface : Parcelable {
    val displayNameId: Int
}

@Parcelize
@Serializable
enum class PlayListType: PlayListTypeInterface {
    Anime {
        override val displayNameId: Int = R.string.Anime
    },
    Manga {
        override val displayNameId: Int = R.string.Manga
    },
    Music {
        override val displayNameId: Int = R.string.Music
    },
    AnimeNManga {
        override val displayNameId: Int = R.string.AnimeNManga
    }
}

interface ArtistTypeInterface : Parcelable {
    val displayNameId: Int
}

@Parcelize
@Serializable
enum class ArtistType : ArtistTypeInterface {
    Music {
        override val displayNameId: Int = R.string.Music
    },
    Anime {
        override val displayNameId: Int = R.string.Anime
    },
    Manga {
        override val displayNameId: Int = R.string.Manga
    }
}

@Serializable
sealed interface ObjectData {
    val id: String
    val position: Int
    val link: LinkData?
    val isUserCreated: Boolean
    val name: String
    val favourite: Boolean

    fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData
    fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData
    fun copyWithPosition(position: Int): ObjectData
    fun copyWithFavourite(favourite: Boolean): ObjectData

    @Serializable
    @SerialName("carousel")
    @Parcelize
    data class Carousel(
        override val id: String = "-1",
        override val position: Int = 0,
        override val link: LinkData? = null,
        override val isUserCreated: Boolean = false,
        override val name: String = "",
        override val favourite: Boolean = false,
        val showIco: Boolean = false,
        val ico: ImageData? = null,
        val childsShowName: Boolean = false,
        val childsNamePosition: Int = 0,
        val childsShowAuthor: Boolean = false,
        val carouselType: CarouselType = CarouselType.Anime,
        val carouselCollectionType: CollectionType = CollectionType.None,
        val childsCornerRadius: SizeType = SizeType.MEDIUM,
        val childsSize: CardSize = CardSize.MEDIUM,
        val layoutType: LayoutType = LayoutType.DEFAULT,
        val dovodchik: Boolean = false,
        val showDovodchikDots: Boolean = false,
        val objectsInOneLine: Int? = null,
        val maxLines: Int? = null,
        val adaptiveGridSize: Boolean = false,
        val maxObjectsInOneLineForAdaptiveSize: Int? = null,
        val maxLinesForAdaptiveSize: Int? = null
    ) : ObjectData, Parcelable {
        override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
            return copy(
                id = "${entity.source.name}_${entity.id}",
                position = entity.position,
                link = entity.link,
                isUserCreated = entity.isUserCreated,
                name = entity.name
            )
        }

        override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
            return copy(
                id = "${EntitySourceType.Web.name}_${entity.id}",
                position = entity.position,
                link = LinkData.Self,
                isUserCreated = false,
                name = entity.name
            )
        }

        override fun copyWithPosition(position: Int): ObjectData {
            return copy(position = position)
        }

        override fun copyWithFavourite(favourite: Boolean): ObjectData {
            return copy(favourite = favourite)
        }
    }

    @Serializable
    sealed interface Card : ObjectData {
        val author: String
        val image: ImageData
        val genre: List<GridGenreItem>

        /** Связь с источником. Хранится в колонке externalId, сюда подставляется при чтении. */
        val externalId: String?

        fun copyWithAuthors(authors: List<String>): Card

        @Serializable
        @SerialName("card_anime")
        @Parcelize
        data class Anime(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val description: String = "",
            val episodesList: List<EpisodeInfo> = emptyList(), // Local episodes
            val anilibriaCardId: Long? = null,
            val lastVoiceName: String? = null
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(author = authors.firstOrNull() ?: "")
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }

        @Serializable
        @SerialName("card_manga")
        @Parcelize
        data class Manga(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val description: String = "",
            val chaptersList: List<ChapterInfo> = emptyList(),
            val lastTranslation: String? = null,
            val mangadexCardId: String? = null
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(author = authors.firstOrNull() ?: "")
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }

        @Serializable
        @SerialName("card_music")
        @Parcelize
        data class Music(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val authors: List<String> = emptyList(),
            val song: LinkData? = null,
            /** Откуда скачан файл из [song]: пригодится, если файл пропадёт */
            val sourceLink: LinkData? = null,
            val horizontalVideo: LinkData? = null,
            val musicBrainzCardId: String? = null,
            val lyrics: String? = null,
            val durationMs: Long? = null,
            /** Ссылку уже искали в MusicBrainz: song == null значит, что её там нет */
            val isLinkChecked: Boolean = false
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(authors = authors)
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }

        @Serializable
        @SerialName("card_artist")
        @Parcelize
        data class Artist(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val artistType: ArtistType,
            val musicBrainzCardId: String? = null
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(author = authors.firstOrNull() ?: "")
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }

        @Serializable
        @SerialName("card_album")
        @Parcelize
        data class Album(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val isSingle: Boolean = false,
            val songs: List<Long> = emptyList(),
            val musicBrainzCardId: String? = null,
            val authors: List<String> = emptyList(),
            /** "Album", "Single", "EP"... */
            val albumType: String? = null,
            val year: Int? = null
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(author = authors.firstOrNull() ?: "", authors = authors)
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }

        @Serializable
        @SerialName("card_playlist")
        @Parcelize
        data class Playlist(
            override val id: String = "-1",
            override val position: Int = 0,
            override val link: LinkData? = null,
            override val isUserCreated: Boolean = false,
            override val name: String = "",
            override val author: String = "",
            override val image: ImageData,
            override val genre: List<GridGenreItem> = emptyList(),
            override val favourite: Boolean = false,
            override val externalId: String? = null,
            val playListType: PlayListType,
            val cardsList: List<Long> = emptyList()
        ) : Card, Parcelable {
            override fun injectLocalObjectEntityData(entity: ObjectEntity): ObjectData {
                return copy(
                    id = "${entity.source.name}_${entity.id}",
                    position = entity.position,
                    link = entity.link,
                    isUserCreated = entity.isUserCreated,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun injectWebObjectEntityData(entity: WebObjectEntity): ObjectData {
                return copy(
                    id = "${EntitySourceType.Web.name}_${entity.id}",
                    position = entity.position,
                    link = LinkData.Self,
                    isUserCreated = false,
                    name = entity.name,
                    externalId = entity.externalId
                )
            }

            override fun copyWithPosition(position: Int): ObjectData {
                return copy(position = position)
            }

            override fun copyWithAuthors(authors: List<String>): Card {
                return copy(author = authors.firstOrNull() ?: "")
            }

            override fun copyWithFavourite(favourite: Boolean): ObjectData {
                return copy(favourite = favourite)
            }
        }
    }
}
