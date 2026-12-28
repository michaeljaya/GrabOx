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

    const val SUPPORTED_PLATFORMS_SUMMARY =
        "YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, dan Twitch"
    const val SUPPORTED_PLATFORMS_SUMMARY_EN =
        "YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, and Twitch"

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

    private val xHosts = setOf(
        "x.com",
        "www.x.com",
        "mobile.x.com",
        "m.x.com",
        "twitter.com",
        "www.twitter.com",
        "mobile.twitter.com",
        "m.twitter.com"
    )

    private val facebookHosts = setOf(
        "facebook.com",
        "www.facebook.com",
        "m.facebook.com",
        "web.facebook.com",
        "mbasic.facebook.com",
        "touch.facebook.com",
        "fb.com",
        "www.fb.com"
    )

    private val facebookShortHosts = setOf(
        "fb.watch",
        "www.fb.watch"
    )

    private val pinterestShortHosts = setOf(
        "pin.it",
        "www.pin.it"
    )

    private val pinterestHostRegex = Regex(
        """^(?:[a-z]{2,3}\.)?pinterest\.(?:com|ca|de|fr|jp|es|it|ph|ru|se|ch|at|nz|cl|ie|pt|dk|nl|be|in|mx|com\.au|co\.uk|co\.kr|co\.id)$"""
    )

    private val dailymotionHosts = setOf(
        "dailymotion.com",
        "www.dailymotion.com",
        "m.dailymotion.com",
        "touch.dailymotion.com",
        "geo.dailymotion.com"
    )

    private val dailymotionShortHosts = setOf(
        "dai.ly",
        "www.dai.ly"
    )

    private val twitchHosts = setOf(
        "twitch.tv",
        "www.twitch.tv",
        "m.twitch.tv",
        "go.twitch.tv"
    )

    private val twitchClipHosts = setOf(
        "clips.twitch.tv"
    )

    private val ipv4Regex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val safeIdRegex = Regex("""^[A-Za-z0-9_-]{3,80}$""")
    private val digitsOnlyRegex = Regex("""^\d{4,32}$""")
    private val xHandleRegex = Regex("""^[A-Za-z0-9_]{1,32}$""")
    private val tiktokHandleRegex = Regex("""^@[A-Za-z0-9._-]{1,64}$""")
    private val dailymotionIdRegex = Regex("""^[kx][A-Za-z0-9]{4,16}$""")

    fun isAllowlistedHost(host: String): Boolean {
        val normalized = host.lowercase().trimEnd('.')
        return normalized in youtubeHosts ||
            normalized in youtuBeHosts ||
            normalized in instagramHosts ||
            normalized in tiktokHosts ||
            normalized in tiktokShortHosts ||
            normalized in xHosts ||
            normalized in facebookHosts ||
            normalized in facebookShortHosts ||
            normalized in pinterestShortHosts ||
            pinterestHostRegex.matches(normalized) ||
            normalized in dailymotionHosts ||
            normalized in dailymotionShortHosts ||
            normalized in twitchHosts ||
            normalized in twitchClipHosts
    }

    fun validateAndNormalize(
        rawInput: String,
        language: AppLanguage = AppLanguage.ID
    ): UrlValidationResult {
        val en = language == AppLanguage.ENG
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "Enter a valid link from $SUPPORTED_PLATFORMS_SUMMARY_EN."
                else "Masukkan tautan yang valid dari $SUPPORTED_PLATFORMS_SUMMARY."
            )
        }

        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "Link cannot contain spaces or control characters."
                else "Tautan tidak boleh mengandung spasi atau karakter kontrol."
            )
        }

        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return invalidUrl(language)
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme != "https") {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "Use an official https:// link from $SUPPORTED_PLATFORMS_SUMMARY_EN."
                else "Gunakan tautan resmi yang diawali https:// dari $SUPPORTED_PLATFORMS_SUMMARY."
            )
        }

        if (!uri.userInfo.isNullOrEmpty() || uri.port != -1) {
            return invalidUrl(language)
        }

        val host = uri.host?.lowercase()?.trimEnd('.')
            ?: return invalidUrl(language)

        if (host == "localhost" || ipv4Regex.matches(host) || host.contains(":")) {
            return invalidUrl(language)
        }

        val pathSegments = (uri.rawPath ?: "")
            .split('/')
            .filter { it.isNotBlank() }

        return when {
            host in youtuBeHosts -> validateYoutuBe(pathSegments, language)
            host in youtubeHosts -> validateYouTube(host, pathSegments, uri.rawQuery, language)
            host in instagramHosts -> validateInstagram(pathSegments, language)
            host in tiktokShortHosts -> validateTikTokShort(host, pathSegments, language)
            host in tiktokHosts -> validateTikTok(pathSegments, language)
            host in xHosts -> validateX(pathSegments, language)
            host in facebookShortHosts -> validateFacebookShort(pathSegments, language)
            host in facebookHosts -> validateFacebook(pathSegments, uri.rawQuery, language)
            host in pinterestShortHosts -> validatePinterestShort(pathSegments, language)
            pinterestHostRegex.matches(host) -> validatePinterest(pathSegments, language)
            host in dailymotionShortHosts -> validateDailymotionShort(pathSegments, language)
            host in dailymotionHosts -> validateDailymotion(pathSegments, uri.rawQuery, language)
            host in twitchClipHosts -> validateTwitchClipHost(pathSegments, uri.rawQuery, language)
            host in twitchHosts -> validateTwitch(pathSegments, language)
            else -> invalidUrl(language)
        }
    }

    private fun validateYoutuBe(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val videoId = segments.firstOrNull()
        if (videoId == null || !safeIdRegex.matches(videoId)) {
            return invalidUrl(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.youtube.com/watch?v=$videoId",
            platform = PlatformSource.YOUTUBE
        )
    }

    private fun validateYouTube(
        host: String,
        segments: List<String>,
        rawQuery: String?,
        language: AppLanguage
    ): UrlValidationResult {
        val en = language == AppLanguage.ENG
        val first = segments.firstOrNull()?.lowercase()
        val videoId = when {
            first == "watch" -> parseQueryParam(rawQuery, "v")
            first in setOf("shorts", "live", "embed", "v") && segments.size >= 2 -> segments[1]
            else -> null
        }

        if (videoId == null || !safeIdRegex.matches(videoId)) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "YouTube link must point to a video, Shorts, or Music track (not a home or channel page)."
                else "Tautan YouTube harus mengarah ke video, Shorts, atau Music (bukan beranda/kanal)."
            )
        }

        val normalizedHost = if (host == "music.youtube.com") "music.youtube.com" else "www.youtube.com"
        return UrlValidationResult.Valid(
            canonicalUrl = "https://$normalizedHost/watch?v=$videoId",
            platform = PlatformSource.YOUTUBE
        )
    }

    private fun validateInstagram(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val en = language == AppLanguage.ENG
        val first = segments.firstOrNull()?.lowercase()
        if (first == "stories") {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_IG_STORIES_UNSUPPORTED,
                if (en) "Instagram Stories require account login and are not supported."
                else "Instagram Stories memerlukan login akun sehingga tidak didukung."
            )
        }
        if (first !in setOf("reel", "reels", "p", "tv") || segments.size < 2) {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "Instagram link must be a Reel (/reel/), video post (/p/), or (/tv/)."
                else "Tautan Instagram harus berupa Reels (/reel/), postingan video (/p/), atau (/tv/)."
            )
        }
        val shortcode = segments[1]
        if (!safeIdRegex.matches(shortcode)) {
            return invalidUrl(language)
        }
        val canonicalType = if (first == "reels") "reel" else first
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.instagram.com/$canonicalType/$shortcode/",
            platform = PlatformSource.INSTAGRAM
        )
    }

    private fun validateTikTokShort(host: String, segments: List<String>, language: AppLanguage): UrlValidationResult {
        val shortCode = segments.firstOrNull()
        if (shortCode == null || !safeIdRegex.matches(shortCode)) {
            return invalidUrl(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://$host/$shortCode",
            platform = PlatformSource.TIKTOK
        )
    }

    private fun validateTikTok(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val first = segments.firstOrNull() ?: return invalidTikTokPath(language)
        return when {
            tiktokHandleRegex.matches(first) &&
                segments.size >= 3 &&
                segments[1].lowercase() == "photo" &&
                safeIdRegex.matches(segments[2]) -> {
                val en = language == AppLanguage.ENG
                UrlValidationResult.Invalid(
                    GrabOxErrorCode.ERR_TIKTOK_PHOTO_UNSUPPORTED,
                    if (en) "TikTok photo slideshows are not supported because TikTok restricts direct access to original images without login."
                    else "Slide foto TikTok belum didukung karena TikTok membatasi akses gambar asli tanpa login."
                )
            }
            tiktokHandleRegex.matches(first) &&
                segments.size >= 3 &&
                segments[1].lowercase() == "video" &&
                safeIdRegex.matches(segments[2]) -> {
                UrlValidationResult.Valid(
                    canonicalUrl = "https://www.tiktok.com/$first/video/${segments[2]}",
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
            else -> invalidTikTokPath(language)
        }
    }

    private fun validateX(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val first = segments.firstOrNull() ?: return invalidXPath(language)
        val firstLower = first.lowercase()
        val canonical = when {
            firstLower == "i" && segments.size >= 3 &&
                segments[1].lowercase() == "status" &&
                digitsOnlyRegex.matches(segments[2]) -> {
                "https://x.com/i/status/${segments[2]}"
            }
            firstLower == "i" && segments.size >= 4 &&
                segments[1].lowercase() == "web" &&
                segments[2].lowercase() == "status" &&
                digitsOnlyRegex.matches(segments[3]) -> {
                "https://x.com/i/status/${segments[3]}"
            }
            firstLower == "i" && segments.size >= 4 &&
                segments[1].lowercase() == "videos" &&
                segments[2].lowercase() == "tweet" &&
                digitsOnlyRegex.matches(segments[3]) -> {
                "https://x.com/i/videos/tweet/${segments[3]}"
            }
            firstLower == "i" && segments.size >= 3 &&
                segments[1].lowercase() in setOf("videos", "spaces", "broadcasts") &&
                safeIdRegex.matches(segments[2]) -> {
                "https://x.com/i/${segments[1].lowercase()}/${segments[2]}"
            }
            firstLower == "statuses" && segments.size >= 2 &&
                digitsOnlyRegex.matches(segments[1]) -> {
                "https://x.com/i/status/${segments[1]}"
            }
            xHandleRegex.matches(first) &&
                segments.size >= 3 &&
                segments[1].lowercase() in setOf("status", "statuses") &&
                digitsOnlyRegex.matches(segments[2]) -> {
                val videoSuffix = if (segments.size >= 5 &&
                    segments[3].lowercase() == "video" &&
                    segments[4].all { it.isDigit() }
                ) {
                    "/video/${segments[4]}"
                } else {
                    ""
                }
                "https://x.com/$first/status/${segments[2]}$videoSuffix"
            }
            else -> return invalidXPath(language)
        }
        return UrlValidationResult.Valid(canonicalUrl = canonical, platform = PlatformSource.X)
    }

    private fun validateFacebookShort(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val shortCode = segments.firstOrNull()
        if (shortCode == null || !safeIdRegex.matches(shortCode)) {
            return invalidUrl(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://fb.watch/$shortCode/",
            platform = PlatformSource.FACEBOOK
        )
    }

    private fun validateFacebook(segments: List<String>, rawQuery: String?, language: AppLanguage): UrlValidationResult {
        val first = segments.firstOrNull()?.lowercase() ?: return invalidFacebookPath(language)
        val canonical = when {
            first == "reel" && segments.size >= 2 && safeIdRegex.matches(segments[1]) -> {
                "https://www.facebook.com/reel/${segments[1]}"
            }
            first == "share" && segments.size >= 3 &&
                segments[1].lowercase() in setOf("r", "v", "p") &&
                safeIdRegex.matches(segments[2]) -> {
                "https://www.facebook.com/share/${segments[1].lowercase()}/${segments[2]}"
            }
            first == "share" && segments.size >= 2 && safeIdRegex.matches(segments[1]) -> {
                "https://www.facebook.com/share/${segments[1]}"
            }
            first == "watch" -> {
                val vParam = parseQueryParam(rawQuery, "v")
                if (vParam != null && safeIdRegex.matches(vParam)) {
                    "https://www.facebook.com/watch/?v=$vParam"
                } else {
                    return invalidFacebookPath(language)
                }
            }
            first == "video.php" -> {
                val vParam = parseQueryParam(rawQuery, "v")
                if (vParam != null && safeIdRegex.matches(vParam)) {
                    "https://www.facebook.com/video.php?v=$vParam"
                } else {
                    return invalidFacebookPath(language)
                }
            }
            first in setOf("permalink.php", "story.php") -> {
                val storyId = parseQueryParam(rawQuery, "story_fbid")
                val ownerId = parseQueryParam(rawQuery, "id")
                if (storyId != null && safeIdRegex.matches(storyId)) {
                    if (ownerId != null && safeIdRegex.matches(ownerId)) {
                        "https://www.facebook.com/$first?story_fbid=$storyId&id=$ownerId"
                    } else {
                        "https://www.facebook.com/$first?story_fbid=$storyId"
                    }
                } else {
                    return invalidFacebookPath(language)
                }
            }
            first in setOf("photo", "photo.php") -> {
                val fbid = parseQueryParam(rawQuery, "fbid")
                if (fbid != null && safeIdRegex.matches(fbid)) {
                    "https://www.facebook.com/photo/?fbid=$fbid"
                } else {
                    return invalidFacebookPath(language)
                }
            }
            first == "videos" && segments.size >= 2 && safeIdRegex.matches(segments.last()) -> {
                "https://www.facebook.com/watch/?v=${segments.last()}"
            }
            first == "groups" && segments.size >= 4 &&
                segments[2].lowercase() in setOf("posts", "permalink", "videos") &&
                safeIdRegex.matches(segments[3]) -> {
                "https://www.facebook.com/groups/${segments[1]}/${segments[2].lowercase()}/${segments[3]}"
            }
            segments.size >= 3 && segments[1].lowercase() == "videos" -> {
                val vidSegment = segments.lastOrNull { safeIdRegex.matches(it) }
                    ?.takeIf { it.all(Char::isDigit) || it.startsWith("pfbid") }
                    ?: segments[2].takeIf { safeIdRegex.matches(it) }
                    ?: return invalidFacebookPath(language)
                "https://www.facebook.com/${segments[0]}/videos/$vidSegment/"
            }
            segments.size >= 3 && segments[1].lowercase() == "reel" && safeIdRegex.matches(segments[2]) -> {
                "https://www.facebook.com/reel/${segments[2]}"
            }
            segments.size >= 3 && segments[1].lowercase() == "posts" && safeIdRegex.matches(segments[2]) -> {
                "https://www.facebook.com/${segments[0]}/posts/${segments[2]}"
            }
            else -> return invalidFacebookPath(language)
        }
        return UrlValidationResult.Valid(canonicalUrl = canonical, platform = PlatformSource.FACEBOOK)
    }

    private fun validatePinterestShort(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val code = segments.firstOrNull()
        if (code == null || !safeIdRegex.matches(code)) {
            return invalidUrl(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://pin.it/$code",
            platform = PlatformSource.PINTEREST
        )
    }

    private fun validatePinterest(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val en = language == AppLanguage.ENG
        if (segments.size < 2 || segments[0].lowercase() != "pin") {
            return UrlValidationResult.Invalid(
                GrabOxErrorCode.ERR_URL_INVALID,
                if (en) "Pinterest link must point directly to a pin (/pin/...)."
                else "Tautan Pinterest harus mengarah langsung ke pin (/pin/...)."
            )
        }
        val rawSeg = segments[1]
        val extractedId = rawSeg.substringAfterLast("--", rawSeg)
        if (!digitsOnlyRegex.matches(extractedId)) {
            return invalidUrl(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.pinterest.com/pin/$extractedId/",
            platform = PlatformSource.PINTEREST
        )
    }

    private fun validateDailymotionShort(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val rawId = segments.firstOrNull()?.substringBefore('_')
        if (rawId == null || !dailymotionIdRegex.matches(rawId)) {
            return invalidDailymotionPath(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.dailymotion.com/video/$rawId",
            platform = PlatformSource.DAILYMOTION
        )
    }

    private fun validateDailymotion(segments: List<String>, rawQuery: String?, language: AppLanguage): UrlValidationResult {
        val first = segments.firstOrNull()?.lowercase() ?: return invalidDailymotionPath(language)
        val rawId = when {
            first == "video" && segments.size >= 2 -> segments[1].substringBefore('_')
            first == "embed" && segments.size >= 3 && segments[1].lowercase() == "video" ->
                segments[2].substringBefore('_')
            first == "player.html" -> parseQueryParam(rawQuery, "video")?.substringBefore('_')
            else -> null
        }
        if (rawId == null || !dailymotionIdRegex.matches(rawId)) {
            return invalidDailymotionPath(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://www.dailymotion.com/video/$rawId",
            platform = PlatformSource.DAILYMOTION
        )
    }

    private fun validateTwitchClipHost(segments: List<String>, rawQuery: String?, language: AppLanguage): UrlValidationResult {
        val slug = when {
            segments.firstOrNull()?.lowercase() == "embed" -> parseQueryParam(rawQuery, "clip")
            else -> segments.lastOrNull()
        }
        if (slug == null || !safeIdRegex.matches(slug)) {
            return invalidTwitchPath(language)
        }
        return UrlValidationResult.Valid(
            canonicalUrl = "https://clips.twitch.tv/$slug",
            platform = PlatformSource.TWITCH
        )
    }

    private fun validateTwitch(segments: List<String>, language: AppLanguage): UrlValidationResult {
        val first = segments.firstOrNull()?.lowercase() ?: return invalidTwitchPath(language)
        val canonical = when {
            first == "videos" && segments.size >= 2 && segments[1].all(Char::isDigit) && segments[1].length >= 4 -> {
                "https://www.twitch.tv/videos/${segments[1]}"
            }
            segments.size >= 3 && segments[1].lowercase() == "clip" && safeIdRegex.matches(segments[2]) -> {
                "https://www.twitch.tv/${segments[0]}/clip/${segments[2]}"
            }
            segments.size >= 3 && segments[1].lowercase() in setOf("v", "video") &&
                segments[2].all(Char::isDigit) && segments[2].length >= 4 -> {
                "https://www.twitch.tv/videos/${segments[2]}"
            }
            else -> return invalidTwitchPath(language)
        }
        return UrlValidationResult.Valid(canonicalUrl = canonical, platform = PlatformSource.TWITCH)
    }

    private fun invalidTikTokPath(language: AppLanguage): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "TikTok link must point directly to a video (not a profile page)."
        else "Tautan TikTok harus mengarah langsung ke video (bukan halaman profil)."
    )

    private fun invalidXPath(language: AppLanguage): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "X link must point directly to a post or video (not a profile page)."
        else "Tautan X harus mengarah langsung ke postingan atau video (bukan halaman profil)."
    )

    private fun invalidFacebookPath(language: AppLanguage): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "Facebook link must point directly to a video, Reel (/reel/), or Watch page."
        else "Tautan Facebook harus mengarah langsung ke video, Reels (/reel/), atau Watch."
    )

    private fun invalidDailymotionPath(language: AppLanguage): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "Dailymotion link must be a video (/video/...) or dai.ly link."
        else "Tautan Dailymotion harus berupa video (/video/...) atau dai.ly."
    )

    private fun invalidTwitchPath(language: AppLanguage): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "Twitch link must be a clip (/clip/) or recorded VOD (/videos/)."
        else "Tautan Twitch harus berupa klip (/clip/) atau VOD rekaman (/videos/)."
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

    private fun invalidUrl(language: AppLanguage = AppLanguage.ID): UrlValidationResult.Invalid = UrlValidationResult.Invalid(
        GrabOxErrorCode.ERR_URL_INVALID,
        if (language == AppLanguage.ENG) "Unrecognized link. Use a link from $SUPPORTED_PLATFORMS_SUMMARY_EN."
        else "Tautan tidak dikenali. Gunakan tautan dari $SUPPORTED_PLATFORMS_SUMMARY."
    )
}
