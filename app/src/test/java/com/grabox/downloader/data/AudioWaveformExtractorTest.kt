package com.grabox.downloader.data

import android.media.AudioFormat
import com.grabox.downloader.domain.WaveformState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class AudioWaveformExtractorTest {

    @Test
    fun `extracts accurate rms contrast between silence, quiet verse, and loud chorus from pcm16`() {
        val bins = 16
        val rmsValues = DoubleArray(bins)
        val peakValues = FloatArray(bins)

        for (b in 0 until bins) {
            val amplitude = when (b) {
                in 0..3 -> 0.0        // silence intro
                in 4..7 -> 0.18       // quiet verse
                in 8..11 -> 0.02      // bridge pause
                else -> 0.92          // loud chorus drop
            }
            val sampleCount = 512
            val buf = ByteBuffer.allocate(sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until sampleCount) {
                val sampleFloat = amplitude * sin(i * 0.25)
                val pcm16 = (sampleFloat * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
                buf.putShort(pcm16)
            }
            buf.flip()
            val stats = AudioWaveformExtractor.measurePcmBuffer(
                buffer = buf,
                byteCount = sampleCount * 2,
                pcmEncoding = AudioFormat.ENCODING_PCM_16BIT,
                strideSamples = 1
            )
            assertEquals(sampleCount, stats.sampleCount)
            rmsValues[b] = kotlin.math.sqrt(stats.sumSquares / stats.sampleCount)
            peakValues[b] = stats.maxAbs
        }

        val normalized = AudioWaveformExtractor.normalizeWaveformBins(
            rmsValues = rmsValues,
            peakValues = peakValues,
            visitedBins = BooleanArray(bins) { true },
            binCount = bins
        )

        assertEquals(bins, normalized.size)
        // Silence intro should stay near minimum floor
        assertTrue("Silence bin should be <= 0.08, was ${normalized[1]}", normalized[1] <= 0.08f)
        // Quiet verse should visibly beat silence
        assertTrue("Quiet verse (${normalized[5]}) must exceed silence (${normalized[1]})", normalized[5] > normalized[1] + 0.10f)
        // Bridge pause should drop well below quiet verse
        assertTrue("Pause (${normalized[9]}) must drop below verse (${normalized[5]})", normalized[9] < normalized[5])
        // Loud chorus should exceed 0.85
        assertTrue("Loud chorus (${normalized[13]}) should be >= 0.85f", normalized[13] >= 0.85f)
    }

    @Test
    fun `decodes 32-bit float pcm frames safely clamping NaN and overflow`() {
        val sampleCount = 8
        val buf = ByteBuffer.allocate(sampleCount * 4).order(ByteOrder.LITTLE_ENDIAN)
        buf.putFloat(0.5f)
        buf.putFloat(-0.5f)
        buf.putFloat(Float.NaN)
        buf.putFloat(1.8f) // over 1.0 should clamp cleanly
        buf.putFloat(0f)
        buf.putFloat(0.5f)
        buf.putFloat(-0.5f)
        buf.putFloat(0f)
        buf.flip()

        val stats = AudioWaveformExtractor.measurePcmBuffer(
            buffer = buf,
            byteCount = sampleCount * 4,
            pcmEncoding = AudioFormat.ENCODING_PCM_FLOAT,
            strideSamples = 1
        )
        assertEquals(sampleCount, stats.sampleCount)
        assertEquals(1.0f, stats.maxAbs, 0.0001f)
        assertTrue(stats.sumSquares.isFinite())
    }

    @Test
    fun `interpolates unvisited sparse windows smoothly without artificial zero gaps`() {
        val bins = 9
        val rms = doubleArrayOf(0.2, 0.0, 0.4, 0.0, 0.8, 0.0, 0.4, 0.0, 0.2)
        val peaks = floatArrayOf(0.2f, 0.0f, 0.4f, 0.0f, 0.8f, 0.0f, 0.4f, 0.0f, 0.2f)
        val visited = booleanArrayOf(true, false, true, false, true, false, true, false, true)

        val res = AudioWaveformExtractor.normalizeWaveformBins(rms, peaks, visited, bins)
        // Unvisited bin 3 lies linearly between bin 2 (0.4) and bin 4 (0.8) -> never drops to 0.06
        assertTrue("Interpolated bin 3 (${res[3]}) must sit between bin 2 (${res[2]}) and bin 4 (${res[4]})", res[3] > res[2] && res[3] < res[4])
    }

    @Test
    fun `enforces https-only stream urls and strips header CRLF injection`() {
        assertTrue(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://rr2---sn-4g5ednsd.googlevideo.com/videoplayback?id=123"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("http://example.com/audio.m4a"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://127.0.0.1/audio.m4a"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://localhost/audio.m4a"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://user:pass@cdn.example.com/audio.m4a"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("file:///sdcard/test.mp3"))

        val cleaned = AudioWaveformExtractor.sanitizeHeaders(
            mapOf(
                "User-Agent\r\nX-Injected: bad" to "Mozilla\nEvil: 1",
                "Referer" to "https://www.youtube.com/",
                "  \r\n " to "blank-key"
            )
        )
        assertFalse(cleaned.keys.any { it.contains("\r") || it.contains("\n") })
        assertFalse(cleaned.values.any { it.contains("\r") || it.contains("\n") })
        assertEquals("https://www.youtube.com/", cleaned["Referer"])
    }

    @Test
    fun `parses hls segments resolving relative https paths and filtering plaintext http`() {
        val playlist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXTINF:4.0,
            seg_001.ts
            #EXTINF:4.0,
            http://insecure.example.com/seg_002.ts
            #EXTINF:4.0,
            https://cdn.twitch.tv/live/seg_003.ts
        """.trimIndent()

        val segs = AudioWaveformExtractor.parseHlsMediaSegmentUrls(playlist, "https://cdn.twitch.tv/live/index.m3u8")
        assertEquals(2, segs.size)
        assertEquals("https://cdn.twitch.tv/live/seg_001.ts", segs[0])
        assertEquals("https://cdn.twitch.tv/live/seg_003.ts", segs[1])

        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=128000
            http://insecure.example.com/low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=256000
            audio_only/playlist.m3u8
        """.trimIndent()
        val variant = AudioWaveformExtractor.parseFirstHlsVariantUrl(master, "https://cdn.twitch.tv/master.m3u8")
        assertEquals("https://cdn.twitch.tv/audio_only/playlist.m3u8", variant)
        assertNull(AudioWaveformExtractor.parseFirstHlsVariantUrl("#EXTM3U", "https://cdn.twitch.tv/m.m3u8"))
    }

    @Test
    fun `interleavedIndices visits all windows exactly once starting from coarse spread`() {
        val count = 36
        val order = AudioWaveformExtractor.interleavedIndices(count)
        assertEquals(count, order.size)
        assertEquals((0 until count).toSet(), order.toSet())
        // First 7 indices span across quarters/eighths evenly across full duration
        val firstBatch = order.take(7)
        assertTrue(firstBatch.min() <= 5 && firstBatch.max() >= 28)
    }

    @Test
    fun `mergeSeekSampleBuckets combines disjoint parallel worker samples accurately`() {
        val bins = 8
        val b0 = AudioWaveformExtractor.SeekSampleBucket.empty(bins).apply {
            accumulate(1, AudioWaveformExtractor.PcmStats(sumSquares = 0.04 * 100, sampleCount = 100, maxAbs = 0.25f))
            accumulate(5, AudioWaveformExtractor.PcmStats(sumSquares = 0.64 * 100, sampleCount = 100, maxAbs = 0.90f))
        }
        val b1 = AudioWaveformExtractor.SeekSampleBucket.empty(bins).apply {
            accumulate(3, AudioWaveformExtractor.PcmStats(sumSquares = 0.16 * 100, sampleCount = 100, maxAbs = 0.45f))
            accumulate(5, AudioWaveformExtractor.PcmStats(sumSquares = 0.36 * 100, sampleCount = 100, maxAbs = 0.95f))
        }
        val merged = AudioWaveformExtractor.mergeSeekSampleBuckets(listOf(b0, b1), bins)
        assertTrue(merged.visited[1])
        assertFalse(merged.visited[2])
        assertTrue(merged.visited[3])
        assertTrue(merged.visited[5])
        assertEquals(200, merged.counts[5])
        assertEquals(0.95f, merged.peaks[5], 0.0001f)
    }

    @Test
    fun `parses valid HTTP 206 Content-Range total size and detects cross-host redirects`() {
        assertEquals(3_449_447L, AudioWaveformExtractor.parseContentRangeTotalBytes("bytes 0-65535/3449447"))
        assertEquals(128L, AudioWaveformExtractor.parseContentRangeTotalBytes("BYTES 0-127/128"))
        assertEquals(-1L, AudioWaveformExtractor.parseContentRangeTotalBytes("bytes 0-100/*"))
        assertEquals(-1L, AudioWaveformExtractor.parseContentRangeTotalBytes(null))

        assertFalse(
            AudioWaveformExtractor.shouldStripCredentialHeaderOnRedirect(
                "https://rr2.googlevideo.com/videoplayback",
                "https://rr2.googlevideo.com/other"
            )
        )
        assertTrue(
            AudioWaveformExtractor.shouldStripCredentialHeaderOnRedirect(
                "https://www.instagram.com/reel/abc",
                "https://scontent.cdninstagram.com/v/video.mp4"
            )
        )
    }

    @Test
    fun `rejects local internal ipv4 and credentialed stream urls`() {
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://localhost/stream.mp4"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://service.local/stream.mp4"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://metadata.internal/stream.mp4"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://192.168.1.10/stream.mp4"))
        assertFalse(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://user:pass@cdn.example.com/a.mp4"))
        assertTrue(AudioWaveformExtractor.isSafeHttpsStreamUrl("https://rr2.googlevideo.com/videoplayback"))
    }

    @Test
    fun `detects partial tail cutoff versus full coverage when finalizing seek buckets`() {
        val bins = 64
        val partialBucket = AudioWaveformExtractor.SeekSampleBucket.empty(bins).apply {
            for (b in 1..33 step 2) {
                accumulate(b, AudioWaveformExtractor.PcmStats(sumSquares = 0.25 * 50, sampleCount = 50, maxAbs = 0.6f))
            }
        }
        val partialState = AudioWaveformExtractor.finalizeSeekBuckets(listOf(partialBucket), bins) as WaveformState.Ready
        assertFalse(partialState.hasFullCoverage)

        val fullBucket = AudioWaveformExtractor.SeekSampleBucket.empty(bins).apply {
            for (b in 1..63 step 2) {
                accumulate(b, AudioWaveformExtractor.PcmStats(sumSquares = 0.25 * 50, sampleCount = 50, maxAbs = 0.6f))
            }
        }
        val fullState = AudioWaveformExtractor.finalizeSeekBuckets(listOf(fullBucket), bins) as WaveformState.Ready
        assertTrue(fullState.hasFullCoverage)
    }
}
