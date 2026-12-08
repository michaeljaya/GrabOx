package com.grabox.downloader.domain

data class MappedError(
    val code: GrabOxErrorCode,
    val userMessage: String
)

object ErrorMapper {

    fun mapExtractorException(rawMessage: String?, isDuringDownload: Boolean = false): MappedError {
        val msg = rawMessage.orEmpty()
        val lower = msg.lowercase()

        return when {
            "drm" in lower || "widevine" in lower || "fairplay" in lower -> MappedError(
                GrabOxErrorCode.ERR_DRM_PROTECTED,
                "Konten ini dilindungi manajemen hak digital (DRM) dan tidak dapat diproses."
            )
            "live event will begin" in lower || "is_live" in lower || "premieres in" in lower || "live stream" in lower -> MappedError(
                GrabOxErrorCode.ERR_LIVE_ACTIVE,
                "Siaran langsung yang masih berjalan belum dapat diunduh. Tunggu hingga siaran selesai."
            )
            "private video" in lower || "this account is private" in lower || "login required" in lower ||
                "sign in to confirm your age" in lower || "members-only" in lower ||
                "only available for registered users" in lower || "use --cookies" in lower -> MappedError(
                GrabOxErrorCode.ERR_MEDIA_PRIVATE,
                "Video ini bersifat privat atau memerlukan izin akun sehingga tidak dapat diunduh."
            )
            "429" in lower || "too many requests" in lower || "rate-limit" in lower || "rate limit" in lower -> MappedError(
                GrabOxErrorCode.ERR_RATE_LIMIT,
                "Platform sumber membatasi permintaan sementara waktu. Coba lagi beberapa menit lagi."
            )
            "no video formats found" in lower || "there is no video in this post" in lower ||
                "no video could be found" in lower -> MappedError(
                GrabOxErrorCode.ERR_IG_IMAGE_ONLY,
                "Postingan ini tidak memiliki aliran video atau audio yang dapat diunduh."
            )
            "video unavailable" in lower || "404" in lower || "not found" in lower ||
                "has been removed" in lower || "not available in your country" in lower ||
                "cannot parse data" in lower -> MappedError(
                GrabOxErrorCode.ERR_MEDIA_UNAVAILABLE,
                "Video tidak ditemukan, sudah dihapus, atau dibatasi di wilayah Anda."
            )
            "mediastore" in lower || "aliran output" in lower || "berkas hasil konversi kosong" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                "Gagal menyimpan berkas ke folder Music/Movies perangkat. Periksa izin dan ruang penyimpanan."
            )
            "permission denied" in lower || "eacces" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                "Izin penyimpanan ditolak. Berikan izin penyimpanan untuk menyimpan berkas."
            )
            "no space left" in lower || "enospc" in lower -> MappedError(
                GrabOxErrorCode.ERR_STORAGE_LOW,
                "Ruang penyimpanan perangkat hampir habis. Kosongkan ruang lalu coba lagi."
            )
            "unable to resolve host" in lower || "failed to connect" in lower ||
                "network is unreachable" in lower || "timed out" in lower || "socket" in lower ||
                "connection reset" in lower -> MappedError(
                GrabOxErrorCode.ERR_NO_NETWORK,
                "Koneksi internet bermasalah atau terputus. Periksa jaringan lalu coba lagi."
            )
            "403" in lower || "forbidden" in lower -> MappedError(
                GrabOxErrorCode.ERR_RATE_LIMIT,
                "Akses stream ditolak sementara oleh server sumber (403). Ketuk Coba Lagi."
            )
            "requested format is not available" in lower -> MappedError(
                GrabOxErrorCode.ERR_FFMPEG_FAIL,
                "Format kualitas yang dipilih tidak tersedia pada sumber. Coba pilih kualitas lain."
            )
            "ffmpeg" in lower || "postprocessing" in lower || "conversion" in lower -> MappedError(
                GrabOxErrorCode.ERR_FFMPEG_FAIL,
                "Gagal memproses media melalui FFmpeg. Coba pilih kualitas lain."
            )
            isDuringDownload -> MappedError(
                GrabOxErrorCode.ERR_UNKNOWN,
                "Unduhan terganggu saat mengambil media dari server. Ketuk Coba Lagi untuk mengulang."
            )
            else -> MappedError(
                GrabOxErrorCode.ERR_UNKNOWN,
                "Gagal memeriksa tautan dari platform sumber. Pastikan tautan benar dan bersifat publik."
            )
        }
    }
}
