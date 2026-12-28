package com.grabox.downloader.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorMapperTest {

    @Test
    fun `maps drm, live, private, rate limit, and image-only errors accurately`() {
        assertEquals(
            GrabOxErrorCode.ERR_DRM_PROTECTED,
            ErrorMapper.mapExtractorException("ERROR: This video is DRM protected").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_LIVE_ACTIVE,
            ErrorMapper.mapExtractorException("ERROR: [youtube] This live event will begin in a few moments").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_MEDIA_PRIVATE,
            ErrorMapper.mapExtractorException("ERROR: Private video. Sign in if you've been granted access").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_RATE_LIMIT,
            ErrorMapper.mapExtractorException("HTTP Error 429: Too Many Requests").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_IG_IMAGE_ONLY,
            ErrorMapper.mapExtractorException("ERROR: [Instagram] No video formats found!").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_TIKTOK_PHOTO_UNSUPPORTED,
            ErrorMapper.mapExtractorException("ERROR: Unsupported URL: https://www.tiktok.com/@burberry/photo/7475761007382629634").code
        )
        assertEquals(
            GrabOxErrorCode.ERR_STORAGE_LOW,
            ErrorMapper.mapExtractorException("Gagal membuat entri MediaStore di Music/GrabOx", isDuringDownload = true).code
        )
        assertEquals(
            GrabOxErrorCode.ERR_STORAGE_LOW,
            ErrorMapper.mapExtractorException("open failed: EACCES (Permission denied)", isDuringDownload = true).code
        )
        val dlFallback = ErrorMapper.mapExtractorException("Unexpected stream hiccup", isDuringDownload = true)
        assertEquals(GrabOxErrorCode.ERR_UNKNOWN, dlFallback.code)
    }

    @Test
    fun `maps extractor exceptions in english when ENG language is active`() {
        val drmEng = ErrorMapper.mapExtractorException("ERROR: DRM protected", language = AppLanguage.ENG)
        assertTrue(drmEng.userMessage.contains("protected", ignoreCase = true))

        val rateEng = ErrorMapper.mapExtractorException("HTTP Error 429: Too Many Requests", language = AppLanguage.ENG)
        assertTrue(rateEng.userMessage.contains("rate-limiting", ignoreCase = true))

        val storageEng = ErrorMapper.mapExtractorException("ENOSPC: no space left on device", isDuringDownload = true, language = AppLanguage.ENG)
        assertTrue(storageEng.userMessage.contains("Storage", ignoreCase = true))

        val editFfmpegId = ErrorMapper.mapExtractorException("FFmpeg gagal memproses edit audio MP3 (exit 1).")
        assertEquals(GrabOxErrorCode.ERR_FFMPEG_FAIL, editFfmpegId.code)
        assertTrue(editFfmpegId.userMessage.contains("edit media melalui FFmpeg"))

        val editFfmpegEng = ErrorMapper.mapExtractorException("FFmpeg gagal memproses edit audio MP3.", language = AppLanguage.ENG)
        assertEquals(GrabOxErrorCode.ERR_FFMPEG_FAIL, editFfmpegEng.code)
        assertTrue(editFfmpegEng.userMessage.contains("media edit through FFmpeg"))
    }

    @Test
    fun `splits active progress status action from percentage and eta without clipping`() {
        assertEquals(
            "Memangkas & memproses video MP4" to "98% • 4d",
            splitStatusActionAndMetric("Memangkas & memproses video MP4 98% • 4d")
        )
        assertEquals(
            "Mengunduh" to "64%",
            splitStatusActionAndMetric("Mengunduh 64%")
        )
        assertEquals(
            "Menyiapkan unduhan lokal..." to null,
            splitStatusActionAndMetric("Menyiapkan unduhan lokal...")
        )
    }

    @Test
    fun `does not misclassify native linker abi mismatch path containing ffmpeg as ffmpeg transcoding error`() {
        val abiErr = "CANNOT LINK EXECUTABLE \"/system/bin/ndk_translation\": \"/data/data/com.grabox/packages/ffmpeg/usr/lib/libandroid.so\" is for EM_AARCH64 instead of EM_X86_64"
        val mapped = ErrorMapper.mapExtractorException(abiErr, language = AppLanguage.ID)
        assertEquals(GrabOxErrorCode.ERR_UNKNOWN, mapped.code)
        assertTrue(mapped.userMessage.contains("arsitektur perangkat"))
    }
}
