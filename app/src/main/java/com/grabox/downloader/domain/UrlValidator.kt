package com.grabox.downloader.domain

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed interface UrlValidationResult {
    data class Valid(
        val canonicalUrl: String,
        val platform: PlatformSource
    ) : UrlValidationResult

    data class Invalid(
        val code: GrabOxErrorCode,
        val message: String
    ) : UrlValidationResult
}

object UrlValidator {

    private val youtubeHosts = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com"
    )

    private val youtuBeHosts = setOf(
        "youtu.be",
        "www.youtu.be"
    )

    private val instagramHosts = setOf(
        "instagram.com",
        "www.instagram.com",
        "m.instagram.com"
    )

    private val tiktokHosts = setOf(
        "tiktok.com",
        "www.tiktok.com",
        "m.tiktok.com"
    )

    private val tiktokShortHosts = setOf(
        "vm.tiktok.com",
        "vt.tiktok.com"
    )

    private val ipv4Regex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val safeIdRegex = Regex("""^[A-Za-z0-9_-]{5,64}$""")
    private val tiktokHandleRegex = Regex("""^@[A-Za-z0-9._-]{1,64}$""")

    fun validateAndNormalize(rawInput: String): UrlValidationResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                "Masukkan tautan YouTube, Instagram, atau TikTok terlebih dahulu."
            )
        }

        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                "Tautan tidak boleh mengandung spasi atau karakter kontrol."
            )
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return invalidUrl()
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme != "https") {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                "Hanya tautan HTTPS dari YouTube, Instagram, atau TikTok yang diizinkan."
            )
        }

        if (!uri.userInfo.isNullOrEmpty() || uri.port != -1) {
            return invalidUrl()
        }

        val host = uri.host?.lowercase()?.trimEnd('.')
            ?: return invalidUrl()

        if (host == "localhost" || ipv4Regex.matches(host) || host.contains(":")) {
            return invalidUrl()
        }

        val pathSegments = (uri.rawPath ?: "")
            .split('/')
            .filter { it.isNotBlank() }

        return when {
            host in youtuBeHosts -> validateYoutuBe(pathSegments)
            host in youtubeHosts -> validateYouTube(host, pathSegments, uri.rawQuery)
            host in instagramHosts -> validateInstagram(pathSegments)
            host in tiktokShortHosts -> validateTikTokShort(host, pathSegments)
            host in tiktokHosts -> validateTikTok(pathSegments)
            else -> invalidUrl()
        }
    }

    private fun validateYoutuBe(segments: List<String>): UrlValidationResult {
        val videoId = segments.firstOrNull()
        if (videoId == null || !safeIdRegex.matches(videoId)) {
            return invalidUrl()
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
            platform = PlatformSource.YOUTUBE
        )
    }

    private fun validateYouTube(
        host: String,
        segments: List<String>,
        rawQuery: String?
    ): UrlValidationResult {
        val first = segments.firstOrNull()?.lowercase()
        val videoId = when {
            first == "watch" -> parseQueryParam(rawQuery, "v")
            first in setOf("shorts", "live", "embed", "v") && segments.size >= 2 -> segments[1]
            else -> null
        }

        if (videoId == null || !safeIdRegex.matches(videoId)) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                "Tautan YouTube harus mengarah ke video, Shorts, atau Music (bukan beranda/kanal)."
            )
        }

        val normalizedHost = if (host == "music.youtube.com") "music.youtube.com" else "www.youtube.com"
        return UrlValidationResult.Valid(
            canonicalUrl = "https://$normalizedHost/watch?v=$videoId",
            platform = PlatformSource.YOUTUBE
        )
    }

    private fun validateInstagram(segments: List<String>): UrlValidationResult {
        val first = segments.firstOrNull()?.lowercase()
        if (first == "stories") {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_IG_STORIES_UNSUPPORTED,
                "Instagram Stories memerlukan login akun sehingga tidak didukung."
            )
        }
        if (first !in setOf("reel", "reels", "p", "tv") || segments.size < 2) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                "Tautan Instagram harus berupa Reels (/reel/), postingan video (/p/), atau (/tv/)."
            )
        }
        val shortcode = segments[1]
        if (!safeIdRegex.matches(shortcode)) {
            return invalidUrl()
        }
        val canonicalType = if (first == "reels") "reel" else first
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.instagram.com/$canonicalType/$shortcode/",
            platform = PlatformSource.INSTAGRAM
        )
    }

    private fun validateTikTokShort(host: String, segments: List<String>): UrlValidationResult {
        val shortCode = segments.firstOrNull()
        if (shortCode == null || !safeIdRegex.matches(shortCode)) {
            return invalidUrl()
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://$host/$shortCode",
            platform = PlatformSource.TIKTOK
        )
    }

    private fun validateTikTok(segments: List<String>): UrlValidationResult {
        val first = segments.firstOrNull() ?: return invalidTikTokPath()
        return when {
            tiktokHandleRegex.matches(first) &&
                segments.size >= 3 &&
                segments[1].lowercase() in setOf("video", "photo") &&
                safeIdRegex.matches(segments[2]) -> {
                UrlValidationResult.Valid(
                    canonicalUrl = "https://www.tiktok.com/$first/${segments[1].lowercase()}/${segments[2]}",
                    platform = PlatformSource.TIKTOK
                )
            }
            first.lowercase() in setOf("t", "v") &&
                segments.size >= 2 &&
                safeIdRegex.matches(segments[1]) -> {
                UrlValidationResult.Valid(
                    canonicalUrl = "https://www.tiktok.com/${first.lowercase()}/${segments[1]}",
                    platform = PlatformSource.TIKTOK
                )
            }
            else -> invalidTikTokPath()
        }
    }

    private fun invalidTikTokPath(): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        "Tautan TikTok harus mengarah langsung ke video (bukan halaman profil)."
    )

    private fun parseQueryParam(rawQuery: String?, targetKey: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        for (pair in rawQuery.split('&')) {
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            if (key == targetKey && idx >= 0) {
                val rawValue = pair.substring(idx + 1)
                return try {
                    URLDecoder.decode(rawValue, StandardCharsets.UTF_8.name())
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }

    private fun invalidUrl(): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        "Tautan tidak dikenali. Gunakan tautan HTTPS dari YouTube, Instagram, atau TikTok."
    )
}
