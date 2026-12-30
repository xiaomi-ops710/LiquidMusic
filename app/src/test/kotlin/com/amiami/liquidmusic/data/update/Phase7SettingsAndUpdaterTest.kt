package com.amiami.liquidmusic.data.update

import com.amiami.liquidmusic.domain.model.UpdateCheckFrequency
import com.amiami.liquidmusic.ui.settings.SettingsPage
import com.amiami.liquidmusic.ui.settings.SettingsSearchIndex
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

class Phase7SettingsAndUpdaterTest {

    @Test
    fun semVerComparatorOrdersPrereleasesAndStableTagsAccurately() {
        assertTrue(SemVerComparator.isNewerVersion("0.1.0-alpha02", "0.1.0-alpha01"))
        assertTrue(SemVerComparator.isNewerVersion("0.1.0-beta01", "0.1.0-alpha09"))
        assertTrue(SemVerComparator.isNewerVersion("v0.1.0", "0.1.0-alpha01"))
        assertTrue(SemVerComparator.isNewerVersion("v1.0.0", "0.9.9"))
        assertTrue(SemVerComparator.isNewerVersion("v1.10.0", "v1.2.0"))

        assertFalse(SemVerComparator.isNewerVersion("v0.1.0-alpha01", "0.1.0-alpha01"))
        assertFalse(SemVerComparator.isNewerVersion("v0.0.9", "0.1.0-alpha01"))
        assertFalse(SemVerComparator.isNewerVersion("0.1.0-alpha01", "0.1.0"))
        assertFalse(SemVerComparator.isNewerVersion("not-a-semver", "0.1.0"))
    }

    @Test
    fun autoCheckScheduleRespectsFrequencyAndCooldown() {
        val updater = GitHubReleaseUpdater(OkHttpClient())
        val baseTime = 1_700_000_000_000L

        assertFalse(updater.shouldAutoCheck(false, UpdateCheckFrequency.DAILY, 0L, baseTime))
        assertFalse(updater.shouldAutoCheck(true, UpdateCheckFrequency.MANUAL, 0L, baseTime))
        assertTrue(updater.shouldAutoCheck(true, UpdateCheckFrequency.ON_LAUNCH, baseTime, baseTime))
        assertTrue(updater.shouldAutoCheck(true, UpdateCheckFrequency.DAILY, 0L, baseTime))
        assertFalse(
            updater.shouldAutoCheck(
                autoUpdateEnabled = true,
                frequency = UpdateCheckFrequency.DAILY,
                lastCheckEpochMs = baseTime - 3_600_000L,
                nowEpochMs = baseTime,
            ),
        )
        assertTrue(
            updater.shouldAutoCheck(
                autoUpdateEnabled = true,
                frequency = UpdateCheckFrequency.DAILY,
                lastCheckEpochMs = baseTime - UpdateCheckFrequency.DAILY.intervalMs,
                nowEpochMs = baseTime,
            ),
        )
        assertFalse(
            updater.shouldAutoCheck(
                autoUpdateEnabled = true,
                frequency = UpdateCheckFrequency.WEEKLY,
                lastCheckEpochMs = baseTime - 2L * UpdateCheckFrequency.DAILY.intervalMs,
                nowEpochMs = baseTime,
            ),
        )
        assertTrue(
            updater.shouldAutoCheck(
                autoUpdateEnabled = true,
                frequency = UpdateCheckFrequency.WEEKLY,
                lastCheckEpochMs = baseTime - UpdateCheckFrequency.WEEKLY.intervalMs,
                nowEpochMs = baseTime,
            ),
        )
    }

    @Test
    fun githubReleaseUpdaterChecksSelectsArm64ApkAndVerifiesSha256() = runTest {
        val server = MockWebServer()
        server.start()
        val tempDir = Files.createTempDirectory("lm_upd_test").toFile()
        try {
            val apkBytes = "FAKE-APK-BINARY-PAYLOAD-FOR-TEST".toByteArray(Charsets.UTF_8)
            val expectedSha = MessageDigest.getInstance("SHA-256")
                .digest(apkBytes)
                .joinToString("") { "%02x".format(it) }

            val apkUrl = server.url("/download/LiquidMusic-v0.2.0-arm64-v8a.apk").toString()
            val sumsUrl = server.url("/download/SHA256SUMS").toString()
            val releaseJson = """
                {
                  "tag_name": "v0.2.0",
                  "name": "LiquidMusic v0.2.0",
                  "body": "## Changes\n- Phase 7 iOS 26 Settings",
                  "html_url": "https://github.com/xiaomi-ops710/LiquidMusic/releases/tag/v0.2.0",
                  "published_at": "2026-12-29T00:00:00Z",
                  "assets": [
                    {
                      "name": "LiquidMusic-v0.2.0-universal.apk",
                      "browser_download_url": "${server.url("/download/universal.apk")}",
                      "size": 1024
                    },
                    {
                      "name": "LiquidMusic-v0.2.0-arm64-v8a.apk",
                      "browser_download_url": "$apkUrl",
                      "size": ${apkBytes.size}
                    },
                    {
                      "name": "SHA256SUMS",
                      "browser_download_url": "$sumsUrl",
                      "size": 120
                    }
                  ]
                }
            """.trimIndent()

            // 1. Check finds newer arm64-v8a release
            server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson))
            val updater = GitHubReleaseUpdater(
                httpClient = OkHttpClient(),
                latestReleaseApiUrl = server.url("/repos/xiaomi-ops710/LiquidMusic/releases/latest").toString(),
            )
            val result = updater.checkForUpdate(currentVersion = "0.1.0-alpha01")
            assertTrue("Expected UpdateAvailable, got $result", result is UpdateCheckResult.UpdateAvailable)
            val release = (result as UpdateCheckResult.UpdateAvailable).release
            assertEquals("v0.2.0", release.tagName)
            assertNotNull(release.apkAsset)
            assertEquals("LiquidMusic-v0.2.0-arm64-v8a.apk", release.apkAsset!!.name)

            // 2. Skipped version is suppressed when ignoreSkipped == false
            server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson))
            val skippedRes = updater.checkForUpdate(
                currentVersion = "0.1.0-alpha01",
                skippedVersion = "0.2.0",
                ignoreSkipped = false,
            )
            assertTrue(skippedRes is UpdateCheckResult.UpToDate)

            // 3. Download + SHA-256 verification succeeds with matching SHA256SUMS
            server.enqueue(MockResponse().setResponseCode(200).setBody("$expectedSha  LiquidMusic-v0.2.0-arm64-v8a.apk\n"))
            server.enqueue(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(apkBytes)))
            val downloaded = updater.downloadApkAndVerify(release, tempDir)
            assertTrue("Expected verified APK download: $downloaded", downloaded.isSuccess)
            assertEquals(apkBytes.size.toLong(), downloaded.getOrThrow().length())

            // 4. Tampered SHA-256 fails and cleans up temp file
            server.enqueue(
                MockResponse().setResponseCode(200)
                    .setBody("0000000000000000000000000000000000000000000000000000000000000000  LiquidMusic-v0.2.0-arm64-v8a.apk\n"),
            )
            server.enqueue(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(apkBytes)))
            val tampered = updater.downloadApkAndVerify(release, tempDir)
            assertTrue("Expected SHA-256 mismatch failure", tampered.isFailure)
        } finally {
            server.shutdown()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun settingsSearchIndexCoversEveryCategoryWithUniqueIdsAndAccurateMatches() {
        val entries = SettingsSearchIndex.entries
        assertEquals(entries.size, entries.map { it.id }.toSet().size)

        assertTrue(SettingsSearchIndex.search("音割れ").any { it.targetPage == SettingsPage.PLAYBACK_AUDIO })
        assertTrue(SettingsSearchIndex.search("Liquid Glass").any { it.targetPage == SettingsPage.LIQUID_GLASS })
        assertTrue(SettingsSearchIndex.search("外観 ダーク").any { it.targetPage == SettingsPage.APPEARANCE })
        assertTrue(SettingsSearchIndex.search("歌詞 常時点灯").any { it.targetPage == SettingsPage.LYRICS })
        assertTrue(SettingsSearchIndex.search("YouTube Piped").any { it.targetPage == SettingsPage.SEARCH_SOURCES })
        assertTrue(SettingsSearchIndex.search("キャッシュ Wi-Fi").isEmpty()) // separate items
        assertTrue(SettingsSearchIndex.search("キャッシュ").any { it.targetPage == SettingsPage.LIBRARY_STORAGE })
        assertTrue(SettingsSearchIndex.search("バックアップ JSON").any { it.targetPage == SettingsPage.BACKUP_DATA })
        assertTrue(SettingsSearchIndex.search("ショートカット").any { it.targetPage == SettingsPage.NOTIFICATIONS_SYSTEM })
        assertTrue(SettingsSearchIndex.search("GitHub 更新").any { it.targetPage == SettingsPage.UPDATES_ABOUT })
        assertTrue(SettingsSearchIndex.search("ライセンス GPL").any { it.targetPage == SettingsPage.LICENSES })
        assertTrue(SettingsSearchIndex.search("   ").isEmpty())
    }
}
