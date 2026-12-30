package com.amiami.liquidmusic.data.backup

import com.amiami.liquidmusic.domain.model.AppSettings
import com.amiami.liquidmusic.domain.model.AppearanceMode
import com.amiami.liquidmusic.domain.model.ArtworkCornerStyle
import com.amiami.liquidmusic.domain.model.ArtworkQuality
import com.amiami.liquidmusic.domain.model.AudioQuality
import com.amiami.liquidmusic.domain.model.AudioSource
import com.amiami.liquidmusic.domain.model.EqualizerPreset
import com.amiami.liquidmusic.domain.model.LyricsAlignment
import com.amiami.liquidmusic.domain.model.LyricsTimingPolicy
import com.amiami.liquidmusic.domain.model.NavigationMode
import com.amiami.liquidmusic.domain.model.SearchSource
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.UpdateCheckFrequency
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

data class SanitizedBackupPlaylist(
    val id: String,
    val name: String,
    val songs: List<String>,
    val isFolder: Boolean = false,
    val parentFolderId: String? = null,
)

data class SanitizedBackupPin(
    val route: String,
    val name: String,
)

sealed interface SanitizedRecentEntry {
    val id: String

    data class LocalRef(override val id: String) : SanitizedRecentEntry
    data class RemoteTrack(val track: Track) : SanitizedRecentEntry {
        override val id: String get() = track.id
    }
}

data class SanitizedWebSettings(
    val appearance: AppearanceMode? = null,
    val accentHex: String? = null,
    val refractionStrength: Float? = null,
    val glassBlur: Float? = null,
    val glassTint: Float? = null,
    val boldText: Boolean? = null,
    val reduceParallax: Boolean? = null,
    val reduceMotion: Boolean? = null,
    val fontScale: Float? = null,
    val autoplay: Boolean? = null,
    val rememberPlayback: Boolean? = null,
)

data class SanitizedAndroidExtensions(
    val lyricOffsets: Map<String, Double>? = null,
    val dislikedTrackIds: List<String>? = null,
    val glassRefractionEnabled: Boolean? = null,
    val reducedTransparency: Boolean? = null,
    val adaptiveColor: Boolean? = null,
    val hdrHighlights: Boolean? = null,
    val hapticsEnabled: Boolean? = null,
    val strongHaptics: Boolean? = null,
    val playbackSpeed: Float? = null,
    val crossfadeEnabled: Boolean? = null,
    val crossfadeDurationSec: Float? = null,
    val seekIncrementSec: Int? = null,
    val audioQuality: AudioQuality? = null,
    val pauseOnBluetoothDisconnect: Boolean? = null,
    val autoHeadroomEnabled: Boolean? = null,
    val equalizerEnabled: Boolean? = null,
    val equalizerPreset: EqualizerPreset? = null,
    val equalizerBandLevelsMb: List<Int>? = null,
    val bassBoostEnabled: Boolean? = null,
    val bassBoostStrength: Int? = null,
    val loudnessEnhancerEnabled: Boolean? = null,
    val loudnessTargetGainMb: Int? = null,
    val virtualizerEnabled: Boolean? = null,
    val virtualizerStrength: Int? = null,
    val profileAvatarColorHex: String? = null,
    val navigationMode: NavigationMode? = null,
    val startupTab: String? = null,
    val artworkQuality: ArtworkQuality? = null,
    val artworkCornerStyle: ArtworkCornerStyle? = null,
    val autoFetchLyrics: Boolean? = null,
    val lyricsFontSizeSp: Int? = null,
    val lyricsAlignment: LyricsAlignment? = null,
    val keepScreenOnLyrics: Boolean? = null,
    val lyricsAutoResumeSec: Float? = null,
    val lyricsTimingPolicy: LyricsTimingPolicy? = null,
    val audioCacheMaxMb: Int? = null,
    val wifiOnlyStreaming: Boolean? = null,
    val wifiOnlyDownload: Boolean? = null,
    val cacheArtworkOffline: Boolean? = null,
    val maxPlayHistoryCount: Int? = null,
    val maxSearchHistoryCount: Int? = null,
    val defaultSearchSource: SearchSource? = null,
    val youtubePreferredClient: YouTubeClientPreference? = null,
    val youtubeAutoRotateClients: Boolean? = null,
    val dynamicShortcutsEnabled: Boolean? = null,
    val autoUpdateCheckEnabled: Boolean? = null,
    val updateCheckFrequency: UpdateCheckFrequency? = null,
)

data class SanitizedBackupData(
    val playlists: List<SanitizedBackupPlaylist>? = null,
    val favorites: List<String>? = null,
    val recent: List<SanitizedRecentEntry>? = null,
    val playCounts: Map<String, Int>? = null,
    val pins: List<SanitizedBackupPin>? = null,
    val userName: String? = null,
    val webSettings: SanitizedWebSettings? = null,
    val songs: List<Track>? = null,
    val androidExtensions: SanitizedAndroidExtensions? = null,
)

/**
 * Exact Kotlin port of `cleanBackup(j)` from `legacy-web/app.js` with full sanitization and length caps,
 * plus optional Android extension parsing (ignored cleanly by Web importers).
 */
object WebBackupSanitizer {
    private val HTTP_URL_REGEX = Regex("^https?://.*", RegexOption.IGNORE_CASE)
    private val HEX_COLOR_REGEX = AppSettings.HEX_COLOR_REGEX

    private const val MAX_PLAYLISTS = 2000
    private const val MAX_IDS = 5000
    private const val MAX_RECENT = 60
    private const val MAX_COUNTS = 5000
    private const val MAX_PINS = 200
    private const val MAX_SONGS = 10000

    fun parseAndSanitize(rawJson: String, json: Json = Json { isLenient = true }): SanitizedBackupData? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject
            ?: return null
        return sanitize(root)
    }

    fun sanitize(root: JsonObject): SanitizedBackupData {
        val playlists = (root["pl"] as? JsonArray)?.let { arr ->
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj.strictString("id") ?: return@mapNotNull null
                val name = obj.strictString("name") ?: return@mapNotNull null
                SanitizedBackupPlaylist(
                    id = id.take(80),
                    name = name.take(200),
                    songs = sanitizeIds(obj["songs"]),
                    isFolder = obj["folder"]?.isTruthy() == true,
                    parentFolderId = obj.strictString("parent")?.take(80),
                )
            }.take(MAX_PLAYLISTS)
        }

        val favorites = (root["fav"] as? JsonArray)?.let { sanitizeIds(it) }

        val recent = (root["recent"] as? JsonArray)?.let { arr ->
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj.strictString("id") ?: return@mapNotNull null
                if (obj["local"]?.isTruthy() == true) {
                    SanitizedRecentEntry.LocalRef(id.take(300))
                } else {
                    SanitizedRecentEntry.RemoteTrack(sanitizeTrack(obj))
                }
            }.take(MAX_RECENT)
        }

        val playCounts = (root["cnt"] as? JsonObject)?.let { obj ->
            val out = LinkedHashMap<String, Int>()
            for ((k, v) in obj) {
                if (out.size >= MAX_COUNTS) break
                val n = (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: continue
                if (n.isFinite() && n >= 0.0) {
                    out[k.take(300)] = n.toInt()
                }
            }
            out
        }

        val pins = (root["pins"] as? JsonArray)?.let { arr ->
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val route = obj.strictString("r") ?: return@mapNotNull null
                val name = obj.strictString("name").orEmpty()
                SanitizedBackupPin(route = route.take(200), name = name.take(200))
            }.take(MAX_PINS)
        }

        val userName = root.strictString("name")?.take(30)

        val webSettings = (root["set"] as? JsonObject)?.let { sanitizeWebSettings(it) }

        val songs = (root["songs"] as? JsonArray)?.let { arr ->
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj.strictString("id")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                sanitizeTrack(obj, explicitId = id)
            }.take(MAX_SONGS)
        }

        val androidExt = (root["android"] as? JsonObject)?.let { sanitizeAndroidExtensions(it) }

        return SanitizedBackupData(
            playlists = playlists,
            favorites = favorites,
            recent = recent,
            playCounts = playCounts,
            pins = pins,
            userName = userName,
            webSettings = webSettings,
            songs = songs,
            androidExtensions = androidExt,
        )
    }

    private fun sanitizeTrack(obj: JsonObject, explicitId: String? = null): Track {
        val id = (explicitId ?: obj.strictString("id").orEmpty()).take(300)
        val title = obj.strictString("title")?.take(300)?.ifEmpty { "Untitled" } ?: "Untitled"
        val artist = obj.strictString("artist").orEmpty().take(200)
        val album = obj.strictString("album").orEmpty().take(200)
        val art = sanitizeHttpUrl(obj.strictString("art"))
        val url = sanitizeHttpUrl(obj.strictString("url"))
        val durSec = obj.finiteDouble("dur") ?: 0.0
        val rawSrc = obj.strictString("src")
        val src = if (rawSrc != null && rawSrc in AudioSource.backupRemoteWireValues) {
            AudioSource.fromWireValue(rawSrc)
        } else {
            AudioSource.URL
        }
        val yt = obj.strictString("yt")?.takeIf { it.isNotEmpty() }?.take(40)
        val cid = obj["cid"]?.let { elem ->
            val p = elem as? JsonPrimitive ?: return@let null
            when {
                p.isString -> p.contentOrNull?.take(80)
                p.doubleOrNull != null -> p.contentOrNull?.take(80)
                else -> null
            }
        }
        return Track(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = Track.secondsToMs(durSec),
            streamUrl = url,
            artworkUrl = art,
            source = src,
            youtubeId = yt,
            collectionId = cid,
        )
    }

    private fun sanitizeWebSettings(obj: JsonObject): SanitizedWebSettings {
        val ap = obj.strictString("ap")?.lowercase()?.takeIf { it in setOf("auto", "light", "dark") }
            ?.let { AppearanceMode.fromWireValue(it) }
        val acc = obj.strictString("acc")?.takeIf { HEX_COLOR_REGEX.matches(it) }?.lowercase()
        return SanitizedWebSettings(
            appearance = ap,
            accentHex = acc,
            refractionStrength = obj.finiteDouble("refr")?.toFloat(),
            glassBlur = obj.finiteDouble("blur")?.toFloat(),
            glassTint = obj.finiteDouble("lg")?.toFloat(),
            boldText = obj.flagBoolean("bold"),
            reduceParallax = obj.flagBoolean("rp"),
            reduceMotion = obj.flagBoolean("rm"),
            fontScale = obj.finiteDouble("fs")?.toFloat(),
            autoplay = obj.flagBoolean("auto"),
            rememberPlayback = obj.flagBoolean("resume"),
        )
    }

    private fun sanitizeAndroidExtensions(obj: JsonObject): SanitizedAndroidExtensions {
        val lyricOffsets = (obj["lyricOffsets"] as? JsonObject)?.let { map ->
            val out = LinkedHashMap<String, Double>()
            for ((k, v) in map) {
                if (out.size >= MAX_SONGS) break
                val d = (v as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull ?: continue
                if (d.isFinite()) out[k.take(300)] = d
            }
            out
        }
        val disliked = (obj["disliked"] as? JsonArray)?.let { sanitizeIds(it) }
        val eqBands = (obj["equalizerBandLevelsMb"] as? JsonArray)?.mapNotNull { elem ->
            (elem as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        }?.take(32)

        return SanitizedAndroidExtensions(
            lyricOffsets = lyricOffsets,
            dislikedTrackIds = disliked,
            glassRefractionEnabled = obj.flagBoolean("glassRefractionEnabled"),
            reducedTransparency = obj.flagBoolean("reducedTransparency"),
            adaptiveColor = obj.flagBoolean("adaptiveColor"),
            hdrHighlights = obj.flagBoolean("hdrHighlights"),
            hapticsEnabled = obj.flagBoolean("hapticsEnabled"),
            strongHaptics = obj.flagBoolean("strongHaptics"),
            playbackSpeed = obj.finiteDouble("playbackSpeed")?.toFloat(),
            crossfadeEnabled = obj.flagBoolean("crossfadeEnabled"),
            crossfadeDurationSec = obj.finiteDouble("crossfadeDurationSec")?.toFloat(),
            seekIncrementSec = obj.finiteDouble("seekIncrementSec")?.toInt(),
            audioQuality = obj.strictString("audioQuality")?.let { AudioQuality.fromWireValue(it) },
            pauseOnBluetoothDisconnect = obj.flagBoolean("pauseOnBluetoothDisconnect"),
            autoHeadroomEnabled = obj.flagBoolean("autoHeadroomEnabled"),
            equalizerEnabled = obj.flagBoolean("equalizerEnabled"),
            equalizerPreset = obj.strictString("equalizerPreset")?.let { EqualizerPreset.fromWireValue(it) },
            equalizerBandLevelsMb = eqBands,
            bassBoostEnabled = obj.flagBoolean("bassBoostEnabled"),
            bassBoostStrength = obj.finiteDouble("bassBoostStrength")?.toInt(),
            loudnessEnhancerEnabled = obj.flagBoolean("loudnessEnhancerEnabled"),
            loudnessTargetGainMb = obj.finiteDouble("loudnessTargetGainMb")?.toInt(),
            virtualizerEnabled = obj.flagBoolean("virtualizerEnabled"),
            virtualizerStrength = obj.finiteDouble("virtualizerStrength")?.toInt(),
            profileAvatarColorHex = obj.strictString("profileAvatarColorHex")
                ?.takeIf { HEX_COLOR_REGEX.matches(it) }?.lowercase(),
            navigationMode = obj.strictString("navigationMode")?.let { NavigationMode.fromWireValue(it) },
            startupTab = obj.strictString("startupTab")?.lowercase(),
            artworkQuality = obj.strictString("artworkQuality")?.let { ArtworkQuality.fromWireValue(it) },
            artworkCornerStyle = obj.strictString("artworkCornerStyle")?.let { ArtworkCornerStyle.fromWireValue(it) },
            autoFetchLyrics = obj.flagBoolean("autoFetchLyrics"),
            lyricsFontSizeSp = obj.finiteDouble("lyricsFontSizeSp")?.toInt(),
            lyricsAlignment = obj.strictString("lyricsAlignment")?.let { LyricsAlignment.fromWireValue(it) },
            keepScreenOnLyrics = obj.flagBoolean("keepScreenOnLyrics"),
            lyricsAutoResumeSec = obj.finiteDouble("lyricsAutoResumeSec")?.toFloat(),
            lyricsTimingPolicy = obj.strictString("lyricsTimingPolicy")?.let { LyricsTimingPolicy.fromWireValue(it) },
            audioCacheMaxMb = obj.finiteDouble("audioCacheMaxMb")?.toInt(),
            wifiOnlyStreaming = obj.flagBoolean("wifiOnlyStreaming"),
            wifiOnlyDownload = obj.flagBoolean("wifiOnlyDownload"),
            cacheArtworkOffline = obj.flagBoolean("cacheArtworkOffline"),
            maxPlayHistoryCount = obj.finiteDouble("maxPlayHistoryCount")?.toInt(),
            maxSearchHistoryCount = obj.finiteDouble("maxSearchHistoryCount")?.toInt(),
            defaultSearchSource = obj.strictString("defaultSearchSource")?.let { SearchSource.fromWireValue(it) },
            youtubePreferredClient = obj.strictString("youtubePreferredClient")
                ?.let { YouTubeClientPreference.fromWireValue(it) },
            youtubeAutoRotateClients = obj.flagBoolean("youtubeAutoRotateClients"),
            dynamicShortcutsEnabled = obj.flagBoolean("dynamicShortcutsEnabled"),
            autoUpdateCheckEnabled = obj.flagBoolean("autoUpdateCheckEnabled"),
            updateCheckFrequency = obj.strictString("updateCheckFrequency")
                ?.let { UpdateCheckFrequency.fromWireValue(it) },
        )
    }

    private fun sanitizeIds(element: JsonElement?): List<String> {
        val arr = element as? JsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val p = elem as? JsonPrimitive ?: return@mapNotNull null
            if (!p.isString) return@mapNotNull null
            val s = p.contentOrNull ?: return@mapNotNull null
            if (s.length < 300) s else null
        }.take(MAX_IDS)
    }

    private fun sanitizeHttpUrl(raw: String?): String? {
        if (raw == null) return null
        return if (HTTP_URL_REGEX.matches(raw)) raw.take(2000) else null
    }

    private fun JsonObject.strictString(key: String): String? {
        val p = this[key] as? JsonPrimitive ?: return null
        return if (p.isString) p.contentOrNull else null
    }

    private fun JsonObject.finiteDouble(key: String): Double? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p.isString) return null
        return p.doubleOrNull?.takeIf { it.isFinite() }
    }

    /** Accepts Web numeric flags (`0`/`1`) as well as JSON booleans (`false`/`true`). */
    private fun JsonObject.flagBoolean(key: String): Boolean? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p.isString) return null
        p.booleanOrNull?.let { return it }
        p.doubleOrNull?.takeIf { it.isFinite() }?.let { return it != 0.0 }
        return null
    }

    private fun JsonElement.isTruthy(): Boolean {
        val p = this as? JsonPrimitive ?: return false
        p.booleanOrNull?.let { return it }
        p.doubleOrNull?.let { return it.isFinite() && it != 0.0 }
        return p.isString && p.contentOrNull.orEmpty().isNotEmpty()
    }
}
