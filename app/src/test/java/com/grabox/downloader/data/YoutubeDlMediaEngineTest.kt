package com.grabox.downloader.data

import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.VideoQualityOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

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

    private fun buildSyntheticJpeg(
        sofMarker: Int,
        width: Int,
        height: Int,
        chromaFactors: IntArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(0xD8)
        out.write(0xFF)
        out.write(sofMarker)
        val segLen = 2 + 1 + 2 + 2 + 1 + 3 * chromaFactors.size
        out.write((segLen shr 8) and 0xFF)
        out.write(segLen and 0xFF)
        out.write(8)
        out.write((height shr 8) and 0xFF)
        out.write(height and 0xFF)
        out.write((width shr 8) and 0xFF)
        out.write(width and 0xFF)
        out.write(chromaFactors.size)
        chromaFactors.forEachIndexed { idx, sf ->
            out.write(idx + 1)
            out.write(sf)
            out.write(0)
        }
        out.write(0xFF)
        out.write(0xDA)
        out.write(0xFF)
        out.write(0xD9)
        return out.toByteArray()
    }

    private fun buildSyntheticId3WithApic(
        verMajor: Int = 3,
        mime: String = "image/jpeg",
        picType: Int = 3,
        imgBytes: ByteArray?
    ): ByteArray {
        val frames = ByteArrayOutputStream()
        if (imgBytes != null) {
            val payload = ByteArrayOutputStream()
            payload.write(0)
            payload.write(mime.toByteArray(Charsets.US_ASCII))
            payload.write(0)
            payload.write(picType)
            payload.write("Album cover".toByteArray(Charsets.US_ASCII))
            payload.write(0)
            payload.write(imgBytes)
            val payloadBytes = payload.toByteArray()
            frames.write("APIC".toByteArray(Charsets.US_ASCII))
            val sz = payloadBytes.size
            if (verMajor == 4) {
                frames.write((sz shr 21) and 0x7F)
                frames.write((sz shr 14) and 0x7F)
                frames.write((sz shr 7) and 0x7F)
                frames.write(sz and 0x7F)
            } else {
                frames.write((sz shr 24) and 0xFF)
                frames.write((sz shr 16) and 0xFF)
                frames.write((sz shr 8) and 0xFF)
                frames.write(sz and 0xFF)
            }
            frames.write(0)
            frames.write(0)
            frames.write(payloadBytes)
        } else {
            frames.write("TIT2".toByteArray(Charsets.US_ASCII))
            val text = byteArrayOf(0, 'A'.code.toByte(), 0)
            frames.write(0); frames.write(0); frames.write(0); frames.write(text.size)
            frames.write(0); frames.write(0)
            frames.write(text)
        }
        val frameBytes = frames.toByteArray()
        val tagSize = frameBytes.size
        val out = ByteArrayOutputStream()
        out.write("ID3".toByteArray(Charsets.US_ASCII))
        out.write(verMajor)
        out.write(0)
        out.write(0)
        out.write((tagSize shr 21) and 0x7F)
        out.write((tagSize shr 14) and 0x7F)
        out.write((tagSize shr 7) and 0x7F)
        out.write(tagSize and 0x7F)
        out.write(frameBytes)
        return out.toByteArray()
    }

    @Test
    fun `detects missing, valid baseline 420, and non-compliant mp3 cover art`() {
        val noApic = buildSyntheticId3WithApic(imgBytes = null)
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.MISSING,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(noApic)
        )

        val validJpeg = buildSyntheticJpeg(0xC0, 720, 405, intArrayOf(0x22, 0x11, 0x11))
        val validMp3 = buildSyntheticId3WithApic(verMajor = 3, mime = "image/jpeg", picType = 3, imgBytes = validJpeg)
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.VALID_BASELINE_JPEG,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(validMp3)
        )

        val progressiveJpeg = buildSyntheticJpeg(0xC2, 720, 405, intArrayOf(0x22, 0x11, 0x11))
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.NEEDS_NORMALIZATION,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(buildSyntheticId3WithApic(imgBytes = progressiveJpeg))
        )

        val yuv444Jpeg = buildSyntheticJpeg(0xC0, 480, 360, intArrayOf(0x11, 0x11, 0x11))
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.NEEDS_NORMALIZATION,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(buildSyntheticId3WithApic(imgBytes = yuv444Jpeg))
        )

        val oversizedJpeg = buildSyntheticJpeg(0xC0, 1280, 720, intArrayOf(0x22, 0x11, 0x11))
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.NEEDS_NORMALIZATION,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(buildSyntheticId3WithApic(imgBytes = oversizedJpeg))
        )

        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.NEEDS_NORMALIZATION,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(buildSyntheticId3WithApic(mime = "image/png", imgBytes = pngHeader))
        )

        assertEquals(
            YoutubeDlMediaEngine.Mp3CoverStatus.NEEDS_NORMALIZATION,
            YoutubeDlMediaEngine.inspectMp3CoverBytes(buildSyntheticId3WithApic(verMajor = 4, imgBytes = validJpeg))
        )
    }

    @Test
    fun `sniffs image extensions by magic bytes and rejects non-image payloads`() {
        assertEquals(
            ".jpg",
            YoutubeDlMediaEngine.sniffImageExtensionFromBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        )
        assertEquals(
            ".png",
            YoutubeDlMediaEngine.sniffImageExtensionFromBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        )
        assertEquals(
            ".webp",
            YoutubeDlMediaEngine.sniffImageExtensionFromBytes("RIFF1234WEBP".toByteArray(Charsets.US_ASCII))
        )
        assertEquals(
            null,
            YoutubeDlMediaEngine.sniffImageExtensionFromBytes("<html>403</html>".toByteArray(Charsets.US_ASCII))
        )
    }

    @Test
    fun `matches estimated MP4 bytes strictly to chosen codec and avoids progressive zeroing`() {
        val formats = listOf(
            // Progressive 360p (avc1 + mp4a) must not clobber DASH 360p video-only audio addition
            YoutubeDlMediaEngine.RawFormatInfo("18", "mp4", "avc1.42001E", "mp4a.40.2", 360, 25, exactBytes = null, approxBytes = 11_832_459L),
            YoutubeDlMediaEngine.RawFormatInfo("134", "mp4", "avc1.4D401E", "none", 360, 25, exactBytes = 8_390_921L, approxBytes = null),
            // Smaller VP9 at 360p and larger VP9 at 1080p compared against H.264
            YoutubeDlMediaEngine.RawFormatInfo("243", "webm", "vp9", "none", 360, 25, exactBytes = 6_014_765L, approxBytes = null),
            YoutubeDlMediaEngine.RawFormatInfo("137", "mp4", "avc1.640028", "none", 1080, 25, exactBytes = 26_000_000L, approxBytes = null),
            YoutubeDlMediaEngine.RawFormatInfo("248", "webm", "vp9", "none", 1080, 60, exactBytes = 55_000_000L, approxBytes = null),
            // Separate audio streams: m4a vs larger opus
            YoutubeDlMediaEngine.RawFormatInfo("140", "m4a", "none", "mp4a.40.2", 0, 0, exactBytes = 3_449_447L, approxBytes = null),
            YoutubeDlMediaEngine.RawFormatInfo("251", "webm", "none", "opus", 0, 0, exactBytes = 4_900_000L, approxBytes = null)
        )

        val qualities = YoutubeDlMediaEngine.buildVideoQualitiesFromFormats(formats, PlatformSource.YOUTUBE)
        val q1080 = qualities.first { it.height == 1080 }
        val q360 = qualities.first { it.height == 360 }

        // 1080p selects H.264 + M4A, NOT the larger 55 MB VP9 or 4.9 MB Opus
        assertEquals(26_000_000L + 3_449_447L, q1080.estimatedBytes)
        // 360p with DASH H.264 still includes M4A audio bytes even though progressive format 18 is present
        assertEquals(8_390_921L + 3_449_447L, q360.estimatedBytes)
    }

    @Test
    fun `mp3 metadata mux command omits -frames v 1 while cover normalization isolates it`() {
        val dummyBin = "/bin/ffmpeg"
        val dummyAudio = java.io.File("/tmp/in.mp3")
        val dummyCover = java.io.File("/tmp/cover.jpg")
        val dummyOut = java.io.File("/tmp/out.mp3")

        val muxCmd = YoutubeDlMediaEngine.buildMp3MetadataCommand(
            ffmpegBin = dummyBin,
            inputAudio = dummyAudio,
            externalCover = dummyCover,
            includeAttachedCover = true,
            title = "Title",
            artist = "Artist",
            album = "Title",
            outputFile = dummyOut
        )
        assertTrue(muxCmd.contains("-c:a"))
        assertTrue(muxCmd.contains("copy"))
        assertFalse(muxCmd.contains("-frames:v"))
        assertFalse(muxCmd.contains("-vf"))

        val normCmd = YoutubeDlMediaEngine.buildCoverNormalizationCommand(
            ffmpegBin = dummyBin,
            sourceFile = dummyAudio,
            stripAudioStream = true,
            outputCoverFile = dummyCover
        )
        assertTrue(normCmd.contains("-an"))
        assertTrue(normCmd.contains("-frames:v"))
        assertTrue(normCmd.contains("mjpeg"))
        assertTrue(normCmd.contains("yuvj420p"))
        assertTrue(normCmd.contains("-update"))
    }

    @Test
    fun `aborts retry stages cleanly when job is cancelled or interrupted`() {
        val activeCtx = kotlinx.coroutines.Job()
        assertFalse(
            YoutubeDlMediaEngine.shouldAbortStageAfterError(
                error = java.io.IOException("403 Forbidden"),
                isJobMarkedCancelled = false,
                coroutineContext = activeCtx
            )
        )
        assertTrue(
            YoutubeDlMediaEngine.shouldAbortStageAfterError(
                error = RuntimeException("Process destroyed"),
                isJobMarkedCancelled = true,
                coroutineContext = activeCtx
            )
        )
        assertTrue(
            YoutubeDlMediaEngine.shouldAbortStageAfterError(
                error = InterruptedException("interrupted"),
                isJobMarkedCancelled = false,
                coroutineContext = activeCtx
            )
        )
        activeCtx.cancel()
        assertTrue(
            YoutubeDlMediaEngine.shouldAbortStageAfterError(
                error = RuntimeException("any"),
                isJobMarkedCancelled = false,
                coroutineContext = activeCtx
            )
        )
    }
}
