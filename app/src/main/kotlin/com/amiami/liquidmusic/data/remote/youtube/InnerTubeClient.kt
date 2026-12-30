package com.amiami.liquidmusic.data.remote.youtube

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.TextParsingUtils
import com.amiami.liquidmusic.data.remote.postJson
import com.amiami.liquidmusic.data.remote.raceFirstSuccess
import com.amiami.liquidmusic.domain.model.AudioQuality
import com.amiami.liquidmusic.domain.model.ResolvedAudioStream
import com.amiami.liquidmusic.domain.model.Track
import com.amiami.liquidmusic.domain.model.YouTubeClientKind
import com.amiami.liquidmusic.domain.model.YouTubeClientPreference
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit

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
    val deviceMake: String? = null,
    val deviceModel: String? = null,
    val osName: String? = null,
    val osVersion: String? = null,
    val sendOriginHeaders: Boolean = false,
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

    @Volatile
    var preferredClient: YouTubeClientPreference = YouTubeClientPreference.AUTO

    @Volatile
    var audioQuality: AudioQuality = AudioQuality.HIGH

    private val fastHttpClient: OkHttpClient = httpClient.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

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
        val eligible = profiles.filter { it.supportsPlayer && it.kind !in excludedClients }
        if (eligible.isEmpty()) return null

        val locale = localeProvider()
        val hl = locale.language.ifBlank { "en" }
        val gl = locale.country.ifBlank { if (hl == "ja") "JP" else "US" }

        val preferredKind = when (preferredClient) {
            YouTubeClientPreference.ANDROID_VR -> YouTubeClientKind.INNER_TUBE_ANDROID_VR
            YouTubeClientPreference.IOS -> YouTubeClientKind.INNER_TUBE_IOS
            YouTubeClientPreference.TV_EMBEDDED -> YouTubeClientKind.INNER_TUBE_TV_EMBEDDED
            YouTubeClientPreference.ANDROID_MUSIC -> YouTubeClientKind.INNER_TUBE_ANDROID_MUSIC
            else -> null
        }

        // If the user pinned a specific InnerTube client and it's eligible, try it first deterministically
        if (preferredKind != null) {
            val targetProfile = eligible.firstOrNull { it.kind == preferredKind }
            if (targetProfile != null) {
                runCatching {
                    val base = (overrideBaseUrl ?: targetProfile.host).trimEnd('/')
                    val url = "$base/youtubei/v1/player?prettyPrint=false"
                    val payload = buildPlayerPayload(targetProfile, videoId, hl, gl)
                    val raw = fastHttpClient.postJson(url, payload, buildHeaders(targetProfile, base), logger)
                    parsePlayerResponse(raw, videoId, targetProfile)
                }.getOrNull()?.let { preferredStream ->
                    logger?.yt("InnerTube preferred client ok via ${preferredStream.client} (${preferredStream.bitrateKbps} kbps)")
                    return preferredStream
                }
            }
        }

        val failures = ConcurrentLinkedQueue<String>()
        return try {
            raceFirstSuccess(eligible) { profile ->
                try {
                    val base = (overrideBaseUrl ?: profile.host).trimEnd('/')
                    val url = "$base/youtubei/v1/player?prettyPrint=false"
                    val payload = buildPlayerPayload(profile, videoId, hl, gl)
                    val raw = fastHttpClient.postJson(url, payload, buildHeaders(profile, base), logger)
                    parsePlayerResponse(raw, videoId, profile)
                        ?: throw IOException("No direct playable stream from ${profile.clientName}")
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Throwable) {
                    failures.add("${profile.clientName}: ${e.message ?: e::class.java.simpleName}")
                    logger?.warn("InnerTube player failed (${profile.clientName}) for $videoId", e)
                    throw e
                }
            }.also { stream ->
                logger?.yt("InnerTube stream race ok via ${stream.client} (${stream.bitrateKbps} kbps)")
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            val summary = failures.joinToString("; ").ifBlank { err.message ?: err::class.java.simpleName }
            logger?.warn("InnerTube player race yielded no direct stream for $videoId: $summary", err)
            throw IOException("InnerTube failed ($summary)", err)
        }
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
        val playability = root["playabilityStatus"]?.asObjOrNull()
        val status = playability?.str("status")
        if (!status.equals("OK", ignoreCase = true)) {
            val reason = playability?.str("reason").orEmpty()
            logger?.warn("InnerTube playability=${status ?: "unknown"} reason=$reason (${profile.clientName}) for $videoId")
            return null
        }

        val streamingData = root["streamingData"]?.asObjOrNull() ?: return null
        val adaptive = streamingData["adaptiveFormats"]?.asArrayOrNull().orEmpty()
        val directAudio = adaptive.mapNotNull { it.asObjOrNull() }
            .filter { fmt ->
                val mime = fmt.str("mimeType").orEmpty()
                val directUrl = fmt.str("url")
                val hasDrm = fmt["drmFamilies"] != null
                val isOtf = fmt.str("type").equals("FORMAT_STREAM_TYPE_OTF", ignoreCase = true)
                mime.startsWith("audio/", ignoreCase = true) &&
                    !directUrl.isNullOrBlank() &&
                    !hasDrm &&
                    !isOtf
            }

        val quality = audioQuality
        // Respect AudioQuality preference (STANDARD caps ~144kbps to save data; HIGH prefers AAC/M4A; BEST prefers highest bitrate)
        val best = directAudio.maxWithOrNull(
            compareBy<JsonObject>(
                { fmt ->
                    val audioTrack = fmt["audioTrack"]?.asObjOrNull()
                    if (audioTrack == null || (audioTrack["audioIsDefault"] as? JsonPrimitive)?.booleanOrNull == true) 1 else 0
                },
                { fmt ->
                    val bitrate = fmt.intVal("bitrate") ?: fmt.intVal("averageBitrate") ?: 0
                    when (quality) {
                        AudioQuality.STANDARD -> if (bitrate in 48_000..160_000) 2 else if (bitrate > 0) 1 else 0
                        else -> 0
                    }
                },
                { fmt ->
                    val mime = fmt.str("mimeType").orEmpty().lowercase()
                    when (quality) {
                        AudioQuality.BEST -> when {
                            "audio/webm" in mime -> 2
                            "audio/mp4" in mime -> 2
                            else -> 0
                        }
                        else -> when {
                            "audio/mp4" in mime -> 2
                            "audio/webm" in mime -> 1
                            else -> 0
                        }
                    }
                },
                { fmt ->
                    val bitrate = fmt.intVal("bitrate") ?: fmt.intVal("averageBitrate") ?: 0
                    if (quality == AudioQuality.STANDARD) -kotlin.math.abs(bitrate - 128_000) else bitrate
                },
            ),
        ) ?: run {
            val formats = streamingData["formats"]?.asArrayOrNull().orEmpty()
            val progressive = formats.mapNotNull { it.asObjOrNull() }
                .filter { fmt ->
                    val mime = fmt.str("mimeType").orEmpty().lowercase()
                    val directUrl = fmt.str("url")
                    val hasDrm = fmt["drmFamilies"] != null
                    val isOtf = fmt.str("type").equals("FORMAT_STREAM_TYPE_OTF", ignoreCase = true)
                    val hasAudio = fmt.str("audioQuality") != null ||
                        mime.startsWith("audio/") ||
                        "mp4a" in mime
                    !directUrl.isNullOrBlank() && !hasDrm && !isOtf && hasAudio
                }
            if (progressive.isEmpty()) {
                logger?.warn(
                    "InnerTube (${profile.clientName}) returned no direct audio for $videoId " +
                        "(adaptive=${adaptive.size}, formats=${formats.size})",
                )
                return null
            }
            progressive.maxByOrNull { fmt -> fmt.intVal("bitrate") ?: fmt.intVal("averageBitrate") ?: 0 }
                ?: return null
        }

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

    internal fun buildPlayerPayload(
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
            profile.deviceMake?.let { put("deviceMake", it) }
            profile.deviceModel?.let { put("deviceModel", it) }
            profile.osName?.let { put("osName", it) }
            profile.osVersion?.let { put("osVersion", it) }
            profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
        }
        profile.thirdPartyEmbedUrl?.let { embedUrl ->
            putJsonObject("thirdParty") {
                put("embedUrl", embedUrl)
            }
        }
    }

    internal fun buildHeaders(profile: InnerTubeClientProfile, base: String): Map<String, String> = buildMap {
        put("User-Agent", profile.userAgent)
        put("X-YouTube-Client-Name", profile.clientNameHeaderId)
        put("X-YouTube-Client-Version", profile.clientVersion)
        if (profile.sendOriginHeaders) {
            put("Origin", base)
            put("Referer", "$base/")
        }
    }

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
                clientVersion = "1.65.10",
                clientNameHeaderId = "28",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
                host = "https://youtubei.googleapis.com",
                supportsSearch = false,
                supportsPlayer = true,
                androidSdkVersion = 32,
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                osName = "Android",
                osVersion = "12L",
                sendOriginHeaders = false,
            ),
            InnerTubeClientProfile(
                kind = YouTubeClientKind.INNER_TUBE_IOS,
                clientName = "IOS",
                clientVersion = "20.10.4",
                clientNameHeaderId = "5",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
                host = "https://youtubei.googleapis.com",
                supportsSearch = false,
                supportsPlayer = true,
                deviceMake = "Apple",
                deviceModel = "iPhone16,2",
                osName = "iPhone",
                osVersion = "18.3.2.22D82",
                sendOriginHeaders = false,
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
                sendOriginHeaders = true,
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
                deviceMake = "Google",
                deviceModel = "Pixel 8",
                osName = "Android",
                osVersion = "14",
                sendOriginHeaders = false,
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
                sendOriginHeaders = true,
            ),
        )
    }
}
