package com.grabox.downloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseCheckerTest {

    @Test
    fun `detects newer stable github release with apk asset`() {
        val json = """
            {
              "tag_name": "v2.1.5",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5",
              "assets": [
                { "name": "GrabOx-v2.1.5-arm64.apk" }
              ]
            }
        """.trimIndent()

        val parsed = AppReleaseChecker.parseLatestApkReleaseJson(json, currentVersion = "2.1.4")
        assertNotNull(parsed)
        assertEquals("2.1.5", parsed!!.latestVersion)
        assertEquals("v2.1.5", parsed.tagName)
        assertEquals("https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5", parsed.releaseUrl)
        assertTrue(parsed.hasApkAsset)
    }

    @Test
    fun `ignores equal older draft prerelease or release without apk`() {
        val equalJson = """
            {
              "tag_name": "v2.1.4",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.4",
              "assets": [ { "name": "GrabOx-v2.1.4-arm64.apk" } ]
            }
        """.trimIndent()
        assertNull(AppReleaseChecker.parseLatestApkReleaseJson(equalJson, "2.1.4"))

        val prereleaseJson = """
            {
              "tag_name": "v2.1.5",
              "draft": false,
              "prerelease": true,
              "html_url": "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5",
              "assets": [ { "name": "GrabOx-v2.1.5-arm64.apk" } ]
            }
        """.trimIndent()
        assertNull(AppReleaseChecker.parseLatestApkReleaseJson(prereleaseJson, "2.1.4"))

        val noApkJson = """
            {
              "tag_name": "v2.1.5",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5",
              "assets": [ { "name": "source-notes.txt" } ]
            }
        """.trimIndent()
        assertNull(AppReleaseChecker.parseLatestApkReleaseJson(noApkJson, "2.1.4"))
    }

    @Test
    fun `compares semantic versions and rejects non-stable tags`() {
        assertTrue(AppReleaseChecker.isVersionNewer("v2.1.5", "2.1.4"))
        assertTrue(AppReleaseChecker.isVersionNewer("2.2", "2.1.9"))
        assertFalse(AppReleaseChecker.isVersionNewer("v2.1.3", "2.1.4"))
        assertFalse(AppReleaseChecker.isVersionNewer("v2.1.5-beta1", "2.1.4"))
        assertFalse(AppReleaseChecker.isVersionNewer("v2.1.5-rc1", "2.1.4"))
    }

    @Test
    fun `sanitizes release url strictly to allowed github repo releases path`() {
        assertEquals(
            "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5",
            AppReleaseChecker.sanitizeReleasePageUrl("https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.5")
        )
        assertEquals(
            AppReleaseChecker.RELEASES_PAGE_URL,
            AppReleaseChecker.sanitizeReleasePageUrl("https://evil.example.com/phishing")
        )
        assertEquals(
            AppReleaseChecker.RELEASES_PAGE_URL,
            AppReleaseChecker.sanitizeReleasePageUrl("javascript:alert(1)")
        )
    }

    @Test
    fun `parses maven stable release skipping alpha and beta artifacts`() {
        val xml = """
            <metadata>
              <versioning>
                <release>0.19.0-beta1</release>
                <versions>
                  <version>0.18.0</version>
                  <version>0.18.1</version>
                  <version>0.19.0-alpha2</version>
                  <version>0.19.0-beta1</version>
                </versions>
              </versioning>
            </metadata>
        """.trimIndent()
        assertEquals("0.18.1", AppReleaseChecker.parseMavenStableReleaseVersion(xml))
    }

    @Test
    fun `consolidates active package components and formats component update banners`() {
        val updatedMedia3 = EngineComponentVersion("media3", "Media3 Player", "1.8.1", isOtaUpdatable = false)
        val status = EngineStatusInfo(
            ytDlpVersion = "2026.12.06",
            ffmpegVersion = "0.18.1",
            pythonVersion = "3.11",
            quickJsVersion = "2024",
            media3Version = "1.8.1",
            updatedComponents = listOf(updatedMedia3)
        )

        val components = status.allActiveComponents()
        assertEquals(5, components.size)
        assertEquals(listOf("yt-dlp", "FFmpeg", "Media3 Player", "Python", "QuickJS"), components.map { it.displayName })
        assertTrue(components.first { it.id == "yt-dlp" }.isOtaUpdatable)
        assertFalse(components.first { it.id == "media3" }.isOtaUpdatable)

        val idNotice = IndonesianStrings.formatBannerNotice(
            EngineBannerNotice.ComponentsUpdated(
                components = listOf(updatedMedia3),
                apkUpdateTag = "v2.1.6"
            )
        )
        assertTrue(idNotice.contains("Komponen pendukung"))
        assertTrue(idNotice.contains("Media3 Player v1.8.1"))
        assertTrue(idNotice.contains("v2.1.6"))

        val engNotice = EnglishStrings.formatBannerNotice(
            EngineBannerNotice.ComponentsUpdated(
                components = listOf(
                    EngineComponentVersion("yt-dlp", "yt-dlp", "2026.12.10", isOtaUpdatable = true),
                    updatedMedia3
                )
            )
        )
        assertTrue(engNotice.contains("Supporting components"))
        assertTrue(engNotice.contains("yt-dlp v2026.12.10"))
        assertTrue(engNotice.contains("Media3 Player v1.8.1"))

        val upToDateId = IndonesianStrings.formatBannerNotice(
            EngineBannerNotice.PackageUpToDate(packageSummary = status.compactSummaryLabel())
        )
        assertTrue(upToDateId.contains("5 komponen"))

        val upToDateEng = EnglishStrings.formatBannerNotice(
            EngineBannerNotice.PackageUpToDate(packageSummary = status.compactSummaryLabel())
        )
        assertTrue(upToDateEng.contains("5 components"))
        assertFalse(upToDateEng.contains("5 komponen"))
        assertEquals("Komponen Pendukung", IndonesianStrings.packageComponentsTitle)
        assertEquals("Supporting Components", EnglishStrings.packageComponentsTitle)
        assertEquals(listOf("yt-dlp"), components.filter { it.isOtaUpdatable }.map { it.id })
        assertEquals("5 komponen aktif", String.format(IndonesianStrings.packageComponentsSubtitle, components.size))
        assertEquals("5 active components", String.format(EnglishStrings.packageComponentsSubtitle, components.size))
        assertEquals("Mundur 5 detik", IndonesianStrings.skipBackwardDesc)
        assertEquals("Maju 5 detik", IndonesianStrings.skipForwardDesc)
        assertEquals("Putar orientasi layar", IndonesianStrings.rotateScreenDesc)
        assertEquals("Back 5 seconds", EnglishStrings.skipBackwardDesc)
        assertEquals("Forward 5 seconds", EnglishStrings.skipForwardDesc)
        assertEquals("Rotate screen orientation", EnglishStrings.rotateScreenDesc)
    }

    @Test
    fun `formats localized fade, quality, and legacy job details across ID and ENG`() {
        assertEquals("3 dtk", IndonesianStrings.formatFadeSeconds(3))
        assertEquals("3s", EnglishStrings.formatFadeSeconds(3))
        assertEquals("Best · Trim 00:01.0-00:05.0 • Vol 150%", EnglishStrings.formatQualityLabel("Terbaik · Trim 00:01.0-00:05.0 • Vol 150%"))
        assertEquals("Standard", EnglishStrings.formatQualityLabel("Standar"))
        assertEquals(
            "Saved to Music/GrabOx/song.mp3",
            EnglishStrings.formatJobStatusDetail(
                DownloadJob(
                    id = "1",
                    canonicalUrl = "https://www.youtube.com/watch?v=abc",
                    platform = PlatformSource.YOUTUBE,
                    title = "Song",
                    creator = "Artist",
                    thumbnailUrl = null,
                    outputFormat = OutputFormat.MP3,
                    qualityLabel = "320 kbps",
                    audioBitrate = AudioBitrate.KBPS_320,
                    videoQuality = null,
                    status = JobStatus.COMPLETED,
                    progressPercent = 100f,
                    statusDetail = "Tersimpan di Music/GrabOx/song.mp3"
                )
            )
        )
    }

    @Test
    fun `parses latest release notes even on current version and formats markdown blocks`() {
        val json = """
            {
              "tag_name": "v2.1.13",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-12-28T09:00:00Z",
              "html_url": "https://github.com/michaeljaya/GrabOx/releases/tag/v2.1.13",
              "body": "### What's New\r\n- Fix **FFmpeg** edit speed\r\n- Added `Instagram` photo downloads\r\n\r\nSee [details](https://github.com/michaeljaya/GrabOx).",
              "assets": [ { "name": "GrabOx-v2.1.13-arm64.apk" } ]
            }
        """.trimIndent()
        val sameVersion = AppReleaseChecker.parseLatestReleaseJson(json, currentVersion = "2.1.13")
        assertNotNull(sameVersion)
        assertFalse(sameVersion!!.isNewerThanCurrent)
        assertTrue(sameVersion.releaseNotes.contains("What's New"))
        assertEquals("28 Des 2026", AppReleaseChecker.formatReleaseDate(sameVersion.publishedAt, AppLanguage.ID))
        assertEquals("Dec 28, 2026", AppReleaseChecker.formatReleaseDate(sameVersion.publishedAt, AppLanguage.ENG))

        val blocks = AppReleaseChecker.parseReleaseNotes(sameVersion.releaseNotes)
        assertEquals(
            listOf(
                ReleaseNoteBlock.Heading("What's New"),
                ReleaseNoteBlock.Bullet("Fix FFmpeg edit speed"),
                ReleaseNoteBlock.Bullet("Added Instagram photo downloads"),
                ReleaseNoteBlock.Paragraph("See details.")
            ),
            blocks
        )
        assertTrue(AppReleaseChecker.parseReleaseNotes("   ").isEmpty())
    }
}
