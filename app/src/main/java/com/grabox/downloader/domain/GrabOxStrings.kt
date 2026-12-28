package com.grabox.downloader.domain

import androidx.compose.runtime.staticCompositionLocalOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppLanguage(val label: String) {
    ID("ID"),
    ENG("ENG")
}

sealed interface EngineBannerNotice {
    data object CheckingUpdates : EngineBannerNotice
    data class ComponentsUpdated(
        val components: List<EngineComponentVersion>,
        val apkUpdateTag: String? = null
    ) : EngineBannerNotice
    data class PackageUpToDate(
        val packageSummary: String,
        val apkUpdateTag: String? = null,
        val hasNewerBundledUpstream: Boolean = false
    ) : EngineBannerNotice
    data object UpdateFailed : EngineBannerNotice
    data object StorageLow : EngineBannerNotice
}

val LocalAppStrings = staticCompositionLocalOf { IndonesianStrings }

fun grabOxStringsFor(language: AppLanguage): GrabOxStrings = when (language) {
    AppLanguage.ID -> IndonesianStrings
    AppLanguage.ENG -> EnglishStrings
}

data class GrabOxStrings(
    val language: AppLanguage,
    val splashLogoDesc: String,
    val infoBadgeDescDefault: String,
    val infoBadgeDescUpdate: String,
    val switchToLightDesc: String,
    val switchToDarkDesc: String,
    val switchLanguageDesc: String,
    val languageSettingTitle: String,
    val closeNotificationDesc: String,
    val linkInputTitle: String,
    val linkInputPlaceholder: String,
    val clearLinkDesc: String,
    val pasteLabel: String,
    val inspectLabel: String,
    val inspectingLabel: String,
    val supportedPlatformsLine: String,
    val verifyingLink: String,
    val fetchingMetadataPrefix: String,
    val mediaGenericWord: String,
    val preparingAudioVideoOptions: String,
    val waitingSourceServer: String,
    val cancelLabel: String,
    val unrecognizedLinkTitle: String,
    val unsupportedContentTitle: String,
    val unrecognizedLinkDesc: String,
    val failedLoadMediaTitle: String,
    val linkGuideIconDesc: String,
    val errorIconDesc: String,
    val clearLinkButton: String,
    val clearLabel: String,
    val retryLabel: String,
    val tabAudioMp3: String,
    val tabVideoMp4: String,
    val tabEdit: String,
    val editActiveChipTitle: String,
    val changeLabel: String,
    val noMp4Resolution: String,
    val fileNameLabel: String,
    val fileNamePlaceholder: String,
    val clearFileNameDesc: String,
    val savedAsPrefix: String,
    val artistCreatorLabel: String,
    val artistCreatorPlaceholder: String,
    val clearArtistDesc: String,
    val useOriginalLabel: String,
    val downloadMp3Prefix: String,
    val downloadMp4Prefix: String,
    val bestLabel: String,
    val standardQualityLabel: String,
    val videoFallbackWord: String,
    val editSuffix: String,
    val changeCoverLabel: String,
    val galleryCoverActiveBadge: String,
    val originalLabel: String,
    val thumbnailDescPrefix: String,
    val clipWord: String,
    val chooseClipPrefix: String,
    val videosWord: String,
    val editTargetHint: String,
    val trimAudioTitle: String,
    val trimVideoTitle: String,
    val skipBackwardDesc: String,
    val skipForwardDesc: String,
    val pauseLabel: String,
    val playClipDesc: String,
    val rotateScreenDesc: String,
    val noAudioTrackNotice: String,
    val startLabel: String,
    val durationLabel: String,
    val endLabel: String,
    val autoDurationHint: String,
    val fadeAudioTitle: String,
    val fadeInLabel: String,
    val fadeOutLabel: String,
    val offStatusPrefix: String,
    val secondsShortUnit: String,
    val volumeAudioTitle: String,
    val volumeBoostHint: String,
    val coverPreviewDesc: String,
    val coverThumbnailTitle: String,
    val customGalleryCoverSubtitle: String,
    val originalThumbnailSubtitle: String,
    val restoreOriginalThumbDesc: String,
    val pickGalleryLabel: String,
    val replaceLabel: String,
    val resetLabel: String,
    val doneContinuePrefix: String,
    val previewAudioMp3Tag: String,
    val previewVideoMp4Tag: String,
    val reloadPreviewLabel: String,
    val playPreviewDesc: String,
    val pausePreviewDesc: String,
    val expandFullscreenDesc: String,
    val collapseFullscreenDesc: String,
    val previewFallbackTitle: String,
    val playLabel: String,
    val streamUnavailableMsg: String,
    val secureStreamUnavailableMsg: String,
    val previewGenericUnavailable: String,
    val aboutTitle: String,
    val aboutDescription: String,
    val newReleasePillPrefix: String,
    val packageComponentsTitle: String,
    val packageComponentsSubtitle: String,
    val packageComponentUpdatedPrefix: String,
    val packageAutoUpdateChannelNote: String,
    val otaTag: String,
    val appBundleTag: String,
    val appReleasesButton: String,
    val viewReleaseDetailsButton: String,
    val releaseNotesTitle: String,
    val releaseNotesLoading: String,
    val releaseNotesEmpty: String,
    val releaseNotesError: String,
    val openOnGitHubButton: String,
    val downloadOnGitHubButton: String,
    val photoBadgeLabel: String,
    val downloadPhotoLabel: String,
    val downloadingPhotoDetail: String,
    val photoPreviewUnavailable: String,
    val checkUpdatesButton: String,
    val checkingUpdatesButton: String,
    val downloadsTitle: String,
    val clearAllLabel: String,
    val emptyHistoryTitle: String,
    val emptyHistorySubtitle: String,
    val completedLabel: String,
    val failedLabel: String,
    val cancelledLabel: String,
    val cancelledByUserLabel: String,
    val downloadFailedDefault: String,
    val cancelJobDescPrefix: String,
    val openJobDescPrefix: String,
    val removeJobDescPrefix: String,
    val retryJobDescPrefix: String,
    val closeDetailDesc: String,
    val creatorDetailLabel: String,
    val formatQualityDetailLabel: String,
    val fileNameDetailLabel: String,
    val sizeDetailLabel: String,
    val locationDetailLabel: String,
    val timeDetailLabel: String,
    val closeButton: String,
    val openFileButton: String,
    val openFileChooserTitle: String,
    val noPlayerToastTemplate: String,
    val statusQueued: String,
    val statusPreparingLocal: String,
    val statusCheckingStream: String,
    val statusConnecting: String,
    val statusRefreshingStream: String,
    val statusDownloadStartPrefix: String,
    val statusDownloadingPrefix: String,
    val statusProcessingFfmpeg: String,
    val statusConvertingMp3: String,
    val statusMergingMp4: String,
    val statusFallbackMp3: String,
    val statusFallbackVideo: String,
    val statusSavedInPrefix: String,
    val checkingBannerText: String,
    val updateFailedBannerText: String,
    val storageLowBannerText: String,
    val bitrateNote128: String,
    val bitrateNote192: String,
    val bitrateNote256: String,
    val bitrateNote320: String,
    val estimatePrefix: String,
    val errorNoVideoStreamForMp4: String,
    val errorInitLocalModule: String
) {
    fun formatFadeSeconds(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return if (language == AppLanguage.ID) "$safe dtk" else "${safe}s"
    }

    fun formatFadeReadout(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        return if (safe == 0) "$offStatusPrefix (${formatFadeSeconds(0)})" else formatFadeSeconds(safe)
    }

    fun formatLoadingEta(elapsedSeconds: Int, remainingMax: Int, inWindow: Boolean): String {
        return if (language == AppLanguage.ID) {
            if (inWindow) "Sisa ±$remainingMax detik (${elapsedSeconds}d)" else "Menunggu respons server (${elapsedSeconds}d)"
        } else {
            if (inWindow) "~${remainingMax}s remaining (${elapsedSeconds}s)" else "Waiting for server response (${elapsedSeconds}s)"
        }
    }

    fun formatEstimateNote(formattedSize: String, bitrate: AudioBitrate): String {
        val note = usageNote(bitrate)
        val rateHint = note.substringAfter("(", "").removeSuffix(")").takeIf { it.isNotBlank() }
        return if (rateHint != null) "$estimatePrefix ~$formattedSize ($rateHint)" else "$estimatePrefix ~$formattedSize"
    }

    fun usageNote(bitrate: AudioBitrate): String = when (bitrate) {
        AudioBitrate.KBPS_128 -> bitrateNote128
        AudioBitrate.KBPS_192 -> bitrateNote192
        AudioBitrate.KBPS_256 -> bitrateNote256
        AudioBitrate.KBPS_320 -> bitrateNote320
    }

    fun statusLabel(status: JobStatus): String = when (status) {
        JobStatus.QUEUED -> statusQueued
        JobStatus.FETCHING_STREAM -> statusCheckingStream
        JobStatus.DOWNLOADING -> statusDownloadingPrefix
        JobStatus.PROCESSING_FFMPEG -> statusProcessingFfmpeg
        JobStatus.COMPLETED -> completedLabel
        JobStatus.FAILED -> failedLabel
        JobStatus.CANCELLED -> cancelledLabel
    }

    fun formatJobStatusDetail(job: DownloadJob): String {
        val raw = job.statusDetail
        if (language == AppLanguage.ID) return raw
        return when {
            raw == "Menunggu giliran antrean" || raw == "Menunggu di antrean" -> statusQueued
            raw == "Menyiapkan unduhan lokal..." -> statusPreparingLocal
            raw == "Menyegarkan tautan stream..." -> statusRefreshingStream
            raw == "Menghubungkan..." || raw == "Menghubungkan stream..." -> statusConnecting
            raw.startsWith("Memulai unduhan dari ") ->
                "$statusDownloadStartPrefix ${raw.removePrefix("Memulai unduhan dari ")}"
            raw.startsWith("Mengunduh ") -> {
                val translatedSuffix = raw.removePrefix("Mengunduh ")
                    .replace(Regex("""(\d+)j\b"""), "$1h")
                    .replace(Regex("""(\d+)d\b"""), "$1s")
                "$statusDownloadingPrefix $translatedSuffix"
            }
            raw.startsWith("Memangkas & memproses audio MP3") ->
                "Trimming & processing MP3 audio" + raw.removePrefix("Memangkas & memproses audio MP3")
                    .replace(Regex("""(\d+)j\b"""), "$1h")
                    .replace(Regex("""(\d+)d\b"""), "$1s")
            raw.startsWith("Memangkas & memproses video MP4") ->
                "Trimming & processing MP4 video" + raw.removePrefix("Memangkas & memproses video MP4")
                    .replace(Regex("""(\d+)j\b"""), "$1h")
                    .replace(Regex("""(\d+)d\b"""), "$1s")
            raw.startsWith("Mengonversi MP3") ->
                "Converting MP3" + raw.removePrefix("Mengonversi MP3")
                    .replace(Regex("""(\d+)j\b"""), "$1h")
                    .replace(Regex("""(\d+)d\b"""), "$1s")
            raw.startsWith("Menggabungkan video MP4") ->
                "Merging MP4 video" + raw.removePrefix("Menggabungkan video MP4")
                    .replace(Regex("""(\d+)j\b"""), "$1h")
                    .replace(Regex("""(\d+)d\b"""), "$1s")
            raw == "Mencoba jalur cadangan MP3..." ->
                statusFallbackMp3
            raw == "Mencoba jalur cadangan video..." ->
                statusFallbackVideo
            raw.startsWith("Tersimpan di ") ->
                "$statusSavedInPrefix ${raw.removePrefix("Tersimpan di ")}"
            raw == "Dibatalkan oleh pengguna" -> cancelledByUserLabel
            raw == "Dibatalkan" -> cancelledLabel
            else -> raw
        }
    }

    fun formatTimestamp(millis: Long): String {
        val locale = if (language == AppLanguage.ID) Locale.forLanguageTag("id-ID") else Locale.US
        return SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(millis))
    }

    fun formatQualityLabel(raw: String): String {
        if (language == AppLanguage.ID) return raw
        return raw
            .replace("Terbaik", bestLabel)
            .replace("Standar", standardQualityLabel)
            .replace(" • Vol ", " • Vol ")
            .replace(" dtk", secondsShortUnit)
    }

    fun formatBannerNotice(notice: EngineBannerNotice): String {
        return when (notice) {
            EngineBannerNotice.CheckingUpdates -> checkingBannerText
            EngineBannerNotice.UpdateFailed -> updateFailedBannerText
            EngineBannerNotice.StorageLow -> storageLowBannerText
            is EngineBannerNotice.ComponentsUpdated -> {
                val items = notice.components.joinToString(", ") { "${it.displayName} v${it.version}" }
                val base = if (language == AppLanguage.ID) {
                    if (notice.components.size == 1) {
                        "Komponen pendukung berhasil diperbarui: $items telah diperbarui."
                    } else {
                        "Komponen pendukung berhasil diperbarui: $items."
                    }
                } else {
                    "Supporting components updated: $items."
                }
                if (notice.apkUpdateTag != null) {
                    if (language == AppLanguage.ID) {
                        "$base · Rilis APK ${notice.apkUpdateTag} tersedia."
                    } else {
                        "$base · APK ${notice.apkUpdateTag} release available."
                    }
                } else {
                    base
                }
            }
            is EngineBannerNotice.PackageUpToDate -> {
                val localizedSummary = if (language == AppLanguage.ENG) {
                    notice.packageSummary
                        .replace(" komponen", " components")
                        .replace(" modul", " components")
                } else {
                    notice.packageSummary.replace(" modul", " komponen")
                }
                val base = if (language == AppLanguage.ID) {
                    "Komponen pendukung sudah menggunakan versi stabil terbaru ($localizedSummary)."
                } else {
                    "Supporting components are on the latest stable release ($localizedSummary)."
                }
                if (notice.apkUpdateTag != null) {
                    if (language == AppLanguage.ID) {
                        "$base · Rilis APK ${notice.apkUpdateTag} tersedia."
                    } else {
                        "$base · APK ${notice.apkUpdateTag} release available."
                    }
                } else {
                    base
                }
            }
        }
    }
}

private val STATUS_METRIC_SUFFIX_REGEX = Regex("""^(.+?)\s+(\d+%(?:\s+•\s+.+)?)$""")

/**
 * Splits a progress detail string like `"Memproses video MP4 98% • 4d"` into its descriptive
 * action label and trailing numeric metric so the percentage/ETA is never clipped horizontally.
 */
fun splitStatusActionAndMetric(statusText: String): Pair<String, String?> {
    val trimmed = statusText.trim()
    val match = STATUS_METRIC_SUFFIX_REGEX.find(trimmed) ?: return trimmed to null
    return match.groupValues[1].trim() to match.groupValues[2].trim()
}

val IndonesianStrings = GrabOxStrings(
    language = AppLanguage.ID,
    splashLogoDesc = "Logo GrabOx",
    infoBadgeDescDefault = "Info dan pembaruan komponen pendukung",
    infoBadgeDescUpdate = "Info dan pembaruan rilis baru tersedia",
    switchToLightDesc = "Beralih ke mode terang",
    switchToDarkDesc = "Beralih ke mode gelap",
    switchLanguageDesc = "Ganti bahasa antara Indonesia dan Inggris",
    languageSettingTitle = "Bahasa Aplikasi",
    closeNotificationDesc = "Tutup pemberitahuan",
    linkInputTitle = "Tautan Media",
    linkInputPlaceholder = "Tempel tautan video, audio, atau foto",
    clearLinkDesc = "Bersihkan tautan",
    pasteLabel = "Tempel",
    inspectLabel = "Periksa",
    inspectingLabel = "Memeriksa...",
    supportedPlatformsLine = "Mendukung YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, dan Twitch",
    verifyingLink = "Memverifikasi tautan...",
    fetchingMetadataPrefix = "Mengambil metadata",
    mediaGenericWord = "media",
    preparingAudioVideoOptions = "Menyiapkan opsi audio & video...",
    waitingSourceServer = "Menunggu respons server sumber...",
    cancelLabel = "Batal",
    unrecognizedLinkTitle = "Tautan belum dikenali",
    unsupportedContentTitle = "Belum didukung",
    unrecognizedLinkDesc = "Masukkan tautan yang valid dari YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, atau Twitch.",
    failedLoadMediaTitle = "Gagal memuat media",
    linkGuideIconDesc = "Panduan tautan",
    errorIconDesc = "Kesalahan",
    clearLinkButton = "Bersihkan Tautan",
    clearLabel = "Bersihkan",
    retryLabel = "Coba Lagi",
    tabAudioMp3 = "Audio MP3",
    tabVideoMp4 = "Video MP4",
    tabEdit = "Edit",
    editActiveChipTitle = "Edit Aktif",
    changeLabel = "Ubah",
    noMp4Resolution = "Tidak ada resolusi MP4 yang tersedia.",
    fileNameLabel = "Nama Berkas",
    fileNamePlaceholder = "Masukkan nama berkas",
    clearFileNameDesc = "Hapus nama berkas",
    savedAsPrefix = "Disimpan sebagai:",
    artistCreatorLabel = "Artis atau Kreator",
    artistCreatorPlaceholder = "Masukkan nama artis atau kreator",
    clearArtistDesc = "Hapus nama artis atau kreator",
    useOriginalLabel = "Gunakan asli",
    downloadMp3Prefix = "Unduh MP3",
    downloadMp4Prefix = "Unduh MP4",
    bestLabel = "Terbaik",
    standardQualityLabel = "Standar",
    videoFallbackWord = "video",
    editSuffix = "(Edit)",
    changeCoverLabel = "Ganti Cover",
    galleryCoverActiveBadge = "Cover Galeri ✓",
    originalLabel = "Asli",
    thumbnailDescPrefix = "Thumbnail",
    clipWord = "Klip",
    chooseClipPrefix = "Pilih Klip",
    videosWord = "video",
    editTargetHint = "Pilih Edit MP3 atau Edit MP4 untuk membuka pemutar preview, pemangkas klip, fade, volume, dan ganti cover galeri.",
    trimAudioTitle = "Pangkas Audio",
    trimVideoTitle = "Pangkas Video",
    skipBackwardDesc = "Mundur 5 detik",
    skipForwardDesc = "Maju 5 detik",
    pauseLabel = "Jeda",
    playClipDesc = "Putar klip",
    rotateScreenDesc = "Putar orientasi layar",
    noAudioTrackNotice = "Media ini tidak memiliki trek audio.",
    startLabel = "Mulai",
    durationLabel = "Durasi",
    endLabel = "Akhir",
    autoDurationHint = "Durasi total akan terdeteksi otomatis saat preview dimuat.",
    fadeAudioTitle = "Fade Audio (Masuk & Keluar)",
    fadeInLabel = "Fade In (Awal)",
    fadeOutLabel = "Fade Out (Akhir)",
    offStatusPrefix = "Mati",
    secondsShortUnit = "dtk",
    volumeAudioTitle = "Volume Audio",
    volumeBoostHint = "Bawaan 100%. Naik hingga 200% dengan limiter 32-bit float agar suara lantang tanpa menurunkan kualitas.",
    coverPreviewDesc = "Pratinjau Cover",
    coverThumbnailTitle = "Cover / Thumbnail",
    customGalleryCoverSubtitle = "Gambar galeri kustom aktif",
    originalThumbnailSubtitle = "Mengikuti thumbnail asli",
    restoreOriginalThumbDesc = "Kembalikan thumbnail asli",
    pickGalleryLabel = "Pilih Galeri",
    replaceLabel = "Ganti",
    resetLabel = "Reset",
    doneContinuePrefix = "Selesai · Lanjut",
    previewAudioMp3Tag = "Preview Audio MP3",
    previewVideoMp4Tag = "Preview Video MP4",
    reloadPreviewLabel = "Muat Ulang Preview",
    playPreviewDesc = "Putar Preview",
    pausePreviewDesc = "Jeda Preview",
    expandFullscreenDesc = "Perbesar preview video layar penuh",
    collapseFullscreenDesc = "Perkecil preview video",
    previewFallbackTitle = "Preview Video MP4",
    playLabel = "Putar",
    streamUnavailableMsg = "Preview streaming tidak tersedia dari server sumber. Pengaturan pangkas, fade, dan volume tetap aktif secara manual.",
    secureStreamUnavailableMsg = "Tautan preview aman (HTTPS) belum tersedia untuk media ini. Gunakan kontrol editor manual di bawah.",
    previewGenericUnavailable = "Preview tidak tersedia.",
    aboutTitle = "Tentang GrabOx",
    aboutDescription = "Unduh MP3, MP4, dan foto dari YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, dan Twitch langsung di perangkat.",
    newReleasePillPrefix = "Rilis Baru",
    packageComponentsTitle = "Komponen Pendukung",
    packageComponentsSubtitle = "%d komponen aktif",
    packageComponentUpdatedPrefix = "Baru diperbarui:",
    packageAutoUpdateChannelNote = "yt-dlp diperbarui otomatis. FFmpeg, pemutar media, dan modul lainnya diperbarui lewat pembaruan aplikasi.",
    otaTag = "Otomatis",
    appBundleTag = "Paket App",
    appReleasesButton = "Rilis Aplikasi",
    viewReleaseDetailsButton = "Lihat Detail Rilis",
    releaseNotesTitle = "Catatan Rilis",
    releaseNotesLoading = "Memuat catatan rilis dari GitHub...",
    releaseNotesEmpty = "Belum ada catatan pembaruan untuk rilis ini.",
    releaseNotesError = "Catatan rilis belum dapat dimuat saat ini. Anda tetap bisa membukanya langsung di GitHub.",
    openOnGitHubButton = "Buka GitHub",
    downloadOnGitHubButton = "Unduh di GitHub",
    photoBadgeLabel = "Foto",
    downloadPhotoLabel = "Unduh Foto JPG",
    downloadingPhotoDetail = "Mengunduh foto...",
    photoPreviewUnavailable = "Pratinjau foto tidak dapat dimuat",
    checkUpdatesButton = "Periksa Pembaruan",
    checkingUpdatesButton = "Memeriksa pembaruan...",
    downloadsTitle = "Unduhan",
    clearAllLabel = "Hapus Semua",
    emptyHistoryTitle = "Tidak ada histori unduhan",
    emptyHistorySubtitle = "Riwayat lagu MP3, video MP4, dan foto yang diunduh akan tampil di sini.",
    completedLabel = "Selesai",
    failedLabel = "Gagal",
    cancelledLabel = "Dibatalkan",
    cancelledByUserLabel = "Dibatalkan oleh pengguna",
    downloadFailedDefault = "Unduhan gagal",
    cancelJobDescPrefix = "Batalkan",
    openJobDescPrefix = "Buka",
    removeJobDescPrefix = "Hapus",
    retryJobDescPrefix = "Coba lagi",
    closeDetailDesc = "Tutup detail unduhan",
    creatorDetailLabel = "Artis / Kreator",
    formatQualityDetailLabel = "Format & Kualitas",
    fileNameDetailLabel = "Nama Berkas",
    sizeDetailLabel = "Ukuran",
    locationDetailLabel = "Lokasi",
    timeDetailLabel = "Waktu",
    closeButton = "Tutup",
    openFileButton = "Buka Berkas",
    openFileChooserTitle = "Buka berkas dengan",
    noPlayerToastTemplate = "Tidak ada aplikasi pemutar yang terpasang. Cek folder %s.",
    statusQueued = "Menunggu giliran antrean",
    statusPreparingLocal = "Menyiapkan unduhan lokal...",
    statusCheckingStream = "Memeriksa stream",
    statusConnecting = "Menghubungkan...",
    statusRefreshingStream = "Menyegarkan tautan stream...",
    statusDownloadStartPrefix = "Memulai unduhan dari",
    statusDownloadingPrefix = "Mengunduh",
    statusProcessingFfmpeg = "Memproses FFmpeg",
    statusConvertingMp3 = "Mengonversi MP3...",
    statusMergingMp4 = "Menggabungkan video MP4...",
    statusFallbackMp3 = "Mencoba jalur cadangan MP3...",
    statusFallbackVideo = "Mencoba jalur cadangan video...",
    statusSavedInPrefix = "Tersimpan di",
    checkingBannerText = "Memeriksa pembaruan komponen pendukung & aplikasi...",
    updateFailedBannerText = "Gagal memeriksa pembaruan komponen saat ini. Coba lagi nanti.",
    storageLowBannerText = "Ruang penyimpanan perangkat hampir penuh. Kosongkan minimal 50 MB sebelum mengunduh.",
    bitrateNote128 = "Hemat ukuran (sekitar 0,96 MB/menit)",
    bitrateNote192 = "Seimbang untuk musik harian (sekitar 1,44 MB/menit)",
    bitrateNote256 = "Audio berdetail tinggi (sekitar 1,92 MB/menit)",
    bitrateNote320 = "Bitrate MP3 maksimal (sekitar 2,40 MB/menit)",
    estimatePrefix = "Perkiraan",
    errorNoVideoStreamForMp4 = "Tidak ada stream video yang tersedia untuk diunduh sebagai MP4.",
    errorInitLocalModule = "Gagal menyiapkan modul pengunduh lokal di perangkat."
)

val EnglishStrings = GrabOxStrings(
    language = AppLanguage.ENG,
    splashLogoDesc = "GrabOx Logo",
    infoBadgeDescDefault = "Info and supporting component updates",
    infoBadgeDescUpdate = "Info and new app release available",
    switchToLightDesc = "Switch to light mode",
    switchToDarkDesc = "Switch to dark mode",
    switchLanguageDesc = "Switch language between Indonesian and English",
    languageSettingTitle = "App Language",
    closeNotificationDesc = "Dismiss notification",
    linkInputTitle = "Media Link",
    linkInputPlaceholder = "Paste a video, audio, or photo link",
    clearLinkDesc = "Clear link",
    pasteLabel = "Paste",
    inspectLabel = "Check",
    inspectingLabel = "Checking...",
    supportedPlatformsLine = "Supports YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, and Twitch",
    verifyingLink = "Verifying link...",
    fetchingMetadataPrefix = "Fetching metadata for",
    mediaGenericWord = "media",
    preparingAudioVideoOptions = "Preparing audio & video options...",
    waitingSourceServer = "Waiting for source server response...",
    cancelLabel = "Cancel",
    unrecognizedLinkTitle = "Unrecognized link",
    unsupportedContentTitle = "Not supported",
    unrecognizedLinkDesc = "Enter a valid link from YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, or Twitch.",
    failedLoadMediaTitle = "Failed to load media",
    linkGuideIconDesc = "Link guide",
    errorIconDesc = "Error",
    clearLinkButton = "Clear Link",
    clearLabel = "Clear",
    retryLabel = "Try Again",
    tabAudioMp3 = "Audio MP3",
    tabVideoMp4 = "Video MP4",
    tabEdit = "Edit",
    editActiveChipTitle = "Active Edits",
    changeLabel = "Edit",
    noMp4Resolution = "No MP4 resolutions available.",
    fileNameLabel = "File Name",
    fileNamePlaceholder = "Enter file name",
    clearFileNameDesc = "Clear file name",
    savedAsPrefix = "Saved as:",
    artistCreatorLabel = "Artist or Creator",
    artistCreatorPlaceholder = "Enter artist or creator name",
    clearArtistDesc = "Clear artist or creator",
    useOriginalLabel = "Use original",
    downloadMp3Prefix = "Download MP3",
    downloadMp4Prefix = "Download MP4",
    bestLabel = "Best",
    standardQualityLabel = "Standard",
    videoFallbackWord = "video",
    editSuffix = "(Edited)",
    changeCoverLabel = "Change Cover",
    galleryCoverActiveBadge = "Gallery Cover ✓",
    originalLabel = "Original",
    thumbnailDescPrefix = "Thumbnail",
    clipWord = "Clip",
    chooseClipPrefix = "Select Clip",
    videosWord = "videos",
    editTargetHint = "Choose Edit MP3 or Edit MP4 to open the preview player, clip trimmer, fade, volume, and gallery cover.",
    trimAudioTitle = "Trim Audio",
    trimVideoTitle = "Trim Video",
    skipBackwardDesc = "Back 5 seconds",
    skipForwardDesc = "Forward 5 seconds",
    pauseLabel = "Pause",
    playClipDesc = "Play clip",
    rotateScreenDesc = "Rotate screen orientation",
    noAudioTrackNotice = "This media has no audio track.",
    startLabel = "Start",
    durationLabel = "Duration",
    endLabel = "End",
    autoDurationHint = "Total duration will be detected once preview loads.",
    fadeAudioTitle = "Audio Fade (In & Out)",
    fadeInLabel = "Fade In (Start)",
    fadeOutLabel = "Fade Out (End)",
    offStatusPrefix = "Off",
    secondsShortUnit = "s",
    volumeAudioTitle = "Audio Volume",
    volumeBoostHint = "Default 100%. Boost up to 200% with a 32-bit float limiter for loud audio without distortion.",
    coverPreviewDesc = "Cover Preview",
    coverThumbnailTitle = "Cover / Thumbnail",
    customGalleryCoverSubtitle = "Custom gallery image active",
    originalThumbnailSubtitle = "Using original thumbnail",
    restoreOriginalThumbDesc = "Restore original thumbnail",
    pickGalleryLabel = "Choose Gallery",
    replaceLabel = "Replace",
    resetLabel = "Reset",
    doneContinuePrefix = "Done · Continue",
    previewAudioMp3Tag = "MP3 Audio Preview",
    previewVideoMp4Tag = "MP4 Video Preview",
    reloadPreviewLabel = "Reload Preview",
    playPreviewDesc = "Play Preview",
    pausePreviewDesc = "Pause Preview",
    expandFullscreenDesc = "Expand fullscreen video preview",
    collapseFullscreenDesc = "Exit fullscreen preview",
    previewFallbackTitle = "MP4 Video Preview",
    playLabel = "Play",
    streamUnavailableMsg = "Streaming preview is unavailable from the source server. Trim, fade, and volume settings remain active.",
    secureStreamUnavailableMsg = "A secure HTTPS preview stream is not yet available for this media. Use the manual controls below.",
    previewGenericUnavailable = "Preview unavailable.",
    aboutTitle = "About GrabOx",
    aboutDescription = "Download MP3, MP4, and photos from YouTube, Instagram, TikTok, X, Facebook, Pinterest, Dailymotion, and Twitch directly on-device.",
    newReleasePillPrefix = "New Release",
    packageComponentsTitle = "Supporting Components",
    packageComponentsSubtitle = "%d active components",
    packageComponentUpdatedPrefix = "Recently updated:",
    packageAutoUpdateChannelNote = "yt-dlp updates automatically. FFmpeg, the media player, and other modules update with the app.",
    otaTag = "Auto",
    appBundleTag = "App Bundle",
    appReleasesButton = "App Releases",
    viewReleaseDetailsButton = "View Release Details",
    releaseNotesTitle = "Release Notes",
    releaseNotesLoading = "Loading release notes from GitHub...",
    releaseNotesEmpty = "No release notes written for this release yet.",
    releaseNotesError = "Unable to load release notes right now. You can still open them directly on GitHub.",
    openOnGitHubButton = "Open GitHub",
    downloadOnGitHubButton = "Download on GitHub",
    photoBadgeLabel = "Photo",
    downloadPhotoLabel = "Download JPG Photo",
    downloadingPhotoDetail = "Downloading photo...",
    photoPreviewUnavailable = "Photo preview unavailable",
    checkUpdatesButton = "Check Updates",
    checkingUpdatesButton = "Checking updates...",
    downloadsTitle = "Downloads",
    clearAllLabel = "Clear All",
    emptyHistoryTitle = "No download history",
    emptyHistorySubtitle = "Downloaded MP3 songs, MP4 videos, and photos will appear here.",
    completedLabel = "Completed",
    failedLabel = "Failed",
    cancelledLabel = "Cancelled",
    cancelledByUserLabel = "Cancelled by user",
    downloadFailedDefault = "Download failed",
    cancelJobDescPrefix = "Cancel",
    openJobDescPrefix = "Open",
    removeJobDescPrefix = "Remove",
    retryJobDescPrefix = "Retry",
    closeDetailDesc = "Close download details",
    creatorDetailLabel = "Artist / Creator",
    formatQualityDetailLabel = "Format & Quality",
    fileNameDetailLabel = "File Name",
    sizeDetailLabel = "Size",
    locationDetailLabel = "Location",
    timeDetailLabel = "Time",
    closeButton = "Close",
    openFileButton = "Open File",
    openFileChooserTitle = "Open file with",
    noPlayerToastTemplate = "No compatible player app found. Check folder %s.",
    statusQueued = "Queued for download",
    statusPreparingLocal = "Preparing local download...",
    statusCheckingStream = "Checking stream",
    statusConnecting = "Connecting...",
    statusRefreshingStream = "Refreshing stream link...",
    statusDownloadStartPrefix = "Starting download from",
    statusDownloadingPrefix = "Downloading",
    statusProcessingFfmpeg = "Processing FFmpeg",
    statusConvertingMp3 = "Converting MP3...",
    statusMergingMp4 = "Merging MP4 video...",
    statusFallbackMp3 = "Trying backup MP3 path...",
    statusFallbackVideo = "Trying backup video path...",
    statusSavedInPrefix = "Saved to",
    checkingBannerText = "Checking updates for supporting components & app...",
    updateFailedBannerText = "Failed to check component updates right now. Please try again later.",
    storageLowBannerText = "Device storage is nearly full. Free at least 50 MB before downloading.",
    bitrateNote128 = "Compact size (around 0.96 MB/min)",
    bitrateNote192 = "Balanced for daily music (around 1.44 MB/min)",
    bitrateNote256 = "High-detail audio (around 1.92 MB/min)",
    bitrateNote320 = "Maximum MP3 bitrate (around 2.40 MB/min)",
    estimatePrefix = "Estimated",
    errorNoVideoStreamForMp4 = "No video stream available to download as MP4.",
    errorInitLocalModule = "Failed to initialize local downloader modules on device."
)
