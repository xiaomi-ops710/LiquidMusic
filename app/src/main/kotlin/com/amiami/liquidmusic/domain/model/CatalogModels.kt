package com.amiami.liquidmusic.domain.model

/**
 * Album metadata used across iTunes, Internet Archive, and local library views.
 */
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val genre: String? = null,
    val releaseYear: String? = null,
    val source: AudioSource = AudioSource.ITUNES,
    val collectionId: String? = null,
    val archiveIdentifier: String? = null,
    val trackCount: Int = 0,
) {
    /** Numeric iTunes collectionId with any `"ialbum:"` prefix safely stripped. */
    val resolvedCollectionId: String
        get() = collectionId?.takeIf { it.isNotBlank() }?.removePrefix("ialbum:")
            ?: id.removePrefix("ialbum:")
}

/**
 * Artist summary used across library and online artist pages.
 */
data class Artist(
    val name: String,
    val id: String? = null,
    val primaryGenre: String? = null,
    val artworkUrl: String? = null,
    val trackCount: Int = 0,
)

data class AlbumDetail(
    val album: Album,
    val tracks: List<Track>,
)

data class ArtistDetail(
    val artist: Artist,
    val tracks: List<Track>,
    val albums: List<Album>,
    val similarArtists: List<Artist>,
)

data class ArchiveItemSummary(
    val identifier: String,
    val title: String,
    val creator: String,
    val artworkUrl: String,
)

data class HomeShelf(
    val id: String,
    val title: String,
    val query: String,
    val tracks: List<Track>,
)

data class GenreCategory(
    val name: String,
    val query: String,
    val hue: Int,
)

data class RadioChannel(
    val id: String,
    val label: String,
    val query: String,
    val accentHex: String,
)

data class LiveRadioShow(
    val id: String,
    val mark: String,
    val title: String,
    val badgeJa: String,
    val badgeEn: String,
    val descriptionJa: String,
    val descriptionEn: String,
    val query: String,
    val startColorHex: String,
    val endColorHex: String,
)

/**
 * Static discovery catalog definitions ported from `legacy-web/app.js` (`CATS`, `RSTA`, `RLIVE`).
 * Radio branding uses neutral LiquidMusic naming per MIGRATION_PLAN §1.2 copyright guidelines.
 */
object DiscoveryCatalog {
    val genres: List<GenreCategory> = listOf(
        "Pop" to "pop",
        "Hits" to "hits",
        "J-POP" to "j-pop",
        "Alternative" to "alternative",
        "Hip-Hop" to "hip hop",
        "Country" to "country",
        "Dance" to "dance",
        "Rock" to "rock",
        "Latin" to "latin",
        "R&B" to "r&b",
        "Jazz" to "jazz",
        "Classical" to "classical",
        "Electronic" to "electronic",
        "Anime" to "anime",
        "Soul / Funk" to "soul funk",
        "Reggae" to "reggae",
        "Blues" to "blues",
        "Lo-fi" to "lofi",
    ).mapIndexed { index, (name, query) ->
        GenreCategory(name = name, query = query, hue = (index * 47 + 340) % 360)
    }

    val radioChannels: List<RadioChannel> = listOf(
        RadioChannel("rt1", "1", "pop hits", "#fa2d48"),
        RadioChannel("rthits", "HITS", "top hits", "#00a2ff"),
        RadioChannel("rtctry", "COUNTRY", "country", "#f5a623"),
        RadioChannel("rtuno", "MÚSICA UNO", "latin pop", "#d9387a"),
        RadioChannel("rtclub", "club", "dance club", "#8e8e93"),
        RadioChannel("rtchill", "Chill", "chill lofi", "#198cff"),
    )

    val liveShows: List<LiveRadioShow> = listOf(
        LiveRadioShow(
            id = "live_1",
            mark = "1",
            title = "Liquid Radio 1",
            badgeJa = "ライブ · 毎日放送",
            badgeEn = "LIVE · Daily",
            descriptionJa = "今日の新曲・トップヒットをお届け",
            descriptionEn = "New hits & fresh releases every day",
            query = "pop hits",
            startColorHex = "#ff3b5c",
            endColorHex = "#ff7a3c",
        ),
        LiveRadioShow(
            id = "live_hits",
            mark = "HITS",
            title = "Liquid Radio Hits",
            badgeJa = "ライブ · ヒット選曲",
            badgeEn = "LIVE · Hits Mix",
            descriptionJa = "時代を象徴する定番ポップ・ミックス",
            descriptionEn = "Songs you know and love all day",
            query = "top hits",
            startColorHex = "#1d5bff",
            endColorHex = "#35a7ff",
        ),
        LiveRadioShow(
            id = "live_chill",
            mark = "CHILL",
            title = "Liquid Radio Chill",
            badgeJa = "ライブ · チル",
            badgeEn = "LIVE · Chill",
            descriptionJa = "夜や作業に寄り添うチル＆ローファイ",
            descriptionEn = "Mellow lo-fi & downtempo blends",
            query = "chill lofi",
            startColorHex = "#3b2d66",
            endColorHex = "#1f3b5c",
        ),
        LiveRadioShow(
            id = "live_anime",
            mark = "ANIME",
            title = "Anime Radio",
            badgeJa = "ライブ · アニソン",
            badgeEn = "LIVE · Anime",
            descriptionJa = "話題のアニメソング＆サントラ特集",
            descriptionEn = "Latest anime openings & soundtracks",
            query = "anime",
            startColorHex = "#c43a9e",
            endColorHex = "#fa2d48",
        ),
    )
}
