package com.amiami.liquidmusic.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.amiami.liquidmusic.data.diagnostics.DiagnosticsLogger
import com.amiami.liquidmusic.data.remote.NetworkFactory
import com.amiami.liquidmusic.data.remote.awaitResponse
import com.amiami.liquidmusic.domain.model.UpdateCheckFrequency
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

data class ReleaseAssetInfo(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val digestSha256: String? = null,
)

data class GitHubReleaseInfo(
    val tagName: String,
    val title: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkAsset: ReleaseAssetInfo?,
    val sha256SumsAsset: ReleaseAssetInfo?,
)

sealed interface UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val latestTag: String,
    ) : UpdateCheckResult

    data class UpdateAvailable(
        val currentVersion: String,
        val release: GitHubReleaseInfo,
    ) : UpdateCheckResult

    data class Error(
        val message: String,
    ) : UpdateCheckResult
}

data class UpdateDownloadProgress(
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val fraction: Float,
)

/**
 * Pure SemVer 2.0 comparator handling tags like `v1.2.3`, `0.1.0-alpha01`, `1.0.0-beta.2`, etc.
 */
object SemVerComparator {
    private val VERSION_REGEX = Regex(
        "^[vV]?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:-([0-9A-Za-z.-]+))?(?:\\+.*)?$",
    )

    internal data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val preRelease: List<String>,
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)

            if (preRelease.isEmpty() && other.preRelease.isEmpty()) return 0
            if (preRelease.isEmpty()) return 1 // Release > pre-release
            if (other.preRelease.isEmpty()) return -1

            val maxLen = maxOf(preRelease.size, other.preRelease.size)
            for (i in 0 until maxLen) {
                val a = preRelease.getOrNull(i) ?: return -1
                val b = other.preRelease.getOrNull(i) ?: return 1
                val cmp = comparePreReleaseToken(a, b)
                if (cmp != 0) return cmp
            }
            return 0
        }

        private fun comparePreReleaseToken(a: String, b: String): Int {
            val aNum = a.toLongOrNull()
            val bNum = b.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                bNum != null -> 1
                else -> compareAlphanumericParts(a, b)
            }
        }

        private fun compareAlphanumericParts(a: String, b: String): Int {
            val aParts = splitAlphaNum(a)
            val bParts = splitAlphaNum(b)
            val max = maxOf(aParts.size, bParts.size)
            for (i in 0 until max) {
                val pa = aParts.getOrNull(i) ?: return -1
                val pb = bParts.getOrNull(i) ?: return 1
                val na = pa.toLongOrNull()
                val nb = pb.toLongOrNull()
                val c = if (na != null && nb != null) na.compareTo(nb) else pa.compareTo(pb)
                if (c != 0) return c
            }
            return 0
        }

        private fun splitAlphaNum(token: String): List<String> =
            Regex("(\\d+|\\D+)").findAll(token).map { it.value }.toList()
    }

    internal fun parse(raw: String): ParsedVersion? {
        val match = VERSION_REGEX.matchEntire(raw.trim()) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        val pre = match.groupValues[4]
            .takeIf { it.isNotBlank() }
            ?.split('.')
            ?.filter { it.isNotBlank() }
            .orEmpty()
        return ParsedVersion(major, minor, patch, pre)
    }

    fun normalizeTag(raw: String): String = raw.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(candidateTag: String, currentVersion: String): Boolean {
        val candidate = parse(candidateTag) ?: return false
        val current = parse(currentVersion) ?: return false
        return candidate > current
    }
}

/**
 * GitHub Releases auto-updater targeting `xiaomi-ops710/LiquidMusic`.
 * Checks latest tag, compares SemVer, selects arm64-v8a APK asset, downloads with progress,
 * optionally verifies SHA-256 digest, and launches Android package installer via FileProvider.
 */
class GitHubReleaseUpdater(
    private val httpClient: OkHttpClient,
    private val logger: DiagnosticsLogger? = null,
    private val latestReleaseApiUrl: String = DEFAULT_LATEST_RELEASE_URL,
    private val json: Json = NetworkFactory.json,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun shouldAutoCheck(
        autoUpdateEnabled: Boolean,
        frequency: UpdateCheckFrequency,
        lastCheckEpochMs: Long,
        nowEpochMs: Long = clock(),
    ): Boolean {
        if (!autoUpdateEnabled || frequency == UpdateCheckFrequency.MANUAL) return false
        if (frequency == UpdateCheckFrequency.ON_LAUNCH) return true
        if (lastCheckEpochMs <= 0L) return true
        return (nowEpochMs - lastCheckEpochMs) >= frequency.intervalMs
    }

    suspend fun checkForUpdate(
        currentVersion: String,
        skippedVersion: String = "",
        ignoreSkipped: Boolean = false,
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(latestReleaseApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
                .build()

            val bodyText = httpClient.newCall(request).awaitResponse().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(
                        currentVersion = currentVersion,
                        latestTag = currentVersion,
                    )
                }
                if (!response.isSuccessful) {
                    throw IOException("GitHub API HTTP ${response.code}")
                }
                response.body.string()
            }

            val dto = json.decodeFromString<GitHubReleaseDto>(bodyText)
            val assets = dto.assets.mapNotNull { asset ->
                val name = asset.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val url = asset.browserDownloadUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val sha = asset.digest
                    ?.trim()
                    ?.takeIf { it.startsWith("sha256:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.lowercase()
                ReleaseAssetInfo(
                    name = name,
                    downloadUrl = url,
                    sizeBytes = asset.size ?: -1L,
                    digestSha256 = sha,
                )
            }

            val release = GitHubReleaseInfo(
                tagName = dto.tagName.trim(),
                title = dto.name?.takeIf { it.isNotBlank() } ?: dto.tagName.trim(),
                body = dto.body.orEmpty().trim(),
                htmlUrl = dto.htmlUrl?.takeIf { it.isNotBlank() } ?: DEFAULT_RELEASES_WEB_URL,
                publishedAt = dto.publishedAt.orEmpty(),
                apkAsset = selectArm64ApkAsset(assets),
                sha256SumsAsset = assets.firstOrNull {
                    it.name.equals("SHA256SUMS", ignoreCase = true) ||
                        it.name.equals("SHA256SUMS.txt", ignoreCase = true)
                },
            )

            val isNewer = SemVerComparator.isNewerVersion(release.tagName, currentVersion)
            val isSkipped = !ignoreSkipped &&
                skippedVersion.isNotBlank() &&
                SemVerComparator.normalizeTag(skippedVersion).equals(
                    SemVerComparator.normalizeTag(release.tagName),
                    ignoreCase = true,
                )

            logger?.info("GitHub release check: current=$currentVersion, latest=${release.tagName}, newer=$isNewer, skipped=$isSkipped")
            if (isNewer && !isSkipped) {
                UpdateCheckResult.UpdateAvailable(currentVersion = currentVersion, release = release)
            } else {
                UpdateCheckResult.UpToDate(currentVersion = currentVersion, latestTag = release.tagName)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            logger?.warn("GitHub release check failed", t)
            UpdateCheckResult.Error(t.message ?: "更新の確認に失敗しました")
        }
    }

    suspend fun downloadApkAndVerify(
        release: GitHubReleaseInfo,
        updatesDir: File,
        onProgress: (UpdateDownloadProgress) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        val asset = release.apkAsset
            ?: return@withContext Result.failure(IOException("arm64-v8a APK アセットが見つかりません"))

        if (!updatesDir.exists()) updatesDir.mkdirs()
        val safeName = asset.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val tempFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        try {
            val expectedSha256 = asset.digestSha256 ?: release.sha256SumsAsset?.let { sumsAsset ->
                fetchExpectedSha256(sumsAsset.downloadUrl, asset.name)
            }

            val request = Request.Builder()
                .url(asset.downloadUrl)
                .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
                .build()

            val digest = MessageDigest.getInstance("SHA-256")
            httpClient.newCall(request).awaitResponse().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("APK ダウンロードに失敗しました (HTTP ${response.code})")
                }
                val body = response.body
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: asset.sizeBytes
                var downloaded = 0L
                tempFile.outputStream().use { out ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            val fraction = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            onProgress(UpdateDownloadProgress(downloaded, totalBytes, fraction))
                        }
                    }
                }
                if (downloaded <= 0L) {
                    throw IOException("ダウンロードされた APK が空です")
                }
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                tempFile.delete()
                throw IOException("APK の SHA-256 検証に失敗しました")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            logger?.info("Downloaded update APK ${finalFile.name} (sha256=${actualSha256.take(12)}...)")
            Result.success(finalFile)
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (t: Throwable) {
            tempFile.delete()
            logger?.warn("Update APK download failed", t)
            Result.failure(t)
        }
    }

    internal fun parseSha256Sums(rawText: String, targetFileName: String): String? {
        for (line in rawText.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size != 2) continue
            val hash = parts[0].trim()
            val file = parts[1].trim().removePrefix("*").substringAfterLast('/')
            if (hash.length == 64 && file.equals(targetFileName, ignoreCase = true)) {
                return hash.lowercase()
            }
        }
        return null
    }

    private suspend fun fetchExpectedSha256(sumsUrl: String, assetName: String): String? = runCatching {
        val req = Request.Builder()
            .url(sumsUrl)
            .header("User-Agent", NetworkFactory.DEFAULT_USER_AGENT)
            .build()
        httpClient.newCall(req).awaitResponse().use { resp ->
            if (!resp.isSuccessful) return@use null
            parseSha256Sums(resp.body.string(), assetName)
        }
    }.getOrNull()

    internal fun selectArm64ApkAsset(assets: List<ReleaseAssetInfo>): ReleaseAssetInfo? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        return apks.firstOrNull {
            val lower = it.name.lowercase()
            "arm64-v8a" in lower || "arm64" in lower || "aarch64" in lower
        } ?: apks.first()
    }

    @Serializable
    private data class GitHubReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val name: String? = null,
        val body: String? = null,
        @SerialName("html_url") val htmlUrl: String? = null,
        @SerialName("published_at") val publishedAt: String? = null,
        val assets: List<GitHubAssetDto> = emptyList(),
    )

    @Serializable
    private data class GitHubAssetDto(
        val name: String? = null,
        @SerialName("browser_download_url") val browserDownloadUrl: String? = null,
        val size: Long? = null,
        val digest: String? = null,
    )

    companion object {
        const val REPO_SLUG = "xiaomi-ops710/LiquidMusic"
        const val DEFAULT_LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO_SLUG/releases/latest"
        const val DEFAULT_RELEASES_WEB_URL = "https://github.com/$REPO_SLUG/releases"

        fun canRequestPackageInstalls(context: Context): Boolean =
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

        fun createUnknownSourcesSettingsIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun createInstallApkIntent(context: Context, apkFile: File): Intent {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }
}
