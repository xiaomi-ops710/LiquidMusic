package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.postJson
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.OkHttpClient
import java.net.URI
import java.util.Locale

data class InnerTubeClientProfile(
    val kind: YouTubeClientKind,
    val clientName: String,
    val clientVersion: String,
    val clientNameHeaderId: String,
    val userAgent: String,
    val host: String,
    val supportsSearch: Boolean,
    val supportsPlayer: Boolean,
    val androidSdkVersion: Int? = null,
    val thirdPartyEmbedUrl: String? = null,
)

/**
 * Clean-room Kotlin InnerTube v1 client rotating across multiple YouTube client profiles
 * (architecturally inspired by Metrolist's multi-client fallback pattern; zero copied code).
 *
 * When a player response only exposes ciphered (`signatureCipher`) streams, this client yields
 * `null` so the downstream [YouTubeStreamResolver] chain (e.g. NewPipeExtractor or Piped/Invidious)
 * can decipher or proxy the stream.
 */
class InnerTubeClient(
    private val httpClient: OkHttpClient,
    private val json: Json = NetworkFactory.json,
    private val logger: DiagnosticsLogger? = null,
    private val profiles: List<InnerTubeClientProfile> = DEFAULT_PROFILES,
    private val overrideBaseUrl: String? = null,
    private val localeProvider: () -> Locale = Locale::getDefault,
) : YouTubeSearchProvider, YouTubeStreamResolver {

    override val name: String = "InnerTube"

    override suspend fun search(query: String, limit: Int): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val locale = localeProvider()
        val hl = locale.language.ifBlank { "en" }
        val gl = locale.country.ifBlank { if (hl == "ja") "JP" else "US" }

        var lastError: Throwable? = null
        for (profile in profiles.filter { it.supportsSearch }) {
            try {
                val base = (overrideBaseUrl ?: profile.host).trimEnd('/')
                val url = "$base/youtubei/v1/search?prettyPrint=false"
                val payload = buildSearchPayload(profile, trimmed, hl, gl)
                val raw = httpClient.postJson(url, payload, buildHeaders(profile, base), logger)
                val tracks = parseSearchResponse(raw, limit)
                if (tracks.isNotEmpty()) {
                    logger?.yt("InnerTube search ok via ${profile.clientName}: ${tracks.size} items")
                    return tracks
                }
            } catch (t: Throwable) {
                lastError = t
                logger?.warn("InnerTube search failed (${profile.clientName})", t)
            }
        }
        if (lastError != null) throw lastError
        return emptyList()
    }

    override suspend fun resolveAudioStream(
        videoId: String,
        excludedClients: Set<YouTubeClientKind>,
    ): ResolvedAudioStream? {
        val locale = localeProvider()
        val hl = locale.language.ifBlank { "en" }
        val gl = locale.country.ifBlank { if (hl == "ja") "JP" else "US" }

        for (profile in profiles.filter { it.supportsPlayer && it.kind !in excludedClients }) {
            try {
                val base = (overrideBaseUrl ?: profile.host).trimEnd('/')
                val url = "$base/youtubei/v1/player?prettyPrint=false"
                val payload = buildPlayerPayload(profile, videoId, hl, gl)
                val raw = httpClient.postJson(url, payload, buildHeaders(profile, base), logger)
                val stream = parsePlayerResponse(raw, videoId, profile)
                if (stream != null) {
                    logger?.yt("InnerTube stream ok via ${profile.clientName} (${stream.bitrateKbps} kbps)")
                    return stream
                }
            } catch (t: Throwable) {
                logger?.warn("InnerTube player failed (${profile.clientName}) for $videoId", t)
            }
        }
        return null
    }

    internal fun parseSearchResponse(rawJson: String, limit: Int = 25): List<Track> {
        val root = json.parseToJsonElement(rawJson)
        val out = LinkedHashMap<String, Track>()
        collectSearchTracks(root, out, limit)
        return out.values.toList()
    }

    internal fun parsePlayerResponse(
        rawJson: String,
        videoId: String,
        profile: InnerTubeClientProfile,
    ): ResolvedAudioStream? {
        val root = json.parseToJsonElement(rawJson) as? JsonObject ?: return null
        val status = root["playabilityStatus"]?.asObjOrNull()?.str("status")
        if (!status.equals("OK", ignoreCase = true)) {
            logger?.warn("InnerTube playability=${status ?: "unknown"} (${profile.clientName}) for $videoId")
            return null
        }

        val streamingData = root["streamingData"]?.asObjOrNull() ?: return null
        val adaptive = streamingData["adaptiveFormats"]?.asArrayOrNull().orEmpty()
        val directAudio = adaptive.mapNotNull { it.asObjOrNull() }
            .filter { fmt ->
                val mime = fmt.str("mimeType").orEmpty()
                val directUrl = fmt.str("url")
                mime.startsWith("audio/", ignoreCase = true) && !directUrl.isNullOrBlank()
            }

        if (directAudio.isEmpty()) return null

        // Prefer audio/mp4 (AAC) or audio/webm (Opus) at highest bitrate for Media3 ExoPlayer.
        val best = directAudio.maxWithOrNull(
            compareBy<JsonObject>(
                { fmt ->
                    val mime = fmt.str("mimeType").orEmpty().lowercase()
                    when {
                        "audio/mp4" in mime -> 2
                        "audio/webm" in mime -> 1
                        else -> 0
                    }
                },
                { fmt -> fmt.intVal("bitrate") ?: fmt.intVal("averageBitrate") ?: 0 },
            ),
        ) ?: return null

        val streamUrl = best.str("url") ?: return null
        val bitrateBps = best.intVal("bitrate") ?: best.intVal("averageBitrate") ?: 0
        val mime = best.str("mimeType")?.substringBefore(';')?.trim()
        val contentLength = best.longVal("contentLength")
        val expiresAtMs = extractExpireEpochMs(streamUrl)
            ?: streamingData.longVal("expiresInSeconds")?.let { System.currentTimeMillis() + it * 1000L }

        return ResolvedAudioStream(
            videoId = videoId,
            url = streamUrl,
            mimeType = mime,
            bitrateKbps = bitrateBps / 1000,
            contentLength = contentLength,
            expiresAtEpochMs = expiresAtMs,
            headers = mapOf("User-Agent" to profile.userAgent),
            client = profile.kind,
        )
    }

    private fun collectSearchTracks(
        node: JsonElement,
        out: MutableMap<String, Track>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (node) {
            is JsonArray -> node.forEach { collectSearchTracks(it, out, limit) }
            is JsonObject -> {
                node["videoRenderer"]?.asObjOrNull()?.let { parseVideoRenderer(it) }?.let { track ->
                    out.putIfAbsent(track.id, track)
                }
                node["musicResponsiveListItemRenderer"]?.asObjOrNull()?.let { parseMusicItemRenderer(it) }?.let { track ->
                    out.putIfAbsent(track.id, track)
                }
                if (out.size < limit) {
                    node.values.forEach { child ->
                        if (child is JsonObject || child is JsonArray) {
                            collectSearchTracks(child, out, limit)
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    private fun parseVideoRenderer(obj: JsonObject): Track? {
        val videoId = obj.str("videoId")?.takeIf { it.isNotBlank() } ?: return null
        val title = extractRunsText(obj["title"]) ?: return null
        val artist = extractRunsText(obj["ownerText"])
            ?: extractRunsText(obj["longBylineText"])
            ?: extractRunsText(obj["shortBylineText"])
            ?: "YouTube"
        val lengthText = extractRunsText(obj["lengthText"])
        val durSec = TextParsingUtils.parseDurationSeconds(lengthText)
        return Track.youtubeTrack(videoId = videoId, title = title, artist = artist, durationSec = durSec)
    }

    private fun parseMusicItemRenderer(obj: JsonObject): Track? {
        val videoId = obj["playlistItemData"]?.asObjOrNull()?.str("videoId")
            ?: obj["overlay"]?.asObjOrNull()
                ?.get("musicItemThumbnailOverlayRenderer")?.asObjOrNull()
                ?.get("content")?.asObjOrNull()
                ?.get("musicPlayButtonRenderer")?.asObjOrNull()
                ?.get("playNavigationEndpoint")?.asObjOrNull()
                ?.get("watchEndpoint")?.asObjOrNull()
                ?.str("videoId")
            ?: return null

        val flexColumns = obj["flexColumns"]?.asArrayOrNull().orEmpty()
        val columnTexts = flexColumns.mapNotNull { col ->
            col.asObjOrNull()
                ?.get("musicResponsiveListItemFlexColumnRenderer")?.asObjOrNull()
                ?.get("text")
                ?.let { extractRunsText(it) }
        }
        val title = columnTexts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val metaParts = columnTexts.getOrNull(1)
            ?.split("•", "·")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()

        val durationPart = metaParts.lastOrNull { DURATION_TOKEN_REGEX.matches(it) }
        val artistPart = metaParts.firstOrNull {
            !DURATION_TOKEN_REGEX.matches(it) &&
                !it.equals("Song", ignoreCase = true) &&
                !it.equals("Video", ignoreCase = true) &&
                it != "曲" &&
                it != "動画"
        } ?: "YouTube"

        return Track.youtubeTrack(
            videoId = videoId,
            title = title,
            artist = artistPart,
            durationSec = TextParsingUtils.parseDurationSeconds(durationPart),
        )
    }

    private fun buildSearchPayload(
        profile: InnerTubeClientProfile,
        query: String,
        hl: String,
        gl: String,
    ): String = buildJsonObject {
        put("context", buildContextObject(profile, hl, gl))
        put("query", query)
        if (profile.kind == YouTubeClientKind.INNER_TUBE_ANDROID_MUSIC ||
            profile.kind == YouTubeClientKind.INNER_TUBE_WEB_REMIX
        ) {
            // Music songs filter param in YouTube Music InnerTube search
            put("params", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D")
        }
    }.toString()

    private fun buildPlayerPayload(
        profile: InnerTubeClientProfile,
        videoId: String,
        hl: String,
        gl: String,
    ): String = buildJsonObject {
        put("context", buildContextObject(profile, hl, gl))
        put("videoId", videoId)
        put("contentCheckOk", true)
        put("racyCheckOk", true)
    }.toString()

    private fun buildContextObject(
        profile: InnerTubeClientProfile,
        hl: String,
        gl: String,
    ): JsonObject = buildJsonObject {
        putJsonObject("client") {
            put("clientName", profile.clientName)
            put("clientVersion", profile.clientVersion)
            put("hl", hl)
            put("gl", gl)
            profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
        }
        profile.thirdPartyEmbedUrl?.let { embedUrl ->
            putJsonObject("thirdParty") {
                put("embedUrl", embedUrl)
            }
        }
    }

    private fun buildHeaders(profile: InnerTubeClientProfile, base: String): Map<String, String> = mapOf(
        "User-Agent" to profile.userAgent,
        "X-YouTube-Client-Name" to profile.clientNameHeaderId,
        "X-YouTube-Client-Version" to profile.clientVersion,
        "Origin" to base,
        "Referer" to "$base/",
    )

    private fun extractExpireEpochMs(url: String): Long? {
        val query = runCatching { URI(url).rawQuery }.getOrNull() ?: return null
        val expireParam = query.split('&')
            .firstOrNull { it.startsWith("expire=") }
            ?.substringAfter("expire=")
            ?.toLongOrNull()
        return expireParam?.times(1000L)
    }

    private fun extractRunsText(element: JsonElement?): String? {
        val obj = element?.asObjOrNull() ?: return null
        obj.str("simpleText")?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        val runs = obj["runs"]?.asArrayOrNull() ?: return null
        val joined = runs.mapNotNull { it.asObjOrNull()?.str("text") }.joinToString("").trim()
        return joined.takeIf { it.isNotEmpty() }
    }

    private fun JsonElement.asObjOrNull(): JsonObject? = this as? JsonObject
    private fun JsonElement.asArrayOrNull(): JsonArray? = this as? JsonArray
    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.intVal(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
        ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()
    private fun JsonObject.longVal(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
        ?: (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    companion object {
        private val DURATION_TOKEN_REGEX = Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$")

        val DEFAULT_PROFILES: List<InnerTubeClientProfile> = listOf(
            InnerTubeClientProfile(
                kind = YouTubeClientKind.INNER_TUBE_ANDROID_VR,
                clientName = "ANDROID_VR",
                clientVersion = "1.61.48",
                clientNameHeaderId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                host = "https://youtubei.googleapis.com",
                supportsSearch = false,
                supportsPlayer = true,
                androidSdkVersion = 32,
            ),
            InnerTubeClientProfile(
                kind = YouTubeClientKind.INNER_TUBE_ANDROID_MUSIC,
                clientName = "ANDROID_MUSIC",
                clientVersion = "7.27.52",
                clientNameHeaderId = "21",
                userAgent = "com.google.android.apps.youtube.music/7.27.52 (Linux; U; Android 14; en_US; Pixel 8) gzip",
                host = "https://music.youtube.com",
                supportsSearch = true,
                supportsPlayer = true,
                androidSdkVersion = 34,
            ),
            InnerTubeClientProfile(
                kind = YouTubeClientKind.INNER_TUBE_TV_EMBEDDED,
                clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                clientVersion = "2.0",
                clientNameHeaderId = "85",
                userAgent = "Mozilla/5.0 (PlayStation; PlayStation 4/12.02) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.4 Safari/605.1.15",
                host = "https://www.youtube.com",
                supportsSearch = false,
                supportsPlayer = true,
                thirdPartyEmbedUrl = "https://www.youtube.com/",
            ),
            InnerTubeClientProfile(
                kind = YouTubeClientKind.INNER_TUBE_WEB_REMIX,
                clientName = "WEB_REMIX",
                clientVersion = "1.20250501.01.00",
                clientNameHeaderId = "67",
                userAgent = NetworkFactory.DEFAULT_USER_AGENT,
                host = "https://music.youtube.com",
                supportsSearch = true,
                supportsPlayer = false,
            ),
        )
    }
}
