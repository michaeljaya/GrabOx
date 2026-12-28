package com.grabox.downloader.domain

import java.util.Locale
import kotlin.math.pow

enum class PlatformSource(val displayName: String) {
    YOUTUBE("YouTube"),
    INSTAGRAM("Instagram"),
    TIKTOK("TikTok"),
    X("X"),
    FACEBOOK("Facebook"),
    PINTEREST("Pinterest"),
    DAILYMOTION("Dailymotion"),
    TWITCH("Twitch")
}

enum class OutputFormat(val extension: String, val mimeType: String, val label: String) {
    MP3("mp3", "audio/mpeg", "Audio MP3"),
    MP4("mp4", "video/mp4", "Video MP4"),
    JPG("jpg", "image/jpeg", "Foto JPG")
}

enum class PreviewSectionTab(val label: String) {
    MP3("Audio MP3"),
    MP4("Video MP4"),
    EDIT("Edit")
}

sealed interface WaveformState {
    data object Idle : WaveformState
    data object Loading : WaveformState
    data class Ready(
        val peaks: List<Float>,
        val isRealAudio: Boolean,
        val hasAudio: Boolean = true,
        val hasFullCoverage: Boolean = true
    ) : WaveformState
    data object Unavailable : WaveformState
}

data class MediaEditConfig(
    val targetFormat: OutputFormat = OutputFormat.MP3,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    val fadeInSeconds: Int = 0,
    val fadeOutSeconds: Int = 0,
    val volumePercent: Int = 100,
    val isApplied: Boolean = false
) {
    fun normalized(totalDurationMs: Long): MediaEditConfig {
        val safeTotal = totalDurationMs.coerceAtLeast(0L)
        val boundedStart = if (safeTotal > 0L) {
            trimStartMs.coerceIn(0L, (safeTotal - MIN_TRIM_MS).coerceAtLeast(0L))
        } else {
            trimStartMs.coerceAtLeast(0L)
        }
        val rawEnd = when {
            safeTotal <= 0L -> trimEndMs.coerceAtLeast(boundedStart)
            trimEndMs <= 0L -> safeTotal
            else -> {
                val minEnd = (boundedStart + MIN_TRIM_MS.coerceAtMost(safeTotal)).coerceAtMost(safeTotal)
                trimEndMs.coerceIn(minEnd, safeTotal)
            }
        }
        val clipSec = (rawEnd - boundedStart).coerceAtLeast(0L) / 1000L
        val maxEachFade = if (clipSec > 0L) {
            (clipSec / 2L).toInt().coerceIn(0, MAX_FADE_SECONDS)
        } else {
            MAX_FADE_SECONDS
        }
        val clampedFadeIn = fadeInSeconds.coerceIn(0, maxEachFade)
        val clampedFadeOut = fadeOutSeconds.coerceIn(0, maxEachFade)
        val clampedVol = volumePercent.coerceIn(0, MAX_VOLUME_PERCENT)
        return copy(
            trimStartMs = boundedStart,
            trimEndMs = rawEnd,
            fadeInSeconds = clampedFadeIn,
            fadeOutSeconds = clampedFadeOut,
            volumePercent = clampedVol
        )
    }

    fun hasTrim(totalDurationMs: Long): Boolean {
        if (totalDurationMs <= 0L) return trimStartMs > 0L || trimEndMs > trimStartMs
        val norm = normalized(totalDurationMs)
        return norm.trimStartMs > 100L || (norm.trimEndMs in 1L until (totalDurationMs - 100L))
    }

    fun hasAudioEffects(): Boolean =
        fadeInSeconds > 0 || fadeOutSeconds > 0 || volumePercent != 100

    fun hasAnyEdits(totalDurationMs: Long): Boolean =
        hasTrim(totalDurationMs) || hasAudioEffects()

    fun effectiveClipDurationMs(totalDurationMs: Long): Long {
        val norm = normalized(totalDurationMs)
        return when {
            norm.trimEndMs > norm.trimStartMs -> norm.trimEndMs - norm.trimStartMs
            totalDurationMs > 0L -> totalDurationMs
            else -> 0L
        }
    }

    fun buildSummaryLabel(totalDurationMs: Long, strings: GrabOxStrings? = null): String {
        val norm = normalized(totalDurationMs)
        val unit = strings?.secondsShortUnit ?: "dtk"
        val parts = buildList {
            if (hasTrim(totalDurationMs)) {
                add("${formatEditTimestamp(norm.trimStartMs)}-${formatEditTimestamp(norm.trimEndMs)}")
            }
            if (norm.fadeInSeconds > 0) {
                add("Fade In ${formatFadeSeconds(norm.fadeInSeconds, unit)}")
            }
            if (norm.fadeOutSeconds > 0) {
                add("Fade Out ${formatFadeSeconds(norm.fadeOutSeconds, unit)}")
            }
            if (norm.volumePercent != 100) {
                add("Vol ${norm.volumePercent}%")
            }
        }
        return parts.joinToString(" • ")
    }

    companion object {
        const val MIN_TRIM_MS = 1_000L
        const val MAX_FADE_SECONDS = 10
        const val MAX_VOLUME_PERCENT = 200
        const val MAX_BOOST_DB = 9.0

        fun boostDbForPercent(volumePercent: Int): Double {
            val clamped = volumePercent.coerceIn(0, MAX_VOLUME_PERCENT)
            if (clamped <= 100) return 0.0
            return ((clamped - 100) / 100.0) * MAX_BOOST_DB
        }

        fun linearGainForPercent(volumePercent: Int): Double {
            val clamped = volumePercent.coerceIn(0, MAX_VOLUME_PERCENT)
            if (clamped == 0) return 0.0
            if (clamped <= 100) return clamped / 100.0
            return 10.0.pow(boostDbForPercent(clamped) / 20.0)
        }

        fun defaultFor(durationSeconds: Int, targetFormat: OutputFormat = OutputFormat.MP3): MediaEditConfig {
            val totalMs = durationSeconds.coerceAtLeast(0) * 1000L
            return MediaEditConfig(
                targetFormat = targetFormat,
                trimStartMs = 0L,
                trimEndMs = totalMs
            )
        }
    }
}

fun formatEditTimestamp(ms: Long): String {
    val safeMs = ms.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val tenths = (safeMs % 1000L) / 100L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}

fun formatFadeSeconds(seconds: Int, unitSuffix: String = "dtk"): String =
    if (unitSuffix == "s") "${seconds.coerceAtLeast(0)}s" else "${seconds.coerceAtLeast(0)} $unitSuffix"

enum class AudioBitrate(
    val kbps: Int,
    val label: String,
    val usageNote: String
) {
    KBPS_128(128, "128 kbps", "Hemat ukuran (sekitar 0,96 MB/menit)"),
    KBPS_192(192, "192 kbps", "Seimbang untuk musik harian (sekitar 1,44 MB/menit)"),
    KBPS_256(256, "256 kbps", "Audio berdetail tinggi (sekitar 1,92 MB/menit)"),
    KBPS_320(320, "320 kbps", "Bitrate MP3 maksimal (sekitar 2,40 MB/menit)")
}

data class VideoQualityOption(
    val height: Int,
    val label: String,
    val formatSelector: String,
    val estimatedBytes: Long?,
    val hasNativeH264: Boolean,
    val fps: Int? = null
)

data class PreviewStreamCandidate(
    val url: String,
    val companionAudioUrl: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val isHls: Boolean = false,
    val hasAudio: Boolean = true,
    val companionAudioHeaders: Map<String, String> = headers,
    val companionAudioIsHls: Boolean = false,
    val isOriginalAudioPreferred: Boolean = true
)

data class CarouselClip(
    val index: Int,
    val clipUrl: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val videoQualities: List<VideoQualityOption>,
    val audioPreviewUrl: String? = null,
    val videoPreviewUrl: String? = null,
    val companionAudioUrl: String? = null,
    val previewHeaders: Map<String, String> = emptyMap(),
    val audioPreviewCandidates: List<PreviewStreamCandidate> = emptyList(),
    val videoPreviewCandidates: List<PreviewStreamCandidate> = emptyList()
)

data class MediaPreview(
    val canonicalUrl: String,
    val platform: PlatformSource,
    val title: String,
    val creator: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val videoQualities: List<VideoQualityOption>,
    val carouselClips: List<CarouselClip> = emptyList(),
    val selectedClipIndex: Int = 0,
    val cachedInfoJsonPath: String? = null,
    val audioPreviewUrl: String? = null,
    val videoPreviewUrl: String? = null,
    val companionAudioUrl: String? = null,
    val previewHeaders: Map<String, String> = emptyMap(),
    val audioPreviewCandidates: List<PreviewStreamCandidate> = emptyList(),
    val videoPreviewCandidates: List<PreviewStreamCandidate> = emptyList(),
    val isImageOnly: Boolean = false,
    val imageDownloadUrl: String? = null
) {
    val isCarousel: Boolean get() = carouselClips.size > 1
}

enum class JobStatus(val label: String, val isTerminal: Boolean) {
    QUEUED("Menunggu di antrean", false),
    FETCHING_STREAM("Memeriksa stream", false),
    DOWNLOADING("Mengunduh media", false),
    PROCESSING_FFMPEG("Memproses FFmpeg", false),
    COMPLETED("Selesai", true),
    FAILED("Gagal", true),
    CANCELLED("Dibatalkan", true)
}

enum class GrabOxErrorCode {
    ERR_URL_INVALID,
    ERR_MEDIA_PRIVATE,
    ERR_MEDIA_UNAVAILABLE,
    ERR_LIVE_ACTIVE,
    ERR_DRM_PROTECTED,
    ERR_IG_IMAGE_ONLY,
    ERR_IG_STORIES_UNSUPPORTED,
    ERR_TIKTOK_PHOTO_UNSUPPORTED,
    ERR_RATE_LIMIT,
    ERR_FFMPEG_FAIL,
    ERR_STORAGE_LOW,
    ERR_NO_NETWORK,
    ERR_UNKNOWN
}

data class DownloadJob(
    val id: String,
    val canonicalUrl: String,
    val platform: PlatformSource,
    val title: String,
    val creator: String,
    val thumbnailUrl: String?,
    val outputFormat: OutputFormat,
    val qualityLabel: String,
    val audioBitrate: AudioBitrate? = null,
    val videoQuality: VideoQualityOption? = null,
    val editConfig: MediaEditConfig? = null,
    val customThumbnailUriString: String? = null,
    val playlistIndex: Int? = null,
    val cachedInfoJsonPath: String? = null,
    val status: JobStatus = JobStatus.QUEUED,
    val progressPercent: Float = 0f,
    val statusDetail: String = "Menunggu giliran antrean",
    val outputUriString: String? = null,
    val outputDisplayLocation: String? = null,
    val fileSizeBytes: Long? = null,
    val errorCode: GrabOxErrorCode? = null,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
    val targetFileName: String? = null,
    val imageDownloadUrl: String? = null
)
