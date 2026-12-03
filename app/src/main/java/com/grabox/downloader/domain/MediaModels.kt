package com.grabox.downloader.domain

enum class PlatformSource(val displayName: String) {
    YOUTUBE("YouTube"),
    INSTAGRAM("Instagram"),
    TIKTOK("TikTok")
}

enum class OutputFormat(val extension: String, val mimeType: String, val label: String) {
    MP3("mp3", "audio/mpeg", "Audio MP3"),
    MP4("mp4", "video/mp4", "Video MP4")
}

enum class AudioBitrate(
    val kbps: Int,
    val ffmpegArg: String,
    val label: String,
    val usageNote: String
) {
    KBPS_128(128, "128k", "128 kbps", "Hemat ukuran (sekitar 0,96 MB/menit)"),
    KBPS_192(192, "192k", "192 kbps", "Seimbang untuk musik harian (sekitar 1,44 MB/menit)"),
    KBPS_256(256, "256k", "256 kbps", "Audio berdetail tinggi (sekitar 1,92 MB/menit)"),
    KBPS_320(320, "320k", "320 kbps", "Bitrate MP3 maksimal (sekitar 2,40 MB/menit)")
}

data class VideoQualityOption(
    val height: Int,
    val label: String,
    val formatSelector: String,
    val estimatedBytes: Long?,
    val hasNativeH264: Boolean,
    val fps: Int? = null
)

data class CarouselClip(
    val index: Int,
    val clipUrl: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val videoQualities: List<VideoQualityOption>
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
    val cachedInfoJsonPath: String? = null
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
    val targetFileName: String? = null
)
