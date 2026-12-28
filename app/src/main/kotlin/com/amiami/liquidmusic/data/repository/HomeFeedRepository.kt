package com.amiami.liquidmusic.data.repository

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.db.MetadataCacheDao
import com.amiami.liquidmusic.data.local.db.YouTubeShelfCacheEntity
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.HomeShelf
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

data class HomeShelfSpec(
    val id: String,
    val title: String,
    val query: String,
)

/**
 * Manages the 7 Home YouTube shelves with 30-minute Room caching and stale-cache offline fallback,
 * mirroring `ytShelves()` and `ytCached()` in `legacy-web/app.js`.
 */
class HomeFeedRepository(
    private val youTubeRepository: YouTubeRepository,
    private val libraryRepository: LibraryRepository,
    private val metadataCacheDao: MetadataCacheDao,
    private val settingsDataStore: SettingsDataStore? = null,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val isJapaneseLocale: () -> Boolean = { Locale.getDefault().language.equals("ja", ignoreCase = true) },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun buildShelfSpecs(): List<HomeShelfSpec> {
        val ja = isJapaneseLocale()
        val topArtists = libraryRepository.getTopTracks(6)
            .map { it.artist.trim() }
            .filter { it.isNotEmpty() && !it.equals("YouTube", ignoreCase = true) }
            .distinct()

        val specs = mutableListOf<HomeShelfSpec>()
        topArtists.getOrNull(0)?.let { artist ->
            specs.add(
                HomeShelfSpec(
                    id = "artist_0",
                    title = if (ja) "$artist のおすすめ" else "More from $artist",
                    query = if (ja) "$artist 人気曲" else "$artist popular songs",
                ),
            )
        }
        topArtists.getOrNull(1)?.let { artist ->
            specs.add(
                HomeShelfSpec(
                    id = "artist_1",
                    title = if (ja) "$artist が好きなあなたへ" else "Because you like $artist",
                    query = if (ja) "$artist 公式 MV" else "$artist official music video",
                ),
            )
        }
        specs.add(
            HomeShelfSpec(
                id = "popular",
                title = if (ja) "YouTubeで人気の邦楽" else "Popular on YouTube",
                query = if (ja) "邦楽 人気 ランキング 公式" else "top music hits official",
            ),
        )
        specs.add(
            HomeShelfSpec(
                id = "new_music",
                title = if (ja) "新しい音楽(YouTube)" else "New Music (YouTube)",
                query = if (ja) "新曲 公式 MV" else "new music video official",
            ),
        )
        specs.add(
            HomeShelfSpec(
                id = "anime",
                title = if (ja) "アニソン" else "Anime Songs",
                query = if (ja) "アニメ 主題歌 人気" else "anime opening songs",
            ),
        )
        specs.add(
            HomeShelfSpec(
                id = "vocaloid",
                title = if (ja) "ボカロ" else "Vocaloid",
                query = if (ja) "ボカロ 人気曲" else "vocaloid popular",
            ),
        )
        specs.add(
            HomeShelfSpec(
                id = "chill",
                title = if (ja) "作業用・チル" else "Chill & Focus",
                query = if (ja) "作業用 BGM チル" else "lofi chill focus music",
            ),
        )
        return specs
    }

    suspend fun loadShelf(spec: HomeShelfSpec, forceRefresh: Boolean = false): HomeShelf? {
        val now = clock()
        val cached = metadataCacheDao.getYouTubeShelfCache(spec.query)
        val cachedTracks = cached?.let { decodeCachedTracks(it.tracksJson) }

        if (!forceRefresh && cached != null && now - cached.fetchedAt < SHELF_CACHE_TTL_MS && !cachedTracks.isNullOrEmpty()) {
            return HomeShelf(id = spec.id, title = spec.title, query = spec.query, tracks = cachedTracks)
        }

        val apiKey = settingsDataStore?.getSettings()?.youtubeApiKey.orEmpty()
        return try {
            val fresh = youTubeRepository.search(query = spec.query, apiKey = apiKey, limit = MAX_SHELF_TRACKS)
                .take(MAX_SHELF_TRACKS)
            if (fresh.isNotEmpty()) {
                metadataCacheDao.upsertYouTubeShelfCache(
                    YouTubeShelfCacheEntity(
                        queryKey = spec.query,
                        tracksJson = encodeCachedTracks(fresh),
                        fetchedAt = now,
                    ),
                )
                HomeShelf(id = spec.id, title = spec.title, query = spec.query, tracks = fresh)
            } else {
                cachedTracks?.takeIf { it.isNotEmpty() }?.let {
                    HomeShelf(id = spec.id, title = spec.title, query = spec.query, tracks = it)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            logger?.warn("yt shelf", spec.query, t)
            // Offline fallback: return stale cached shelf if available.
            cachedTracks?.takeIf { it.isNotEmpty() }?.let {
                HomeShelf(id = spec.id, title = spec.title, query = spec.query, tracks = it)
            }
        }
    }

    suspend fun clearCache() {
        metadataCacheDao.clearYouTubeShelfCache()
    }

    private fun encodeCachedTracks(tracks: List<Track>): String {
        val dtos = tracks.map {
            CachedShelfTrackDto(
                id = it.id,
                title = it.title,
                artist = it.artist,
                album = it.album,
                durationMs = it.durationMs,
                artworkUrl = it.artworkUrl,
                youtubeId = it.youtubeId,
            )
        }
        return json.encodeToString(dtos)
    }

    private fun decodeCachedTracks(raw: String): List<Track>? =
        runCatching {
            json.decodeFromString<List<CachedShelfTrackDto>>(raw).map { dto ->
                Track(
                    id = dto.id,
                    title = dto.title,
                    artist = dto.artist,
                    album = dto.album,
                    durationMs = dto.durationMs,
                    streamUrl = null,
                    artworkUrl = dto.artworkUrl,
                    source = AudioSource.YOUTUBE,
                    youtubeId = dto.youtubeId,
                )
            }
        }.getOrNull()

    @Serializable
    private data class CachedShelfTrackDto(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val artworkUrl: String? = null,
        val youtubeId: String? = null,
    )

    companion object {
        const val SHELF_CACHE_TTL_MS = 30L * 60L * 1000L
        const val MAX_SHELF_TRACKS = 14
    }
}
