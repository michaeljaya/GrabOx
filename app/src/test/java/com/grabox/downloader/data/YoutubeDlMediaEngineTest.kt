package com.grabox.downloader.data

import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YoutubeDlMediaEngineTest {

    private fun quality(height: Int, label: String = "${height}p"): VideoQualityOption =
        VideoQualityOption(
            height = height,
            label = label,
            formatSelector = "bestvideo[height=$height]+bestaudio",
            estimatedBytes = height * 1_000_000L,
            hasNativeH264 = height <= 1080
        )

    private fun previewWithQualities(vararg heights: Int): MediaPreview =
        MediaPreview(
            canonicalUrl = "https://www.youtube.com/watch?v=aqz-KE-bpKQ",
            platform = PlatformSource.YOUTUBE,
            title = "Test Video",
            creator = "Creator",
            thumbnailUrl = null,
            durationSeconds = 60,
            videoQualities = heights.map { quality(it) }
        )

    @Test
    fun `retries default youtube clients when fast client returns only 360p or less`() {
        assertTrue(
            YoutubeDlMediaEngine.shouldRetryYoutubeWithDefaultClients(
                PlatformSource.YOUTUBE,
                listOf(quality(360))
            )
        )
        assertTrue(
            YoutubeDlMediaEngine.shouldRetryYoutubeWithDefaultClients(
                PlatformSource.YOUTUBE,
                emptyList()
            )
        )
        assertFalse(
            YoutubeDlMediaEngine.shouldRetryYoutubeWithDefaultClients(
                PlatformSource.YOUTUBE,
                listOf(quality(1080), quality(720), quality(360))
            )
        )
        assertFalse(
            YoutubeDlMediaEngine.shouldRetryYoutubeWithDefaultClients(
                PlatformSource.INSTAGRAM,
                listOf(quality(360))
            )
        )
        assertFalse(
            YoutubeDlMediaEngine.shouldRetryYoutubeWithDefaultClients(
                PlatformSource.TIKTOK,
                listOf(quality(360))
            )
        )
    }

    @Test
    fun `picks preview with higher max resolution or richer quality list`() {
        val fast360 = previewWithQualities(360) to "fast_json"
        val fallback1080 = previewWithQualities(1080, 720, 480, 360) to "fallback_json"
        assertEquals("fallback_json", YoutubeDlMediaEngine.pickRicherPreviewResult(fast360, fallback1080).second)

        val fast1080 = previewWithQualities(1080, 720, 360) to "fast_hd"
        val fallback720 = previewWithQualities(720, 360) to "fallback_hd"
        assertEquals("fast_hd", YoutubeDlMediaEngine.pickRicherPreviewResult(fast1080, fallback720).second)

        val tieFew = previewWithQualities(360) to "few"
        val tieMore = previewWithQualities(360, 240, 144) to "more"
        assertEquals("more", YoutubeDlMediaEngine.pickRicherPreviewResult(tieFew, tieMore).second)
    }

    @Test
    fun `configured youtube client chains omit android_vr and include visionos plus legacy fallback`() {
        assertFalse(YoutubeDlMediaEngine.FAST_YOUTUBE_CLIENTS.contains("android_vr"))
        assertTrue(YoutubeDlMediaEngine.FAST_YOUTUBE_CLIENTS.contains("visionos"))
        assertTrue(YoutubeDlMediaEngine.FAST_YOUTUBE_CLIENTS.contains("android_sdkless"))
        assertFalse(YoutubeDlMediaEngine.ALT_YOUTUBE_CLIENTS.contains("android_vr"))
        assertTrue(YoutubeDlMediaEngine.ALT_YOUTUBE_CLIENTS.contains("visionos"))
        assertTrue(YoutubeDlMediaEngine.ALT_YOUTUBE_CLIENTS.contains("tv_samsung"))
    }
}
