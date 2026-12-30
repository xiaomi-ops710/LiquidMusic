package com.amiami.liquidmusic.data.backup

import com.amiami.liquidmusic.data.local.datastore.SettingsDataStore
import com.amiami.liquidmusic.data.local.db.DislikedTrackEntity
import com.amiami.liquidmusic.data.local.db.FavoriteEntity
import com.amiami.liquidmusic.data.local.db.LiquidMusicDatabase
import com.amiami.liquidmusic.data.local.db.LyricOffsetEntity
import com.amiami.liquidmusic.data.local.db.PinEntity
import com.amiami.liquidmusic.data.local.db.PlayCountEntity
import com.amiami.liquidmusic.data.local.db.PlayHistoryEntity
import com.amiami.liquidmusic.data.local.db.PlaylistEntity
import com.amiami.liquidmusic.data.local.db.PlaylistItemEntity
import com.amiami.liquidmusic.data.local.db.toDomain
import com.amiami.liquidmusic.data.local.db.toEntity
import com.amiami.liquidmusic.domain.model.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

data class BackupImportSummary(
    val playlistsImported: Int,
    val favoritesImported: Int,
    val recentImported: Int,
    val playCountsImported: Int,
    val pinsImported: Int,
    val newSongsImported: Int,
    val settingsRestored: Boolean,
)

/**
 * Exports and imports `music-backup.json` in full schema compatibility with `legacy-web/app.js`.
 *
 * Security & fidelity guarantees:
 * - Local API keys (`youtubeApiKey`, `jamendoClientId`) are NEVER included in exported JSON
 *   and NEVER overwritten during import.
 * - Local uploaded audio files (`source == UPLOAD` / `localUri != null`) are excluded from `songs`
 *   and stored as `{ id, local: 1 }` in `recent` (matching Web `slim()`).
 */
class BackupManager(
    private val db: LiquidMusicDatabase,
    private val settingsDataStore: SettingsDataStore,
    private val json: Json = DEFAULT_JSON,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun exportBackupJson(includeAndroidExtensions: Boolean = true): String {
        val trackDao = db.trackDao()
        val playlistDao = db.playlistDao()
        val historyDao = db.historyAndStatsDao()
        val cacheDao = db.metadataCacheDao()

        val settings = settingsDataStore.getSettings()
        val allTracks = trackDao.getAllTracks().map { it.toDomain() }
        val playlists = playlistDao.getPlaylists()
        val playlistItems = playlistDao.getAllPlaylistItems().groupBy { it.playlistId }
        val favorites = trackDao.getFavoriteIds()
        val recent = historyDao.getPlayHistory()
        val playCounts = historyDao.getPlayCounts()
        val pins = playlistDao.getPins()
        val lyricOffsets = cacheDao.getAllLyricOffsets()
        val disliked = historyDao.getDislikedTrackIds()

        val root = buildJsonObject {
            put("v", BACKUP_SCHEMA_VERSION)

            putJsonArray("pl") {
                for (pl in playlists) {
                    val items = playlistItems[pl.id].orEmpty().map { it.trackId }
                    add(
                        buildJsonObject {
                            put("id", pl.id)
                            put("name", pl.name)
                            putJsonArray("songs") { items.forEach { add(it) } }
                            if (pl.isFolder) put("folder", true)
                            pl.parentFolderId?.let { put("parent", it) }
                        },
                    )
                }
            }

            putJsonArray("fav") {
                favorites.forEach { add(it) }
            }

            putJsonArray("recent") {
                for (entry in recent.take(60)) {
                    if (entry.isLocalRef) {
                        add(
                            buildJsonObject {
                                put("id", entry.trackId)
                                put("local", 1)
                            },
                        )
                    } else {
                        add(
                            encodeSlimTrack(
                                id = entry.trackId,
                                title = entry.title,
                                artist = entry.artist,
                                album = entry.album,
                                art = entry.artworkUrl,
                                url = entry.streamUrl,
                                src = entry.source,
                                durSec = entry.durationMs / 1000.0,
                                cid = entry.collectionId,
                                yt = entry.youtubeId,
                            ),
                        )
                    }
                }
            }

            putJsonObject("cnt") {
                for (count in playCounts) {
                    put(count.trackId, count.playCount)
                }
            }

            putJsonArray("pins") {
                for (pin in pins) {
                    add(
                        buildJsonObject {
                            put("r", pin.route)
                            put("name", pin.name)
                        },
                    )
                }
            }

            put("name", settings.userName)

            // Exact `DEF` settings shape expected by Web `cleanBackup` (API keys strictly excluded).
            putJsonObject("set") {
                put("ap", settings.appearance.wireValue)
                put("acc", settings.accentHex)
                put("refr", settings.refractionStrength.toDouble())
                put("blur", settings.glassBlur.toDouble())
                put("lg", settings.glassTint.toDouble())
                put("bold", if (settings.boldText) 1 else 0)
                put("rp", if (settings.reduceParallax) 1 else 0)
                put("rm", if (settings.reduceMotion) 1 else 0)
                put("fs", settings.fontScale.toDouble())
                put("auto", if (settings.autoplay) 1 else 0)
                put("resume", if (settings.rememberPlayback) 1 else 0)
            }

            // Exclude local device uploads (matching Web `[...lib.values()].filter(x => !x.blob).map(slim)`).
            putJsonArray("songs") {
                for (track in allTracks) {
                    if (track.isLocal) continue
                    add(
                        encodeSlimTrack(
                            id = track.id,
                            title = track.title,
                            artist = track.artist,
                            album = track.album,
                            art = track.artworkUrl,
                            url = track.streamUrl,
                            src = track.source.wireValue,
                            durSec = track.durationSec,
                            cid = track.collectionId,
                            yt = track.youtubeId,
                        ),
                    )
                }
            }

            if (includeAndroidExtensions) {
                putJsonObject("android") {
                    put("profileAvatarColorHex", settings.profileAvatarColorHex)
                    put("navigationMode", settings.navigationMode.wireValue)
                    put("startupTab", settings.startupTab)
                    put("artworkQuality", settings.artworkQuality.wireValue)
                    put("artworkCornerStyle", settings.artworkCornerStyle.wireValue)
                    put("glassRefractionEnabled", settings.glassRefractionEnabled)
                    put("reducedTransparency", settings.reducedTransparency)
                    put("adaptiveColor", settings.adaptiveColor)
                    put("hdrHighlights", settings.hdrHighlights)
                    put("hapticsEnabled", settings.hapticsEnabled)
                    put("strongHaptics", settings.strongHaptics)
                    put("playbackSpeed", settings.playbackSpeed.toDouble())
                    put("crossfadeEnabled", settings.crossfadeEnabled)
                    put("crossfadeDurationSec", settings.crossfadeDurationSec.toDouble())
                    put("seekIncrementSec", settings.seekIncrementSec)
                    put("audioQuality", settings.audioQuality.wireValue)
                    put("pauseOnBluetoothDisconnect", settings.pauseOnBluetoothDisconnect)
                    put("autoHeadroomEnabled", settings.autoHeadroomEnabled)
                    put("equalizerEnabled", settings.equalizerEnabled)
                    put("equalizerPreset", settings.equalizerPreset.wireValue)
                    putJsonArray("equalizerBandLevelsMb") {
                        settings.equalizerBandLevelsMb.forEach { add(it) }
                    }
                    put("bassBoostEnabled", settings.bassBoostEnabled)
                    put("bassBoostStrength", settings.bassBoostStrength)
                    put("loudnessEnhancerEnabled", settings.loudnessEnhancerEnabled)
                    put("loudnessTargetGainMb", settings.loudnessTargetGainMb)
                    put("virtualizerEnabled", settings.virtualizerEnabled)
                    put("virtualizerStrength", settings.virtualizerStrength)
                    put("autoFetchLyrics", settings.autoFetchLyrics)
                    put("lyricsFontSizeSp", settings.lyricsFontSizeSp)
                    put("lyricsAlignment", settings.lyricsAlignment.wireValue)
                    put("keepScreenOnLyrics", settings.keepScreenOnLyrics)
                    put("lyricsAutoResumeSec", settings.lyricsAutoResumeSec.toDouble())
                    put("lyricsTimingPolicy", settings.lyricsTimingPolicy.wireValue)
                    put("audioCacheMaxMb", settings.audioCacheMaxMb)
                    put("wifiOnlyStreaming", settings.wifiOnlyStreaming)
                    put("wifiOnlyDownload", settings.wifiOnlyDownload)
                    put("cacheArtworkOffline", settings.cacheArtworkOffline)
                    put("maxPlayHistoryCount", settings.maxPlayHistoryCount)
                    put("maxSearchHistoryCount", settings.maxSearchHistoryCount)
                    put("defaultSearchSource", settings.defaultSearchSource.wireValue)
                    put("youtubePreferredClient", settings.youtubePreferredClient.wireValue)
                    put("youtubeAutoRotateClients", settings.youtubeAutoRotateClients)
                    put("dynamicShortcutsEnabled", settings.dynamicShortcutsEnabled)
                    put("autoUpdateCheckEnabled", settings.autoUpdateCheckEnabled)
                    put("updateCheckFrequency", settings.updateCheckFrequency.wireValue)
                    putJsonObject("lyricOffsets") {
                        lyricOffsets.forEach { put(it.trackId, it.offsetSec) }
                    }
                    putJsonArray("disliked") {
                        disliked.forEach { add(it) }
                    }
                }
            }
        }

        return json.encodeToString(JsonObject.serializer(), root)
    }

    suspend fun importBackupJson(rawJson: String): Result<BackupImportSummary> {
        val sanitized = WebBackupSanitizer.parseAndSanitize(rawJson, json)
            ?: return Result.failure(IllegalArgumentException("Invalid backup JSON format"))

        val now = clock()
        var newSongsInserted = 0

        db.inWriteTransaction {
            val trackDao = db.trackDao()
            val playlistDao = db.playlistDao()
            val historyDao = db.historyAndStatsDao()
            val cacheDao = db.metadataCacheDao()

            // 1. Merge songs without clobbering existing library tracks (matches Web `if (!lib.has(s.id))`).
            sanitized.songs?.let { incomingSongs ->
                val existingIds = trackDao.getAllTracks().map { it.id }.toHashSet()
                val toInsert = incomingSongs
                    .filter { it.id !in existingIds }
                    .mapIndexed { idx, track ->
                        track.copy(addedAt = now - idx).toEntity()
                    }
                if (toInsert.isNotEmpty()) {
                    trackDao.upsertTracks(toInsert)
                    newSongsInserted = toInsert.size
                }
            }

            // 2. Replace playlists & playlist items when present.
            sanitized.playlists?.let { incomingPlaylists ->
                playlistDao.clearPlaylistItems()
                playlistDao.clearPlaylists()
                val plEntities = incomingPlaylists.mapIndexed { idx, pl ->
                    PlaylistEntity(
                        id = pl.id,
                        name = pl.name,
                        isFolder = pl.isFolder,
                        parentFolderId = pl.parentFolderId,
                        createdAt = now + idx,
                        updatedAt = now + idx,
                    )
                }
                if (plEntities.isNotEmpty()) {
                    playlistDao.upsertPlaylists(plEntities)
                }
                val itemEntities = incomingPlaylists.flatMap { pl ->
                    pl.songs.distinct().mapIndexed { pos, trackId ->
                        PlaylistItemEntity(
                            playlistId = pl.id,
                            trackId = trackId,
                            position = pos,
                            addedAt = now,
                        )
                    }
                }
                if (itemEntities.isNotEmpty()) {
                    playlistDao.insertPlaylistItems(itemEntities)
                }
            }

            // 3. Replace favorites when present.
            sanitized.favorites?.let { incomingFavs ->
                trackDao.clearFavorites()
                val favEntities = incomingFavs.distinct().mapIndexed { idx, trackId ->
                    FavoriteEntity(trackId = trackId, addedAt = now - idx)
                }
                if (favEntities.isNotEmpty()) {
                    trackDao.insertFavorites(favEntities)
                }
            }

            // 4. Replace recent play history preserving exact descending order.
            sanitized.recent?.let { incomingRecent ->
                historyDao.clearPlayHistory()
                val historyEntities = incomingRecent.distinctBy { it.id }.mapIndexed { idx, entry ->
                    val ts = now - idx
                    when (entry) {
                        is SanitizedRecentEntry.LocalRef -> PlayHistoryEntity(
                            trackId = entry.id,
                            playedAt = ts,
                            isLocalRef = true,
                            title = "",
                            artist = "",
                            album = "",
                            artworkUrl = null,
                            streamUrl = null,
                            source = "upload",
                            durationMs = 0L,
                            collectionId = null,
                            youtubeId = null,
                        )
                        is SanitizedRecentEntry.RemoteTrack -> PlayHistoryEntity(
                            trackId = entry.track.id,
                            playedAt = ts,
                            isLocalRef = false,
                            title = entry.track.title,
                            artist = entry.track.artist,
                            album = entry.track.album,
                            artworkUrl = entry.track.artworkUrl,
                            streamUrl = entry.track.streamUrl,
                            source = entry.track.source.wireValue,
                            durationMs = entry.track.durationMs,
                            collectionId = entry.track.collectionId,
                            youtubeId = entry.track.youtubeId,
                        )
                    }
                }
                if (historyEntities.isNotEmpty()) {
                    historyDao.upsertPlayHistoryList(historyEntities)
                }
            }

            // 5. Replace play counts when present.
            sanitized.playCounts?.let { incomingCounts ->
                historyDao.clearPlayCounts()
                val countEntities = incomingCounts.entries.map { (trackId, count) ->
                    PlayCountEntity(trackId = trackId, playCount = count, lastPlayedAt = now)
                }
                if (countEntities.isNotEmpty()) {
                    historyDao.upsertPlayCounts(countEntities)
                }
            }

            // 6. Replace sidebar pins when present.
            sanitized.pins?.let { incomingPins ->
                playlistDao.clearPins()
                val pinEntities = incomingPins.distinctBy { it.route }.mapIndexed { idx, pin ->
                    PinEntity(route = pin.route, name = pin.name, position = idx)
                }
                if (pinEntities.isNotEmpty()) {
                    playlistDao.upsertPins(pinEntities)
                }
            }

            // 7. Restore optional Android extension DB tables.
            sanitized.androidExtensions?.lyricOffsets?.let { offsets ->
                cacheDao.clearLyricOffsets()
                val entities = offsets.entries
                    .filter { it.value != 0.0 }
                    .map { (id, off) -> LyricOffsetEntity(trackId = id, offsetSec = off) }
                if (entities.isNotEmpty()) cacheDao.upsertLyricOffsets(entities)
            }
            sanitized.androidExtensions?.dislikedTrackIds?.let { disliked ->
                historyDao.clearDislikedTracks()
                val entities = disliked.distinct().mapIndexed { idx, id ->
                    DislikedTrackEntity(trackId = id, createdAt = now - idx)
                }
                if (entities.isNotEmpty()) historyDao.insertDislikedTracks(entities)
            }
        }

        val webSet = sanitized.webSettings
        val ext = sanitized.androidExtensions
        val restoredSettings = sanitized.userName != null || webSet != null || ext != null
        if (restoredSettings) {
            settingsDataStore.applyBackupSettings(
                userName = sanitized.userName,
                appearance = webSet?.appearance,
                accentHex = webSet?.accentHex,
                refractionStrength = webSet?.refractionStrength,
                glassBlur = webSet?.glassBlur,
                glassTint = webSet?.glassTint,
                boldText = webSet?.boldText,
                reduceParallax = webSet?.reduceParallax,
                reduceMotion = webSet?.reduceMotion,
                fontScale = webSet?.fontScale,
                autoplay = webSet?.autoplay,
                rememberPlayback = webSet?.rememberPlayback,
                glassRefractionEnabled = ext?.glassRefractionEnabled,
                reducedTransparency = ext?.reducedTransparency,
                adaptiveColor = ext?.adaptiveColor,
                hdrHighlights = ext?.hdrHighlights,
                hapticsEnabled = ext?.hapticsEnabled,
                strongHaptics = ext?.strongHaptics,
                playbackSpeed = ext?.playbackSpeed,
                crossfadeEnabled = ext?.crossfadeEnabled,
                equalizerEnabled = ext?.equalizerEnabled,
                equalizerPreset = ext?.equalizerPreset,
                equalizerBandLevelsMb = ext?.equalizerBandLevelsMb,
                bassBoostEnabled = ext?.bassBoostEnabled,
                bassBoostStrength = ext?.bassBoostStrength,
                loudnessEnhancerEnabled = ext?.loudnessEnhancerEnabled,
                loudnessTargetGainMb = ext?.loudnessTargetGainMb,
                virtualizerEnabled = ext?.virtualizerEnabled,
                virtualizerStrength = ext?.virtualizerStrength,
                autoHeadroomEnabled = ext?.autoHeadroomEnabled,
                profileAvatarColorHex = ext?.profileAvatarColorHex,
                navigationMode = ext?.navigationMode,
                startupTab = ext?.startupTab,
                artworkQuality = ext?.artworkQuality,
                artworkCornerStyle = ext?.artworkCornerStyle,
                crossfadeDurationSec = ext?.crossfadeDurationSec,
                seekIncrementSec = ext?.seekIncrementSec,
                audioQuality = ext?.audioQuality,
                pauseOnBluetoothDisconnect = ext?.pauseOnBluetoothDisconnect,
                autoFetchLyrics = ext?.autoFetchLyrics,
                lyricsFontSizeSp = ext?.lyricsFontSizeSp,
                lyricsAlignment = ext?.lyricsAlignment,
                keepScreenOnLyrics = ext?.keepScreenOnLyrics,
                lyricsAutoResumeSec = ext?.lyricsAutoResumeSec,
                lyricsTimingPolicy = ext?.lyricsTimingPolicy,
                audioCacheMaxMb = ext?.audioCacheMaxMb,
                wifiOnlyStreaming = ext?.wifiOnlyStreaming,
                wifiOnlyDownload = ext?.wifiOnlyDownload,
                cacheArtworkOffline = ext?.cacheArtworkOffline,
                maxPlayHistoryCount = ext?.maxPlayHistoryCount,
                maxSearchHistoryCount = ext?.maxSearchHistoryCount,
                defaultSearchSource = ext?.defaultSearchSource,
                youtubePreferredClient = ext?.youtubePreferredClient,
                youtubeAutoRotateClients = ext?.youtubeAutoRotateClients,
                dynamicShortcutsEnabled = ext?.dynamicShortcutsEnabled,
                autoUpdateCheckEnabled = ext?.autoUpdateCheckEnabled,
                updateCheckFrequency = ext?.updateCheckFrequency,
            )
        }

        return Result.success(
            BackupImportSummary(
                playlistsImported = sanitized.playlists?.size ?: 0,
                favoritesImported = sanitized.favorites?.size ?: 0,
                recentImported = sanitized.recent?.size ?: 0,
                playCountsImported = sanitized.playCounts?.size ?: 0,
                pinsImported = sanitized.pins?.size ?: 0,
                newSongsImported = newSongsInserted,
                settingsRestored = restoredSettings,
            ),
        )
    }

    private fun encodeSlimTrack(
        id: String,
        title: String,
        artist: String,
        album: String,
        art: String?,
        url: String?,
        src: String,
        durSec: Double,
        cid: String?,
        yt: String?,
    ): JsonObject = buildJsonObject {
        put("id", id)
        put("title", title)
        put("artist", artist)
        put("album", album)
        if (art != null) put("art", art) else put("art", JsonNull)
        if (url != null) put("url", url) else put("url", JsonNull)
        put("src", src)
        put("dur", durSec)
        if (!cid.isNullOrBlank()) {
            cid.toLongOrNull()?.let { put("cid", it) } ?: put("cid", cid)
        }
        if (!yt.isNullOrBlank()) put("yt", yt)
    }

    companion object {
        const val BACKUP_SCHEMA_VERSION = 1

        private val DEFAULT_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
            prettyPrint = false
        }
    }
}
