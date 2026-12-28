package com.grabox.downloader.domain

data class MappedError(
    val code: GrabOxErrorCode,
    val userMessage: String
)

object ErrorMapper {

    fun mapExtractorException(
        rawMessage: String?,
        isDuringDownload: Boolean = false,
        language: AppLanguage = AppLanguage.ID
    ): MappedError {
        val msg = rawMessage.orEmpty()
        val lower = msg.lowercase()
        val en = language == AppLanguage.ENG

        return when {
            "drm" in lower || "widevine" in lower || "fairplay" in lower -> MappedError(
                GrabOxErrorCode.ERR_DRM_PROTECTED,
                if (en) "This content is DRM-protected and cannot be processed."
                else "Konten ini dilindungi manajemen hak digital (DRM) dan tidak dapat diproses."
            )
            "live event will begin" in lower || "is_live" in lower || "premieres in" in lower || "live stream" in lower -> MappedError(
                GrabOxErrorCode.ERR_LIVE_ACTIVE,
                if (en) "Active live streams cannot be downloaded yet. Wait until the stream ends."
                else "Siaran langsung yang masih berjalan belum dapat diunduh. Tunggu hingga siaran selesai."
            )
            "private video" in lower || "this account is private" in lower || "login required" in lower ||
                "sign in to confirm your age" in lower || "members-only" in lower ||
                "only available for registered users" in lower || "use --cookies" in lower -> MappedError(
                GrabOxErrorCode.ERR_MEDIA_PRIVATE,
                if (en) "This media is private or requires account login, so it cannot be downloaded."
                else "Video ini bersifat privat atau memerlukan izin akun sehingga tidak dapat diunduh."
            )
            "429" in lower || "too many requests" in lower || "rate-limit" in lower || "rate limit" in lower -> MappedError(
                GrabOxErrorCode.ERR_RATE_LIMIT,
                if (en) "The source platform is temporarily rate-limiting requests. Try again in a few minutes."
                else "Platform sumber membatasi permintaan sementara waktu. Coba lagi beberapa menit lagi."
            )
            "tiktok_photo_unsupported" in lower ||
                ("unsupported url" in lower && "tiktok.com" in lower && "/photo/" in lower) -> MappedError(
                GrabOxErrorCode.ERR_TIKTOK_PHOTO_UNSUPPORTED,
                if (en) "TikTok photo slideshows are not supported because TikTok restricts direct access to original images without login."
                else "Slide foto TikTok belum didukung karena TikTok membatasi akses gambar asli tanpa login."
            )
            "no video formats found" in lower || "there is no video in this post" in lower ||
                "no video could be found" in lower -> MappedError(
                GrabOxErrorCode.ERR_IG_IMAGE_ONLY,
                if (en) "This post contains no downloadable video or audio stream."
                else "Postingan ini tidak memiliki aliran video atau audio yang dapat diunduh."
            )
            "video unavailable" in lower || "404" in lower || "not found" in lower ||
                "has been removed" in lower || "not available in your country" in lower ||
                "cannot parse data" in lower -> MappedError(
                GrabOxErrorCode.ERR_MEDIA_UNAVAILABLE,
                if (en) "Media was not found, has been removed, or is restricted in your region."
                else "Video tidak ditemukan, sudah dihapus, atau dibatasi di wilayah Anda."
            )
            "mediastore" in lower || "aliran output" in lower || "berkas hasil konversi kosong" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                if (en) "Failed to save file to device Music/Movies folder. Check storage space and permissions."
                else "Gagal menyimpan berkas ke folder Music/Movies perangkat. Periksa izin dan ruang penyimpanan."
            )
            "permission denied" in lower || "eacces" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                if (en) "Storage permission denied. Grant storage permission to save files."
                else "Izin penyimpanan ditolak. Berikan izin penyimpanan untuk menyimpan berkas."
            )
            "no space left" in lower || "enospc" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                if (en) "Device storage is nearly full. Free up space and try again."
                else "Ruang penyimpanan perangkat hampir habis. Kosongkan ruang lalu coba lagi."
            )
            "unable to resolve host" in lower || "failed to connect" in lower ||
                "network is unreachable" in lower || "timed out" in lower || "socket" in lower ||
                "connection reset" in lower -> MappedError(
                GrabOxErrorCode.ERR_NO_NETWORK,
                if (en) "Internet connection issue or interrupted. Check your connection and try again."
                else "Koneksi internet bermasalah atau terputus. Periksa jaringan lalu coba lagi."
            )
            "403" in lower || "forbidden" in lower -> MappedError(
                GrabOxErrorCode.ERR_RATE_LIMIT,
                if (en) "Stream access was temporarily denied by the source server (403). Tap Try Again."
                else "Akses stream ditolak sementara oleh server sumber (403). Ketuk Coba Lagi."
            )
            "cannot link executable" in lower || "em_aarch64" in lower || "em_x86_64" in lower -> MappedError(
                GrabOxErrorCode.ERR_UNKNOWN,
                if (en) "Local media module is incompatible with this device architecture. Install the matching APK variant."
                else "Modul media lokal tidak kompatibel dengan arsitektur perangkat ini. Pasang varian APK yang sesuai."
            )
            "requested format is not available" in lower -> MappedError(
                GrabOxErrorCode.ERR_FFMPEG_FAIL,
                if (en) "Selected quality format is unavailable from source. Try choosing another quality."
                else "Format kualitas yang dipilih tidak tersedia pada sumber. Coba pilih kualitas lain."
            )
            "ffmpeg" in lower || "postprocessing" in lower || "conversion" in lower -> MappedError(
                GrabOxErrorCode.ERR_FFMPEG_FAIL,
                if ("edit" in lower) {
                    if (en) "Failed to process media edit through FFmpeg. Re-check the link or try another quality."
                    else "Gagal memproses edit media melalui FFmpeg. Periksa ulang tautan atau pilih kualitas lain."
                } else {
                    if (en) "Failed to process media through FFmpeg. Try another quality option."
                    else "Gagal memproses media melalui FFmpeg. Coba pilih kualitas lain."
                }
            )
            isDuringDownload -> MappedError(
                GrabOxErrorCode.ERR_UNKNOWN,
                if (en) "Download was interrupted while fetching media. Tap Try Again to resume."
                else "Unduhan terganggu saat mengambil media dari server. Ketuk Coba Lagi untuk mengulang."
            )
            else -> MappedError(
                GrabOxErrorCode.ERR_UNKNOWN,
                if (en) "Failed to inspect the link from the source platform. Verify the link is valid and public."
                else "Gagal memeriksa tautan dari platform sumber. Pastikan tautan benar dan bersifat publik."
            )
        }
    }
}
