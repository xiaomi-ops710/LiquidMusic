package com.amiami.liquidmusic.data.remote

import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HttpStatusException(
    val statusCode: Int,
    val url: String,
    val responseBody: String? = null,
) : IOException("HTTP $statusCode for $url")

object NetworkFactory {
    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Mobile Safari/537.36"

    fun createOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
}

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

/**
 * Executes an OkHttp [Call] suspensively while forwarding coroutine cancellation to [Call.cancel].
 */
suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isCancelled) {
                    cont.resumeWithException(e)
                }
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isCancelled) {
                    response.close()
                } else {
                    cont.resume(response)
                }
            }
        },
    )
}

suspend fun OkHttpClient.getText(
    url: String,
    headers: Map<String, String> = emptyMap(),
    logger: DiagnosticsLogger? = null,
): String = withContext(Dispatchers.IO) {
    val builder = Request.Builder()
        .url(url)
        .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
        .header("Accept", "application/json, text/plain, */*")
    headers.forEach { (k, v) -> builder.header(k, v) }

    newCall(builder.build()).awaitResponse().use { response ->
        val body = response.body.string()
        if (!response.isSuccessful) {
            logger?.error("NET", url.substringBefore('?'), "HTTP ${response.code}")
            throw HttpStatusException(response.code, url, body.take(300))
        }
        logger?.net("OK", url.substringBefore('?'))
        body
    }
}

suspend fun OkHttpClient.postJson(
    url: String,
    jsonBody: String,
    headers: Map<String, String> = emptyMap(),
    logger: DiagnosticsLogger? = null,
): String = withContext(Dispatchers.IO) {
    val builder = Request.Builder()
        .url(url)
        .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
        .header("Accept", "application/json")
        .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
    headers.forEach { (k, v) -> builder.header(k, v) }

    newCall(builder.build()).awaitResponse().use { response ->
        val body = response.body.string()
        if (!response.isSuccessful) {
            logger?.error("NET", url.substringBefore('?'), "HTTP ${response.code}")
            throw HttpStatusException(response.code, url, body.take(300))
        }
        logger?.net("OK", url.substringBefore('?'))
        body
    }
}

/**
 * Races multiple suspending tasks in parallel and returns the first successful result,
 * immediately cancelling all remaining in-flight tasks (Kotlin equivalent of JS `Promise.any`).
 */
suspend fun <T, R> raceFirstSuccess(
    inputs: List<T>,
    block: suspend (T) -> R,
): R {
    if (inputs.isEmpty()) throw IOException("No endpoints available to race")
    return coroutineScope {
        val resultChannel = Channel<Result<R>>(inputs.size)
        val jobs = inputs.map { input ->
            launch {
                val res = try {
                    Result.success(block(input))
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Result.failure(t)
                }
                resultChannel.trySend(res)
            }
        }
        var lastError: Throwable? = null
        try {
            repeat(inputs.size) {
                val res = resultChannel.receive()
                if (res.isSuccess) {
                    jobs.forEach { it.cancel() }
                    return@coroutineScope res.getOrThrow()
                } else {
                    lastError = res.exceptionOrNull()
                }
            }
        } finally {
            jobs.forEach { it.cancel() }
            resultChannel.close()
        }
        throw IOException("All ${inputs.size} endpoints failed", lastError)
    }
}

object TextParsingUtils {
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9a-fA-F]+);")
    private val ISO_DURATION_REGEX = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?")
    private val NATURAL_CHUNK_REGEX = Regex("(\\d+|\\D+)")

    fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    fun stripHtmlTags(raw: String?): String =
        raw.orEmpty().replace(HTML_TAG_REGEX, "").trim()

    fun decodeHtmlEntities(raw: String?): String {
        if (raw.isNullOrEmpty()) return ""
        val named = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
        return NUMERIC_ENTITY_REGEX.replace(named) { match ->
            val token = match.groupValues[1]
            val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                token.substring(1).toIntOrNull(16)
            } else {
                token.toIntOrNull(10)
            }
            if (codePoint != null && Character.isValidCodePoint(codePoint)) {
                String(Character.toChars(codePoint))
            } else {
                match.value
            }
        }
    }

    /** Parses ISO-8601 duration strings such as `PT3M42S` or `PT1H2M5S` into seconds. */
    fun parseIso8601DurationSeconds(iso: String?): Double {
        if (iso.isNullOrBlank()) return 0.0
        val match = ISO_DURATION_REGEX.find(iso) ?: return 0.0
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        return (h * 3600L + m * 60L + s).toDouble()
    }

    /** Parses `HH:MM:SS`, `MM:SS`, or plain numeric seconds into seconds (matches `parseLen`). */
    fun parseDurationSeconds(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val trimmed = raw.trim()
        if (':' in trimmed) {
            val parts = trimmed.split(':')
            var acc = 0.0
            for (part in parts) {
                val n = part.trim().toDoubleOrNull() ?: return 0.0
                acc = acc * 60.0 + n
            }
            return acc
        }
        return trimmed.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    }

    /** Natural numeric string comparator matching JS `localeCompare(..., { numeric: true })`. */
    val naturalOrderComparator: Comparator<String> = Comparator { a, b ->
        val chunksA = NATURAL_CHUNK_REGEX.findAll(a).map { it.value }.toList()
        val chunksB = NATURAL_CHUNK_REGEX.findAll(b).map { it.value }.toList()
        val minLen = minOf(chunksA.size, chunksB.size)
        for (i in 0 until minLen) {
            val ca = chunksA[i]
            val cb = chunksB[i]
            val cmp = if (ca[0].isDigit() && cb[0].isDigit()) {
                val na = ca.toBigInteger()
                val nb = cb.toBigInteger()
                val numCmp = na.compareTo(nb)
                if (numCmp != 0) numCmp else ca.length.compareTo(cb.length)
            } else {
                ca.compareTo(cb, ignoreCase = true)
            }
            if (cmp != 0) return@Comparator cmp
        }
        chunksA.size.compareTo(chunksB.size)
    }
}
