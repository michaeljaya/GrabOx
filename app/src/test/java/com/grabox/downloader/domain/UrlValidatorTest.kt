package com.grabox.downloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlValidatorTest {

    @Test
    fun `accepts standard youtube watch url and strips tracking params`() {
        val result = UrlValidator.validateAndNormalize(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&si=abcdef123&list=PL123"
        )
        assertTrue(result is UrlValidationResult.Valid)
        val valid = result as UrlValidationResult.Valid
        assertEquals(PlatformSource.YOUTUBE, valid.platform)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", valid.canonicalUrl)
    }

    @Test
    fun `accepts youtu be short link and youtube shorts`() {
        val shortRes = UrlValidator.validateAndNormalize("https://youtu.be/aqz-KE-bpKQ?si=xyz")
        assertEquals(
            UrlValidationResult.Valid("https://www.youtube.com/watch?v=aqz-KE-bpKQ", PlatformSource.YOUTUBE),
            shortRes
        )

        val shortsRes = UrlValidator.validateAndNormalize("https://youtube.com/shorts/abc123XYZ_0?feature=share")
        assertEquals(
            UrlValidationResult.Valid("https://www.youtube.com/watch?v=abc123XYZ_0", PlatformSource.YOUTUBE),
            shortsRes
        )
    }

    @Test
    fun `accepts youtube music url`() {
        val result = UrlValidator.validateAndNormalize("https://music.youtube.com/watch?v=9bZkp7q19f0&si=track")
        assertEquals(
            UrlValidationResult.Valid("https://music.youtube.com/watch?v=9bZkp7q19f0", PlatformSource.YOUTUBE),
            result
        )
    }

    @Test
    fun `accepts instagram reel and post urls and normalizes`() {
        val reelRes = UrlValidator.validateAndNormalize("https://www.instagram.com/reels/C8xYzAbCdEf/?igsh=MW123")
        assertEquals(
            UrlValidationResult.Valid("https://www.instagram.com/reel/C8xYzAbCdEf/", PlatformSource.INSTAGRAM),
            reelRes
        )

        val postRes = UrlValidator.validateAndNormalize("https://instagram.com/p/C9aBcDeFgHi/?utm_source=ig_web")
        assertEquals(
            UrlValidationResult.Valid("https://www.instagram.com/p/C9aBcDeFgHi/", PlatformSource.INSTAGRAM),
            postRes
        )
    }

    @Test
    fun `accepts tiktok standard and short share urls`() {
        val fullRes = UrlValidator.validateAndNormalize(
            "https://www.tiktok.com/@creator.name/video/7312345678901234567?is_from_webapp=1&_t=abc"
        )
        assertEquals(
            UrlValidationResult.Valid(
                "https://www.tiktok.com/@creator.name/video/7312345678901234567",
                PlatformSource.TIKTOK
            ),
            fullRes
        )

        val shortRes = UrlValidator.validateAndNormalize("https://vt.tiktok.com/ZSjAbCdEf/?_r=1")
        assertEquals(
            UrlValidationResult.Valid("https://vt.tiktok.com/ZSjAbCdEf", PlatformSource.TIKTOK),
            shortRes
        )

        val profileRes = UrlValidator.validateAndNormalize("https://www.tiktok.com/@creator.name")
        assertTrue(profileRes is UrlValidationResult.Invalid)
    }

    @Test
    fun `rejects instagram stories with specific error`() {
        val result = UrlValidator.validateAndNormalize("https://www.instagram.com/stories/creator/33445566/")
        assertTrue(result is UrlValidationResult.Invalid)
        assertEquals(GrabOxErrorCode.ERR_IG_STORIES_UNSUPPORTED, (result as UrlValidationResult.Invalid).code)
    }

    @Test
    fun `rejects non https, localhost, ip addresses, and spoofed hosts`() {
        val badUrls = listOf(
            "",
            "http://127.0.0.1/watch?v=dQw4w9WgXcQ",
            "http://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://192.168.1.10/watch?v=dQw4w9WgXcQ",
            "https://localhost:8080/watch?v=dQw4w9WgXcQ",
            "https://user:pass@www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://evil.com/youtube.com/watch?v=dQw4w9WgXcQ",
            "file:///data/local/tmp/test.mp4",
            "javascript:alert(1)",
            "https://www.youtube.com/@SomeCreator",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ && rm -rf /"
        )

        for (bad in badUrls) {
            val res = UrlValidator.validateAndNormalize(bad)
            assertTrue("Expected invalid for $bad", res is UrlValidationResult.Invalid)
        }
    }
}
