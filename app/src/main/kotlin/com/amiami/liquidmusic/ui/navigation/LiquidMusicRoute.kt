package com.amiami.liquidmusic.ui.navigation

import androidx.compose.runtime.Immutable
import io.github.neoruaa.glasmio.icons.SfSymbol

/**
 * Primary bottom-dock / top-tab destinations for LiquidMusic.
 */
enum class TopTab(
    val routeKey: String,
    val labelJa: String,
    val symbol: SfSymbol,
    val selectedSymbol: SfSymbol,
) {
    HOME(
        routeKey = "home",
        labelJa = "ホーム",
        symbol = SfSymbol.HouseFilled,
        selectedSymbol = SfSymbol.HouseFilled,
    ),
    NEW(
        routeKey = "new",
        labelJa = "新着",
        symbol = SfSymbol.SafariFilled,
        selectedSymbol = SfSymbol.SafariFilled,
    ),
    RADIO(
        routeKey = "radio",
        labelJa = "ラジオ",
        symbol = SfSymbol.RadioFilled,
        selectedSymbol = SfSymbol.RadioFilled,
    ),
    LIBRARY(
        routeKey = "library",
        labelJa = "ライブラリ",
        symbol = SfSymbol.MusicNoteSquareStackFilled,
        selectedSymbol = SfSymbol.MusicNoteSquareStackFilled,
    ),
    ;

    fun rootRoute(): LiquidMusicRoute = when (this) {
        HOME -> LiquidMusicRoute.Home
        NEW -> LiquidMusicRoute.New
        RADIO -> LiquidMusicRoute.Radio
        LIBRARY -> LiquidMusicRoute.Library
    }
}

/**
 * Keys for LiquidDroid bottom dock / top tab bar controls.
 */
@Immutable
sealed interface DockKey {
    @Immutable
    data class Tab(val tab: TopTab) : DockKey

    @Immutable
    data object Search : DockKey
}

/**
 * All 21 application routes ported from `legacy-web/app.js`.
 */
@Immutable
sealed interface LiquidMusicRoute {
    val routeKey: String
    val titleJa: String
    val ownerTab: TopTab
    val isRootTab: Boolean
        get() = false

    // Top-level routes (5)
    data object Home : LiquidMusicRoute {
        override val routeKey: String = "home"
        override val titleJa: String = "ホーム"
        override val ownerTab: TopTab = TopTab.HOME
        override val isRootTab: Boolean = true
    }

    data object New : LiquidMusicRoute {
        override val routeKey: String = "new"
        override val titleJa: String = "新着"
        override val ownerTab: TopTab = TopTab.NEW
        override val isRootTab: Boolean = true
    }

    data object Radio : LiquidMusicRoute {
        override val routeKey: String = "radio"
        override val titleJa: String = "ラジオ"
        override val ownerTab: TopTab = TopTab.RADIO
        override val isRootTab: Boolean = true
    }

    data object Library : LiquidMusicRoute {
        override val routeKey: String = "library"
        override val titleJa: String = "ライブラリ"
        override val ownerTab: TopTab = TopTab.LIBRARY
        override val isRootTab: Boolean = true
    }

    data object Search : LiquidMusicRoute {
        override val routeKey: String = "search"
        override val titleJa: String = "検索"
        override val ownerTab: TopTab = TopTab.HOME
    }

    // Library sub-routes (9)
    data object RecentAdded : LiquidMusicRoute {
        override val routeKey: String = "recent"
        override val titleJa: String = "最近追加した項目"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object PlayHistory : LiquidMusicRoute {
        override val routeKey: String = "history"
        override val titleJa: String = "最近再生した項目"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object TopPlayed : LiquidMusicRoute {
        override val routeKey: String = "top"
        override val titleJa: String = "よく再生した項目"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Artists : LiquidMusicRoute {
        override val routeKey: String = "artists"
        override val titleJa: String = "アーティスト"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Albums : LiquidMusicRoute {
        override val routeKey: String = "albums"
        override val titleJa: String = "アルバム"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Songs : LiquidMusicRoute {
        override val routeKey: String = "songs"
        override val titleJa: String = "曲"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Downloads : LiquidMusicRoute {
        override val routeKey: String = "uploads"
        override val titleJa: String = "ダウンロード済み"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Playlists : LiquidMusicRoute {
        override val routeKey: String = "playlists"
        override val titleJa: String = "すべてのプレイリスト"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data object Favorites : LiquidMusicRoute {
        override val routeKey: String = "fav"
        override val titleJa: String = "お気に入りの曲"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    // Detail routes (7)
    data class PlaylistDetail(val playlistId: String) : LiquidMusicRoute {
        override val routeKey: String = "pl:$playlistId"
        override val titleJa: String = "プレイリスト"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data class FolderDetail(val folderId: String) : LiquidMusicRoute {
        override val routeKey: String = "folder:$folderId"
        override val titleJa: String = "フォルダ"
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data class ItunesAlbumDetail(val collectionId: String) : LiquidMusicRoute {
        override val routeKey: String = "ialbum:$collectionId"
        override val titleJa: String = "アルバム"
        override val ownerTab: TopTab = TopTab.NEW
    }

    data class ArtistDetail(val artistName: String) : LiquidMusicRoute {
        override val routeKey: String = "iartist:$artistName"
        override val titleJa: String = artistName.ifBlank { "アーティスト" }
        override val ownerTab: TopTab = TopTab.HOME
    }

    data class InternetArchiveDetail(val identifier: String) : LiquidMusicRoute {
        override val routeKey: String = "iaitem:$identifier"
        override val titleJa: String = "アーカイブ"
        override val ownerTab: TopTab = TopTab.HOME
    }

    data class LocalAlbumDetail(val artistAlbumKey: String) : LiquidMusicRoute {
        override val routeKey: String = "lalbum:$artistAlbumKey"
        override val titleJa: String = artistAlbumKey.substringAfter('|', missingDelimiterValue = artistAlbumKey).ifBlank { "アルバム" }
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    data class LocalArtistDetail(val artistName: String) : LiquidMusicRoute {
        override val routeKey: String = "lartist:$artistName"
        override val titleJa: String = artistName.ifBlank { "アーティスト" }
        override val ownerTab: TopTab = TopTab.LIBRARY
    }

    companion object {
        fun fromRouteKey(raw: String): LiquidMusicRoute {
            val trimmed = raw.trim()
            return when {
                trimmed == Home.routeKey -> Home
                trimmed == New.routeKey -> New
                trimmed == Radio.routeKey -> Radio
                trimmed == Library.routeKey -> Library
                trimmed == Search.routeKey -> Search
                trimmed == RecentAdded.routeKey -> RecentAdded
                trimmed == PlayHistory.routeKey -> PlayHistory
                trimmed == TopPlayed.routeKey -> TopPlayed
                trimmed == Artists.routeKey -> Artists
                trimmed == Albums.routeKey -> Albums
                trimmed == Songs.routeKey -> Songs
                trimmed == Downloads.routeKey -> Downloads
                trimmed == Playlists.routeKey -> Playlists
                trimmed == Favorites.routeKey -> Favorites
                trimmed.startsWith("pl:") -> PlaylistDetail(trimmed.removePrefix("pl:"))
                trimmed.startsWith("folder:") -> FolderDetail(trimmed.removePrefix("folder:"))
                trimmed.startsWith("ialbum:") -> ItunesAlbumDetail(trimmed.removePrefix("ialbum:"))
                trimmed.startsWith("iartist:") -> ArtistDetail(trimmed.removePrefix("iartist:"))
                trimmed.startsWith("iaitem:") -> InternetArchiveDetail(trimmed.removePrefix("iaitem:"))
                trimmed.startsWith("lalbum:") -> LocalAlbumDetail(trimmed.removePrefix("lalbum:"))
                trimmed.startsWith("lartist:") -> LocalArtistDetail(trimmed.removePrefix("lartist:"))
                else -> Home
            }
        }
    }
}
