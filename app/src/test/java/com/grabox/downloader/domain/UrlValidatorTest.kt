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
    fun `rejects instagram stories and tiktok photo slideshows with specific errors`() {
        val result = UrlValidator.validateAndNormalize("https://www.instagram.com/stories/creator/33445566/")
        assertTrue(result is UrlValidationResult.Invalid)
        assertEquals(GrabOxErrorCode.ERR_IG_STORIES_UNSUPPORTED, (result as UrlValidationResult.Invalid).code)

        val ttPhoto = UrlValidator.validateAndNormalize("https://www.tiktok.com/@burberry/photo/7475761007382629634")
        assertTrue(ttPhoto is UrlValidationResult.Invalid)
        assertEquals(GrabOxErrorCode.ERR_TIKTOK_PHOTO_UNSUPPORTED, (ttPhoto as UrlValidationResult.Invalid).code)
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
            "https://x.com/NASA",
            "https://www.twitch.tv/riotgames",
            "https://www.bilibili.com/video/BV13x41117TL",
            "https://b23.tv/abc123",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ && rm -rf /"
        )

        for (bad in badUrls) {
            val res = UrlValidator.validateAndNormalize(bad)
            assertTrue("Expected invalid for $bad", res is UrlValidationResult.Invalid)
        }
    }

    @Test
    fun `accepts x, facebook, pinterest, dailymotion, and twitch canonical and share urls`() {
        assertEquals(
            UrlValidationResult.Valid("https://x.com/NASA/status/1821249160582848981", PlatformSource.X),
            UrlValidator.validateAndNormalize("https://twitter.com/NASA/status/1821249160582848981?s=20&t=xyz")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.facebook.com/reel/274175099429670", PlatformSource.FACEBOOK),
            UrlValidator.validateAndNormalize("https://m.facebook.com/reel/274175099429670/?mibextid=abc")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.facebook.com/watch/?v=10153231379946729", PlatformSource.FACEBOOK),
            UrlValidator.validateAndNormalize("https://fb.com/videos/10153231379946729/?mibextid=r")
        )
        assertEquals(
            UrlValidationResult.Valid(
                "https://www.facebook.com/groups/graboxdemo/permalink/9988776655",
                PlatformSource.FACEBOOK
            ),
            UrlValidator.validateAndNormalize("https://web.facebook.com/groups/graboxdemo/permalink/9988776655/?mibextid=abc")
        )
        assertEquals(
            UrlValidationResult.Valid("https://fb.watch/abc123XYZ/", PlatformSource.FACEBOOK),
            UrlValidator.validateAndNormalize("https://fb.watch/abc123XYZ/?mibextid=123")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.facebook.com/photo/?fbid=10150123456789012", PlatformSource.FACEBOOK),
            UrlValidator.validateAndNormalize("https://www.facebook.com/photo/?fbid=10150123456789012&set=a.123")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.facebook.com/photo/?fbid=10150123456789012", PlatformSource.FACEBOOK),
            UrlValidator.validateAndNormalize("https://m.facebook.com/photo.php?fbid=10150123456789012")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.pinterest.com/pin/664281013778109217/", PlatformSource.PINTEREST),
            UrlValidator.validateAndNormalize("https://id.pinterest.com/pin/cool-origami--664281013778109217/?utm_source=test")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.dailymotion.com/video/x5kesuj", PlatformSource.DAILYMOTION),
            UrlValidator.validateAndNormalize("https://dai.ly/x5kesuj")
        )
        assertEquals(
            UrlValidationResult.Valid("https://clips.twitch.tv/FaintLightGullWholeWheat", PlatformSource.TWITCH),
            UrlValidator.validateAndNormalize("https://clips.twitch.tv/FaintLightGullWholeWheat?tt_medium=clips_api")
        )
        assertEquals(
            UrlValidationResult.Valid("https://www.twitch.tv/videos/6528877", PlatformSource.TWITCH),
            UrlValidator.validateAndNormalize("https://www.twitch.tv/riotgames/v/6528877?t=5m10s")
        )
    }

    @Test
    fun `returns localized english validation errors when ENG language is selected`() {
        val stories = UrlValidator.validateAndNormalize(
            "https://www.instagram.com/stories/creator/33445566/",
            AppLanguage.ENG
        ) as UrlValidationResult.Invalid
        assertTrue(stories.message.contains("Instagram Stories", ignoreCase = true))
        assertTrue(stories.message.contains("not supported", ignoreCase = true))

        val invalid = UrlValidator.validateAndNormalize("https://example.com/video", AppLanguage.ENG)
            as UrlValidationResult.Invalid
        assertTrue(invalid.message.contains("Unrecognized link", ignoreCase = true))
    }
}
