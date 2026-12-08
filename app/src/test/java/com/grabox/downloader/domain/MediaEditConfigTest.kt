package com.grabox.downloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaEditConfigTest {

    @Test
    fun `default config reports no active trim or audio effects`() {
        val cfg = MediaEditConfig.defaultFor(durationSeconds = 120, targetFormat = OutputFormat.MP3)
        assertEquals(0L, cfg.trimStartMs)
        assertEquals(120_000L, cfg.trimEndMs)
        assertEquals(100, cfg.volumePercent)
        assertFalse(cfg.hasTrim(120_000L))
        assertFalse(cfg.hasAudioEffects())
        assertFalse(cfg.hasAnyEdits(120_000L))
    }

    @Test
    fun `normalizes trim boundaries with minimum 1 second gap and clamps integer fade durations`() {
        val raw = MediaEditConfig(
            targetFormat = OutputFormat.MP4,
            trimStartMs = 9_500L,
            trimEndMs = 9_800L,
            fadeInSeconds = 5,
            fadeOutSeconds = 5,
            volumePercent = 250
        )
        val norm = raw.normalized(totalDurationMs = 10_000L)
        assertEquals(9_000L, norm.trimStartMs)
        assertEquals(10_000L, norm.trimEndMs)
        assertEquals(1_000L, norm.effectiveClipDurationMs(10_000L))
        // For a 1.0s clip, integer fade in and fade out clamp to 0 seconds
        assertEquals(0, norm.fadeInSeconds)
        assertEquals(0, norm.fadeOutSeconds)
        assertEquals(MediaEditConfig.MAX_VOLUME_PERCENT, norm.volumePercent)

        // For a 10.0s clip, each fade clamps to 5s (half clip), and 30s+ clip caps at MAX_FADE_SECONDS (10s)
        val midClip = MediaEditConfig(
            targetFormat = OutputFormat.MP3,
            trimStartMs = 0L,
            trimEndMs = 10_000L,
            fadeInSeconds = 8,
            fadeOutSeconds = 8
        ).normalized(totalDurationMs = 10_000L)
        assertEquals(5, midClip.fadeInSeconds)
        assertEquals(5, midClip.fadeOutSeconds)

        val longClip = MediaEditConfig(
            targetFormat = OutputFormat.MP3,
            trimStartMs = 0L,
            trimEndMs = 30_000L,
            fadeInSeconds = 15,
            fadeOutSeconds = 12
        ).normalized(totalDurationMs = 30_000L)
        assertEquals(MediaEditConfig.MAX_FADE_SECONDS, longClip.fadeInSeconds)
        assertEquals(MediaEditConfig.MAX_FADE_SECONDS, longClip.fadeOutSeconds)
    }

    @Test
    fun `summary label includes trim, fade, and volume when present`() {
        val cfg = MediaEditConfig(
            targetFormat = OutputFormat.MP3,
            trimStartMs = 10_000L,
            trimEndMs = 45_500L,
            fadeInSeconds = 2,
            fadeOutSeconds = 3,
            volumePercent = 165,
            isApplied = true
        )
        val summary = cfg.buildSummaryLabel(totalDurationMs = 90_000L)
        assertTrue(cfg.hasTrim(90_000L))
        assertTrue(cfg.hasAudioEffects())
        assertTrue(summary.contains("00:10.0-00:45.5"))
        assertTrue(summary.contains("Fade In 2 dtk"))
        assertTrue(summary.contains("Fade Out 3 dtk"))
        assertTrue(summary.contains("Vol 165%"))
    }

    @Test
    fun `formats timestamps cleanly including hours and subseconds`() {
        assertEquals("00:00.0", formatEditTimestamp(0L))
        assertEquals("01:05.3", formatEditTimestamp(65_340L))
        assertEquals("1:02:03.9", formatEditTimestamp(3_723_910L))
        assertEquals("0 dtk", formatFadeSeconds(0))
        assertEquals("2 dtk", formatFadeSeconds(2))
        assertEquals("10 dtk", formatFadeSeconds(10))
    }
}
