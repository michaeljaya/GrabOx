package com.grabox.downloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilenameSanitizerTest {

    @Test
    fun `sanitizes traversal and shell characters`() {
        val clean = FilenameSanitizer.sanitizeBaseName("../../etc/passwd?a=1&b=2|rm")
        assertFalse(clean.contains(".."))
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains("\\"))
        assertFalse(clean.contains("?"))
        assertFalse(clean.contains("|"))
    }

    @Test
    fun `handles reserved windows filenames and blank fallback`() {
        assertEquals("CON_media", FilenameSanitizer.sanitizeBaseName("CON"))
        assertEquals("GrabOx_Media", FilenameSanitizer.sanitizeBaseName("   ...   "))
        assertEquals("GrabOx_Media", FilenameSanitizer.sanitizeBaseName(null))
    }

    @Test
    fun `caps filename length safely and formats extension`() {
        val longTitle = "A".repeat(150)
        val built = FilenameSanitizer.buildDownloadFileName(longTitle, "320kbps", "MP3")
        assertTrue(built.endsWith("_320kbps.mp3"))
        assertTrue(built.length <= 95)
    }

    @Test
    fun `uses custom filename directly when edited and strips duplicate extension`() {
        assertEquals(
            "Lagu Favoritku.mp3",
            FilenameSanitizer.buildTargetFileName("Lagu Favoritku", "Original Title", "320kbps", "mp3")
        )
        assertEquals(
            "Video Liburan.mp4",
            FilenameSanitizer.buildTargetFileName("Video Liburan.MP4", "Original Title", "1080p", "mp4")
        )
        assertEquals(
            "Original Title_256kbps.mp3",
            FilenameSanitizer.buildTargetFileName("Original Title", "Original Title", "256kbps", "mp3")
        )
    }
}
