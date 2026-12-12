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
    }
}
