package com.grabox.downloader.data

import android.content.Context
import com.grabox.downloader.domain.CarouselClip
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaEngine
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.VideoQualityOption
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class YoutubeDlMediaEngine(
    private val appContext: Context
) : MediaEngine {

    private val initialized = AtomicBoolean(false)
    private val autoUpdateAttempted = AtomicBoolean(false)
    private val engineLock = ReentrantReadWriteLock()
    private val initLock = Any()
    private val sessionPreviewCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, MediaPreview>>()

    override suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized.get()) return@withContext Result.success(Unit)
        runCatching {
            synchronized(initLock) {
                if (!initialized.get()) {
                    YoutubeDL.getInstance().init(appContext)
                    FFmpeg.getInstance().init(appContext)
                    initialized.set(true)
                }
            }
        }
    }

    override suspend fun fetchPreview(
        canonicalUrl: String,
        platform: PlatformSource
    ): Result<MediaPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val cached = sessionPreviewCache[canonicalUrl]
            if (cached != null && (System.currentTimeMillis() - cached.first) < SESSION_PREVIEW_CACHE_MS) {
                val cachedInfoPath = cached.second.cachedInfoJsonPath
                if (cachedInfoPath == null || File(cachedInfoPath).exists()) {
                    return@runCatching cached.second
                }
            }

            val (preview, jsonPayload) = if (platform == PlatformSource.YOUTUBE) {
                try {
                    // visionos/android_sdkless skip slow QuickJS challenges while keeping HD-4K streams
                    val fastResult = fetchAndParsePreview(
                        canonicalUrl = canonicalUrl,
                        platform = platform,
                        youtubePlayerClient = FAST_YOUTUBE_CLIENTS,
                        retries = 1,
                        socketTimeoutSeconds = 12
                    )
                    if (shouldRetryYoutubeWithDefaultClients(platform, fastResult.first.videoQualities)) {
                        runCatching {
                            pickRicherPreviewResult(fastResult, fetchDefaultPreview(canonicalUrl, platform))
                        }.getOrElse { fallbackErr ->
                            if (fallbackErr is InterruptedException) throw fallbackErr
                            fastResult
                        }
                    } else {
                        fastResult
                    }
                } catch (firstErr: Throwable) {
                    if (firstErr is InterruptedException) throw firstErr
                    fetchDefaultPreview(canonicalUrl, platform)
                }
            } else {
                fetchDefaultPreview(canonicalUrl, platform)
            }

            val infoFile = writeMetaCacheFile(canonicalUrl, jsonPayload)
            val readyPreview = preview.copy(cachedInfoJsonPath = infoFile?.absolutePath)
            sessionPreviewCache[canonicalUrl] = System.currentTimeMillis() to readyPreview
            readyPreview
        }
    }

    private fun fetchDefaultPreview(
        canonicalUrl: String,
        platform: PlatformSource
    ): Pair<MediaPreview, String> = fetchAndParsePreview(
        canonicalUrl = canonicalUrl,
        platform = platform,
        youtubePlayerClient = null,
        retries = 2,
        socketTimeoutSeconds = 16
    )

    private fun fetchAndParsePreview(
        canonicalUrl: String,
        platform: PlatformSource,
        youtubePlayerClient: String?,
        retries: Int,
        socketTimeoutSeconds: Int
    ): Pair<MediaPreview, String> {
        val response = executeMetadataRequest(
            canonicalUrl = canonicalUrl,
            platform = platform,
            youtubePlayerClient = youtubePlayerClient,
            retries = retries,
            socketTimeoutSeconds = socketTimeoutSeconds
        )
        val rawOut = response.out.trim()
        val jsonStart = rawOut.indexOf('{')
        if (jsonStart < 0) {
            throw IOException(response.err.ifBlank { "Metadata JSON kosong dari extractor." })
        }
        val jsonPayload = rawOut.substring(jsonStart)
        val root = JSONObject(jsonPayload)
        return parseJsonToPreview(root, canonicalUrl, platform) to jsonPayload
    }

    private fun executeMetadataRequest(
        canonicalUrl: String,
        platform: PlatformSource,
        youtubePlayerClient: String?,
        retries: Int,
        socketTimeoutSeconds: Int
    ): com.yausername.youtubedl_android.YoutubeDLResponse {
        val request = YoutubeDLRequest(canonicalUrl).apply {
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--skip-download")
            addOption("--no-exec")
            addOption("--retries", retries)
            if (platform == PlatformSource.YOUTUBE || platform == PlatformSource.TIKTOK) {
                addOption("--no-playlist")
            }
            if (platform == PlatformSource.YOUTUBE && !youtubePlayerClient.isNullOrBlank()) {
                addOption("--extractor-args", "youtube:player_client=$youtubePlayerClient")
            }
            addOption("--socket-timeout", socketTimeoutSeconds)
        }
        return engineLock.read {
            YoutubeDL.getInstance().execute(request, "meta_${System.currentTimeMillis()}")
        }
    }

    override suspend fun executeDownload(
        job: DownloadJob,
        workDir: File,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            workDir.mkdirs()
            val outTemplate = File(workDir, "media_%(id)s.%(ext)s").absolutePath

            val cachedInfoFile = job.cachedInfoJsonPath
                ?.let { File(it) }
                ?.takeIf {
                    it.exists() &&
                        it.length() > 0L &&
                        (System.currentTimeMillis() - it.lastModified()) < INFO_CACHE_MAX_AGE_MS
                }

            onProgress(0f, JobStatus.DOWNLOADING, "Memulai unduhan dari ${job.platform.displayName}...")

            var lastError: Throwable? = null
            var succeeded = false

            // Stage 1: Fast path via default client (or cached default-client info.json if available)
            val stage1Request = buildDownloadRequest(
                job = job,
                outTemplate = outTemplate,
                infoJsonPath = cachedInfoFile?.absolutePath,
                useChunkedHttp = job.platform == PlatformSource.YOUTUBE,
                useYoutubeAltClient = false,
                useRelaxedFormat = false,
                embedThumbnail = job.outputFormat == OutputFormat.MP3
            )

            try {
                runDownloadExecute(stage1Request, job, onProgress)
                succeeded = true
            } catch (e: Throwable) {
                if (e is InterruptedException) throw e
                android.util.Log.w("GrabOxEngine", "Stage 1 download failed: ${e.message}")
                lastError = e
            }

            // Stage 2: Fresh default-client recovery without chunked-range header and with relaxed format selection
            if (!succeeded) {
                cachedInfoFile?.delete()
                cleanWorkDirExcept(workDir)
                onProgress(0f, JobStatus.FETCHING_STREAM, "Menyegarkan tautan stream...")
                val stage2Request = buildDownloadRequest(
                    job = job,
                    outTemplate = outTemplate,
                    infoJsonPath = null,
                    useChunkedHttp = false,
                    useYoutubeAltClient = false,
                    useRelaxedFormat = true,
                    embedThumbnail = job.outputFormat == OutputFormat.MP3
                )
                try {
                    runDownloadExecute(stage2Request, job, onProgress)
                    succeeded = true
                } catch (e: Throwable) {
                    if (e is InterruptedException) throw e
                    android.util.Log.w("GrabOxEngine", "Stage 2 download failed: ${e.message}")
                    lastError = e
                }
            }

            // Stage 3: Fallback using alternate web_safari/mweb/tv clients and skipping thumbnail embed if MP3
            if (!succeeded) {
                cleanWorkDirExcept(workDir)
                onProgress(
                    0f,
                    JobStatus.DOWNLOADING,
                    if (job.outputFormat == OutputFormat.MP3) "Mencoba jalur cadangan MP3..." else "Mencoba jalur cadangan video..."
                )
                val stage3Request = buildDownloadRequest(
                    job = job,
                    outTemplate = outTemplate,
                    infoJsonPath = null,
                    useChunkedHttp = false,
                    useYoutubeAltClient = job.platform == PlatformSource.YOUTUBE,
                    useRelaxedFormat = true,
                    embedThumbnail = false
                )
                runDownloadExecute(stage3Request, job, onProgress)
                succeeded = true
            }

            if (!succeeded) {
                throw lastError ?: IOException("Gagal menyelesaikan unduhan media.")
            }

            val expectedExt = job.outputFormat.extension
            val producedFile = workDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && it.extension.equals(expectedExt, ignoreCase = true) }
                ?.maxByOrNull { it.lastModified() }
                ?: throw IOException("Berkas hasil .$expectedExt tidak ditemukan setelah FFmpeg selesai.")

            applyCustomMetadataTags(
                inputFile = producedFile,
                title = job.title,
                artist = job.creator,
                outputFormat = job.outputFormat,
                workDir = workDir
            )
        }
    }

    private fun applyCustomMetadataTags(
        inputFile: File,
        title: String,
        artist: String,
        outputFormat: OutputFormat,
        workDir: File
    ): File {
        val ffmpegBin = File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.exists()) return inputFile

        val packagesDir = File(appContext.noBackupFilesDir, "youtubedl-android/packages")
        val ldLibPath = listOf(
            File(packagesDir, "python/usr/lib"),
            File(packagesDir, "ffmpeg/usr/lib"),
            File(packagesDir, "aria2c/usr/lib")
        ).joinToString(":") { it.absolutePath }

        val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.${outputFormat.extension}")
        val cmd = buildList {
            add(ffmpegBin.absolutePath)
            add("-y")
            add("-i")
            add(inputFile.absolutePath)
            add("-map")
            add("0")
            add("-c")
            add("copy")
            if (outputFormat == OutputFormat.MP3) {
                add("-id3v2_version")
                add("3")
            } else {
                add("-movflags")
                add("+faststart")
            }
            add("-metadata")
            add("title=$title")
            add("-metadata")
            add("artist=$artist")
            add(taggedFile.absolutePath)
        }

        return runCatching {
            val process = ProcessBuilder(cmd).apply {
                environment()["LD_LIBRARY_PATH"] = ldLibPath
                redirectErrorStream(true)
            }.start()
            process.inputStream.bufferedReader().readText()
            val exitCode = process.waitFor()
            if (exitCode == 0 && taggedFile.exists() && taggedFile.length() > 0L) {
                inputFile.delete()
                taggedFile
            } else {
                taggedFile.delete()
                inputFile
            }
        }.getOrElse {
            taggedFile.delete()
            inputFile
        }
    }

    private fun cleanWorkDirExcept(workDir: File) {
        runCatching {
            workDir.listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
        }
    }

    private fun buildDownloadRequest(
        job: DownloadJob,
        outTemplate: String,
        infoJsonPath: String?,
        useChunkedHttp: Boolean,
        useYoutubeAltClient: Boolean,
        useRelaxedFormat: Boolean,
        embedThumbnail: Boolean
    ): YoutubeDLRequest {
        val request = if (infoJsonPath != null) {
            YoutubeDLRequest(emptyList()).apply {
                addOption("--load-info-json", infoJsonPath)
            }
        } else {
            YoutubeDLRequest(job.canonicalUrl)
        }

        return request.apply {
            addOption("--no-warnings")
            addOption("--no-exec")
            addOption("--no-mtime")
            addOption("--concurrent-fragments", 4)
            if (useChunkedHttp) {
                addOption("--http-chunk-size", "10M")
            }
            if (useYoutubeAltClient && infoJsonPath == null) {
                addOption("--extractor-args", "youtube:player_client=$ALT_YOUTUBE_CLIENTS")
            }
            addOption("--socket-timeout", 20)
            addOption("--retries", 3)
            addOption("--fragment-retries", 3)
            if (job.playlistIndex != null) {
                addOption("--playlist-items", job.playlistIndex)
            } else {
                addOption("--no-playlist")
            }
            addOption("-o", outTemplate)

            when (job.outputFormat) {
                OutputFormat.MP3 -> {
                    val kbps = job.audioBitrate?.kbps ?: 320
                    addOption("-f", "bestaudio/best")
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "${kbps}K")
                    addOption("--embed-metadata")
                    if (embedThumbnail) {
                        addOption("--embed-thumbnail")
                        addOption("--convert-thumbnails", "jpg")
                    }
                }
                OutputFormat.MP4 -> {
                    val requestedHeight = job.videoQuality?.height
                    val selector = when {
                        !useRelaxedFormat && job.videoQuality != null -> job.videoQuality.formatSelector
                        requestedHeight != null && job.platform == PlatformSource.TIKTOK -> {
                            "bestvideo[height<=$requestedHeight][vcodec^=avc1][format_id!*='download']+bestaudio/" +
                                "best[height<=$requestedHeight][format_id!*='download'][ext=mp4]/" +
                                "best[height<=$requestedHeight]/best"
                        }
                        requestedHeight != null -> {
                            "bestvideo[height<=$requestedHeight][vcodec^=avc1]+bestaudio[ext=m4a]/" +
                                "bestvideo[height<=$requestedHeight]+bestaudio/" +
                                "best[height<=$requestedHeight][ext=mp4]/best[height<=$requestedHeight]/best"
                        }
                        job.platform == PlatformSource.TIKTOK -> {
                            "bestvideo[vcodec^=avc1][format_id!*='download']+bestaudio/best[vcodec^=avc1][format_id!*='download']/best[ext=mp4]/best"
                        }
                        else -> {
                            "bestvideo[vcodec^=avc1]+bestaudio[ext=m4a]/best[ext=mp4]/bestvideo+bestaudio/best"
                        }
                    }
                    addOption("-f", selector)
                    addOption("--merge-output-format", "mp4")
                }
            }
        }
    }

    private fun runDownloadExecute(
        request: YoutubeDLRequest,
        job: DownloadJob,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ) {
        engineLock.read {
            YoutubeDL.getInstance().execute(request, job.id) { progress, etaSeconds, line ->
                val cleanLine = line.orEmpty()
                val isPostProcessing = cleanLine.contains("[ExtractAudio]") ||
                    cleanLine.contains("[Merger]") ||
                    cleanLine.contains("[EmbedThumbnail]") ||
                    cleanLine.contains("[Metadata]") ||
                    cleanLine.contains("[ThumbnailsConvertor]")

                if (isPostProcessing) {
                    val detail = when (job.outputFormat) {
                        OutputFormat.MP3 -> "Mengonversi MP3 (${job.qualityLabel})..."
                        OutputFormat.MP4 -> "Menggabungkan video MP4..."
                    }
                    onProgress(99f, JobStatus.PROCESSING_FFMPEG, detail)
                } else {
                    val pct = if (progress >= 0f) progress.coerceIn(0f, 99f) else 0f
                    val etaText = if (etaSeconds > 0L) " • ${etaSeconds}d" else ""
                    onProgress(
                        pct,
                        JobStatus.DOWNLOADING,
                        String.format("Mengunduh %.0f%%%s", pct, etaText)
                    )
                }
            }
        }
    }

    override fun cancelJob(jobId: String) {
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(jobId)
        }
    }

    override fun getExtractorVersion(): String? {
        return runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull()
    }

    override suspend fun updateExtractor(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized().getOrThrow()
            val status = engineLock.write {
                YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
            }
            markAutoUpdateChecked()
            val currentVer = getExtractorVersion()?.let { " (v$it)" }.orEmpty()
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Engine yt-dlp diperbarui ke versi stable terbaru$currentVer."
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Engine yt-dlp sudah versi stable terbaru$currentVer."
                null -> "Pembaruan engine yt-dlp selesai$currentVer."
            }
        }
    }

    override suspend fun autoUpdateStableIfNeeded(): Result<Boolean> = withContext(Dispatchers.IO) {
        if (!autoUpdateAttempted.compareAndSet(false, true)) {
            return@withContext Result.success(false)
        }
        val prefs = appContext.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_AUTO_UPDATE_MS, 0L)
        if ((System.currentTimeMillis() - lastCheck) < AUTO_UPDATE_INTERVAL_MS) {
            return@withContext Result.success(false)
        }
        // Let immediate user interaction (paste + Periksa) run unblocked before holding write lock
        kotlinx.coroutines.delay(1500L)
        val lock = engineLock.writeLock()
        if (!lock.tryLock()) {
            return@withContext Result.success(false)
        }
        try {
            runCatching {
                ensureInitialized().getOrThrow()
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
                markAutoUpdateChecked()
                status == YoutubeDL.UpdateStatus.DONE
            }
        } finally {
            lock.unlock()
        }
    }

    private fun markAutoUpdateChecked() {
        appContext.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_AUTO_UPDATE_MS, System.currentTimeMillis())
            .apply()
    }

    private fun parseJsonToPreview(
        root: JSONObject,
        canonicalUrl: String,
        platform: PlatformSource
    ): MediaPreview {
        if (root.optBoolean("is_live", false)) {
            throw IllegalStateException("is_live: Siaran langsung aktif tidak didukung.")
        }
        if (root.optBoolean("has_drm", false)) {
            throw IllegalStateException("drm: Konten dilindungi DRM.")
        }

        val entries = root.optJSONArray("entries")
        if (entries != null && entries.length() > 0) {
            return parseCarouselOrMultiEntry(root, entries, canonicalUrl, platform)
        }

        val formats = root.optJSONArray("formats")
        val qualities = extractVideoQualities(formats, platform)
        val hasAudioOrVideo = (formats?.length() ?: 0) > 0
        if (!hasAudioOrVideo || (qualities.isEmpty() && !hasAnyAudioFormat(formats))) {
            if (platform == PlatformSource.INSTAGRAM) {
                throw IllegalStateException("there is no video in this post")
            }
            throw IllegalStateException("Video unavailable")
        }

        val title = root.optString("title").ifBlank {
            root.optString("fulltitle").ifBlank { "Video ${platform.displayName}" }
        }
        val creator = root.optString("uploader").ifBlank {
            root.optString("channel").ifBlank {
                root.optString("creator").ifBlank { root.optString("uploader_id", "") }
            }
        }
        val thumbnail = pickBestThumbnail(root)
        val duration = root.optInt("duration", 0)

        return MediaPreview(
            canonicalUrl = canonicalUrl,
            platform = platform,
            title = title,
            creator = creator,
            thumbnailUrl = thumbnail,
            durationSeconds = duration,
            videoQualities = qualities
        )
    }

    private fun parseCarouselOrMultiEntry(
        root: JSONObject,
        entries: JSONArray,
        canonicalUrl: String,
        platform: PlatformSource
    ): MediaPreview {
        val clips = mutableListOf<CarouselClip>()
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            if (entry.optBoolean("has_drm", false)) continue
            val entryFormats = entry.optJSONArray("formats")
            val entryQualities = extractVideoQualities(entryFormats, platform)
            if (entryQualities.isEmpty()) continue

            clips.add(
                CarouselClip(
                    index = i + 1,
                    clipUrl = canonicalUrl,
                    title = entry.optString("title").ifBlank {
                        root.optString("title").ifBlank { "Klip Video ${i + 1}" }
                    },
                    thumbnailUrl = pickBestThumbnail(entry) ?: pickBestThumbnail(root),
                    durationSeconds = entry.optInt("duration", 0),
                    videoQualities = entryQualities
                )
            )
        }

        if (clips.isEmpty()) {
            throw IllegalStateException("there is no video in this post")
        }

        val first = clips.first()
        val creator = root.optString("uploader").ifBlank { root.optString("channel", "") }

        return MediaPreview(
            canonicalUrl = canonicalUrl,
            platform = platform,
            title = root.optString("title").ifBlank { first.title },
            creator = creator,
            thumbnailUrl = first.thumbnailUrl ?: pickBestThumbnail(root),
            durationSeconds = first.durationSeconds,
            videoQualities = first.videoQualities,
            carouselClips = if (clips.size > 1) clips else emptyList(),
            selectedClipIndex = 0
        )
    }

    private fun extractVideoQualities(
        formats: JSONArray?,
        platform: PlatformSource
    ): List<VideoQualityOption> {
        if (formats == null) return emptyList()

        data class HeightAggregate(
            val height: Int,
            var maxFps: Int = 0,
            var hasNativeH264: Boolean = false,
            var bestExactVideoBytes: Long? = null,
            var bestApproxVideoBytes: Long? = null,
            var bestAudioBytes: Long? = null
        )

        val byHeight = mutableMapOf<Int, HeightAggregate>()
        var bestAudioFallbackBytes: Long? = null

        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            if (f.optBoolean("has_drm", false)) continue
            val vcodec = f.optString("vcodec", "none")
            val acodec = f.optString("acodec", "none")
            val ext = f.optString("ext", "")
            val formatId = f.optString("format_id", "")
            val exactSize = f.optLong("filesize", 0L).takeIf { it > 0L }
            val approxSize = f.optLong("filesize_approx", 0L).takeIf { it > 0L }
            val size = exactSize ?: approxSize

            if (vcodec == "none" && acodec != "none") {
                if (size != null && (bestAudioFallbackBytes == null || size > bestAudioFallbackBytes!!)) {
                    bestAudioFallbackBytes = size
                }
                continue
            }

            if (vcodec == "none") continue
            val height = f.optInt("height", 0)
            if (height <= 0) continue

            // Skip TikTok watermarked 'download' variant from size estimation when clean play stream exists
            if (platform == PlatformSource.TIKTOK && formatId.contains("download", ignoreCase = true) && byHeight.containsKey(height)) {
                continue
            }

            val agg = byHeight.getOrPut(height) { HeightAggregate(height) }
            val fps = f.optInt("fps", 0)
            if (fps > agg.maxFps) agg.maxFps = fps
            if (vcodec.startsWith("avc1", ignoreCase = true) ||
                vcodec.startsWith("h264", ignoreCase = true) ||
                (ext == "mp4" && vcodec != "none" && !vcodec.startsWith("vp", true) && !vcodec.startsWith("av01", true) && !vcodec.startsWith("hev", true) && !vcodec.startsWith("bytevc1", true))
            ) {
                agg.hasNativeH264 = true
            }
            if (exactSize != null && (agg.bestExactVideoBytes == null || exactSize > agg.bestExactVideoBytes!!)) {
                agg.bestExactVideoBytes = exactSize
            } else if (approxSize != null && (agg.bestApproxVideoBytes == null || approxSize > agg.bestApproxVideoBytes!!)) {
                agg.bestApproxVideoBytes = approxSize
            }
            if (acodec != "none" && size != null) {
                agg.bestAudioBytes = 0L
            }
        }

        val sortedHeights = byHeight.values.sortedByDescending { it.height }
        return sortedHeights.map { agg ->
            val fpsNote = if (agg.maxFps >= 50) "${agg.height}p${agg.maxFps}" else "${agg.height}p"
            val codecTag = if (agg.hasNativeH264) "H.264" else "VP9/HEVC"
            val label = if (platform == PlatformSource.YOUTUBE) "$fpsNote ($codecTag)" else "${agg.height}p"

            val selector = when (platform) {
                PlatformSource.TIKTOK -> {
                    "bestvideo[height=${agg.height}][vcodec^=avc1][format_id!*='download']+bestaudio/" +
                        "best[height=${agg.height}][vcodec^=avc1][format_id!*='download']/" +
                        "best[height<=${agg.height}][format_id!*='download'][ext=mp4]/" +
                        "bestvideo[height<=${agg.height}]+bestaudio/best[height<=${agg.height}]"
                }
                else -> {
                    if (agg.hasNativeH264) {
                        "bestvideo[height=${agg.height}][vcodec^=avc1]+bestaudio[ext=m4a]/bestvideo[height=${agg.height}]+bestaudio/best[height<=${agg.height}][ext=mp4]/best[height<=${agg.height}]"
                    } else {
                        "bestvideo[height=${agg.height}]+bestaudio/best[height<=${agg.height}]"
                    }
                }
            }

            val resolvedVideoBytes = agg.bestExactVideoBytes ?: agg.bestApproxVideoBytes
            val totalEstimated = resolvedVideoBytes?.let { v ->
                v + (agg.bestAudioBytes ?: bestAudioFallbackBytes ?: 0L)
            }

            VideoQualityOption(
                height = agg.height,
                label = label,
                formatSelector = selector,
                estimatedBytes = totalEstimated,
                hasNativeH264 = agg.hasNativeH264,
                fps = agg.maxFps.takeIf { it > 0 }
            )
        }
    }

    private fun hasAnyAudioFormat(formats: JSONArray?): Boolean {
        if (formats == null) return false
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            if (f.optString("acodec", "none") != "none") return true
        }
        return false
    }

    private fun pickBestThumbnail(obj: JSONObject): String? {
        val direct = obj.optString("thumbnail").takeIf { it.startsWith("https://") }
        if (direct != null) return direct
        val thumbs = obj.optJSONArray("thumbnails") ?: return null
        for (i in thumbs.length() - 1 downTo 0) {
            val url = thumbs.optJSONObject(i)?.optString("url").orEmpty()
            if (url.startsWith("https://")) return url
        }
        return null
    }

    private fun writeMetaCacheFile(canonicalUrl: String, jsonPayload: String): File? {
        return runCatching {
            val metaDir = File(appContext.cacheDir, "grabox_meta").apply { mkdirs() }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(canonicalUrl.toByteArray())
                .take(8)
                .joinToString("") { "%02x".format(it) }
            File(metaDir, "meta_$digest.json").apply {
                writeText(jsonPayload)
            }
        }.getOrNull()
    }

    internal companion object {
        const val INFO_CACHE_MAX_AGE_MS = 20L * 60L * 1000L
        const val SESSION_PREVIEW_CACHE_MS = 5L * 60L * 1000L
        const val AUTO_UPDATE_INTERVAL_MS = 6L * 60L * 60L * 1000L
        const val ENGINE_PREFS = "grabox_engine_prefs"
        const val KEY_LAST_AUTO_UPDATE_MS = "last_auto_update_check_ms"
        const val MIN_EXPECTED_YOUTUBE_HD_HEIGHT = 360
        const val FAST_YOUTUBE_CLIENTS = "visionos,android_sdkless"
        const val ALT_YOUTUBE_CLIENTS = "visionos,android_sdkless,tv_samsung,web_safari"

        internal fun shouldRetryYoutubeWithDefaultClients(
            platform: PlatformSource,
            qualities: List<VideoQualityOption>
        ): Boolean {
            if (platform != PlatformSource.YOUTUBE) return false
            val maxHeight = qualities.maxOfOrNull { it.height } ?: 0
            return maxHeight <= MIN_EXPECTED_YOUTUBE_HD_HEIGHT
        }

        internal fun <T> pickRicherPreviewResult(
            primary: Pair<MediaPreview, T>,
            fallback: Pair<MediaPreview, T>
        ): Pair<MediaPreview, T> {
            val primaryMax = primary.first.videoQualities.maxOfOrNull { it.height } ?: 0
            val fallbackMax = fallback.first.videoQualities.maxOfOrNull { it.height } ?: 0
            return if (fallbackMax > primaryMax ||
                (fallbackMax == primaryMax && fallback.first.videoQualities.size > primary.first.videoQualities.size)
            ) {
                fallback
            } else {
                primary
            }
        }
    }
}
