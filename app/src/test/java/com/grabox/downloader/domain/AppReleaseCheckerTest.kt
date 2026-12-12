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
}
