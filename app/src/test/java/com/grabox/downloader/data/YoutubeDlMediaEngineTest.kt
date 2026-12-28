package com.grabox.downloader.data

import com.grabox.downloader.domain.AppLanguage
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.PreviewStreamCandidate
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.ui.GrabOxPreviewController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class YoutubeDlMediaEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    @Test
    fun `builds audio filter chain with fade in, fade out, boost, and soft limiter`() {
        assertNull(
            YoutubeDlMediaEngine.buildAudioFilterChain(
                fadeInSeconds = 0,
                fadeOutSeconds = 0,
                volumePercent = 100,
                clipDurationMs = 30_000L
            )
        )

        val chain = YoutubeDlMediaEngine.buildAudioFilterChain(
            fadeInSeconds = 2,
            fadeOutSeconds = 3,
            volumePercent = 175,
            clipDurationMs = 20_000L,
            resetPts = true
        )
        assertNotNull(chain)
        assertTrue(chain!!.startsWith("asetpts=PTS-STARTPTS,"))
        assertTrue(chain.contains("afade=t=in:st=0:d=2.000"))
        assertTrue(chain.contains("afade=t=out:st=17.000:d=3.000"))
        assertTrue(chain.contains("aformat=sample_fmts=fltp"))
        assertTrue(chain.contains("acompressor=threshold=-18dB:ratio=1.80"))
        assertTrue(chain.contains("volume=2.18"))
        assertTrue(chain.contains("alimiter=limit=0.87:attack=10:release=260:asc=1:asc_level=0.8:level=0"))

        val attenuate = YoutubeDlMediaEngine.buildAudioFilterChain(
            fadeInSeconds = 0,
            fadeOutSeconds = 0,
            volumePercent = 60,
            clipDurationMs = 15_000L
        )
        assertEquals("volume=0.60", attenuate)

        val muted = YoutubeDlMediaEngine.buildAudioFilterChain(
            fadeInSeconds = 0,
            fadeOutSeconds = 0,
            volumePercent = 0,
            clipDurationMs = 15_000L
        )
        assertEquals("volume=0", muted)
    }

    @Test
    fun `builds single-pass mp3 and two-stage mp4 edit commands with expected flags`() {
        val rawIn = File("in.webm")
        val mp3Out = File("out.mp3")
        val edit = MediaEditConfig(
            targetFormat = OutputFormat.MP3,
            trimStartMs = 5_000L,
            trimEndMs = 25_000L,
            fadeInSeconds = 2,
            fadeOutSeconds = 3,
            volumePercent = 150,
            isApplied = true
        )
        val mp3Cmd = YoutubeDlMediaEngine.buildAudioEditCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = rawIn,
            outputFile = mp3Out,
            edit = edit,
            actualDurationMs = 60_000L,
            audioKbps = 320
        )
        assertTrue(mp3Cmd.contains("-nostdin"))
        assertTrue(mp3Cmd.contains("-map"))
        assertTrue(mp3Cmd.contains("0:a:0"))
        assertTrue(mp3Cmd.contains("-ss"))
        assertTrue(mp3Cmd.contains("5.000"))
        assertTrue(mp3Cmd.contains("-t"))
        assertTrue(mp3Cmd.contains("20.000"))
        assertTrue(mp3Cmd.contains("libmp3lame"))
        assertTrue(mp3Cmd.contains("320k"))
        assertTrue(mp3Cmd.contains("-compression_level"))
        assertTrue(mp3Cmd.contains("3"))
        assertFalse(mp3Cmd.contains("-q:a"))
        assertTrue(mp3Cmd.contains("44100"))
        assertTrue(mp3Cmd.any { it.contains("asetpts=PTS-STARTPTS") && it.contains("afade=t=in:st=0:d=2.000") })
        assertTrue(mp3Cmd.any { it.contains("afade=t=out:st=17.000:d=3.000") })
        assertTrue(mp3Cmd.any { it.contains("volume=1.68") && it.contains("alimiter=limit=0.87") && it.contains("aresample=44100") && !it.contains("soxr") })

        // Verify start=0 fade config resets PTS and preserves exact 256kbps CBR + fallback compat mode
        val fullFadeEdit = MediaEditConfig(
            targetFormat = OutputFormat.MP3,
            trimStartMs = 0L,
            trimEndMs = 268_100L,
            fadeInSeconds = 2,
            fadeOutSeconds = 5,
            volumePercent = 100,
            isApplied = true
        )
        val mp3StartFadeCmd = YoutubeDlMediaEngine.buildAudioEditCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = rawIn,
            outputFile = mp3Out,
            edit = fullFadeEdit,
            actualDurationMs = 268_100L,
            audioKbps = 256
        )
        assertTrue(mp3StartFadeCmd.contains("256k"))
        assertTrue(mp3StartFadeCmd.contains("-compression_level"))
        assertFalse(mp3StartFadeCmd.contains("-q:a"))
        assertTrue(mp3StartFadeCmd.any { it.contains("asetpts=PTS-STARTPTS") && it.contains("afade=t=out:st=263.100:d=5.000") })

        val compatCmd = YoutubeDlMediaEngine.buildAudioEditCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = rawIn,
            outputFile = mp3Out,
            edit = edit,
            actualDurationMs = 60_000L,
            audioKbps = 256,
            useCompatMode = true
        )
        assertTrue(compatCmd.contains("-err_detect"))
        assertTrue(compatCmd.contains("ignore_err"))
        assertTrue(compatCmd.contains("-ac"))
        assertTrue(compatCmd.contains("2"))
        assertTrue(compatCmd.any { it.contains("aresample=44100") && !it.contains("soxr") && !it.contains("acompressor") })

        val mp4In = File("in.mp4")
        val mp4Trim = File("trim.mp4")
        val trimCmd = YoutubeDlMediaEngine.buildVideoTrimCopyCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = mp4In,
            outputFile = mp4Trim,
            trimStartMs = 12_000L,
            clipDurationMs = 18_000L
        )
        assertTrue(trimCmd.contains("-c"))
        assertTrue(trimCmd.contains("copy"))
        assertTrue(trimCmd.contains("make_zero"))
        assertTrue(trimCmd.contains("+faststart"))

        val intermediateTrimCmd = YoutubeDlMediaEngine.buildVideoTrimCopyCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = mp4In,
            outputFile = mp4Trim,
            trimStartMs = 12_000L,
            clipDurationMs = 18_000L,
            writeFastStart = false
        )
        assertFalse(intermediateTrimCmd.contains("+faststart"))

        val fxCmd = YoutubeDlMediaEngine.buildVideoAudioEffectsCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputFile = mp4Trim,
            outputFile = File("fx.mp4"),
            fadeInSeconds = 1,
            fadeOutSeconds = 2,
            volumePercent = 200,
            clipDurationMs = 18_000L,
            title = "Track",
            artist = "Artist"
        )
        assertTrue(fxCmd.contains("title=Track"))
        assertTrue(fxCmd.contains("artist=Artist"))
        assertTrue(fxCmd.contains("-nostdin"))
        assertTrue(fxCmd.contains("-c:v"))
        assertTrue(fxCmd.contains("copy"))
        assertTrue(fxCmd.contains("aac"))
        assertTrue(fxCmd.contains("256k"))
        assertTrue(fxCmd.any { it.contains("asetpts=PTS-STARTPTS") && it.contains("volume=2.82") && it.contains("alimiter=limit=0.87") })
        assertEquals(0.0, com.grabox.downloader.domain.MediaEditConfig.boostDbForPercent(100), 0.0001)
        assertEquals(9.0, com.grabox.downloader.domain.MediaEditConfig.boostDbForPercent(200), 0.0001)
        assertEquals(2.818, com.grabox.downloader.domain.MediaEditConfig.linearGainForPercent(200), 0.01)
    }

    @Test
    fun `parses ffmpeg stderr duration string accurately`() {
        val sample = "  Duration: 00:03:27.45, start: 0.000000, bitrate: 129 kb/s"
        assertEquals(207_450L, YoutubeDlMediaEngine.parseFfmpegDurationMs(sample))
        assertEquals(0L, YoutubeDlMediaEngine.parseFfmpegDurationMs("No duration"))
    }

    @Test
    fun `builds mp4 cover art attachment command preserving video and audio streams`() {
        val mp4CoverCmd = YoutubeDlMediaEngine.buildMp4MetadataAndCoverCommand(
            ffmpegBin = "/lib/libffmpeg.so",
            inputVideo = File("in.mp4"),
            coverImage = File("custom.jpg"),
            title = "My Clip",
            artist = "Creator",
            outputFile = File("out.mp4")
        )
        assertTrue(mp4CoverCmd.contains("0:v:0"))
        assertTrue(mp4CoverCmd.contains("0:a:0?"))
        assertTrue(mp4CoverCmd.contains("1:0"))
        assertTrue(mp4CoverCmd.contains("attached_pic"))
        assertTrue(mp4CoverCmd.contains("+faststart"))
        assertTrue(mp4CoverCmd.contains("title=My Clip"))
    }

    @Test
    fun `preserves facebook unmeasured height progressive formats and filters storyboards`() {
        val rawFormats = listOf(
            YoutubeDlMediaEngine.RawFormatInfo(
                formatId = "sb0",
                ext = "mhtml",
                vcodec = "none",
                acodec = "none",
                height = 124,
                fps = 0
            ),
            YoutubeDlMediaEngine.RawFormatInfo(
                formatId = "hd",
                ext = "mp4",
                vcodec = "unknown",
                acodec = "unknown",
                height = 0,
                fps = 0
            ),
            YoutubeDlMediaEngine.RawFormatInfo(
                formatId = "sd",
                ext = "mp4",
                vcodec = "unknown",
                acodec = "unknown",
                height = 0,
                fps = 0
            )
        )
        val qualities = YoutubeDlMediaEngine.buildVideoQualitiesFromFormats(rawFormats, PlatformSource.FACEBOOK)
        assertEquals(2, qualities.size)
        assertEquals("HD", qualities[0].label)
        assertEquals("SD", qualities[1].label)
    }

    @Test
    fun `normalizes short sub-second edit ranges without coerceIn crash`() {
        val shortClip = MediaEditConfig(
            targetFormat = OutputFormat.MP4,
            trimStartMs = 450L,
            trimEndMs = 480L,
            fadeInSeconds = 4,
            fadeOutSeconds = 4,
            volumePercent = 250
        ).normalized(totalDurationMs = 500L)

        assertEquals(0L, shortClip.trimStartMs)
        assertEquals(500L, shortClip.trimEndMs)
        assertEquals(MediaEditConfig.MAX_VOLUME_PERCENT, shortClip.volumePercent)
    }

    @Test
    fun `formats compact localized eta across seconds minutes and hours`() {
        assertEquals("", YoutubeDlMediaEngine.formatCompactEta(0L, AppLanguage.ID))
        assertEquals("45d", YoutubeDlMediaEngine.formatCompactEta(45L, AppLanguage.ID))
        assertEquals("45s", YoutubeDlMediaEngine.formatCompactEta(45L, AppLanguage.ENG))
        assertEquals("2m 5d", YoutubeDlMediaEngine.formatCompactEta(125L, AppLanguage.ID))
        assertEquals("2m 5s", YoutubeDlMediaEngine.formatCompactEta(125L, AppLanguage.ENG))
        assertEquals("1j 5m", YoutubeDlMediaEngine.formatCompactEta(3900L, AppLanguage.ID))
        assertEquals("1h 5m", YoutubeDlMediaEngine.formatCompactEta(3900L, AppLanguage.ENG))
    }

    @Test
    fun `maps split mp4 download streams monotonically without resetting to zero`() {
        val vEnd = YoutubeDlMediaEngine.mapDownloadPassProgress(OutputFormat.MP4, passIndex = 0, rawPercent = 100f)
        val aStart = YoutubeDlMediaEngine.mapDownloadPassProgress(OutputFormat.MP4, passIndex = 1, rawPercent = 5f)
        val aEnd = YoutubeDlMediaEngine.mapDownloadPassProgress(OutputFormat.MP4, passIndex = 1, rawPercent = 100f)
        assertTrue("Expected pass 1 ($aStart) >= pass 0 end ($vEnd)", aStart >= vEnd)
        assertTrue("Expected pass 1 end ($aEnd) <= 92%", aEnd in 85f..92f)

        val mp3Half = YoutubeDlMediaEngine.mapDownloadPassProgress(OutputFormat.MP3, passIndex = 0, rawPercent = 50f)
        assertEquals(45f, mp3Half, 0.01f)

        val mp3EditFull = YoutubeDlMediaEngine.mapDownloadPassProgress(
            OutputFormat.MP3, passIndex = 0, rawPercent = 100f, downloadCeilingPercent = 70f
        )
        assertEquals(68f, mp3EditFull, 0.01f)

        val mp4EditVEnd = YoutubeDlMediaEngine.mapDownloadPassProgress(
            OutputFormat.MP4, passIndex = 0, rawPercent = 100f, downloadCeilingPercent = 70f
        )
        val mp4EditAEnd = YoutubeDlMediaEngine.mapDownloadPassProgress(
            OutputFormat.MP4, passIndex = 1, rawPercent = 100f, downloadCeilingPercent = 70f
        )
        assertTrue("Expected MP4 edit audio end ($mp4EditAEnd) >= video end ($mp4EditVEnd)", mp4EditAEnd >= mp4EditVEnd)
        assertEquals(69f, mp4EditAEnd, 0.01f)
    }

    @Test
    fun `parses ffmpeg stderr out_time progress timestamps`() {
        val line = "frame=  420 fps=60 q=-1.0 size=   10240kB time=00:01:23.45 bitrate=1001.2kbits/s speed=3.5x"
        assertEquals(83_450L, YoutubeDlMediaEngine.parseFfmpegTimeMs(line))
        assertNull(YoutubeDlMediaEngine.parseFfmpegTimeMs("size=123kB"))
    }

    @Test
    fun `parses ytdlp SHA2-256SUMS entry strictly and validates zipapp signature`() {
        val fakeHash = "a".repeat(64)
        val sums = """
            $fakeHash  yt-dlp
            ${"b".repeat(64)}  yt-dlp_linux
        """.trimIndent()
        assertEquals(fakeHash, YoutubeDlMediaEngine.parseYtdlpSha256Sums(sums))
        assertNull(YoutubeDlMediaEngine.parseYtdlpSha256Sums("short  yt-dlp"))

        val validZipApp = "#!/usr/bin/env python3\nPK\u0003\u0004rest_of_archive".toByteArray(Charsets.US_ASCII)
        assertTrue(YoutubeDlMediaEngine.looksLikeYtdlpZipApp(validZipApp))
        assertFalse(YoutubeDlMediaEngine.looksLikeYtdlpZipApp("not a script".toByteArray()))
    }

    @Test
    fun `prefers youtube original language audio over ai dubbed and ambiguous muxed streams in preview`() {
        val candidates = listOf(
            // AI-dubbed English track listed FIRST with higher default ordering
            YoutubeDlMediaEngine.RawPreviewCandidate(
                url = "https://rr1.googlevideo.com/dub_en_140_0",
                formatId = "140-0",
                ext = "m4a",
                vcodec = "none",
                acodec = "mp4a.40.2",
                height = 0,
                abr = 129.0,
                language = "en-us",
                formatNote = "english (us), medium",
                languagePreference = -1
            ),
            // Original Indonesian voice track
            YoutubeDlMediaEngine.RawPreviewCandidate(
                url = "https://rr1.googlevideo.com/orig_id_140_1",
                formatId = "140-1",
                ext = "m4a",
                vcodec = "none",
                acodec = "mp4a.40.2",
                height = 0,
                abr = 129.0,
                language = "id",
                formatNote = "indonesian original (default), medium",
                languagePreference = 10
            ),
            // Split H.264 720p video
            YoutubeDlMediaEngine.RawPreviewCandidate(
                url = "https://rr1.googlevideo.com/vid_720_136",
                formatId = "136",
                ext = "mp4",
                vcodec = "avc1.4D401F",
                acodec = "none",
                height = 720
            ),
            // Ambiguous muxed 360p (no original tag)
            YoutubeDlMediaEngine.RawPreviewCandidate(
                url = "https://rr1.googlevideo.com/mux_18",
                formatId = "18",
                ext = "mp4",
                vcodec = "avc1.42001E",
                acodec = "mp4a.40.2",
                height = 360,
                languagePreference = -1
            )
        )

        val streams = YoutubeDlMediaEngine.extractPreviewStreamsFromCandidates(
            candidates = candidates,
            platform = PlatformSource.YOUTUBE,
            declaredVideoLangBase = "id"
        )
        assertEquals("https://rr1.googlevideo.com/orig_id_140_1", streams.audioUrl)
        assertTrue(streams.audioCandidates.none { it.url.contains("dub_en") })

        assertEquals("https://rr1.googlevideo.com/vid_720_136", streams.videoUrl)
        assertEquals("https://rr1.googlevideo.com/orig_id_140_1", streams.companionAudioUrl)
        assertEquals("https://rr1.googlevideo.com/orig_id_140_1", streams.videoCandidates.first().companionAudioUrl)
        assertTrue(streams.videoCandidates.first().isOriginalAudioPreferred)

        // Ensure mergeBackupPreviewStreams also preserves original split stream over unverified muxed fallback
        val primaryPreview = previewWithQualities(720).copy(
            audioPreviewUrl = streams.audioUrl,
            videoPreviewUrl = streams.videoUrl,
            companionAudioUrl = streams.companionAudioUrl,
            audioPreviewCandidates = streams.audioCandidates,
            videoPreviewCandidates = streams.videoCandidates
        )
        val backupWithUnverifiedMuxed = primaryPreview.copy(
            videoPreviewCandidates = listOf(
                PreviewStreamCandidate(
                    url = "https://rr2.googlevideo.com/backup_mux_18",
                    isHls = false,
                    hasAudio = true,
                    isOriginalAudioPreferred = false
                )
            )
        )
        val merged = YoutubeDlMediaEngine.mergeBackupPreviewStreams(
            chosen = primaryPreview to "p",
            backup = backupWithUnverifiedMuxed to "b"
        ).first
        assertEquals("https://rr1.googlevideo.com/orig_id_140_1", merged.companionAudioUrl)

        // Single-language videos without dubbing keep fast progressive muxed stream first
        val singleLangStreams = YoutubeDlMediaEngine.extractPreviewStreamsFromCandidates(
            candidates = listOf(
                YoutubeDlMediaEngine.RawPreviewCandidate(
                    url = "https://rr1.googlevideo.com/mux_single_18",
                    formatId = "18",
                    ext = "mp4",
                    vcodec = "avc1.42001E",
                    acodec = "mp4a.40.2",
                    height = 360
                ),
                YoutubeDlMediaEngine.RawPreviewCandidate(
                    url = "https://rr1.googlevideo.com/single_140",
                    formatId = "140",
                    ext = "m4a",
                    vcodec = "none",
                    acodec = "mp4a.40.2",
                    height = 0,
                    abr = 129.0
                ),
                YoutubeDlMediaEngine.RawPreviewCandidate(
                    url = "https://rr1.googlevideo.com/single_136",
                    formatId = "136",
                    ext = "mp4",
                    vcodec = "avc1.4D401F",
                    acodec = "none",
                    height = 720
                )
            ),
            platform = PlatformSource.YOUTUBE,
            declaredVideoLangBase = "en"
        )
        assertEquals("https://rr1.googlevideo.com/mux_single_18", singleLangStreams.videoUrl)
        assertNull(singleLangStreams.companionAudioUrl)
    }

    @Test
    fun `skips slow default fallback when fast client already supplies split hd video and audio`() {
        val fastSplitReady = previewWithQualities(720, 480, 360).copy(
            audioPreviewUrl = "https://rr1.googlevideo.com/140",
            videoPreviewUrl = "https://rr1.googlevideo.com/136",
            companionAudioUrl = "https://rr1.googlevideo.com/140",
            videoPreviewCandidates = listOf(
                PreviewStreamCandidate(
                    url = "https://rr1.googlevideo.com/136",
                    companionAudioUrl = "https://rr1.googlevideo.com/140",
                    isHls = false,
                    hasAudio = true,
                    isOriginalAudioPreferred = true
                )
            )
        )
        assertFalse(
            YoutubeDlMediaEngine.needsDefaultPreviewFallback(PlatformSource.YOUTUBE, fastSplitReady)
        )

        val missingAudio = fastSplitReady.copy(
            videoPreviewCandidates = listOf(
                PreviewStreamCandidate(
                    url = "https://rr1.googlevideo.com/136",
                    companionAudioUrl = null,
                    isHls = false,
                    hasAudio = false
                )
            )
        )
        assertTrue(
            YoutubeDlMediaEngine.needsDefaultPreviewFallback(PlatformSource.YOUTUBE, missingAudio)
        )
        assertFalse(
            YoutubeDlMediaEngine.needsDefaultPreviewFallback(PlatformSource.INSTAGRAM, missingAudio)
        )
    }

    @Test
    fun `switching between edit mp3 and edit mp4 never auto plays previous playback state`() {
        assertFalse(
            GrabOxPreviewController.resolveAutoPlayOnBind(
                autoPlayOnSwitch = false,
                previousSessionKey = "https://youtu.be/abc|0|MP3",
                nextSessionKey = "https://youtu.be/abc|0|MP4",
                wasTryingToPlay = true,
                isErrorRecovery = false
            )
        )
        assertFalse(
            GrabOxPreviewController.resolveAutoPlayOnBind(
                autoPlayOnSwitch = false,
                previousSessionKey = "https://youtu.be/abc|0|MP4",
                nextSessionKey = "https://youtu.be/abc|0|MP3",
                wasTryingToPlay = true,
                isErrorRecovery = true
            )
        )
        assertTrue(
            GrabOxPreviewController.resolveAutoPlayOnBind(
                autoPlayOnSwitch = false,
                previousSessionKey = "https://youtu.be/abc|0|MP4",
                nextSessionKey = "https://youtu.be/abc|0|MP4",
                wasTryingToPlay = true,
                isErrorRecovery = true
            )
        )
    }

    @Test
    fun `validates ffmpeg shared library directory completeness strictly`() {
        val libDir = tempFolder.newFolder("ffmpeg_usr_lib")
        assertFalse(YoutubeDlMediaEngine.areFfmpegLibsIntact(libDir))

        val required = listOf(
            "libavcodec.so", "libavdevice.so", "libavfilter.so", "libavformat.so",
            "libavutil.so", "libswresample.so", "libswscale.so", "libpostproc.so",
            "libmp3lame.so", "libsoxr.so", "libx264.so"
        )
        required.forEach { File(libDir, it).writeBytes(byteArrayOf(1)) }
        // Fewer than 30 entries still fails partial extraction check
        assertFalse(YoutubeDlMediaEngine.areFfmpegLibsIntact(libDir))

        repeat(22) { idx -> File(libDir, "libextra_$idx.so").writeBytes(byteArrayOf(1)) }
        assertTrue(YoutubeDlMediaEngine.areFfmpegLibsIntact(libDir))

        // Removing a single required library triggers repair detection
        File(libDir, "libavfilter.so").delete()
        assertFalse(YoutubeDlMediaEngine.areFfmpegLibsIntact(libDir))
    }

    @Test
    fun `filters download work directory artifacts and summarizes ffmpeg error tail`() {
        val dir = tempFolder.newFolder("dl_work")
        val validWebm = File(dir, "media_k0Z6.webm").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val partFrag = File(dir, "media_k0Z6.webm.part-Frag3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val tempFile = File(dir, "media_k0Z6.temp").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val infoJson = File(dir, "media_k0Z6.info.json").apply { writeText("{}") }
        val thumbWebp = File(dir, "media_k0Z6.webp").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        assertTrue(YoutubeDlMediaEngine.isDownloadMediaArtifact(validWebm))
        assertFalse(YoutubeDlMediaEngine.isDownloadMediaArtifact(partFrag))
        assertFalse(YoutubeDlMediaEngine.isDownloadMediaArtifact(tempFile))
        assertFalse(YoutubeDlMediaEngine.isDownloadMediaArtifact(infoJson))
        assertFalse(YoutubeDlMediaEngine.isDownloadMediaArtifact(thumbWebp))

        val summary = YoutubeDlMediaEngine.summarizeFfmpegFailureTail(
            "frame=0 fps=0.0\n[libmp3lame @ 0x1] Error initializing output stream\nConversion failed!",
            exitCode = 1
        )
        assertTrue(summary.contains("exit 1:"))
        assertTrue(summary.contains("Conversion failed!"))
    }

    @Test
    fun `extracts yt-dlp version directly from python zipapp binary`() {
        val fakeBin = File(tempFolder.newFolder("ytdlp_bin"), "yt-dlp")
        val baos = ByteArrayOutputStream()
        baos.write("#!/usr/bin/env python3\n".toByteArray(Charsets.US_ASCII))
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("yt_dlp/version.py"))
            zos.write("__version__ = '2026.12.12'\nCHANNEL = 'stable'\n".toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        fakeBin.writeBytes(baos.toByteArray())
        assertEquals("2026.12.12", YoutubeDlMediaEngine.parseYtdlpZipAppVersion(fakeBin))
        assertNull(YoutubeDlMediaEngine.parseYtdlpZipAppVersion(File(fakeBin.parentFile, "missing")))
    }

    @Test
    fun `parses instagram photo post metadata and strictly allows only cdninstagram and fbcdn urls`() {
        assertEquals("DhMhXqtNNRW", YoutubeDlMediaEngine.extractInstagramPostShortcode("https://www.instagram.com/p/DhMhXqtNNRW/"))
        assertNull(YoutubeDlMediaEngine.extractInstagramPostShortcode("https://evil.example.com/p/DhMhXqtNNRW/"))

        assertTrue(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, "https://scontent.cdninstagram.com/v/t51.82787-15/pic.jpg"))
        assertTrue(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, "https://instagram.fsub32-1.fna.fbcdn.net/v/pic.png"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, "http://scontent.cdninstagram.com/v/pic.jpg"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, "https://evil.example.com/pic.jpg"))

        assertTrue(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.INSTAGRAM, "ERROR: [Instagram] No video formats found!"))
        assertTrue(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.INSTAGRAM, "there is no video in this post"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.INSTAGRAM, "ERROR: This account is private. Login required"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.YOUTUBE, "ERROR: No video formats found!"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.DAILYMOTION, "ERROR: No video formats found!"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.TWITCH, "ERROR: No video formats found!"))

        val sampleHtml = """
            <html><head>
            <meta content="Chonk The Fat Wizard Cat &#x1f9d9; on Instagram: &quot;blehhhh #cat&quot;" property="og:title" />
            <meta name="twitter:title" content="Chonk The Fat Wizard Cat &#x1f9d9; (@fatchonkywizardcat) • Instagram photo" />
            <meta content="https://scontent.cdninstagram.com/v/t51.82787-15/pic.jpg?stp=dst-jpg&amp;oe=1234" property="og:image" />
            <meta property="og:url" content="https://www.instagram.com/fatchonkywizardcat/p/DhMhXqtNNRW/" />
            </head></html>
        """.trimIndent()
        val parsed = YoutubeDlMediaEngine.parsePhotoMetaFromHtml(
            canonicalUrl = "https://www.instagram.com/p/DhMhXqtNNRW/",
            platform = PlatformSource.INSTAGRAM,
            html = sampleHtml
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.isImageOnly)
        assertEquals("@fatchonkywizardcat", parsed.creator)
        assertEquals("blehhhh #cat", parsed.title)
        assertEquals("https://scontent.cdninstagram.com/v/t51.82787-15/pic.jpg?stp=dst-jpg&oe=1234", parsed.imageDownloadUrl)

        val videoHtml = sampleHtml.replace("</head>", """<meta property="og:video" content="https://scontent.cdninstagram.com/v/vid.mp4" /></head>""")
        assertNull(YoutubeDlMediaEngine.parsePhotoMetaFromHtml("https://www.instagram.com/p/DhMhXqtNNRW/", PlatformSource.INSTAGRAM, videoHtml))
    }

    @Test
    fun `supports photo fallback across pinterest, x, facebook, and tiktok with strict cdn checks`() {
        // Pinterest oEmbed + resolution upgrade
        assertTrue(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.PINTEREST, "ERROR: Unsupported URL: https://www.pinterest.com/pin/123/"))
        assertTrue(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.PINTEREST, "https://i.pinimg.com/originals/a7/66/56/pic.jpg"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.PINTEREST, "https://evil.example.com/pic.jpg"))
        val pinOembed = """{"title":"Next stop: Pinterest!","author_name":"Kent Brewster","thumbnail_url":"https://i.pinimg.com/236x/a7/66/56/a76656e966b1958f568d63c3f1c05aec.jpg"}"""
        val pinParsed = YoutubeDlMediaEngine.parsePinterestOembedJson("https://www.pinterest.com/pin/99360735500167749/", pinOembed)
        assertNotNull(pinParsed)
        assertTrue(pinParsed!!.isImageOnly)
        assertEquals("Kent Brewster", pinParsed.creator)
        assertEquals("Next stop: Pinterest!", pinParsed.title)
        assertEquals(
            listOf(
                "https://i.pinimg.com/originals/a7/66/56/a76656e966b1958f568d63c3f1c05aec.jpg",
                "https://i.pinimg.com/736x/a7/66/56/a76656e966b1958f568d63c3f1c05aec.jpg",
                "https://i.pinimg.com/236x/a7/66/56/a76656e966b1958f568d63c3f1c05aec.jpg"
            ),
            YoutubeDlMediaEngine.buildPhotoImageCandidates(PlatformSource.PINTEREST, pinParsed.imageDownloadUrl!!)
        )

        // X accepts pbs.twimg.com/media/ and rejects profile avatars
        assertTrue(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.X, "ERROR: [twitter] 123: No video could be found in this tweet"))
        assertTrue(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.X, "https://pbs.twimg.com/media/GAbCdEf1234.jpg?name=medium"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.X, "https://pbs.twimg.com/profile_images/123/avatar_400x400.jpg"))
        val xHtml = """
            <html><head>
            <meta property="og:title" content="NASA (@NASA) on X" />
            <meta property="og:description" content="New nebula view" />
            <meta property="og:image" content="https://pbs.twimg.com/media/GAbCdEf1234.jpg?name=large" />
            </head></html>
        """.trimIndent()
        val xParsed = YoutubeDlMediaEngine.parsePhotoMetaFromHtml("https://x.com/NASA/status/123456789", PlatformSource.X, xHtml)
        assertNotNull(xParsed)
        assertEquals("@NASA", xParsed!!.creator)
        assertEquals("New nebula view", xParsed.title)
        assertEquals("https://pbs.twimg.com/media/GAbCdEf1234.jpg?name=orig", YoutubeDlMediaEngine.upgradePhotoImageUrl(PlatformSource.X, xParsed.imageDownloadUrl!!))
        val xAvatarOnly = xHtml.replace("/media/GAbCdEf1234.jpg?name=large", "/profile_images/123/avatar_400x400.jpg")
        assertNull(YoutubeDlMediaEngine.parsePhotoMetaFromHtml("https://x.com/NASA/status/123456789", PlatformSource.X, xAvatarOnly))

        // Facebook rejects static assets and accepts fbcdn photos
        assertTrue(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.FACEBOOK, "https://scontent.fsub32-1.fna.fbcdn.net/v/t39.30808-6/photo.jpg"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.FACEBOOK, "https://static.xx.fbcdn.net/rsrc.php/v3/y/r/logo.png"))
        assertFalse(YoutubeDlMediaEngine.isAllowedPhotoImageUrl(PlatformSource.FACEBOOK, "https://external.fbcdn.net/safe_image.php?d=123"))

        // Facebook unsupported photo path fallback enabled; TikTok photo slideshow excluded
        assertTrue(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.FACEBOOK, "ERROR: Unsupported URL: https://www.facebook.com/photo/?fbid=123"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.TIKTOK, "ERROR: Unsupported URL: https://www.tiktok.com/@burberry/photo/7475761007382629634"))
        assertFalse(YoutubeDlMediaEngine.shouldAttemptPhotoFallback(PlatformSource.TIKTOK, "ERROR: [TikTok] No video formats found"))
    }
}
