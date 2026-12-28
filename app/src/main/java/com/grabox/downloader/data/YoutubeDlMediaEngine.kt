package com.grabox.downloader.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.util.UnstableApi
import com.grabox.downloader.domain.AppLanguage
import com.grabox.downloader.domain.AppReleaseChecker
import com.grabox.downloader.domain.CarouselClip
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.EngineComponentVersion
import com.grabox.downloader.domain.EngineStatusInfo
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.MediaEngine
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.PreviewStreamCandidate
import com.grabox.downloader.domain.UrlValidationResult
import com.grabox.downloader.domain.UrlValidator
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.domain.grabOxStringsFor
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_common.SharedPrefsHelper
import com.yausername.youtubedl_common.utils.ZipUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantReadWriteLock
import java.util.zip.ZipFile
import kotlin.concurrent.read
import kotlin.concurrent.write

class YoutubeDlMediaEngine(
    private val appContext: Context
) : MediaEngine {

    private val initialized = AtomicBoolean(false)
    private val autoUpdateAttempted = AtomicBoolean(false)
    private val sessionForcedUpdateAttempted = AtomicBoolean(false)
    private val engineLock = ReentrantReadWriteLock()
    private val initLock = Any()
    private val sessionPreviewCache = ConcurrentHashMap<String, Pair<Long, MediaPreview>>()
    private val cancelledJobIds = ConcurrentHashMap.newKeySet<String>()
    private val metaProcessCounter = AtomicLong(0L)
    private val activeMetaProcessId = AtomicReference<String?>(null)
    private val activeFfmpegProcesses = ConcurrentHashMap<String, Process>()
    private val cachedEngineStatus = AtomicReference(EngineStatusInfo())
    private val sessionUpdatedComponents = ConcurrentHashMap<String, EngineComponentVersion>()
    @Volatile
    private var activeLanguage: AppLanguage = AppLanguage.ID

    override fun setLanguage(language: AppLanguage) {
        activeLanguage = language
    }

    override suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        if (initialized.get() && areNativePackagesPresent()) {
            if (cachedEngineStatus.get().ffmpegVersion == null) {
                refreshEngineStatusSnapshot(trackVersionChanges = true)
            }
            return@withContext Result.success(Unit)
        }
        runCatching {
            synchronized(initLock) {
                purgeBrokenNativePackageDirsLocked()
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                repairMissingNativePackagesLocked()
                initialized.set(true)
            }
            refreshEngineStatusSnapshot(trackVersionChanges = true)
            Unit
        }
    }

    override suspend fun fetchPreview(
        canonicalUrl: String,
        platform: PlatformSource,
        bypassCache: Boolean
    ): Result<MediaPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedTargetUrl = resolveAllowlistedShortlinkIfNeeded(canonicalUrl)
            if (bypassCache) {
                sessionPreviewCache.remove(canonicalUrl)
                sessionPreviewCache.remove(normalizedTargetUrl)
            } else {
                val cached = sessionPreviewCache[normalizedTargetUrl] ?: sessionPreviewCache[canonicalUrl]
                if (cached != null && (System.currentTimeMillis() - cached.first) < SESSION_PREVIEW_CACHE_MS) {
                    val cachedInfoPath = cached.second.cachedInfoJsonPath
                    if (cachedInfoPath == null || File(cachedInfoPath).exists()) {
                        return@runCatching cached.second
                    }
                }
            }

            val (preview, jsonPayload) = try {
                fetchPreviewCore(normalizedTargetUrl, platform, preferFallbackClients = bypassCache)
            } catch (firstErr: Throwable) {
                if (firstErr is InterruptedException || firstErr is CancellationException) {
                    throw firstErr
                }
                if (shouldRetryAfterExtractorUpdate(firstErr.message) && !sessionForcedUpdateAttempted.get()) {
                    sessionForcedUpdateAttempted.set(true)
                    currentCoroutineContext().ensureActive()
                    val updateRes = updateExtractor()
                    if (updateRes.isSuccess) {
                        currentCoroutineContext().ensureActive()
                        fetchPreviewCore(normalizedTargetUrl, platform, preferFallbackClients = bypassCache)
                    } else {
                        throw firstErr
                    }
                } else {
                    throw firstErr
                }
            }

            val infoFile = if (preview.isImageOnly) null else writeMetaCacheFile(normalizedTargetUrl, jsonPayload)
            val readyPreview = preview.copy(cachedInfoJsonPath = infoFile?.absolutePath)
            sessionPreviewCache[canonicalUrl] = System.currentTimeMillis() to readyPreview
            sessionPreviewCache[normalizedTargetUrl] = System.currentTimeMillis() to readyPreview
            readyPreview
        }
    }

    private suspend fun fetchPreviewCore(
        canonicalUrl: String,
        platform: PlatformSource,
        preferFallbackClients: Boolean = false
    ): Pair<MediaPreview, String> {
        return if (platform == PlatformSource.YOUTUBE) {
            if (preferFallbackClients) {
                val altResult = runCatching {
                    fetchAndParsePreview(
                        canonicalUrl = canonicalUrl,
                        platform = platform,
                        youtubePlayerClient = ALT_YOUTUBE_CLIENTS,
                        retries = 1,
                        socketTimeoutSeconds = 12
                    )
                }.getOrElse { altErr ->
                    if (altErr is InterruptedException || altErr is CancellationException) {
                        throw altErr
                    }
                    null
                }
                val defaultResult = runCatching {
                    fetchDefaultPreview(canonicalUrl, platform)
                }.getOrElse { defErr ->
                    if (defErr is InterruptedException || defErr is CancellationException) {
                        throw defErr
                    }
                    if (altResult != null) return altResult
                    throw defErr
                }
                return if (altResult != null) {
                    mergeBackupPreviewStreams(
                        chosen = pickRicherPreviewResult(altResult, defaultResult),
                        backup = if (altResult === pickRicherPreviewResult(altResult, defaultResult)) defaultResult else altResult
                    )
                } else {
                    defaultResult
                }
            }
            try {
                // visionos/android_sdkless skip slow QuickJS challenges while keeping HD-4K streams
                val fastResult = fetchAndParsePreview(
                    canonicalUrl = canonicalUrl,
                    platform = platform,
                    youtubePlayerClient = FAST_YOUTUBE_CLIENTS,
                    retries = 1,
                    socketTimeoutSeconds = 10
                )
                val needsDefaultFallback = needsDefaultPreviewFallback(platform, fastResult.first)
                if (needsDefaultFallback) {
                    currentCoroutineContext().ensureActive()
                    runCatching {
                        val fallbackResult = fetchDefaultPreview(canonicalUrl, platform)
                        val chosen = pickRicherPreviewResult(fastResult, fallbackResult)
                        val other = if (chosen === fallbackResult) fastResult else fallbackResult
                        mergeBackupPreviewStreams(chosen = chosen, backup = other)
                    }.getOrElse { fallbackErr ->
                        if (fallbackErr is InterruptedException || fallbackErr is CancellationException) {
                            throw fallbackErr
                        }
                        fastResult
                    }
                } else {
                    fastResult
                }
            } catch (firstErr: Throwable) {
                if (firstErr is InterruptedException || firstErr is CancellationException) {
                    throw firstErr
                }
                currentCoroutineContext().ensureActive()
                fetchDefaultPreview(canonicalUrl, platform)
            }
        } else if (platform in PHOTO_FALLBACK_PLATFORMS) {
            try {
                fetchDefaultPreview(canonicalUrl, platform)
            } catch (err: Throwable) {
                if (err is InterruptedException || err is CancellationException) {
                    throw err
                }
                if (shouldAttemptPhotoFallback(platform, err.message)) {
                    currentCoroutineContext().ensureActive()
                    val photoPreview = fetchPhotoFallback(canonicalUrl, platform)
                    if (photoPreview != null) {
                        photoPreview to "{}"
                    } else {
                        throw err
                    }
                } else {
                    throw err
                }
            }
        } else {
            fetchDefaultPreview(canonicalUrl, platform)
        }
    }

    private fun fetchDefaultPreview(
        canonicalUrl: String,
        platform: PlatformSource
    ): Pair<MediaPreview, String> = fetchAndParsePreview(
        canonicalUrl = canonicalUrl,
        platform = platform,
        youtubePlayerClient = null,
        retries = 1,
        socketTimeoutSeconds = 12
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
            addOption("--ignore-config")
            addOption("--no-warnings")
            addOption("--skip-download")
            addOption("--no-exec")
            addOption("--retries", retries)
            if (platform !in setOf(PlatformSource.INSTAGRAM, PlatformSource.FACEBOOK)) {
                addOption("--no-playlist")
            }
            if (platform == PlatformSource.YOUTUBE && !youtubePlayerClient.isNullOrBlank()) {
                addOption("--extractor-args", "youtube:player_client=$youtubePlayerClient")
            }
            if (platform == PlatformSource.YOUTUBE &&
                (youtubePlayerClient.isNullOrBlank() ||
                    youtubePlayerClient.contains("web") ||
                    youtubePlayerClient.contains("tv"))
            ) {
                resolveQuickJsRuntimeArg()?.let { addOption("--js-runtimes", it) }
            }
            addOption("--socket-timeout", socketTimeoutSeconds)
        }
        val processId = "grabox_meta_${metaProcessCounter.incrementAndGet()}"
        activeMetaProcessId.getAndSet(processId)?.let { staleId ->
            runCatching { YoutubeDL.getInstance().destroyProcessById(staleId) }
        }
        return try {
            engineLock.read {
                YoutubeDL.getInstance().execute(request, processId)
            }
        } finally {
            activeMetaProcessId.compareAndSet(processId, null)
        }
    }

    private suspend fun checkNotCancelled(jobId: String) {
        currentCoroutineContext().ensureActive()
        if (cancelledJobIds.contains(jobId)) {
            throw CancellationException("Unduhan dibatalkan oleh pengguna.")
        }
    }

    override suspend fun executeDownload(
        job: DownloadJob,
        workDir: File,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        cancelledJobIds.remove(job.id)
        try {
            runCatching {
                checkNotCancelled(job.id)
                workDir.mkdirs()
                val outTemplate = File(workDir, "media_%(id)s.%(ext)s").absolutePath

                val metaCacheRoot = runCatching { File(appContext.cacheDir, "grabox_meta").canonicalFile }.getOrNull()
                val cachedInfoFile = job.cachedInfoJsonPath
                    ?.let { File(it) }
                    ?.takeIf { file ->
                        val canonicalMeta = runCatching { file.canonicalFile }.getOrNull()
                        val insideMetaDir = metaCacheRoot != null &&
                            canonicalMeta != null &&
                            canonicalMeta.path.startsWith(metaCacheRoot.path + File.separator)
                        insideMetaDir &&
                            file.exists() &&
                            file.length() > 0L &&
                            (System.currentTimeMillis() - file.lastModified()) < INFO_CACHE_MAX_AGE_MS
                    }

                val str = grabOxStringsFor(activeLanguage)
                var highestProgressPct = 0f
                val emitProgress: (Float, JobStatus, String) -> Unit = { pct, status, detail ->
                    val safePct = maxOf(highestProgressPct, pct.coerceIn(0f, 100f))
                    highestProgressPct = safePct
                    onProgress(safePct, status, detail)
                }
                if (job.outputFormat == OutputFormat.JPG) {
                    val photoFile = downloadPhotoToWorkDir(job, workDir, emitProgress)
                    return@runCatching photoFile
                }
                emitProgress(0f, JobStatus.DOWNLOADING, "${str.statusDownloadStartPrefix} ${job.platform.displayName}...")
                ensureFfmpegReady()

                val editConfig = job.editConfig?.takeIf { it.isApplied }
                val useRawAudioForEdit = job.outputFormat == OutputFormat.MP3 && editConfig != null
                val downloadCeilingPct = if (editConfig != null) 70f else 92f
                var lastError: Throwable? = null
                var succeeded = false

                // Stage 1: Fast path via default client (or cached default-client info.json if available)
                val stage1Request = buildDownloadRequest(
                    job = job,
                    outTemplate = outTemplate,
                    infoJsonPath = cachedInfoFile?.absolutePath,
                    useChunkedHttp = job.platform == PlatformSource.YOUTUBE,
                    youtubePlayerClient = null,
                    useRelaxedFormat = false,
                    skipFixup = useRawAudioForEdit,
                    embedThumbnail = job.outputFormat == OutputFormat.MP3 && job.customThumbnailUriString.isNullOrBlank()
                )

                try {
                    runDownloadExecute(stage1Request, job, downloadCeilingPct, emitProgress)
                    succeeded = true
                } catch (e: Throwable) {
                    if (shouldAbortStageAfterError(e, cancelledJobIds.contains(job.id), currentCoroutineContext())) {
                        throw CancellationException("Unduhan dibatalkan oleh pengguna.")
                    }
                    android.util.Log.w("GrabOxEngine", "Stage 1 download failed: ${e.message}")
                    lastError = e
                }

                // Stage 2: Fresh fast-client recovery without chunked-range header and with relaxed format selection
                if (!succeeded) {
                    checkNotCancelled(job.id)
                    cachedInfoFile?.delete()
                    cleanWorkDirExcept(workDir)
                    emitProgress(highestProgressPct, JobStatus.FETCHING_STREAM, grabOxStringsFor(activeLanguage).statusRefreshingStream)
                    val stage2Request = buildDownloadRequest(
                        job = job,
                        outTemplate = outTemplate,
                        infoJsonPath = null,
                        useChunkedHttp = false,
                        youtubePlayerClient = if (job.platform == PlatformSource.YOUTUBE) FAST_YOUTUBE_CLIENTS else null,
                        useRelaxedFormat = true,
                        skipFixup = useRawAudioForEdit,
                        embedThumbnail = job.outputFormat == OutputFormat.MP3 && job.customThumbnailUriString.isNullOrBlank()
                    )
                    try {
                        runDownloadExecute(stage2Request, job, downloadCeilingPct, emitProgress)
                        succeeded = true
                    } catch (e: Throwable) {
                        if (shouldAbortStageAfterError(e, cancelledJobIds.contains(job.id), currentCoroutineContext())) {
                            throw CancellationException("Unduhan dibatalkan oleh pengguna.")
                        }
                        android.util.Log.w("GrabOxEngine", "Stage 2 download failed: ${e.message}")
                        lastError = e
                    }
                }

                // Stage 3: Fallback using alternate web_safari/mweb/tv clients and skipping thumbnail embed if MP3
                if (!succeeded) {
                    checkNotCancelled(job.id)
                    cleanWorkDirExcept(workDir)
                    val stage3Str = grabOxStringsFor(activeLanguage)
                    emitProgress(
                        highestProgressPct,
                        JobStatus.DOWNLOADING,
                        if (job.outputFormat == OutputFormat.MP3) stage3Str.statusFallbackMp3 else stage3Str.statusFallbackVideo
                    )
                    val stage3Request = buildDownloadRequest(
                        job = job,
                        outTemplate = outTemplate,
                        infoJsonPath = null,
                        useChunkedHttp = false,
                        youtubePlayerClient = if (job.platform == PlatformSource.YOUTUBE) ALT_YOUTUBE_CLIENTS else null,
                        useRelaxedFormat = true,
                        skipFixup = useRawAudioForEdit,
                        embedThumbnail = false
                    )
                    runDownloadExecute(stage3Request, job, downloadCeilingPct, emitProgress)
                    succeeded = true
                }

                if (!succeeded) {
                    throw lastError ?: IOException("Gagal menyelesaikan unduhan media.")
                }

                checkNotCancelled(job.id)
                val expectedExt = job.outputFormat.extension
                val rawProducedFile = if (useRawAudioForEdit) {
                    findNewestDownloadArtifact(workDir)
                        ?: throw IOException("Berkas audio mentah tidak ditemukan setelah mengunduh.")
                } else {
                    workDir.listFiles()
                        ?.filter { it.isFile && it.length() > 0L && it.extension.equals(expectedExt, ignoreCase = true) }
                        ?.maxByOrNull { it.lastModified() }
                        ?: throw IOException("Berkas hasil .$expectedExt tidak ditemukan setelah FFmpeg selesai.")
                }

                val editedFile = if (editConfig != null) {
                    applyMediaEdits(
                        jobId = job.id,
                        inputFile = rawProducedFile,
                        outputFormat = job.outputFormat,
                        editConfig = editConfig,
                        audioKbps = job.audioBitrate?.kbps ?: 320,
                        title = job.title,
                        artist = job.creator,
                        embedMp4FastStart = job.customThumbnailUriString.isNullOrBlank(),
                        editStartPct = maxOf(highestProgressPct, downloadCeilingPct),
                        workDir = workDir,
                        onProgress = emitProgress
                    )
                } else {
                    rawProducedFile
                }

                checkNotCancelled(job.id)
                val mp4MetadataAlreadyEmbedded = job.outputFormat == OutputFormat.MP4 &&
                    editConfig != null &&
                    editedFile != rawProducedFile &&
                    job.customThumbnailUriString.isNullOrBlank()
                if (mp4MetadataAlreadyEmbedded) {
                    editedFile
                } else {
                    applyCustomMetadataTags(
                        inputFile = editedFile,
                        title = job.title,
                        artist = job.creator,
                        outputFormat = job.outputFormat,
                        thumbnailUrl = job.thumbnailUrl,
                        customThumbnailUriString = job.customThumbnailUriString,
                        workDir = workDir
                    )
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
        } finally {
            cancelledJobIds.remove(job.id)
        }
    }

    internal enum class Mp3CoverStatus {
        MISSING,
        NEEDS_NORMALIZATION,
        VALID_BASELINE_JPEG
    }

    internal data class PreviewStreams(
        val audioUrl: String? = null,
        val videoUrl: String? = null,
        val companionAudioUrl: String? = null,
        val headers: Map<String, String> = emptyMap(),
        val videoCandidates: List<PreviewStreamCandidate> = emptyList(),
        val audioCandidates: List<PreviewStreamCandidate> = emptyList()
    )

    private fun resolveFfmpegEnv(): Pair<File, String>? {
        val ffmpegBin = File(appContext.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        if (!ffmpegBin.exists()) return null
        val packagesDir = File(appContext.noBackupFilesDir, "youtubedl-android/packages")
        val ldLibPath = listOf(
            File(packagesDir, "python/usr/lib"),
            File(packagesDir, "ffmpeg/usr/lib"),
            File(packagesDir, "aria2c/usr/lib")
        ).joinToString(":") { it.absolutePath }
        return ffmpegBin to ldLibPath
    }

    private fun findNewestDownloadArtifact(workDir: File): File? {
        return workDir.listFiles()
            ?.filter { isDownloadMediaArtifact(it) }
            ?.maxByOrNull { it.lastModified() }
    }

    private suspend fun applyMediaEdits(
        jobId: String,
        inputFile: File,
        outputFormat: OutputFormat,
        editConfig: MediaEditConfig,
        audioKbps: Int,
        title: String,
        artist: String,
        embedMp4FastStart: Boolean,
        editStartPct: Float,
        workDir: File,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ): File {
        var localHighPct = editStartPct.coerceIn(0f, 99f)
        val emitEditProgress: (Float, String) -> Unit = { pct, detail ->
            val safePct = maxOf(localHighPct, pct.coerceIn(localHighPct, 99f))
            localHighPct = safePct
            onProgress(safePct, JobStatus.PROCESSING_FFMPEG, detail)
        }
        val editSpanTotal = (99f - localHighPct).coerceAtLeast(1f)

        ensureFfmpegReady()
        var (ffmpegBin, ldLibPath) = resolveFfmpegEnv()
            ?: throw IOException("Komponen FFmpeg tidak tersedia untuk memproses edit.")

        var actualDurationMs = probeMediaDurationMs(ffmpegBin, ldLibPath, inputFile)
        if (actualDurationMs <= 0L) {
            ensureFfmpegReady(forceVerifyProbe = true)
            resolveFfmpegEnv()?.let { (repairedBin, repairedLd) ->
                ffmpegBin = repairedBin
                ldLibPath = repairedLd
            }
            actualDurationMs = probeMediaDurationMs(ffmpegBin, ldLibPath, inputFile)
        }
        val norm = editConfig.normalized(actualDurationMs)
        val needsTrim = norm.hasTrim(actualDurationMs)
        val needsAudioFx = norm.hasAudioEffects()

        return when (outputFormat) {
            OutputFormat.MP3 -> {
                if (!needsTrim && !needsAudioFx && inputFile.extension.equals("mp3", ignoreCase = true)) {
                    return inputFile
                }
                val mp3Detail = if (activeLanguage == AppLanguage.ENG) {
                    "Trimming & processing MP3 audio ($audioKbps kbps)..."
                } else {
                    "Memangkas & memproses audio MP3 ($audioKbps kbps)..."
                }
                val expectedOutDurMs = norm.effectiveClipDurationMs(actualDurationMs).takeIf { it > 0L } ?: actualDurationMs
                val stageStartPct = localHighPct
                emitEditProgress(stageStartPct, mp3Detail)
                val outMp3 = File(workDir, "edited_${System.currentTimeMillis()}.mp3")
                val progressCb: (Float, Long?) -> Unit = { frac, etaSec ->
                    val lang = activeLanguage
                    val base = if (lang == AppLanguage.ENG) {
                        "Trimming & processing MP3 audio"
                    } else {
                        "Memangkas & memproses audio MP3"
                    }
                    val rawPct = (stageStartPct + frac.coerceIn(0f, 1f) * editSpanTotal).coerceIn(stageStartPct, 99f)
                    val safePct = maxOf(localHighPct, rawPct)
                    val etaSuffix = etaSec?.takeIf { it > 0L }?.let { " • ${formatCompactEta(it, lang)}" }.orEmpty()
                    emitEditProgress(safePct, String.format(Locale.US, "%s %.0f%%%s", base, safePct, etaSuffix))
                }
                val primaryCmd = buildAudioEditCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    inputFile = inputFile,
                    outputFile = outMp3,
                    edit = norm,
                    actualDurationMs = actualDurationMs,
                    audioKbps = audioKbps,
                    useCompatMode = false
                )
                val primaryRes = runCancellableFfmpegCommand(
                    jobId = jobId,
                    cmd = primaryCmd,
                    ldLibPath = ldLibPath,
                    expectedOutput = outMp3,
                    expectedDurationMs = expectedOutDurMs,
                    onFfmpegProgress = progressCb
                )
                if (!primaryRes.succeeded) {
                    outMp3.delete()
                    checkNotCancelled(jobId)
                    ensureFfmpegReady(forceVerifyProbe = true)
                    resolveFfmpegEnv()?.let { (repairedBin, repairedLd) ->
                        ffmpegBin = repairedBin
                        ldLibPath = repairedLd
                    }
                    val compatCmd = buildAudioEditCommand(
                        ffmpegBin = ffmpegBin.absolutePath,
                        inputFile = inputFile,
                        outputFile = outMp3,
                        edit = norm,
                        actualDurationMs = actualDurationMs,
                        audioKbps = audioKbps,
                        useCompatMode = true
                    )
                    val compatRes = runCancellableFfmpegCommand(
                        jobId = jobId,
                        cmd = compatCmd,
                        ldLibPath = ldLibPath,
                        expectedOutput = outMp3,
                        expectedDurationMs = expectedOutDurMs,
                        onFfmpegProgress = progressCb
                    )
                    if (!compatRes.succeeded) {
                        outMp3.delete()
                        checkNotCancelled(jobId)
                        val reason = compatRes.errorSummary.ifBlank { primaryRes.errorSummary }
                        val suffix = if (reason.isNotBlank()) " ($reason)" else ""
                        throw IOException("FFmpeg gagal memproses edit audio MP3$suffix.")
                    }
                }
                inputFile.delete()
                outMp3
            }
            OutputFormat.MP4 -> {
                if (!needsTrim && !needsAudioFx) {
                    return inputFile
                }
                val mp4Detail = if (activeLanguage == AppLanguage.ENG) {
                    "Trimming & processing MP4 video..."
                } else {
                    "Memangkas & memproses video MP4..."
                }
                val editBasePct = localHighPct
                emitEditProgress(editBasePct, mp4Detail)
                var currentFile = inputFile
                val expectedClipDurMs = norm.effectiveClipDurationMs(actualDurationMs).takeIf { it > 0L } ?: actualDurationMs
                val willRunAudioFx = needsAudioFx && hasAudioStream(ffmpegBin, ldLibPath, currentFile)
                val trimSpanPct = if (willRunAudioFx) editSpanTotal * 0.28f else editSpanTotal
                if (needsTrim) {
                    val trimmedFile = File(workDir, "trim_mp4_${System.currentTimeMillis()}.mp4")
                    val clipDurMs = norm.effectiveClipDurationMs(actualDurationMs)
                    val trimCmd = buildVideoTrimCopyCommand(
                        ffmpegBin = ffmpegBin.absolutePath,
                        inputFile = currentFile,
                        outputFile = trimmedFile,
                        trimStartMs = norm.trimStartMs,
                        clipDurationMs = clipDurMs,
                        writeFastStart = !willRunAudioFx && embedMp4FastStart,
                        title = if (!willRunAudioFx) title else null,
                        artist = if (!willRunAudioFx) artist else null
                    )
                    val stageBasePct = editBasePct
                    val trimRes = runCancellableFfmpegCommand(
                        jobId = jobId,
                        cmd = trimCmd,
                        ldLibPath = ldLibPath,
                        expectedOutput = trimmedFile,
                        expectedDurationMs = expectedClipDurMs
                    ) { frac, etaSec ->
                        val lang = activeLanguage
                        val base = if (lang == AppLanguage.ENG) {
                            "Trimming & processing MP4 video"
                        } else {
                            "Memangkas & memproses video MP4"
                        }
                        val rawPct = (stageBasePct + frac.coerceIn(0f, 1f) * trimSpanPct).coerceIn(stageBasePct, 99f)
                        val safePct = maxOf(localHighPct, rawPct)
                        val etaSuffix = etaSec?.takeIf { it > 0L }?.let { " • ${formatCompactEta(it, lang)}" }.orEmpty()
                        emitEditProgress(safePct, String.format(Locale.US, "%s %.0f%%%s", base, safePct, etaSuffix))
                    }
                    if (!trimRes.succeeded) {
                        trimmedFile.delete()
                        checkNotCancelled(jobId)
                        val suffix = trimRes.errorSummary.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
                        throw IOException("FFmpeg gagal memangkas edit video MP4$suffix.")
                    }
                    if (currentFile != trimmedFile) currentFile.delete()
                    currentFile = trimmedFile
                }

                if (willRunAudioFx && hasAudioStream(ffmpegBin, ldLibPath, currentFile)) {
                    checkNotCancelled(jobId)
                    // Probe trimmed output duration so keyframe-snapped end aligns with fade-out
                    val currentDurMs = probeMediaDurationMs(ffmpegBin, ldLibPath, currentFile)
                        .takeIf { it > 0L }
                        ?: norm.effectiveClipDurationMs(actualDurationMs)
                    val fxFile = File(workDir, "fx_mp4_${System.currentTimeMillis()}.mp4")
                    val stageBasePct = maxOf(localHighPct, if (needsTrim) editBasePct + trimSpanPct else editBasePct)
                    val stageSpanPct = (99f - stageBasePct).coerceAtLeast(1f)
                    val fxProgressCb: (Float, Long?) -> Unit = { frac, etaSec ->
                        val lang = activeLanguage
                        val base = if (lang == AppLanguage.ENG) {
                            "Trimming & processing MP4 video"
                        } else {
                            "Memangkas & memproses video MP4"
                        }
                        val rawPct = (stageBasePct + frac.coerceIn(0f, 1f) * stageSpanPct).coerceIn(stageBasePct, 99f)
                        val safePct = maxOf(localHighPct, rawPct)
                        val etaSuffix = etaSec?.takeIf { it > 0L }?.let { " • ${formatCompactEta(it, lang)}" }.orEmpty()
                        emitEditProgress(safePct, String.format(Locale.US, "%s %.0f%%%s", base, safePct, etaSuffix))
                    }
                    val fxCmd = buildVideoAudioEffectsCommand(
                        ffmpegBin = ffmpegBin.absolutePath,
                        inputFile = currentFile,
                        outputFile = fxFile,
                        fadeInSeconds = norm.fadeInSeconds,
                        fadeOutSeconds = norm.fadeOutSeconds,
                        volumePercent = norm.volumePercent,
                        clipDurationMs = currentDurMs,
                        useCompatMode = false,
                        writeFastStart = embedMp4FastStart,
                        title = title,
                        artist = artist
                    )
                    val fxRes = runCancellableFfmpegCommand(
                        jobId = jobId,
                        cmd = fxCmd,
                        ldLibPath = ldLibPath,
                        expectedOutput = fxFile,
                        expectedDurationMs = currentDurMs,
                        onFfmpegProgress = fxProgressCb
                    )
                    if (!fxRes.succeeded) {
                        fxFile.delete()
                        checkNotCancelled(jobId)
                        ensureFfmpegReady(forceVerifyProbe = true)
                        resolveFfmpegEnv()?.let { (repairedBin, repairedLd) ->
                            ffmpegBin = repairedBin
                            ldLibPath = repairedLd
                        }
                        val compatFxCmd = buildVideoAudioEffectsCommand(
                            ffmpegBin = ffmpegBin.absolutePath,
                            inputFile = currentFile,
                            outputFile = fxFile,
                            fadeInSeconds = norm.fadeInSeconds,
                            fadeOutSeconds = norm.fadeOutSeconds,
                            volumePercent = norm.volumePercent,
                            clipDurationMs = currentDurMs,
                            useCompatMode = true,
                            writeFastStart = embedMp4FastStart,
                            title = title,
                            artist = artist
                        )
                        val compatFxRes = runCancellableFfmpegCommand(
                            jobId = jobId,
                            cmd = compatFxCmd,
                            ldLibPath = ldLibPath,
                            expectedOutput = fxFile,
                            expectedDurationMs = currentDurMs,
                            onFfmpegProgress = fxProgressCb
                        )
                        if (!compatFxRes.succeeded) {
                            fxFile.delete()
                            checkNotCancelled(jobId)
                            val reason = compatFxRes.errorSummary.ifBlank { fxRes.errorSummary }
                            val suffix = if (reason.isNotBlank()) " ($reason)" else ""
                            throw IOException("FFmpeg gagal memproses efek edit audio pada MP4$suffix.")
                        }
                    }
                    if (currentFile != fxFile) currentFile.delete()
                    currentFile = fxFile
                }
                currentFile
            }
            OutputFormat.JPG -> inputFile
        }
    }

    private fun probeMediaDurationMs(ffmpegBin: File, ldLibPath: String, file: File): Long {
        val mmrDuration = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.takeIf { it > 0L }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
        if (mmrDuration != null && mmrDuration > 0L) return mmrDuration

        val infoOut = runProcessWithTimeout(
            cmd = listOf(ffmpegBin.absolutePath, "-hide_banner", "-i", file.absolutePath),
            ldLibPath = ldLibPath,
            timeoutSeconds = 12L
        ).second

        return parseFfmpegDurationMs(infoOut)
    }

    private fun hasAudioStream(ffmpegBin: File, ldLibPath: String, file: File): Boolean {
        val infoOut = runProcessWithTimeout(
            cmd = listOf(ffmpegBin.absolutePath, "-hide_banner", "-i", file.absolutePath),
            ldLibPath = ldLibPath,
            timeoutSeconds = 12L
        ).second
        return infoOut.contains("Audio:")
    }

    private data class FfmpegExecResult(
        val succeeded: Boolean,
        val errorSummary: String = ""
    )

    private fun runCancellableFfmpegCommand(
        jobId: String,
        cmd: List<String>,
        ldLibPath: String,
        expectedOutput: File,
        expectedDurationMs: Long = 0L,
        onFfmpegProgress: ((fraction: Float, etaSeconds: Long?) -> Unit)? = null
    ): FfmpegExecResult {
        if (cancelledJobIds.contains(jobId)) return FfmpegExecResult(false, "cancelled")
        return runCatching {
            val process = ProcessBuilder(cmd).apply {
                environment()["LD_LIBRARY_PATH"] = ldLibPath
                redirectErrorStream(true)
            }.start()
            activeFfmpegProcesses[jobId] = process
            try {
                val tailBuffer = StringBuilder()
                val lineBuf = StringBuilder()
                val startedMs = System.currentTimeMillis()
                var detectedDurationMs = expectedDurationMs
                var maxFrac = 0f
                var smoothedEtaSec = -1.0
                var lastEmitMs = 0L
                process.inputStream.bufferedReader().use { reader ->
                    val charBuf = CharArray(256)
                    while (true) {
                        val read = reader.read(charBuf)
                        if (read < 0) break
                        for (i in 0 until read) {
                            val ch = charBuf[i]
                            if (ch == '\n' || ch == '\r') {
                                if (lineBuf.isNotEmpty()) {
                                    val line = lineBuf.toString()
                                    lineBuf.setLength(0)
                                    if (tailBuffer.length > 2048) {
                                        tailBuffer.delete(0, tailBuffer.length - 1024)
                                    }
                                    tailBuffer.append(line).append('\n')
                                    if (detectedDurationMs <= 0L) {
                                        val parsedDur = parseFfmpegDurationMs(line)
                                        if (parsedDur > 0L) detectedDurationMs = parsedDur
                                    }
                                    if (onFfmpegProgress != null && detectedDurationMs > 0L) {
                                        val curTimeMs = parseFfmpegTimeMs(line)
                                        val now = System.currentTimeMillis()
                                        if (curTimeMs != null && curTimeMs > 0L && (now - lastEmitMs) >= 220L) {
                                            lastEmitMs = now
                                            val rawFrac = (curTimeMs.toDouble() / detectedDurationMs.toDouble())
                                                .toFloat()
                                                .coerceIn(0f, 1f)
                                            maxFrac = maxOf(maxFrac, rawFrac)
                                            val elapsedSec = ((now - startedMs) / 1000.0).coerceAtLeast(0.4)
                                            val etaSec = if (maxFrac >= 0.03f && maxFrac < 0.99f) {
                                                val rawEta = ((1.0 - maxFrac) / (maxFrac / elapsedSec)).coerceIn(1.0, 3599.0)
                                                smoothedEtaSec = if (smoothedEtaSec <= 0.0) {
                                                    rawEta
                                                } else {
                                                    (0.72 * smoothedEtaSec) + (0.28 * rawEta)
                                                }
                                                kotlin.math.round(smoothedEtaSec).toLong().coerceIn(1L, 3599L)
                                            } else {
                                                null
                                            }
                                            onFfmpegProgress(maxFrac, etaSec)
                                        }
                                    }
                                }
                            } else {
                                lineBuf.append(ch)
                            }
                        }
                    }
                }
                if (lineBuf.isNotEmpty()) {
                    tailBuffer.append(lineBuf.toString())
                }
                val exitCode = process.waitFor()
                val ok = exitCode == 0 && expectedOutput.exists() && expectedOutput.length() > 0L
                val tailStr = tailBuffer.toString()
                if (!ok) {
                    android.util.Log.w("GrabOxEngine", "FFmpeg edit exited ($exitCode): ${tailStr.takeLast(600)}")
                    FfmpegExecResult(false, summarizeFfmpegFailureTail(tailStr, exitCode))
                } else {
                    FfmpegExecResult(true)
                }
            } finally {
                activeFfmpegProcesses.remove(jobId, process)
            }
        }.getOrElse { err ->
            FfmpegExecResult(false, err.message.orEmpty().take(120))
        }
    }

    internal data class RawFormatInfo(
        val formatId: String,
        val ext: String,
        val vcodec: String,
        val acodec: String,
        val height: Int,
        val fps: Int,
        val exactBytes: Long? = null,
        val approxBytes: Long? = null
    )

    internal data class RawPreviewCandidate(
        val url: String,
        val formatId: String,
        val ext: String,
        val vcodec: String,
        val acodec: String,
        val height: Int,
        val abr: Double = 0.0,
        val tbr: Double = 0.0,
        val isProgressive: Boolean = true,
        val isHls: Boolean = false,
        val language: String = "",
        val formatNote: String = "",
        val languagePreference: Int = Int.MIN_VALUE,
        val headers: Map<String, String> = emptyMap()
    )

    private fun stageCustomThumbnailFile(
        uriString: String?,
        ffmpegBin: File,
        ldLibPath: String,
        workDir: File
    ): File? {
        val rawStr = uriString?.takeIf { it.isNotBlank() } ?: return null
        val uri = runCatching { Uri.parse(rawStr) }.getOrNull() ?: return null
        if (!uri.scheme.equals("content", ignoreCase = true)) return null

        val rawTemp = File(workDir, "gallery_cover_raw_${System.currentTimeMillis()}.tmp")
        val normOut = File(workDir, "gallery_cover_norm_${System.currentTimeMillis()}.jpg")
        return try {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                rawTemp.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > 12L * 1024L * 1024L) {
                            throw IOException("Ukuran gambar galeri melebihi 12 MB.")
                        }
                        out.write(buf, 0, read)
                    }
                }
            } ?: return null

            if (!rawTemp.exists() || rawTemp.length() == 0L) return null
            val normCmd = buildCoverNormalizationCommand(
                ffmpegBin = ffmpegBin.absolutePath,
                sourceFile = rawTemp,
                stripAudioStream = false,
                outputCoverFile = normOut
            )
            if (runFfmpegCommand(normCmd, ldLibPath, normOut)) {
                normOut
            } else {
                normOut.delete()
                null
            }
        } catch (_: Throwable) {
            normOut.delete()
            null
        } finally {
            rawTemp.delete()
        }
    }

    private fun applyCustomMetadataTags(
        inputFile: File,
        title: String,
        artist: String,
        outputFormat: OutputFormat,
        thumbnailUrl: String?,
        customThumbnailUriString: String? = null,
        workDir: File
    ): File {
        val (ffmpegBin, ldLibPath) = resolveFfmpegEnv() ?: return inputFile
        val localCustomCover = stageCustomThumbnailFile(customThumbnailUriString, ffmpegBin, ldLibPath, workDir)

        if (outputFormat == OutputFormat.MP4) {
            if (localCustomCover != null) {
                val coverTagged = File(workDir, "tagged_cover_${System.currentTimeMillis()}.mp4")
                val coverCmd = buildMp4MetadataAndCoverCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    inputVideo = inputFile,
                    coverImage = localCustomCover,
                    title = title,
                    artist = artist,
                    outputFile = coverTagged
                )
                if (runFfmpegCommand(coverCmd, ldLibPath, coverTagged)) {
                    localCustomCover.delete()
                    inputFile.delete()
                    return coverTagged
                }
                coverTagged.delete()
            }
            localCustomCover?.delete()
            val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp4")
            val cmd = listOf(
                ffmpegBin.absolutePath,
                "-nostdin",
                "-y",
                "-i", inputFile.absolutePath,
                "-map", "0",
                "-c", "copy",
                "-movflags", "+faststart",
                "-metadata", "title=$title",
                "-metadata", "artist=$artist",
                taggedFile.absolutePath
            )
            return if (runFfmpegCommand(cmd, ldLibPath, taggedFile)) {
                inputFile.delete()
                taggedFile
            } else {
                taggedFile.delete()
                inputFile
            }
        }

        val albumTag = title.ifBlank { inputFile.nameWithoutExtension }
        val coverStatus = inspectMp3CoverStatus(inputFile)
        var downloadedCover: File? = null
        var normalizedCover: File? = null

        try {
            if (localCustomCover != null) {
                val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp3")
                val cmd = buildMp3MetadataCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    inputAudio = inputFile,
                    externalCover = localCustomCover,
                    includeAttachedCover = true,
                    title = title,
                    artist = artist,
                    album = albumTag,
                    outputFile = taggedFile
                )
                if (runFfmpegCommand(cmd, ldLibPath, taggedFile)) {
                    inputFile.delete()
                    return taggedFile
                }
                taggedFile.delete()
            }

            if (coverStatus == Mp3CoverStatus.VALID_BASELINE_JPEG) {
                val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp3")
                val cmd = buildMp3MetadataCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    inputAudio = inputFile,
                    externalCover = null,
                    includeAttachedCover = true,
                    title = title,
                    artist = artist,
                    album = albumTag,
                    outputFile = taggedFile
                )
                if (runFfmpegCommand(cmd, ldLibPath, taggedFile)) {
                    inputFile.delete()
                    return taggedFile
                }
                taggedFile.delete()
            }

            if (coverStatus == Mp3CoverStatus.NEEDS_NORMALIZATION) {
                val normTarget = File(workDir, "cover_norm_${System.currentTimeMillis()}.jpg")
                val normCmd = buildCoverNormalizationCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    sourceFile = inputFile,
                    stripAudioStream = true,
                    outputCoverFile = normTarget
                )
                if (runFfmpegCommand(normCmd, ldLibPath, normTarget)) {
                    normalizedCover = normTarget
                    val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp3")
                    val cmd = buildMp3MetadataCommand(
                        ffmpegBin = ffmpegBin.absolutePath,
                        inputAudio = inputFile,
                        externalCover = normTarget,
                        includeAttachedCover = true,
                        title = title,
                        artist = artist,
                        album = albumTag,
                        outputFile = taggedFile
                    )
                    if (runFfmpegCommand(cmd, ldLibPath, taggedFile)) {
                        inputFile.delete()
                        return taggedFile
                    }
                    taggedFile.delete()
                } else {
                    normTarget.delete()
                }
            }

            downloadedCover = downloadCoverImageToTemp(thumbnailUrl, workDir)
            if (downloadedCover != null) {
                val normTarget = File(workDir, "cover_ext_${System.currentTimeMillis()}.jpg")
                val normCmd = buildCoverNormalizationCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    sourceFile = downloadedCover,
                    stripAudioStream = false,
                    outputCoverFile = normTarget
                )
                val preparedCover = if (runFfmpegCommand(normCmd, ldLibPath, normTarget)) {
                    normalizedCover = normTarget
                    normTarget
                } else {
                    normTarget.delete()
                    downloadedCover
                }
                val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp3")
                val cmd = buildMp3MetadataCommand(
                    ffmpegBin = ffmpegBin.absolutePath,
                    inputAudio = inputFile,
                    externalCover = preparedCover,
                    includeAttachedCover = true,
                    title = title,
                    artist = artist,
                    album = albumTag,
                    outputFile = taggedFile
                )
                if (runFfmpegCommand(cmd, ldLibPath, taggedFile)) {
                    inputFile.delete()
                    return taggedFile
                }
                taggedFile.delete()
            }

            // Final audio-only metadata tag pass when no valid cover source succeeded
            val taggedFile = File(workDir, "tagged_${System.currentTimeMillis()}.mp3")
            val audioOnlyCmd = buildMp3MetadataCommand(
                ffmpegBin = ffmpegBin.absolutePath,
                inputAudio = inputFile,
                externalCover = null,
                includeAttachedCover = coverStatus != Mp3CoverStatus.MISSING,
                title = title,
                artist = artist,
                album = albumTag,
                outputFile = taggedFile
            )
            return if (runFfmpegCommand(audioOnlyCmd, ldLibPath, taggedFile)) {
                inputFile.delete()
                taggedFile
            } else {
                taggedFile.delete()
                inputFile
            }
        } finally {
            localCustomCover?.delete()
            normalizedCover?.delete()
            downloadedCover?.delete()
        }
    }

    private fun runFfmpegCommand(
        cmd: List<String>,
        ldLibPath: String,
        expectedOutput: File
    ): Boolean {
        val (exitCode, _) = runProcessWithTimeout(cmd = cmd, ldLibPath = ldLibPath, timeoutSeconds = 90L)
        return exitCode == 0 && expectedOutput.exists() && expectedOutput.length() > 0L
    }

    private fun runProcessWithTimeout(
        cmd: List<String>,
        ldLibPath: String?,
        timeoutSeconds: Long
    ): Pair<Int, String> {
        return runCatching {
            val process = ProcessBuilder(cmd).apply {
                if (!ldLibPath.isNullOrBlank()) {
                    environment()["LD_LIBRARY_PATH"] = ldLibPath
                }
                redirectErrorStream(true)
            }.start()
            val outBuffer = StringBuilder(4096)
            val readerThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { reader ->
                        val chunk = CharArray(2048)
                        while (true) {
                            val read = reader.read(chunk)
                            if (read <= 0) break
                            if (outBuffer.length < 64_000) {
                                outBuffer.append(chunk, 0, minOf(read, 64_000 - outBuffer.length))
                            }
                        }
                    }
                }
            }.apply {
                isDaemon = true
                start()
            }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(300L)
                return@runCatching -1 to outBuffer.toString()
            }
            readerThread.join(500L)
            process.exitValue() to outBuffer.toString()
        }.getOrDefault(-1 to "")
    }

    private fun downloadCoverImageToTemp(urlString: String?, workDir: File): File? {
        val initialUrl = urlString?.takeIf { AudioWaveformExtractor.isSafeHttpsStreamUrl(it) } ?: return null
        val rawFile = File(workDir, "cover_dl_${System.currentTimeMillis()}.tmp")
        return runCatching {
            var currentUrl: String = initialUrl
            var connection: HttpURLConnection? = null
            try {
                repeat(4) { hop ->
                    if (!AudioWaveformExtractor.isSafeHttpsStreamUrl(currentUrl)) return@runCatching null
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 10_000
                        readTimeout = 10_000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    connection = conn
                    val code = conn.responseCode
                    if (code in 300..399 && hop < 3) {
                        val nextLoc = conn.getHeaderField("Location").orEmpty()
                        conn.disconnect()
                        if (nextLoc.isBlank()) return@runCatching null
                        currentUrl = runCatching { URI(currentUrl).resolve(nextLoc).toString() }.getOrElse { return@runCatching null }
                    } else if (code in 200..299) {
                        BufferedInputStream(conn.inputStream).use { input ->
                            rawFile.outputStream().use { out ->
                                val buf = ByteArray(16 * 1024)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buf)
                                    if (read <= 0) break
                                    total += read
                                    if (total > MAX_COVER_DOWNLOAD_BYTES) {
                                        throw IOException("Cover thumbnail terlalu besar.")
                                    }
                                    out.write(buf, 0, read)
                                }
                            }
                        }
                        if (!rawFile.exists() || rawFile.length() == 0L) {
                            rawFile.delete()
                            return@runCatching null
                        }
                        val header = ByteArray(12)
                        val headerRead = rawFile.inputStream().use { it.read(header) }
                        val ext = sniffImageExtensionFromBytes(header, headerRead)
                        if (ext == null) {
                            rawFile.delete()
                            return@runCatching null
                        }
                        val taggedCover = File(workDir, "cover_dl_${System.currentTimeMillis()}$ext")
                        return@runCatching if (rawFile.renameTo(taggedCover)) taggedCover else rawFile
                    } else {
                        return@runCatching null
                    }
                }
                null
            } finally {
                connection?.disconnect()
            }
        }.onFailure {
            rawFile.delete()
        }.getOrNull()
    }

    private fun inspectMp3CoverStatus(mp3File: File): Mp3CoverStatus {
        if (!mp3File.exists() || mp3File.length() < 10L) return Mp3CoverStatus.MISSING
        return runCatching {
            mp3File.inputStream().use { input ->
                val header = ByteArray(10)
                if (input.read(header) < 10) return@use Mp3CoverStatus.MISSING
                if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
                    return@use Mp3CoverStatus.MISSING
                }
                val tagSize = decodeSynchsafeInt(header, 6)
                val totalToRead = minOf(tagSize.toLong() + 10L, MAX_ID3_INSPECT_BYTES.toLong()).toInt()
                if (totalToRead <= 10) return@use Mp3CoverStatus.MISSING
                val full = ByteArray(totalToRead)
                System.arraycopy(header, 0, full, 0, 10)
                var offset = 10
                while (offset < totalToRead) {
                    val r = input.read(full, offset, totalToRead - offset)
                    if (r <= 0) break
                    offset += r
                }
                inspectMp3CoverBytes(full.copyOf(offset))
            }
        }.getOrDefault(Mp3CoverStatus.MISSING)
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
        youtubePlayerClient: String?,
        useRelaxedFormat: Boolean,
        skipFixup: Boolean,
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
            addOption("--ignore-config")
            addOption("--no-warnings")
            addOption("--no-exec")
            addOption("--no-mtime")
            addOption("--concurrent-fragments", 4)
            if (useChunkedHttp) {
                addOption("--http-chunk-size", "10M")
            }
            if (!youtubePlayerClient.isNullOrBlank() && infoJsonPath == null) {
                addOption("--extractor-args", "youtube:player_client=$youtubePlayerClient")
            }
            if (job.platform == PlatformSource.YOUTUBE && infoJsonPath == null) {
                resolveQuickJsRuntimeArg()?.let { addOption("--js-runtimes", it) }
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
                    val isEditRawAudio = job.editConfig?.isApplied == true
                    val kbps = job.audioBitrate?.kbps ?: 320
                    addOption(
                        "-f",
                        if (useRelaxedFormat) {
                            "bestaudio[ext=m4a]/bestaudio/best[height<=720]/best"
                        } else if (isEditRawAudio) {
                            // Prefer 44.1 kHz m4a to avoid unnecessary sample-rate conversion when encoding MP3 edits
                            "bestaudio[ext=m4a]/bestaudio[acodec^=opus]/bestaudio/best[height<=720]/best"
                        } else {
                            "bestaudio/best[height<=720]/best"
                        }
                    )
                    if (isEditRawAudio && skipFixup) {
                        addOption("--fixup", "never")
                    }
                    if (!isEditRawAudio) {
                        addOption("-x")
                        addOption("--audio-format", "mp3")
                        addOption("--audio-quality", "${kbps}K")
                        // Enforce MPEG-1 Layer III sample rate (44.1 kHz) so low-sample-rate clips never clamp at 160 kbps
                        addOption("--postprocessor-args", "ExtractAudio+ffmpeg:-ar 44100")
                        addOption("--embed-metadata")
                        if (embedThumbnail) {
                            addOption("--embed-thumbnail")
                            addOption("--convert-thumbnails", "jpg")
                        }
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
                OutputFormat.JPG -> Unit
            }
        }
    }

    private fun runDownloadExecute(
        request: YoutubeDLRequest,
        job: DownloadJob,
        downloadCeilingPct: Float,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ) {
        val startedMs = System.currentTimeMillis()
        var passIndex = 0
        var maxRawInPass = 0f
        var maxMappedPct = 0f
        var smoothedEtaSec = -1.0

        engineLock.read {
            YoutubeDL.getInstance().execute(request, job.id) { progress, etaSeconds, line ->
                val cleanLine = line.orEmpty().trimStart()
                val isPostProcessing = cleanLine.startsWith("[ExtractAudio]") ||
                    cleanLine.startsWith("[Merger]") ||
                    cleanLine.startsWith("[EmbedThumbnail]") ||
                    cleanLine.startsWith("[Metadata]") ||
                    cleanLine.startsWith("[ThumbnailsConvertor]")

                val lang = activeLanguage
                val str = grabOxStringsFor(lang)
                if (isPostProcessing) {
                    maxMappedPct = maxOf(maxMappedPct, downloadCeilingPct)
                    val detail = when (job.outputFormat) {
                        OutputFormat.MP3 -> if (lang == AppLanguage.ENG) {
                            "Converting MP3 (${job.qualityLabel})..."
                        } else {
                            "Mengonversi MP3 (${job.qualityLabel})..."
                        }
                        OutputFormat.MP4 -> str.statusMergingMp4
                        OutputFormat.JPG -> str.downloadingPhotoDetail
                    }
                    onProgress(maxMappedPct, JobStatus.PROCESSING_FFMPEG, detail)
                } else {
                    if (progress < 0f) {
                        if (maxMappedPct < 0.5f) {
                            onProgress(0f, JobStatus.DOWNLOADING, str.statusConnecting)
                        }
                        return@execute
                    }

                    if (job.outputFormat == OutputFormat.MP4 && passIndex == 0 && progress < 15f && maxRawInPass >= 80f) {
                        passIndex = 1
                        maxRawInPass = progress
                    } else {
                        maxRawInPass = maxOf(maxRawInPass, progress)
                    }

                    val mapped = mapDownloadPassProgress(
                        outputFormat = job.outputFormat,
                        passIndex = passIndex,
                        rawPercent = progress,
                        downloadCeilingPercent = downloadCeilingPct
                    )
                    maxMappedPct = maxOf(maxMappedPct, mapped)

                    val resolvedEtaSec = if (etaSeconds > 0L) {
                        smoothedEtaSec = if (smoothedEtaSec <= 0.0) {
                            etaSeconds.toDouble()
                        } else {
                            (0.68 * smoothedEtaSec) + (0.32 * etaSeconds.toDouble())
                        }
                        kotlin.math.round(smoothedEtaSec).toLong().coerceAtLeast(1L)
                    } else {
                        val elapsedSec = ((System.currentTimeMillis() - startedMs) / 1000.0)
                        if (elapsedSec >= 1.5 && maxMappedPct >= 2f && maxMappedPct < 98.5f) {
                            kotlin.math.round((100.0 - maxMappedPct) / (maxMappedPct / elapsedSec))
                                .toLong()
                                .coerceIn(1L, 35_999L)
                        } else {
                            0L
                        }
                    }

                    val etaLabel = formatCompactEta(resolvedEtaSec, lang)
                    val etaText = if (etaLabel.isNotEmpty()) " • $etaLabel" else ""
                    onProgress(
                        maxMappedPct,
                        JobStatus.DOWNLOADING,
                        String.format(Locale.US, "${str.statusDownloadingPrefix} %.0f%%%s", maxMappedPct, etaText)
                    )
                }
            }
        }
    }

    override fun cancelJob(jobId: String) {
        cancelledJobIds.add(jobId)
        activeFfmpegProcesses.remove(jobId)?.destroyForcibly()
        runCatching {
            YoutubeDL.getInstance().destroyProcessById(jobId)
        }
    }

    override fun cancelMetadataFetch() {
        activeMetaProcessId.getAndSet(null)?.let { processId ->
            runCatching {
                YoutubeDL.getInstance().destroyProcessById(processId)
            }
        }
    }

    override fun getExtractorVersion(): String? {
        val prefVer = runCatching { YoutubeDL.getInstance().version(appContext) }.getOrNull()
            ?.takeIf { it.isNotBlank() }
        if (prefVer != null) return prefVer

        val ytdlpBin = File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
        val probedVer = parseYtdlpZipAppVersion(ytdlpBin)
        if (!probedVer.isNullOrBlank()) {
            runCatching {
                SharedPrefsHelper.update(appContext, "dlpVersion", probedVer)
                SharedPrefsHelper.update(appContext, "dlpVersionName", probedVer)
            }
        }
        return probedVer
    }

    override fun getEngineStatus(): EngineStatusInfo = cachedEngineStatus.get()

    override suspend fun updateExtractor(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized().getOrThrow()
            sessionUpdatedComponents.clear()
            val ytdlpUpdated = performLockSafeYtdlpUpdate(allowLibraryFallback = true)
            val (upstreamBundle, upstreamMedia3) = runCatching {
                checkStableUpstreamComponentVersions()
            }.getOrDefault(null to null)
            markAutoUpdateChecked()
            val snapshot = refreshEngineStatusSnapshot(
                upstreamBundle = upstreamBundle,
                upstreamMedia3 = upstreamMedia3,
                ytdlpOtaUpdated = ytdlpUpdated,
                trackVersionChanges = true
            )
            if (snapshot.updatedComponents.isNotEmpty()) {
                snapshot.updatedComponents.joinToString(", ") { "${it.displayName} v${it.version}" }
            } else {
                snapshot.compactSummaryLabel()
            }
        }
    }

    override suspend fun autoUpdateStableIfNeeded(): Result<Boolean> = withContext(Dispatchers.IO) {
        if (autoUpdateAttempted.get()) {
            return@withContext Result.success(cachedEngineStatus.get().updatedComponents.isNotEmpty())
        }
        val prefs = appContext.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_AUTO_UPDATE_MS, 0L)
        if ((System.currentTimeMillis() - lastCheck) < AUTO_UPDATE_INTERVAL_MS) {
            autoUpdateAttempted.set(true)
            val snap = refreshEngineStatusSnapshot(trackVersionChanges = true)
            return@withContext Result.success(snap.updatedComponents.isNotEmpty())
        }
        autoUpdateAttempted.set(true)
        runCatching {
            ensureInitialized().getOrThrow()
            // Perform remote version checks and binary downloads outside engineLock so Periksa never blocks on writeLock
            val ytdlpUpdated = performLockSafeYtdlpUpdate(allowLibraryFallback = false)
            val (upstreamBundle, upstreamMedia3) = runCatching {
                checkStableUpstreamComponentVersions()
            }.getOrDefault(null to null)
            markAutoUpdateChecked()
            val snap = refreshEngineStatusSnapshot(
                upstreamBundle = upstreamBundle,
                upstreamMedia3 = upstreamMedia3,
                ytdlpOtaUpdated = ytdlpUpdated,
                trackVersionChanges = true
            )
            ytdlpUpdated || snap.updatedComponents.isNotEmpty()
        }
    }

    private class PreparedYtdlpBinary(
        val tag: String,
        val bytes: ByteArray
    )

    private fun performLockSafeYtdlpUpdate(allowLibraryFallback: Boolean): Boolean {
        val currentVersion = getExtractorVersion()
        val latestTag = fetchLatestYtdlpTagFromRedirect()
        if (latestTag != null && currentVersion != null && !AppReleaseChecker.isVersionNewer(latestTag, currentVersion)) {
            return false
        }
        if (latestTag != null) {
            val prepared = downloadVerifiedYtdlpBinary(latestTag)
            if (prepared != null) {
                return engineLock.write {
                    repairMissingNativePackagesLocked()
                    installPreparedYtdlpBinaryLocked(prepared)
                }
            }
        }
        if (!allowLibraryFallback) {
            return false
        }
        return engineLock.write {
            repairMissingNativePackagesLocked()
            val status = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel._STABLE
                )
            }.getOrNull()
            status == YoutubeDL.UpdateStatus.DONE
        }
    }

    private fun downloadVerifiedYtdlpBinary(latestTag: String): PreparedYtdlpBinary? {
        val baseDownloadUrl = "https://github.com/yt-dlp/yt-dlp/releases/download/$latestTag"
        val sumsBytes = downloadAllowedGitHubReleaseBytes(
            initialUrl = "$baseDownloadUrl/SHA2-256SUMS",
            maxBytes = 256 * 1024L
        ) ?: return null
        val expectedSha = parseYtdlpSha256Sums(String(sumsBytes, Charsets.UTF_8)) ?: return null
        val binBytes = downloadAllowedGitHubReleaseBytes(
            initialUrl = "$baseDownloadUrl/yt-dlp",
            maxBytes = MAX_YTDLP_BINARY_BYTES
        ) ?: return null
        if (binBytes.size < 1_000_000 || !looksLikeYtdlpZipApp(binBytes)) {
            return null
        }
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(binBytes)
            .joinToString("") { "%02x".format(it) }
        if (!actualSha.equals(expectedSha, ignoreCase = true)) {
            android.util.Log.w("GrabOxEngine", "Direct yt-dlp SHA-256 mismatch for $latestTag")
            return null
        }
        return PreparedYtdlpBinary(tag = latestTag, bytes = binBytes)
    }

    private fun installPreparedYtdlpBinaryLocked(prepared: PreparedYtdlpBinary): Boolean {
        val currentVersion = getExtractorVersion()
        if (currentVersion != null && !AppReleaseChecker.isVersionNewer(prepared.tag, currentVersion)) {
            return false
        }
        val ytdlpDir = File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp").apply { mkdirs() }
        val targetFile = File(ytdlpDir, "yt-dlp")
        val tempFile = File(ytdlpDir, "yt-dlp.tmp.${System.currentTimeMillis()}")
        return try {
            tempFile.writeBytes(prepared.bytes)
            tempFile.setExecutable(true, false)
            if (targetFile.exists() && !targetFile.delete()) {
                tempFile.delete()
                return false
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                targetFile.setExecutable(true, false)
                tempFile.delete()
            }
            runCatching {
                SharedPrefsHelper.update(appContext, "dlpVersion", prepared.tag)
                SharedPrefsHelper.update(appContext, "dlpVersionName", prepared.tag)
            }
            true
        } catch (_: Throwable) {
            tempFile.delete()
            false
        }
    }

    private fun fetchLatestYtdlpTagFromRedirect(): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(YTDLP_RELEASES_LATEST_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "GrabOx-Android")
            }
            val code = conn.responseCode
            val loc = if (code in 300..399) conn.getHeaderField("Location").orEmpty() else conn.url.toString()
            val candidateTag = loc.substringAfter("/releases/tag/", "").substringBefore('?').substringBefore('/').trim()
            candidateTag.takeIf { ytdlpDateTagRegex.matches(it) }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun downloadAllowedGitHubReleaseBytes(initialUrl: String, maxBytes: Long): ByteArray? {
        var current = initialUrl
        return runCatching {
            repeat(5) { hop ->
                val uri = URI(current)
                val host = uri.host?.lowercase()?.trimEnd('.') ?: return@runCatching null
                if (!uri.scheme.equals("https", ignoreCase = true) || host !in ALLOWED_YTDLP_RELEASE_HOSTS) {
                    return@runCatching null
                }
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10_000
                    readTimeout = 20_000
                    setRequestProperty("User-Agent", "GrabOx-Android")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399 && hop < 4) {
                        val loc = conn.getHeaderField("Location").orEmpty()
                        if (loc.isBlank()) return@runCatching null
                        current = uri.resolve(loc).toString()
                    } else if (code in 200..299) {
                        val contentLen = conn.contentLengthLong
                        if (contentLen > maxBytes) return@runCatching null
                        val out = java.io.ByteArrayOutputStream()
                        BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                            val buf = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                val r = input.read(buf)
                                if (r <= 0) break
                                total += r
                                if (total > maxBytes) return@runCatching null
                                out.write(buf, 0, r)
                            }
                        }
                        return@runCatching out.toByteArray()
                    } else {
                        return@runCatching null
                    }
                } finally {
                    conn.disconnect()
                }
            }
            null
        }.getOrNull()
    }

    private fun areNativePackagesPresent(): Boolean {
        val baseDir = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffLibDir = File(baseDir, "packages/ffmpeg/usr/lib")
        val pyLibDir = File(baseDir, "packages/python/usr/lib")
        val certPem = File(baseDir, "packages/python/usr/etc/tls/cert.pem")
        val ytdlpBin = File(baseDir, "yt-dlp/yt-dlp")
        val binDir = File(appContext.applicationInfo.nativeLibraryDir)
        return File(binDir, "libffmpeg.so").exists() &&
            File(binDir, "libqjs.so").exists() &&
            areFfmpegLibsIntact(ffLibDir) &&
            pyLibDir.listFiles()?.isNotEmpty() == true &&
            certPem.exists() && certPem.length() > 0L &&
            ytdlpBin.exists() && ytdlpBin.length() > 0L
    }

    private fun purgeBrokenNativePackageDirsLocked() {
        val baseDir = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffDir = File(baseDir, "packages/ffmpeg")
        val ffLibDir = File(ffDir, "usr/lib")
        if (ffDir.exists() && !areFfmpegLibsIntact(ffLibDir)) {
            ffDir.deleteRecursively()
        }
        val pyDir = File(baseDir, "packages/python")
        val pyLibDir = File(pyDir, "usr/lib")
        val certPem = File(pyDir, "usr/etc/tls/cert.pem")
        if (pyDir.exists() && (pyLibDir.listFiles().isNullOrEmpty() || !certPem.exists() || certPem.length() == 0L)) {
            pyDir.deleteRecursively()
        }
    }

    private fun repairMissingFfmpegLocked(forceReextract: Boolean = false) {
        val baseDir = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffDir = File(baseDir, "packages/ffmpeg")
        val ffLibDir = File(ffDir, "usr/lib")
        val binDir = File(appContext.applicationInfo.nativeLibraryDir)
        val ffZip = File(binDir, "libffmpeg.zip.so")
        if ((forceReextract || !areFfmpegLibsIntact(ffLibDir)) && ffZip.exists()) {
            // Re-extract directly via ZipUtils because FFmpeg.init() returns early when FFmpeg.initialized == true
            runCatching {
                ffDir.deleteRecursively()
                ffDir.mkdirs()
                ZipUtils.unzip(ffZip, ffDir)
                SharedPrefsHelper.update(appContext, "ffmpegLibVersion", ffZip.length().toString())
            }.onFailure { err ->
                android.util.Log.w("GrabOxEngine", "Direct FFmpeg package repair failed: ${err.message}")
            }
        }
    }

    private fun ensureFfmpegReady(forceVerifyProbe: Boolean = false) {
        val baseDir = File(appContext.noBackupFilesDir, "youtubedl-android")
        val ffLibDir = File(baseDir, "packages/ffmpeg/usr/lib")
        val needsCheck = forceVerifyProbe || !areFfmpegLibsIntact(ffLibDir)
        if (!needsCheck) return
        synchronized(initLock) {
            val probeBroken = forceVerifyProbe && probeFfmpegVersion() == null
            if (!areFfmpegLibsIntact(ffLibDir) || probeBroken) {
                repairMissingFfmpegLocked(forceReextract = probeBroken)
            }
        }
    }

    private fun repairMissingYtdlpLocked() {
        val baseDir = File(appContext.noBackupFilesDir, "youtubedl-android")
        val pyDir = File(baseDir, "packages/python")
        val pyLibDir = File(pyDir, "usr/lib")
        val certPem = File(pyDir, "usr/etc/tls/cert.pem")
        if (pyLibDir.listFiles().isNullOrEmpty() || !certPem.exists() || certPem.length() == 0L) {
            runCatching { YoutubeDL.getInstance().initPython(appContext, pyDir) }
        }
        val ytdlpDir = File(baseDir, "yt-dlp")
        val ytdlpBin = File(ytdlpDir, "yt-dlp")
        if (!ytdlpBin.exists() || ytdlpBin.length() == 0L) {
            runCatching { YoutubeDL.getInstance().init_ytdlp(appContext, ytdlpDir) }
        }
    }

    private fun repairMissingNativePackagesLocked() {
        repairMissingYtdlpLocked()
        repairMissingFfmpegLocked(forceReextract = false)
    }

    private suspend fun checkStableUpstreamComponentVersions(): Pair<String?, String?> = coroutineScope {
        val ffDef = async(Dispatchers.IO) { AppReleaseChecker.fetchLatestStableMavenVersion(MAVEN_FFMPEG_METADATA_URL) }
        val libDef = async(Dispatchers.IO) { AppReleaseChecker.fetchLatestStableMavenVersion(MAVEN_LIBRARY_METADATA_URL) }
        val media3Def = async(Dispatchers.IO) { AppReleaseChecker.fetchLatestStableMavenVersion(MAVEN_MEDIA3_METADATA_URL) }
        val ffLatest = runCatching { ffDef.await() }.getOrNull()
        val libLatest = runCatching { libDef.await() }.getOrNull()
        val media3Latest = runCatching { media3Def.await() }.getOrNull()
        val bundleCandidates = listOfNotNull(ffLatest, libLatest)
        var bestBundle: String? = bundleCandidates.firstOrNull()
        for (c in bundleCandidates.drop(1)) {
            if (bestBundle == null || AppReleaseChecker.isVersionNewer(c, bestBundle)) {
                bestBundle = c
            }
        }
        bestBundle to media3Latest
    }

    private fun refreshEngineStatusSnapshot(
        upstreamBundle: String? = cachedEngineStatus.get().upstreamEngineBundleVersion,
        upstreamMedia3: String? = cachedEngineStatus.get().upstreamMedia3Version,
        ytdlpOtaUpdated: Boolean = false,
        trackVersionChanges: Boolean = false
    ): EngineStatusInfo {
        val ytVer = getExtractorVersion()
        val ffmpegVer = probeFfmpegVersion()
        val pythonVer = probePythonVersion()
        val quickJsVer = probeQuickJsVersion()
        val media3Ver = probeMedia3Version()

        if (trackVersionChanges) {
            recordAndDetectVersionChanges(
                ytVer = ytVer,
                ffmpegVer = ffmpegVer,
                pythonVer = pythonVer,
                quickJsVer = quickJsVer,
                media3Ver = media3Ver,
                ytdlpOtaUpdated = ytdlpOtaUpdated
            )
        }

        val hasNewerBundle = upstreamBundle != null &&
            AppReleaseChecker.isVersionNewer(upstreamBundle, BUNDLED_ENGINE_ARTIFACT_VERSION)
        val hasNewerMedia3 = upstreamMedia3 != null &&
            AppReleaseChecker.isVersionNewer(upstreamMedia3, media3Ver)

        val updated = EngineStatusInfo(
            ytDlpVersion = ytVer,
            ffmpegVersion = ffmpegVer,
            pythonVersion = pythonVer,
            quickJsVersion = quickJsVer,
            media3Version = media3Ver,
            upstreamEngineBundleVersion = upstreamBundle,
            upstreamMedia3Version = upstreamMedia3,
            hasNewerUpstreamBundle = hasNewerBundle,
            hasNewerUpstreamMedia3 = hasNewerMedia3,
            updatedComponents = sessionUpdatedComponents.values.toList()
        )
        cachedEngineStatus.set(updated)
        return updated
    }

    private fun recordAndDetectVersionChanges(
        ytVer: String?,
        ffmpegVer: String?,
        pythonVer: String?,
        quickJsVer: String?,
        media3Ver: String?,
        ytdlpOtaUpdated: Boolean
    ) {
        val prefs = appContext.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
        val isUpdatedPackageInstall = runCatching {
            val pm = appContext.packageManager
            val info = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(appContext.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(appContext.packageName, 0)
            }
            info.lastUpdateTime > info.firstInstallTime + 2_000L
        }.getOrDefault(false)
        val hasPriorInstallBaseline = prefs.contains(KEY_SEEN_BASELINES) ||
            prefs.contains(KEY_LAST_AUTO_UPDATE_MS) ||
            isUpdatedPackageInstall

        data class TrackedSpec(
            val id: String,
            val prefKey: String,
            val displayName: String,
            val currentVer: String?,
            val isOta: Boolean,
            val legacyPriorVersion: String? = null
        )

        val tracked = listOf(
            TrackedSpec("yt-dlp", KEY_SEEN_YTDLP, "yt-dlp", ytVer, isOta = true),
            TrackedSpec("ffmpeg", KEY_SEEN_FFMPEG, "FFmpeg", ffmpegVer, isOta = false),
            TrackedSpec("media3", KEY_SEEN_MEDIA3, "Media3 Player", media3Ver, isOta = false, legacyPriorVersion = PREVIOUS_BUNDLED_MEDIA3_VERSION),
            TrackedSpec("python", KEY_SEEN_PYTHON, "Python", pythonVer, isOta = false),
            TrackedSpec("quickjs", KEY_SEEN_QUICKJS, "QuickJS", quickJsVer, isOta = false)
        )

        val editor = prefs.edit()
        for (spec in tracked) {
            val curr = spec.currentVer?.takeIf { it.isNotBlank() } ?: continue
            val prev = prefs.getString(spec.prefKey, null)
                ?: if (hasPriorInstallBaseline) spec.legacyPriorVersion else null
            val otaJustUpdated = spec.id == "yt-dlp" && ytdlpOtaUpdated
            val versionChanged = hasPriorInstallBaseline && prev != null && prev != curr
            if (otaJustUpdated || versionChanged) {
                sessionUpdatedComponents[spec.id] = EngineComponentVersion(
                    id = spec.id,
                    displayName = spec.displayName,
                    version = curr,
                    isOtaUpdatable = spec.isOta
                )
            }
            editor.putString(spec.prefKey, curr)
        }
        editor.putBoolean(KEY_SEEN_BASELINES, true)
        editor.apply()
    }

    @OptIn(UnstableApi::class)
    private fun probeMedia3Version(): String = MediaLibraryInfo.VERSION

    private fun probeFfmpegVersion(): String? {
        val (ffmpegBin, ldLibPath) = resolveFfmpegEnv() ?: return null
        val (_, out) = runProcessWithTimeout(listOf(ffmpegBin.absolutePath, "-version"), ldLibPath, 5L)
        return Regex("""ffmpeg version\s+([0-9]+\.[0-9]+(?:\.[0-9]+)?)""").find(out)?.groupValues?.getOrNull(1)
    }

    private fun probePythonVersion(): String? {
        val binDir = File(appContext.applicationInfo.nativeLibraryDir)
        val pyBin = File(binDir, "libpython.so").takeIf { it.exists() } ?: return null
        val packagesDir = File(appContext.noBackupFilesDir, "youtubedl-android/packages")
        val ldLibPath = listOf(
            File(packagesDir, "python/usr/lib"),
            File(packagesDir, "ffmpeg/usr/lib")
        ).joinToString(":") { it.absolutePath }
        val (_, out) = runProcessWithTimeout(listOf(pyBin.absolutePath, "--version"), ldLibPath, 5L)
        return Regex("""Python\s+([0-9]+\.[0-9]+(?:\.[0-9]+)?)""").find(out)?.groupValues?.getOrNull(1)
    }

    private fun resolveQuickJsRuntimeArg(): String? {
        val qjsBin = File(appContext.applicationInfo.nativeLibraryDir, "libqjs.so").takeIf { it.exists() } ?: return null
        return "quickjs:${qjsBin.absolutePath}"
    }

    private fun probeQuickJsVersion(): String? {
        val qjsBin = File(appContext.applicationInfo.nativeLibraryDir, "libqjs.so").takeIf { it.exists() } ?: return null
        val (_, out) = runProcessWithTimeout(listOf(qjsBin.absolutePath, "-h"), null, 5L)
        return Regex("""QuickJS version\s+([^\s\r\n]+)""").find(out)?.groupValues?.getOrNull(1)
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

        val rawFormats = root.optJSONArray("formats")
        val formats = if (rawFormats != null && rawFormats.length() > 0) {
            rawFormats
        } else if (root.optString("url").startsWith("https://")) {
            JSONArray().put(root)
        } else {
            rawFormats
        }
        val qualities = extractVideoQualities(formats, platform)
        val hasAudioOrVideo = (formats?.length() ?: 0) > 0
        if (!hasAudioOrVideo || (qualities.isEmpty() && !hasAnyAudioFormat(formats))) {
            if (platform in PHOTO_FALLBACK_PLATFORMS) {
                throw IllegalStateException("there is no video in this post")
            }
            throw IllegalStateException("Video unavailable")
        }

        val title = root.optNonNullString("title", "").ifBlank {
            root.optNonNullString("fulltitle", "").ifBlank { "Video ${platform.displayName}" }
        }
        val creator = root.optNonNullString("uploader", "").ifBlank {
            root.optNonNullString("channel", "").ifBlank {
                root.optNonNullString("creator", "").ifBlank { root.optNonNullString("uploader_id", "") }
            }
        }
        val thumbnail = pickBestThumbnail(root)
        val duration = root.optInt("duration", 0)
        val previewStreams = extractPreviewStreams(root, null, formats, platform)

        return MediaPreview(
            canonicalUrl = canonicalUrl,
            platform = platform,
            title = title,
            creator = creator,
            thumbnailUrl = thumbnail,
            durationSeconds = duration,
            videoQualities = qualities,
            audioPreviewUrl = previewStreams.audioUrl,
            videoPreviewUrl = previewStreams.videoUrl,
            companionAudioUrl = previewStreams.companionAudioUrl,
            previewHeaders = previewStreams.headers,
            audioPreviewCandidates = previewStreams.audioCandidates,
            videoPreviewCandidates = previewStreams.videoCandidates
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
            val entryStreams = extractPreviewStreams(root, entry, entryFormats, platform)

            clips.add(
                CarouselClip(
                    index = i + 1,
                    clipUrl = canonicalUrl,
                    title = entry.optNonNullString("title", "").ifBlank {
                        root.optNonNullString("title", "").ifBlank { "Klip Video ${i + 1}" }
                    },
                    thumbnailUrl = pickBestThumbnail(entry) ?: pickBestThumbnail(root),
                    durationSeconds = entry.optInt("duration", 0),
                    videoQualities = entryQualities,
                    audioPreviewUrl = entryStreams.audioUrl,
                    videoPreviewUrl = entryStreams.videoUrl,
                    companionAudioUrl = entryStreams.companionAudioUrl,
                    previewHeaders = entryStreams.headers,
                    audioPreviewCandidates = entryStreams.audioCandidates,
                    videoPreviewCandidates = entryStreams.videoCandidates
                )
            )
        }

        if (clips.isEmpty()) {
            throw IllegalStateException("there is no video in this post")
        }

        val first = clips.first()
        val creator = root.optNonNullString("uploader", "").ifBlank {
            root.optNonNullString("channel", "").ifBlank { root.optNonNullString("creator", "") }
        }

        return MediaPreview(
            canonicalUrl = canonicalUrl,
            platform = platform,
            title = root.optNonNullString("title", "").ifBlank { first.title },
            creator = creator,
            thumbnailUrl = first.thumbnailUrl ?: pickBestThumbnail(root),
            durationSeconds = first.durationSeconds,
            videoQualities = first.videoQualities,
            carouselClips = if (clips.size > 1) clips else emptyList(),
            selectedClipIndex = 0,
            audioPreviewUrl = first.audioPreviewUrl,
            videoPreviewUrl = first.videoPreviewUrl,
            companionAudioUrl = first.companionAudioUrl,
            previewHeaders = first.previewHeaders,
            audioPreviewCandidates = first.audioPreviewCandidates,
            videoPreviewCandidates = first.videoPreviewCandidates
        )
    }

    private fun extractVideoQualities(
        formats: JSONArray?,
        platform: PlatformSource
    ): List<VideoQualityOption> {
        if (formats == null) return emptyList()
        val parsed = buildList {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                if (f.optBoolean("has_drm", false)) continue
                val exactSize = f.optLong("filesize", 0L).takeIf { it > 0L }
                val approxSize = f.optLong("filesize_approx", 0L).takeIf { it > 0L }
                add(
                    RawFormatInfo(
                        formatId = f.optNonNullString("format_id", ""),
                        ext = f.optNonNullString("ext", ""),
                        vcodec = f.optNonNullString("vcodec", "unknown"),
                        acodec = f.optNonNullString("acodec", "unknown"),
                        height = f.optInt("height", 0),
                        fps = f.optInt("fps", 0),
                        exactBytes = exactSize,
                        approxBytes = approxSize
                    )
                )
            }
        }
        return buildVideoQualitiesFromFormats(parsed, platform)
    }

    private fun hasAnyAudioFormat(formats: JSONArray?): Boolean {
        if (formats == null) return false
        for (i in 0 until formats.length()) {
            val f = formats.optJSONObject(i) ?: continue
            val acodec = f.optNonNullString("acodec", "unknown")
            val ext = f.optNonNullString("ext", "").lowercase(Locale.US)
            if (acodec != "none" && ext !in STORYBOARD_EXTS) return true
        }
        return false
    }

    private fun resolveAllowlistedShortlinkIfNeeded(canonicalUrl: String): String {
        val uri = runCatching { java.net.URI(canonicalUrl) }.getOrNull() ?: return canonicalUrl
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return canonicalUrl
        val path = uri.rawPath.orEmpty()
        val needsResolve = host in setOf("pin.it", "www.pin.it", "fb.watch", "www.fb.watch") ||
            (host.endsWith("facebook.com") && path.startsWith("/share"))
        if (!needsResolve) return canonicalUrl

        return runCatching {
            var current = canonicalUrl
            repeat(4) {
                if (!current.startsWith("https://")) return@runCatching canonicalUrl
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 4_000
                    readTimeout = 4_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location").orEmpty()
                        if (loc.isBlank()) return@runCatching current
                        val nextUrl = URL(URL(current), loc).toString()
                        val nextHost = runCatching { java.net.URI(nextUrl).host?.lowercase()?.trimEnd('.') }.getOrNull()
                        if (!nextUrl.startsWith("https://") || nextHost == null || !UrlValidator.isAllowlistedHost(nextHost)) {
                            return@runCatching current
                        }
                        current = nextUrl
                    } else {
                        return@runCatching current
                    }
                } finally {
                    conn.disconnect()
                }
            }
            current
        }.getOrDefault(canonicalUrl).let { resolved ->
            val revalidated = UrlValidator.validateAndNormalize(resolved)
            if (revalidated is UrlValidationResult.Valid) revalidated.canonicalUrl else canonicalUrl
        }
    }

    private fun shouldRetryAfterExtractorUpdate(rawMsg: String?): Boolean {
        val lower = rawMsg.orEmpty().lowercase(Locale.US)
        return "i/o operation on closed file" in lower ||
            "cannot parse data" in lower ||
            "unable to extract" in lower
    }

    private fun fetchPhotoFallback(canonicalUrl: String, platform: PlatformSource): MediaPreview? {
        if (platform !in PHOTO_FALLBACK_PLATFORMS) return null
        return when (platform) {
            PlatformSource.INSTAGRAM -> fetchInstagramPhotoFallback(canonicalUrl)
            PlatformSource.PINTEREST -> fetchPinterestPhotoFallback(canonicalUrl)
            PlatformSource.X,
            PlatformSource.FACEBOOK -> fetchGenericPhotoFallback(canonicalUrl, platform)
            else -> null
        }
    }

    private fun fetchInstagramPhotoFallback(canonicalUrl: String): MediaPreview? {
        val shortcode = extractInstagramPostShortcode(canonicalUrl) ?: return null
        val page = fetchPublicPageHtmlAndFinalUrl(canonicalUrl, PlatformSource.INSTAGRAM)
        val html = page?.first
        val parsed = if (html != null) parsePhotoMetaFromHtml(canonicalUrl, PlatformSource.INSTAGRAM, html) else null
        if (parsed == null && html != null && hasOgVideoMeta(html)) {
            return null
        }
        val highResUrl = resolveInstagramMediaRedirectUrl(shortcode)
        val chosenImageUrl = highResUrl?.takeIf { isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, it) }
            ?: parsed?.imageDownloadUrl?.takeIf { isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, it) }
            ?: return null
        return MediaPreview(
            canonicalUrl = canonicalUrl,
            platform = PlatformSource.INSTAGRAM,
            title = parsed?.title?.takeIf { it.isNotBlank() } ?: "Foto Instagram $shortcode",
            creator = parsed?.creator.orEmpty(),
            thumbnailUrl = chosenImageUrl,
            durationSeconds = 0,
            videoQualities = emptyList(),
            isImageOnly = true,
            imageDownloadUrl = chosenImageUrl
        )
    }

    private fun fetchPinterestPhotoFallback(canonicalUrl: String): MediaPreview? {
        val page = fetchPublicPageHtmlAndFinalUrl(canonicalUrl, PlatformSource.PINTEREST)
        val resolvedUrl = page?.second?.takeIf {
            val host = runCatching { URI(it).host?.lowercase(Locale.US)?.trimEnd('.') }.getOrNull()
            host != null && isAllowedPlatformPageHost(PlatformSource.PINTEREST, host)
        } ?: canonicalUrl
        val html = page?.first
        if (html != null && hasOgVideoMeta(html)) {
            return null
        }

        val oembedJson = fetchPinterestOembedJson(resolvedUrl)
        val oembedParsed = if (oembedJson != null) {
            parsePinterestOembedJson(canonicalUrl, oembedJson)
        } else {
            null
        }
        if (oembedParsed != null) {
            val bestImg = resolveBestPinterestImageUrl(oembedParsed.imageDownloadUrl.orEmpty())
                ?: oembedParsed.imageDownloadUrl
            if (bestImg != null && isAllowedPhotoImageUrl(PlatformSource.PINTEREST, bestImg)) {
                return oembedParsed.copy(
                    thumbnailUrl = bestImg,
                    imageDownloadUrl = bestImg
                )
            }
        }

        if (html != null) {
            val htmlParsed = parsePhotoMetaFromHtml(canonicalUrl, PlatformSource.PINTEREST, html)
            if (htmlParsed != null) return htmlParsed
        }
        return null
    }

    private fun fetchGenericPhotoFallback(canonicalUrl: String, platform: PlatformSource): MediaPreview? {
        val page = fetchPublicPageHtmlAndFinalUrl(canonicalUrl, platform) ?: return null
        val parsed = parsePhotoMetaFromHtml(canonicalUrl, platform, page.first) ?: return null
        val upgradedUrl = upgradePhotoImageUrl(platform, parsed.imageDownloadUrl.orEmpty())
        val finalImg = upgradedUrl.takeIf { isAllowedPhotoImageUrl(platform, it) }
            ?: parsed.imageDownloadUrl?.takeIf { isAllowedPhotoImageUrl(platform, it) }
            ?: return null
        return parsed.copy(
            thumbnailUrl = finalImg,
            imageDownloadUrl = finalImg
        )
    }

    private fun fetchPinterestOembedJson(pinUrl: String): String? {
        val uri = runCatching { URI(pinUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) ||
            !uri.userInfo.isNullOrEmpty() ||
            !isAllowedPlatformPageHost(PlatformSource.PINTEREST, host)
        ) {
            return null
        }
        val encoded = java.net.URLEncoder.encode(pinUrl, Charsets.UTF_8.name())
        val endpoint = "https://www.pinterest.com/oembed.json?url=$encoded"
        var conn: HttpURLConnection? = null
        return runCatching {
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
                setRequestProperty("Accept", "application/json")
            }
            conn = connection
            if (connection.responseCode !in 200..299) return@runCatching null
            val out = java.io.ByteArrayOutputStream()
            BufferedInputStream(connection.inputStream, 8 * 1024).use { input ->
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (total < 64_000) {
                    val r = input.read(buf, 0, minOf(buf.size, 64_000 - total))
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    total += r
                }
            }
            out.toString(Charsets.UTF_8.name())
        }.getOrNull().also { conn?.disconnect() }
    }

    private fun resolveBestPinterestImageUrl(rawThumbUrl: String): String? {
        if (!isAllowedPhotoImageUrl(PlatformSource.PINTEREST, rawThumbUrl)) return null
        val candidates = buildPhotoImageCandidates(PlatformSource.PINTEREST, rawThumbUrl)
        for (cand in candidates) {
            if (cand == rawThumbUrl) return cand
            if (isImageUrlReachable(PlatformSource.PINTEREST, cand)) return cand
        }
        return rawThumbUrl
    }

    private fun isImageUrlReachable(platform: PlatformSource, rawUrl: String): Boolean {
        if (!isAllowedPhotoImageUrl(platform, rawUrl)) return false
        var conn: HttpURLConnection? = null
        return runCatching {
            val connection = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
                instanceFollowRedirects = false
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            conn = connection
            connection.responseCode in 200..299
        }.getOrDefault(false).also { conn?.disconnect() }
    }

    private fun fetchPublicPageHtmlAndFinalUrl(
        canonicalUrl: String,
        platform: PlatformSource
    ): Pair<String, String>? {
        val ua = when (platform) {
            PlatformSource.X -> "Twitterbot/1.0"
            else -> "facebookexternalhit/1.1"
        }
        var current = canonicalUrl
        return runCatching {
            repeat(5) { hop ->
                val uri = URI(current)
                val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return@runCatching null
                if (!uri.scheme.equals("https", ignoreCase = true) ||
                    !uri.userInfo.isNullOrEmpty() ||
                    !isAllowedPlatformPageHost(platform, host)
                ) {
                    return@runCatching null
                }
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                    setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399 && hop < 4) {
                        val loc = conn.getHeaderField("Location").orEmpty()
                        val lowerLoc = loc.lowercase(Locale.US)
                        if (loc.isBlank() ||
                            "/accounts/login" in lowerLoc ||
                            "/i/flow/login" in lowerLoc ||
                            lowerLoc.contains("/login?")
                        ) {
                            return@runCatching null
                        }
                        current = uri.resolve(loc).toString()
                    } else if (code in 200..299) {
                        val out = java.io.ByteArrayOutputStream()
                        val maxBytes = if (platform == PlatformSource.PINTEREST) 1_000_000 else 600_000
                        BufferedInputStream(conn.inputStream, 16 * 1024).use { input ->
                            val buf = ByteArray(16 * 1024)
                            var total = 0
                            while (total < maxBytes) {
                                val r = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                                if (r <= 0) break
                                out.write(buf, 0, r)
                                total += r
                            }
                        }
                        return@runCatching out.toString(Charsets.UTF_8.name()) to current
                    } else {
                        return@runCatching null
                    }
                } finally {
                    conn.disconnect()
                }
            }
            null
        }.getOrNull()
    }

    private fun resolveInstagramMediaRedirectUrl(shortcode: String): String? {
        val mediaUrl = "https://www.instagram.com/p/$shortcode/media/?size=l"
        var conn: HttpURLConnection? = null
        return runCatching {
            val connection = (URL(mediaUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            conn = connection
            val code = connection.responseCode
            if (code in 300..399) {
                val loc = connection.getHeaderField("Location").orEmpty()
                loc.takeIf { isAllowedPhotoImageUrl(PlatformSource.INSTAGRAM, it) }
            } else {
                null
            }
        }.getOrNull().also { conn?.disconnect() }
    }

    private suspend fun downloadPhotoToWorkDir(
        job: DownloadJob,
        workDir: File,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ): File {
        val str = grabOxStringsFor(activeLanguage)
        onProgress(5f, JobStatus.DOWNLOADING, str.downloadingPhotoDetail)
        val candidates = buildList {
            job.imageDownloadUrl?.takeIf { isAllowedPhotoImageUrl(job.platform, it) }?.let { raw ->
                addAll(buildPhotoImageCandidates(job.platform, raw))
            }
            job.thumbnailUrl?.takeIf { isAllowedPhotoImageUrl(job.platform, it) }?.let { raw ->
                addAll(buildPhotoImageCandidates(job.platform, raw))
            }
            if (job.platform == PlatformSource.INSTAGRAM) {
                extractInstagramPostShortcode(job.canonicalUrl)?.let { code ->
                    resolveInstagramMediaRedirectUrl(code)?.let { add(it) }
                }
            }
        }.distinct()
        if (candidates.isEmpty()) {
            throw IOException("there is no video in this post")
        }

        val tempFile = File(workDir, "photo_${System.currentTimeMillis()}.tmp")
        var lastErr: Throwable? = null
        for (startUrl in candidates) {
            checkNotCancelled(job.id)
            var current = startUrl
            try {
                repeat(4) { hop ->
                    val uri = URI(current)
                    if (!isAllowedPhotoImageUrl(job.platform, current)) {
                        throw IOException("URL gambar tidak diizinkan.")
                    }
                    val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        setRequestProperty("User-Agent", "Mozilla/5.0")
                    }
                    try {
                        val code = conn.responseCode
                        if (code in 300..399 && hop < 3) {
                            val loc = conn.getHeaderField("Location").orEmpty()
                            if (loc.isBlank()) throw IOException("Redirect gambar kosong.")
                            current = uri.resolve(loc).toString()
                        } else if (code in 200..299) {
                            val expectedBytes = conn.contentLengthLong.takeIf { it > 0L }
                            if (expectedBytes != null && expectedBytes > MAX_IMAGE_DOWNLOAD_BYTES) {
                                throw IOException("Ukuran foto melebihi batas maksimum.")
                            }
                            BufferedInputStream(conn.inputStream, 32 * 1024).use { input ->
                                tempFile.outputStream().use { out ->
                                    val buf = ByteArray(16 * 1024)
                                    var total = 0L
                                    var lastEmitMs = 0L
                                    while (true) {
                                        checkNotCancelled(job.id)
                                        val r = input.read(buf)
                                        if (r <= 0) break
                                        total += r
                                        if (total > MAX_IMAGE_DOWNLOAD_BYTES) {
                                            throw IOException("Ukuran foto melebihi batas maksimum.")
                                        }
                                        out.write(buf, 0, r)
                                        val now = System.currentTimeMillis()
                                        if (expectedBytes != null && (now - lastEmitMs) >= 180L) {
                                            lastEmitMs = now
                                            val pct = (10f + (total.toFloat() / expectedBytes.toFloat()) * 85f)
                                                .coerceIn(10f, 95f)
                                            onProgress(
                                                pct,
                                                JobStatus.DOWNLOADING,
                                                String.format(Locale.US, "%s %.0f%%", str.downloadingPhotoDetail.removeSuffix("..."), pct)
                                            )
                                        }
                                    }
                                }
                            }
                            val header = ByteArray(16)
                            val readHeader = tempFile.inputStream().use { it.read(header) }
                            val sniffedExt = sniffImageExtensionFromBytes(header, readHeader)
                                ?: throw IOException("Format gambar tidak valid.")
                            val finalFile = File(workDir, "photo_${System.currentTimeMillis()}$sniffedExt")
                            if (!tempFile.renameTo(finalFile)) {
                                tempFile.copyTo(finalFile, overwrite = true)
                                tempFile.delete()
                            }
                            onProgress(98f, JobStatus.DOWNLOADING, str.downloadingPhotoDetail)
                            return finalFile
                        } else {
                            throw IOException("HTTP Error $code")
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
            } catch (e: Throwable) {
                tempFile.delete()
                if (e is CancellationException) throw e
                lastErr = e
            }
        }
        throw lastErr ?: IOException("Gagal mengunduh foto ${job.platform.displayName}.")
    }

    private fun pickBestThumbnail(obj: JSONObject): String? {
        val direct = obj.optNonNullString("thumbnail", "")
            .takeIf { AudioWaveformExtractor.isSafeHttpsStreamUrl(it) }
        if (direct != null) return direct
        val thumbs = obj.optJSONArray("thumbnails") ?: return null
        for (i in thumbs.length() - 1 downTo 0) {
            val url = thumbs.optJSONObject(i)?.optNonNullString("url", "").orEmpty()
            if (AudioWaveformExtractor.isSafeHttpsStreamUrl(url)) return url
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
        const val BUNDLED_ENGINE_ARTIFACT_VERSION = "0.18.1"
        const val PREVIOUS_BUNDLED_MEDIA3_VERSION = "1.8.1"
        const val MAVEN_FFMPEG_METADATA_URL =
            "https://repo1.maven.org/maven2/io/github/junkfood02/youtubedl-android/ffmpeg/maven-metadata.xml"
        const val MAVEN_LIBRARY_METADATA_URL =
            "https://repo1.maven.org/maven2/io/github/junkfood02/youtubedl-android/library/maven-metadata.xml"
        const val MAVEN_MEDIA3_METADATA_URL =
            "https://dl.google.com/dl/android/maven2/androidx/media3/media3-exoplayer/maven-metadata.xml"
        const val YTDLP_RELEASES_LATEST_URL =
            "https://github.com/yt-dlp/yt-dlp/releases/latest"
        private const val MAX_YTDLP_BINARY_BYTES = 16L * 1024L * 1024L
        private val ALLOWED_YTDLP_RELEASE_HOSTS = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
        private val ytdlpDateTagRegex = Regex("""^20\d{2}\.\d{2}\.\d{2}(?:\.\d+)?$""")
        const val ENGINE_PREFS = "grabox_engine_prefs"
        const val KEY_LAST_AUTO_UPDATE_MS = "last_auto_update_check_ms"
        const val KEY_SEEN_BASELINES = "seen_component_baselines"
        const val KEY_SEEN_YTDLP = "seen_ver_ytdlp"
        const val KEY_SEEN_FFMPEG = "seen_ver_ffmpeg"
        const val KEY_SEEN_MEDIA3 = "seen_ver_media3"
        const val KEY_SEEN_PYTHON = "seen_ver_python"
        const val KEY_SEEN_QUICKJS = "seen_ver_quickjs"
        const val MIN_EXPECTED_YOUTUBE_HD_HEIGHT = 360
        const val FAST_YOUTUBE_CLIENTS = "visionos,android_sdkless"
        const val ALT_YOUTUBE_CLIENTS = "visionos,android_sdkless,tv_samsung,web_safari"
        const val MAX_COVER_DIMENSION = 800
        const val MAX_COVER_BYTES = 307_200
        const val MAX_COVER_DOWNLOAD_BYTES = 5L * 1024L * 1024L
        const val MAX_ID3_INSPECT_BYTES = 5 * 1024 * 1024
        private val STORYBOARD_EXTS = setOf("mhtml", "jpg", "jpeg", "png", "webp")

        private fun JSONObject.optNonNullString(key: String, fallback: String): String {
            if (!has(key) || isNull(key)) return fallback
            val raw = optString(key, "").trim()
            return if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) fallback else raw
        }

        private class CodecSizeTrack {
            var bestExact: Long? = null
            var bestApprox: Long? = null

            fun record(exact: Long?, approx: Long?) {
                if (exact != null && (bestExact == null || exact > bestExact!!)) {
                    bestExact = exact
                }
                if (approx != null && (bestApprox == null || approx > bestApprox!!)) {
                    bestApprox = approx
                }
            }

            fun resolve(): Long? = bestExact ?: bestApprox
        }

        internal fun buildVideoQualitiesFromFormats(
            formats: List<RawFormatInfo>,
            platform: PlatformSource
        ): List<VideoQualityOption> {
            class HeightAggregate(val height: Int) {
                var maxFps: Int = 0
                var hasNativeH264: Boolean = false
                val h264VideoOnly = CodecSizeTrack()
                val h264Muxed = CodecSizeTrack()
                val altVideoOnly = CodecSizeTrack()
                val altMuxed = CodecSizeTrack()
            }

            val byHeight = mutableMapOf<Int, HeightAggregate>()
            val m4aAudioTrack = CodecSizeTrack()
            val anyAudioTrack = CodecSizeTrack()

            for (f in formats) {
                val extLower = f.ext.lowercase(Locale.US)
                val vcodecLower = f.vcodec.lowercase(Locale.US)
                val acodecLower = f.acodec.lowercase(Locale.US)
                if (extLower in STORYBOARD_EXTS || vcodecLower == "images") continue

                val isAudioOnly = vcodecLower == "none" && acodecLower != "none"
                if (isAudioOnly) {
                    if (extLower == "m4a" || acodecLower.startsWith("mp4a")) {
                        m4aAudioTrack.record(f.exactBytes, f.approxBytes)
                    }
                    anyAudioTrack.record(f.exactBytes, f.approxBytes)
                    continue
                }

                if (vcodecLower == "none") continue

                if (platform == PlatformSource.TIKTOK &&
                    f.formatId.contains("download", ignoreCase = true) &&
                    byHeight.containsKey(f.height)
                ) {
                    continue
                }

                val isUnmeasuredHeight = f.height <= 0
                if (isUnmeasuredHeight && formats.any { it.height > 0 && it.vcodec.lowercase(Locale.US) != "none" && it.ext.lowercase(Locale.US) !in STORYBOARD_EXTS }) {
                    // Only synthesize nominal buckets when no explicit height metadata exists for the stream
                    continue
                }

                val effectiveHeight = when {
                    f.height > 0 -> f.height
                    f.formatId.contains("hd", ignoreCase = true) -> 720
                    f.formatId.contains("sd", ignoreCase = true) -> 480
                    else -> 360
                }

                val agg = byHeight.getOrPut(effectiveHeight) { HeightAggregate(effectiveHeight) }
                if (f.fps > agg.maxFps) agg.maxFps = f.fps

                val isH264 = vcodecLower.startsWith("avc1") ||
                    vcodecLower.startsWith("h264") ||
                    (extLower == "mp4" &&
                        !vcodecLower.startsWith("vp") &&
                        !vcodecLower.startsWith("av01") &&
                        !vcodecLower.startsWith("hev") &&
                        !vcodecLower.startsWith("bytevc1"))

                if (isH264) {
                    agg.hasNativeH264 = true
                }

                val isMuxed = acodecLower != "none"
                when {
                    isH264 && !isMuxed -> agg.h264VideoOnly.record(f.exactBytes, f.approxBytes)
                    isH264 && isMuxed -> agg.h264Muxed.record(f.exactBytes, f.approxBytes)
                    !isMuxed -> agg.altVideoOnly.record(f.exactBytes, f.approxBytes)
                    else -> agg.altMuxed.record(f.exactBytes, f.approxBytes)
                }
            }

            val m4aAudioBytes = m4aAudioTrack.resolve()
            val anyAudioBytes = anyAudioTrack.resolve()
            val allHeightsWereUnmeasured = formats.none {
                it.height > 0 && it.vcodec.lowercase(Locale.US) != "none" && it.ext.lowercase(Locale.US) !in STORYBOARD_EXTS
            }

            return byHeight.values.sortedByDescending { it.height }.map { agg ->
                val fpsNote = if (agg.maxFps >= 50) "${agg.height}p${agg.maxFps}" else "${agg.height}p"
                val codecTag = if (agg.hasNativeH264) "H.264" else "VP9/HEVC"
                val label = when {
                    allHeightsWereUnmeasured && agg.height == 720 -> "HD"
                    allHeightsWereUnmeasured && agg.height == 480 -> "SD"
                    allHeightsWereUnmeasured -> "Standar"
                    platform == PlatformSource.YOUTUBE -> "$fpsNote ($codecTag)"
                    else -> "${agg.height}p"
                }

                val selector = when {
                    allHeightsWereUnmeasured -> {
                        if (agg.height >= 720) {
                            "best[format_id*=hd]/best[ext=mp4]/best"
                        } else {
                            "best[format_id*=sd]/best[ext=mp4]/best"
                        }
                    }
                    platform == PlatformSource.TIKTOK -> {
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

                val totalEstimated = if (agg.hasNativeH264) {
                    agg.h264VideoOnly.resolve()?.let { it + (m4aAudioBytes ?: anyAudioBytes ?: 0L) }
                        ?: agg.h264Muxed.resolve()
                        ?: agg.altVideoOnly.resolve()?.let { it + (anyAudioBytes ?: 0L) }
                        ?: agg.altMuxed.resolve()
                } else {
                    agg.altVideoOnly.resolve()?.let { it + (anyAudioBytes ?: 0L) }
                        ?: agg.altMuxed.resolve()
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

        internal fun buildCoverNormalizationCommand(
            ffmpegBin: String,
            sourceFile: File,
            stripAudioStream: Boolean,
            outputCoverFile: File
        ): List<String> = buildList {
            add(ffmpegBin)
            add("-nostdin")
            add("-y")
            add("-i")
            add(sourceFile.absolutePath)
            if (stripAudioStream) {
                add("-an")
            }
            add("-frames:v")
            add("1")
            add("-c:v")
            add("mjpeg")
            add("-vf")
            add("scale=w='if(gt(iw,ih),max(2,trunc(min(720,iw)/2)*2),-2)':h='if(gt(iw,ih),-2,max(2,trunc(min(720,ih)/2)*2))'")
            add("-pix_fmt")
            add("yuvj420p")
            add("-q:v")
            add("2")
            add("-update")
            add("1")
            add(outputCoverFile.absolutePath)
        }

        // Muxes MP3 using pure stream copy; never combine -frames:v 1 with -c:a copy because FFmpeg 7.x stops muxing audio early.
        internal fun buildMp4MetadataAndCoverCommand(
            ffmpegBin: String,
            inputVideo: File,
            coverImage: File,
            title: String,
            artist: String,
            outputFile: File
        ): List<String> = listOf(
            ffmpegBin,
            "-nostdin",
            "-y",
            "-i", inputVideo.absolutePath,
            "-i", coverImage.absolutePath,
            "-map", "0:v:0",
            "-map", "0:a:0?",
            "-map", "1:0",
            "-c", "copy",
            "-disposition:v:1", "attached_pic",
            "-movflags", "+faststart",
            "-metadata", "title=$title",
            "-metadata", "artist=$artist",
            outputFile.absolutePath
        )

        internal fun buildMp3MetadataCommand(
            ffmpegBin: String,
            inputAudio: File,
            externalCover: File?,
            includeAttachedCover: Boolean,
            title: String,
            artist: String,
            album: String,
            outputFile: File
        ): List<String> = buildList {
            add(ffmpegBin)
            add("-nostdin")
            add("-y")
            add("-i")
            add(inputAudio.absolutePath)
            if (externalCover != null) {
                add("-i")
                add(externalCover.absolutePath)
                add("-map")
                add("0:a:0")
                add("-map")
                add("1:0")
            } else if (includeAttachedCover) {
                add("-map")
                add("0:a:0")
                add("-map")
                add("0:v:0?")
            } else {
                add("-map")
                add("0:a:0")
            }
            add("-c:a")
            add("copy")
            if (includeAttachedCover) {
                add("-c:v")
                add("copy")
                add("-disposition:v:0")
                add("attached_pic")
                add("-metadata:s:v:0")
                add("title=Album cover")
                add("-metadata:s:v:0")
                add("comment=Cover (front)")
            }
            add("-id3v2_version")
            add("3")
            add("-write_id3v1")
            add("1")
            add("-metadata")
            add("title=$title")
            add("-metadata")
            add("artist=$artist")
            add("-metadata")
            add("album=$album")
            add(outputFile.absolutePath)
        }

        internal fun sniffImageExtensionFromBytes(header: ByteArray, length: Int = header.size): String? {
            if (length >= 3 &&
                header[0] == 0xFF.toByte() &&
                header[1] == 0xD8.toByte() &&
                header[2] == 0xFF.toByte()
            ) {
                return ".jpg"
            }
            if (length >= 8 &&
                header[0] == 0x89.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() &&
                header[3] == 0x47.toByte()
            ) {
                return ".png"
            }
            if (length >= 12 &&
                String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WEBP"
            ) {
                return ".webp"
            }
            return null
        }

        internal fun decodeSynchsafeInt(bytes: ByteArray, offset: Int): Int {
            return ((bytes[offset].toInt() and 0x7F) shl 21) or
                ((bytes[offset + 1].toInt() and 0x7F) shl 14) or
                ((bytes[offset + 2].toInt() and 0x7F) shl 7) or
                (bytes[offset + 3].toInt() and 0x7F)
        }

        internal fun inspectMp3CoverBytes(data: ByteArray): Mp3CoverStatus {
            if (data.size < 10) return Mp3CoverStatus.MISSING
            if (data[0] != 'I'.code.toByte() || data[1] != 'D'.code.toByte() || data[2] != '3'.code.toByte()) {
                return Mp3CoverStatus.MISSING
            }
            val verMajor = data[3].toInt() and 0xFF
            if (verMajor !in 2..4) return Mp3CoverStatus.MISSING
            val tagSize = decodeSynchsafeInt(data, 6)
            val end = minOf(data.size, 10 + tagSize)
            if (verMajor == 2) {
                var p = 10
                while (p + 6 <= end) {
                    if (data[p] == 0.toByte()) break
                    val fid = String(data, p, 3, Charsets.US_ASCII)
                    val fsz = ((data[p + 3].toInt() and 0xFF) shl 16) or
                        ((data[p + 4].toInt() and 0xFF) shl 8) or
                        (data[p + 5].toInt() and 0xFF)
                    if (fsz <= 0 || p + 6 + fsz > end) break
                    if (fid == "PIC") return Mp3CoverStatus.NEEDS_NORMALIZATION
                    p += 6 + fsz
                }
                return Mp3CoverStatus.MISSING
            }

            var pos = 10
            var foundAnyApic = false
            while (pos + 10 <= end) {
                if (data[pos] == 0.toByte()) break
                val frameId = String(data, pos, 4, Charsets.US_ASCII)
                val frameSize = if (verMajor == 4) {
                    decodeSynchsafeInt(data, pos + 4)
                } else {
                    ((data[pos + 4].toInt() and 0xFF) shl 24) or
                        ((data[pos + 5].toInt() and 0xFF) shl 16) or
                        ((data[pos + 6].toInt() and 0xFF) shl 8) or
                        (data[pos + 7].toInt() and 0xFF)
                }
                if (frameSize <= 0 || pos + 10 + frameSize > end) break

                if (frameId == "APIC") {
                    val payloadStart = pos + 10
                    val payloadEnd = payloadStart + frameSize
                    if (frameSize < 6) {
                        foundAnyApic = true
                    } else {
                        val enc = data[payloadStart].toInt() and 0xFF
                        var mimeEnd = payloadStart + 1
                        while (mimeEnd < payloadEnd && data[mimeEnd] != 0.toByte()) mimeEnd++
                        if (mimeEnd + 1 < payloadEnd) {
                            val mime = String(data, payloadStart + 1, mimeEnd - (payloadStart + 1), Charsets.US_ASCII).lowercase()
                            val picType = data[mimeEnd + 1].toInt() and 0xFF
                            val descStart = mimeEnd + 2
                            val imgStart = findDescriptionEnd(data, descStart, payloadEnd, utf16 = enc == 1 || enc == 2)
                            val imgLen = if (imgStart in descStart..payloadEnd) payloadEnd - imgStart else 0
                            if (imgLen >= 4) {
                                val isJpegMime = mime.isEmpty() || mime.contains("jpeg") || mime.contains("jpg")
                                if (verMajor == 3 &&
                                    picType == 3 &&
                                    isJpegMime &&
                                    imgLen <= MAX_COVER_BYTES &&
                                    isBaseline420Jpeg(data, imgStart, imgLen)
                                ) {
                                    return Mp3CoverStatus.VALID_BASELINE_JPEG
                                }
                                foundAnyApic = true
                            }
                        } else {
                            foundAnyApic = true
                        }
                    }
                }
                pos += 10 + frameSize
            }
            return if (foundAnyApic) Mp3CoverStatus.NEEDS_NORMALIZATION else Mp3CoverStatus.MISSING
        }

        private fun findDescriptionEnd(data: ByteArray, start: Int, end: Int, utf16: Boolean): Int {
            if (start >= end) return -1
            if (!utf16) {
                var idx = start
                while (idx < end) {
                    if (data[idx] == 0.toByte()) return idx + 1
                    idx++
                }
                return -1
            }
            var idx = start
            while (idx + 1 < end) {
                if (data[idx] == 0.toByte() && data[idx + 1] == 0.toByte()) return idx + 2
                idx += 2
            }
            return -1
        }

        internal fun isBaseline420Jpeg(data: ByteArray, start: Int, length: Int): Boolean {
            val end = start + length
            if (length < 4 || end > data.size) return false
            if (data[start] != 0xFF.toByte() || data[start + 1] != 0xD8.toByte()) return false
            var j = start + 2
            while (j + 1 < end) {
                if ((data[j].toInt() and 0xFF) != 0xFF) return false
                while (j + 1 < end && (data[j + 1].toInt() and 0xFF) == 0xFF) j++
                if (j + 1 >= end) return false
                val marker = data[j + 1].toInt() and 0xFF
                if (marker == 0x00 || marker == 0x01 || marker == 0xD8 || marker in 0xD0..0xD7) {
                    j += 2
                    continue
                }
                if (marker == 0xD9 || marker == 0xDA) return false
                if (j + 3 >= end) return false
                val segLen = ((data[j + 2].toInt() and 0xFF) shl 8) or (data[j + 3].toInt() and 0xFF)
                if (segLen < 2 || j + 2 + segLen > end) return false

                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    if (marker != 0xC0 || j + 10 > end) return false
                    val height = ((data[j + 5].toInt() and 0xFF) shl 8) or (data[j + 6].toInt() and 0xFF)
                    val width = ((data[j + 7].toInt() and 0xFF) shl 8) or (data[j + 8].toInt() and 0xFF)
                    val comps = data[j + 9].toInt() and 0xFF
                    if (width !in 1..MAX_COVER_DIMENSION || height !in 1..MAX_COVER_DIMENSION) return false
                    return when (comps) {
                        1 -> true
                        3 -> {
                            if (j + 19 > end) return false
                            val sf0 = data[j + 11].toInt() and 0xFF
                            val sf1 = data[j + 14].toInt() and 0xFF
                            val sf2 = data[j + 17].toInt() and 0xFF
                            sf0 == 0x22 && sf1 == 0x11 && sf2 == 0x11
                        }
                        else -> false
                    }
                }
                j += 2 + segLen
            }
            return false
        }

        internal fun shouldAbortStageAfterError(
            error: Throwable,
            isJobMarkedCancelled: Boolean,
            coroutineContext: kotlin.coroutines.CoroutineContext
        ): Boolean {
            return isJobMarkedCancelled ||
                error is InterruptedException ||
                error is CancellationException ||
                !kotlinx.coroutines.Job.let { coroutineContext[it]?.isActive ?: true }
        }

        internal fun shouldRetryYoutubeWithDefaultClients(
            platform: PlatformSource,
            qualities: List<VideoQualityOption>
        ): Boolean {
            if (platform != PlatformSource.YOUTUBE) return false
            val maxHeight = qualities.maxOfOrNull { it.height } ?: 0
            return maxHeight <= MIN_EXPECTED_YOUTUBE_HD_HEIGHT
        }

        internal fun needsDefaultPreviewFallback(
            platform: PlatformSource,
            preview: MediaPreview
        ): Boolean {
            if (platform != PlatformSource.YOUTUBE) return false
            return shouldRetryYoutubeWithDefaultClients(platform, preview.videoQualities) ||
                preview.videoPreviewUrl.isNullOrBlank() ||
                preview.audioPreviewUrl.isNullOrBlank() ||
                preview.videoPreviewCandidates.none { it.hasAudio }
        }

        internal fun parseYtdlpSha256Sums(sumsText: String): String? {
            for (line in sumsText.lineSequence()) {
                val parts = line.trim().split(Regex("""\s+"""))
                if (parts.size >= 2 && parts[1] == "yt-dlp" && parts[0].matches(Regex("""[0-9a-fA-F]{64}"""))) {
                    return parts[0].lowercase(Locale.US)
                }
            }
            return null
        }

        internal fun looksLikeYtdlpZipApp(bytes: ByteArray): Boolean {
            if (bytes.size < 32) return false
            val head = String(bytes, 0, minOf(64, bytes.size), Charsets.US_ASCII)
            if (!head.startsWith("#!")) return false
            val scanLimit = minOf(bytes.size - 3, 256)
            for (i in 0 until scanLimit) {
                if (bytes[i] == 'P'.code.toByte() &&
                    bytes[i + 1] == 'K'.code.toByte() &&
                    bytes[i + 2] == 3.toByte() &&
                    bytes[i + 3] == 4.toByte()
                ) {
                    return true
                }
            }
            return false
        }

        internal fun <T> pickRicherPreviewResult(
            primary: Pair<MediaPreview, T>,
            fallback: Pair<MediaPreview, T>
        ): Pair<MediaPreview, T> {
            val primaryMax = primary.first.videoQualities.maxOfOrNull { it.height } ?: 0
            val fallbackMax = fallback.first.videoQualities.maxOfOrNull { it.height } ?: 0
            val primaryHasMuxed = primary.first.videoPreviewCandidates.any {
                it.hasAudio && it.companionAudioUrl == null && !it.isHls
            }
            val fallbackHasMuxed = fallback.first.videoPreviewCandidates.any {
                it.hasAudio && it.companionAudioUrl == null && !it.isHls
            }
            return if (fallbackMax > primaryMax ||
                (fallbackMax == primaryMax && fallback.first.videoQualities.size > primary.first.videoQualities.size) ||
                (fallbackMax == primaryMax && fallbackHasMuxed && !primaryHasMuxed)
            ) {
                fallback
            } else {
                primary
            }
        }

        internal fun mergeBackupPreviewStreams(
            chosen: Pair<MediaPreview, String>,
            backup: Pair<MediaPreview, String>
        ): Pair<MediaPreview, String> {
            val primary = chosen.first
            val extra = backup.first
            val combinedVideos = (primary.videoPreviewCandidates + extra.videoPreviewCandidates)
                .distinctBy { it.url to it.companionAudioUrl }
            val audibleVideos = combinedVideos.filter { it.hasAudio }
            val silentVideos = combinedVideos.filter { !it.hasAudio }
            val originalAudible = audibleVideos.filter { it.isOriginalAudioPreferred }
            val videoPool = originalAudible.ifEmpty { audibleVideos }.ifEmpty { silentVideos }
            val orderedVideos = videoPool.filter { it.companionAudioUrl == null && !it.isHls } +
                videoPool.filter { it.companionAudioUrl != null || it.isHls }
            val mergedVideos = orderedVideos.take(8)

            val combinedAudios = (primary.audioPreviewCandidates + extra.audioPreviewCandidates)
                .distinctBy { it.url }
            val originalAudios = combinedAudios.filter { it.isOriginalAudioPreferred }
            val mergedAudios = originalAudios.ifEmpty { combinedAudios }.take(8)

            val bestVideoCandidate = mergedVideos.firstOrNull()
            val bestAudioCandidate = mergedAudios.firstOrNull()
            val updated = primary.copy(
                audioPreviewUrl = bestAudioCandidate?.url ?: primary.audioPreviewUrl ?: extra.audioPreviewUrl,
                videoPreviewUrl = bestVideoCandidate?.url ?: primary.videoPreviewUrl ?: extra.videoPreviewUrl,
                companionAudioUrl = bestVideoCandidate?.companionAudioUrl ?: primary.companionAudioUrl ?: extra.companionAudioUrl,
                previewHeaders = bestVideoCandidate?.headers?.ifEmpty { primary.previewHeaders } ?: primary.previewHeaders.ifEmpty { extra.previewHeaders },
                videoPreviewCandidates = mergedVideos,
                audioPreviewCandidates = mergedAudios
            )
            return updated to chosen.second
        }

        internal fun formatCompactEta(etaSeconds: Long, language: AppLanguage): String {
            if (etaSeconds <= 0L) return ""
            val isEng = language == AppLanguage.ENG
            val secUnit = if (isEng) "s" else "d"
            val hourUnit = if (isEng) "h" else "j"
            return when {
                etaSeconds < 60L -> "${etaSeconds}$secUnit"
                etaSeconds < 3_600L -> {
                    val m = etaSeconds / 60L
                    val s = etaSeconds % 60L
                    if (s == 0L) "${m}m" else "${m}m ${s}$secUnit"
                }
                else -> {
                    val h = etaSeconds / 3_600L
                    val m = (etaSeconds % 3_600L) / 60L
                    "${h}$hourUnit ${m}m"
                }
            }
        }

        internal fun mapDownloadPassProgress(
            outputFormat: OutputFormat,
            passIndex: Int,
            rawPercent: Float,
            downloadCeilingPercent: Float = 92f
        ): Float {
            val cleanRaw = rawPercent.coerceIn(0f, 100f)
            val ceiling = downloadCeilingPercent.coerceIn(10f, 95f)
            return when (outputFormat) {
                OutputFormat.MP3 -> {
                    val mp3Cap = (ceiling - 2f).coerceAtLeast(10f)
                    (cleanRaw * (mp3Cap / 100f)).coerceIn(0f, mp3Cap)
                }
                OutputFormat.MP4 -> {
                    val mp4Cap = (ceiling - 1f).coerceAtLeast(10f)
                    val videoCap = (mp4Cap * 0.93f)
                    val audioSpan = (mp4Cap - videoCap).coerceAtLeast(1f)
                    if (passIndex <= 0) {
                        (cleanRaw * (videoCap / 100f)).coerceIn(0f, videoCap)
                    } else {
                        (videoCap + cleanRaw * (audioSpan / 100f)).coerceIn(videoCap, mp4Cap)
                    }
                }
                OutputFormat.JPG -> cleanRaw.coerceIn(0f, 95f)
            }
        }

        internal fun parseFfmpegTimeMs(ffmpegLine: String): Long? {
            val match = Regex("""time=(\d+):(\d{2}):(\d{2})(?:\.(\d+))?""").find(ffmpegLine)
                ?: return null
            val h = match.groupValues[1].toLongOrNull() ?: 0L
            val m = match.groupValues[2].toLongOrNull() ?: 0L
            val s = match.groupValues[3].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[4].padEnd(3, '0').take(3)
            val ms = fracRaw.toLongOrNull() ?: 0L
            return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
        }

        internal fun formatSec(ms: Long): String =
            String.format(Locale.US, "%.3f", ms.coerceAtLeast(0L) / 1000.0)

        internal fun parseFfmpegDurationMs(ffmpegOutput: String): Long {
            val match = Regex("""Duration:\s*(\d+):(\d{2}):(\d{2})(?:\.(\d+))?""").find(ffmpegOutput)
                ?: return 0L
            val h = match.groupValues[1].toLongOrNull() ?: 0L
            val m = match.groupValues[2].toLongOrNull() ?: 0L
            val s = match.groupValues[3].toLongOrNull() ?: 0L
            val fracRaw = match.groupValues[4].padEnd(3, '0').take(3)
            val ms = fracRaw.toLongOrNull() ?: 0L
            return ((h * 3600L) + (m * 60L) + s) * 1000L + ms
        }

        internal fun buildAudioFilterChain(
            fadeInSeconds: Int,
            fadeOutSeconds: Int,
            volumePercent: Int,
            clipDurationMs: Long,
            resetPts: Boolean = false,
            useCompatMode: Boolean = false
        ): String? {
            val filters = mutableListOf<String>()
            val clipSec = clipDurationMs.coerceAtLeast(0L) / 1000.0

            if (fadeInSeconds > 0 && clipSec > 0.1) {
                val safeIn = minOf(fadeInSeconds.toDouble(), clipSec * 0.5)
                filters += String.format(Locale.US, "afade=t=in:st=0:d=%.3f", safeIn)
            }
            if (fadeOutSeconds > 0 && clipSec > 0.1) {
                val safeOut = minOf(fadeOutSeconds.toDouble(), clipSec * 0.5)
                val outStart = (clipSec - safeOut).coerceAtLeast(0.0)
                filters += String.format(Locale.US, "afade=t=out:st=%.3f:d=%.3f", outStart, safeOut)
            }

            val clampedVol = volumePercent.coerceIn(0, MediaEditConfig.MAX_VOLUME_PERCENT)
            if (clampedVol == 0) {
                filters += "volume=0"
            } else if (clampedVol != 100) {
                val gain = MediaEditConfig.linearGainForPercent(clampedVol)
                if (clampedVol > 100 && !useCompatMode) {
                    val boostFraction = (clampedVol - 100) / 100.0
                    val ratio = 1.2 + (boostFraction * 0.8)
                    // Run in 32-bit float with gentle soft-knee RMS leveling and program-adaptive lookahead true-peak ceiling (-1.2 dBFS)
                    filters += "aformat=sample_fmts=fltp"
                    filters += String.format(
                        Locale.US,
                        "acompressor=threshold=-18dB:ratio=%.2f:attack=15:release=220:knee=8:detection=rms",
                        ratio
                    )
                    filters += String.format(Locale.US, "volume=%.2f", gain)
                    filters += "alimiter=limit=0.87:attack=10:release=260:asc=1:asc_level=0.8:level=0"
                } else {
                    val safeCompatGain = if (useCompatMode) minOf(gain, 2.0) else gain
                    filters += String.format(Locale.US, "volume=%.2f", safeCompatGain)
                }
            }

            if (filters.isEmpty()) return null
            if (resetPts) {
                filters.add(0, "asetpts=PTS-STARTPTS")
            }
            return filters.joinToString(",")
        }

        internal fun buildAudioEditCommand(
            ffmpegBin: String,
            inputFile: File,
            outputFile: File,
            edit: MediaEditConfig,
            actualDurationMs: Long,
            audioKbps: Int,
            useCompatMode: Boolean = false
        ): List<String> = buildList {
            val norm = edit.normalized(actualDurationMs)
            val needsTrim = norm.hasTrim(actualDurationMs)
            val clipDurMs = norm.effectiveClipDurationMs(actualDurationMs)
                .takeIf { it > 0L }
                ?: actualDurationMs

            add(ffmpegBin)
            add("-nostdin")
            add("-y")
            if (useCompatMode) {
                add("-err_detect")
                add("ignore_err")
            }
            if (needsTrim && norm.trimStartMs > 0L) {
                add("-ss")
                add(formatSec(norm.trimStartMs))
            }
            add("-i")
            add(inputFile.absolutePath)
            if (needsTrim && clipDurMs > 0L) {
                add("-t")
                add(formatSec(clipDurMs))
            }
            add("-vn")
            add("-sn")
            add("-dn")
            add("-map")
            add("0:a:0")
            if (useCompatMode) {
                add("-ac")
                add("2")
            }
            val filterChain = buildAudioFilterChain(
                fadeInSeconds = norm.fadeInSeconds,
                fadeOutSeconds = norm.fadeOutSeconds,
                volumePercent = norm.volumePercent,
                clipDurationMs = clipDurMs,
                resetPts = useCompatMode || (needsTrim && norm.trimStartMs > 0L) || norm.fadeInSeconds > 0 || norm.fadeOutSeconds > 0,
                useCompatMode = useCompatMode
            )
            val resampleFilter = "aresample=44100"
            add("-af")
            if (filterChain != null) {
                add("$filterChain,$resampleFilter")
            } else {
                add(resampleFilter)
            }
            add("-c:a")
            add("libmp3lame")
            add("-b:a")
            add("${audioKbps}k")
            // Use -compression_level 3 (LAME standard CBR quality) instead of 0 for much faster mobile encoding; never use -q:a 0 (overrides -b:a into VBR)
            add("-compression_level")
            add("3")
            add("-ar")
            add("44100")
            add(outputFile.absolutePath)
        }

        internal fun buildVideoTrimCopyCommand(
            ffmpegBin: String,
            inputFile: File,
            outputFile: File,
            trimStartMs: Long,
            clipDurationMs: Long,
            writeFastStart: Boolean = true,
            title: String? = null,
            artist: String? = null
        ): List<String> = buildList {
            add(ffmpegBin)
            add("-nostdin")
            add("-y")
            if (trimStartMs > 0L) {
                add("-ss")
                add(formatSec(trimStartMs))
            }
            add("-i")
            add(inputFile.absolutePath)
            if (clipDurationMs > 0L) {
                add("-t")
                add(formatSec(clipDurationMs))
            }
            add("-map")
            add("0:v:0")
            add("-map")
            add("0:a:0?")
            add("-c")
            add("copy")
            add("-avoid_negative_ts")
            add("make_zero")
            if (writeFastStart) {
                add("-movflags")
                add("+faststart")
            }
            if (!title.isNullOrBlank()) {
                add("-metadata")
                add("title=$title")
            }
            if (!artist.isNullOrBlank()) {
                add("-metadata")
                add("artist=$artist")
            }
            add(outputFile.absolutePath)
        }

        internal fun buildVideoAudioEffectsCommand(
            ffmpegBin: String,
            inputFile: File,
            outputFile: File,
            fadeInSeconds: Int,
            fadeOutSeconds: Int,
            volumePercent: Int,
            clipDurationMs: Long,
            useCompatMode: Boolean = false,
            writeFastStart: Boolean = true,
            title: String? = null,
            artist: String? = null
        ): List<String> = buildList {
            add(ffmpegBin)
            add("-nostdin")
            add("-y")
            if (useCompatMode) {
                add("-err_detect")
                add("ignore_err")
            }
            add("-i")
            add(inputFile.absolutePath)
            add("-map")
            add("0:v:0")
            add("-map")
            add("0:a:0")
            add("-c:v")
            add("copy")
            if (useCompatMode) {
                add("-ac")
                add("2")
            }
            val filterChain = buildAudioFilterChain(
                fadeInSeconds = fadeInSeconds,
                fadeOutSeconds = fadeOutSeconds,
                volumePercent = volumePercent,
                clipDurationMs = clipDurationMs,
                resetPts = useCompatMode || fadeInSeconds > 0 || fadeOutSeconds > 0,
                useCompatMode = useCompatMode
            )
            if (filterChain != null) {
                add("-af")
                add(filterChain)
            }
            add("-c:a")
            add("aac")
            add("-b:a")
            add("256k")
            if (writeFastStart) {
                add("-movflags")
                add("+faststart")
            }
            if (!title.isNullOrBlank()) {
                add("-metadata")
                add("title=$title")
            }
            if (!artist.isNullOrBlank()) {
                add("-metadata")
                add("artist=$artist")
            }
            add(outputFile.absolutePath)
        }

        internal fun extractPreviewStreams(
            root: JSONObject,
            entry: JSONObject?,
            formats: JSONArray?,
            platform: PlatformSource
        ): PreviewStreams {
            val baseHeaders = extractHeadersMap(entry?.optJSONObject("http_headers") ?: root.optJSONObject("http_headers"))
                .toMutableMap()
            val baseCookie = entry?.optString("cookies").orEmpty().ifBlank { root.optString("cookies").orEmpty() }
            if (baseCookie.isNotBlank() && baseHeaders.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                baseHeaders["Cookie"] = baseCookie
            }
            val declaredVideoLangBase = (entry?.optNonNullString("language", "") ?: "")
                .ifBlank { root.optNonNullString("language", "") }
                .lowercase(Locale.US)
                .substringBefore('-')
                .substringBefore('_')
                .trim()

            val candidates = buildList {
                if (formats != null) {
                    for (i in 0 until formats.length()) {
                        val f = formats.optJSONObject(i) ?: continue
                        if (f.optBoolean("has_drm", false)) continue
                        val url = f.optString("url").trim()
                        if (!AudioWaveformExtractor.isSafeHttpsStreamUrl(url)) continue
                        val ext = f.optNonNullString("ext", "").lowercase(Locale.US)
                        val vcodec = f.optNonNullString("vcodec", "unknown").lowercase(Locale.US)
                        // Skip image storyboards / thumbnails so video preview never renders a static sheet
                        if (ext in STORYBOARD_EXTS || vcodec == "images") continue
                        val proto = f.optNonNullString("protocol", "").lowercase(Locale.US)
                        // Media3 build bundles ExoPlayer + HLS; skip raw DASH .mpd manifests
                        val isDashMpd = ext == "mpd" || url.contains(".mpd", ignoreCase = true) || proto.contains("dash_mpd")
                        if (isDashMpd) continue
                        val isHls = proto.contains("m3u8") ||
                            proto.contains("hls") ||
                            url.contains(".m3u8", ignoreCase = true) ||
                            url.contains("/hls_playlist/", ignoreCase = true) ||
                            ext == "m3u8"
                        val isHlsOrDashSegments = isHls || proto.contains("dash")
                        val fmtHeaders = extractHeadersMap(f.optJSONObject("http_headers"))
                        val merged = baseHeaders.toMutableMap().apply { putAll(fmtHeaders) }
                        val fmtCookie = f.optString("cookies").trim()
                        if (fmtCookie.isNotBlank() && merged.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                            merged["Cookie"] = fmtCookie
                        }
                        add(
                            RawPreviewCandidate(
                                url = url,
                                formatId = f.optNonNullString("format_id", ""),
                                ext = ext,
                                vcodec = vcodec,
                                acodec = f.optNonNullString("acodec", "unknown").lowercase(Locale.US),
                                height = f.optInt("height", 0),
                                abr = f.optDouble("abr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                                tbr = f.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                                isProgressive = !isHlsOrDashSegments,
                                isHls = isHls,
                                language = f.optNonNullString("language", "").lowercase(Locale.US),
                                formatNote = f.optNonNullString("format_note", "").lowercase(Locale.US),
                                languagePreference = f.optInt("language_preference", Int.MIN_VALUE),
                                headers = merged
                            )
                        )
                    }
                }
            }

            val topUrl = (entry ?: root).optString("url").trim()
                .takeIf { url ->
                    AudioWaveformExtractor.isSafeHttpsStreamUrl(url) &&
                        !url.endsWith(".jpg", ignoreCase = true) &&
                        !url.endsWith(".png", ignoreCase = true) &&
                        !url.endsWith(".webp", ignoreCase = true) &&
                        !url.contains(".mpd", ignoreCase = true)
                }

            return extractPreviewStreamsFromCandidates(
                candidates = candidates,
                platform = platform,
                declaredVideoLangBase = declaredVideoLangBase,
                topUrl = topUrl,
                baseHeaders = baseHeaders
            )
        }

        internal fun extractPreviewStreamsFromCandidates(
            candidates: List<RawPreviewCandidate>,
            platform: PlatformSource,
            declaredVideoLangBase: String = "",
            topUrl: String? = null,
            baseHeaders: Map<String, String> = emptyMap()
        ): PreviewStreams {
            fun normalizeLangBase(code: String): String =
                code.lowercase(Locale.US).substringBefore('-').substringBefore('_').trim()

            fun RawPreviewCandidate.originalAudioRank(): Int {
                if (formatNote.contains("descriptive") || languagePreference <= -10) return -1
                if (languagePreference >= 10 || formatNote.contains("original")) return 4
                val candLangBase = normalizeLangBase(language)
                if (declaredVideoLangBase.isNotBlank() && candLangBase == declaredVideoLangBase) return 3
                if (languagePreference >= 5 || formatNote.contains("(default)")) return 1
                return 0
            }

            fun RawPreviewCandidate.isH264(): Boolean =
                vcodec.startsWith("avc1") || vcodec.startsWith("h264")

            val nonWatermarkedMuxed = candidates.filter { c ->
                c.vcodec != "none" &&
                    c.acodec != "none" &&
                    !(platform == PlatformSource.TIKTOK && c.formatId.contains("download", ignoreCase = true))
            }
            val anyMuxed = nonWatermarkedMuxed.ifEmpty {
                candidates.filter { it.vcodec != "none" && it.acodec != "none" }
            }

            val audioOnly = candidates.filter { it.vcodec == "none" && it.acodec != "none" }
            val progAudioOnly = audioOnly.filter { it.isProgressive }
            val distinctAudioLangs = audioOnly
                .mapNotNull { it.language.takeIf(String::isNotBlank)?.let(::normalizeLangBase) }
                .toSet()
            val hasExplicitOriginalTrack = audioOnly.any { it.originalAudioRank() >= 3 }
            val hasMultiAudioTracks = platform == PlatformSource.YOUTUBE && (
                distinctAudioLangs.size > 1 ||
                    audioOnly.any { it.languagePreference >= 10 || it.formatNote.contains("original") }
                )

            val preferredProgPool = if (hasMultiAudioTracks && hasExplicitOriginalTrack) {
                progAudioOnly.filter { it.originalAudioRank() >= 3 }.ifEmpty { progAudioOnly }
            } else {
                progAudioOnly
            }
            val orderedProgM4a = preferredProgPool
                .filter { it.ext == "m4a" || it.acodec.startsWith("mp4a") }
                .sortedWith(
                    compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }
                        .thenBy { it.formatId.contains("drc", ignoreCase = true) }
                        .thenByDescending { it.abr.coerceAtLeast(it.tbr) }
                )
            val orderedProgOther = preferredProgPool
                .filter { cand -> orderedProgM4a.none { it.url == cand.url } }
                .sortedWith(
                    compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }
                        .thenBy { it.formatId.contains("drc", ignoreCase = true) }
                        .thenByDescending { it.abr.coerceAtLeast(it.tbr) }
                )
            val orderedProgAudios = (orderedProgM4a + orderedProgOther).distinctBy { it.url }

            val hlsAudioOnly = candidates
                .filter { it.isHls && it.vcodec == "none" }
                .sortedWith(
                    compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }
                        .thenByDescending { it.abr.coerceAtLeast(it.tbr) }
                )
                .firstOrNull()

            val chosenAudioOnly = orderedProgAudios.firstOrNull()
                ?: audioOnly.sortedWith(
                    compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }
                        .thenByDescending { it.abr.coerceAtLeast(it.tbr) }
                ).firstOrNull()

            val progMuxed = anyMuxed.filter { it.isProgressive }
            val chosenProgMuxed = progMuxed
                .filter { it.ext == "mp4" && it.isH264() && it.height in 360..720 }
                .sortedWith(compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }.thenByDescending { it.height })
                .firstOrNull()
                ?: progMuxed.filter { it.ext == "mp4" && it.height in 360..720 }
                    .sortedWith(compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }.thenByDescending { it.height })
                    .firstOrNull()
                ?: progMuxed.filter { it.ext == "mp4" && it.isH264() && it.height in 1..1080 }
                    .sortedWith(compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }.thenByDescending { it.height })
                    .firstOrNull()
                ?: progMuxed.filter { it.ext == "mp4" && it.height in 1..1080 }
                    .sortedWith(compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }.thenByDescending { it.height })
                    .firstOrNull()
                ?: progMuxed.maxByOrNull { it.tbr }

            val altProgMuxed = progMuxed
                .filter { it.url != chosenProgMuxed?.url && it.ext == "mp4" }
                .sortedWith(
                    compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }
                        .thenByDescending { it.isH264() }
                        .thenBy { kotlin.math.abs(it.height - 480) }
                )
                .firstOrNull()

            val videoOnly = candidates.filter { it.vcodec != "none" && it.acodec == "none" }
            val progVideoOnly = videoOnly.filter { it.isProgressive }
            val chosenProgVideoOnly = progVideoOnly
                .filter { it.ext == "mp4" && it.isH264() && it.height in 360..720 }
                .maxByOrNull { it.height }
                ?: progVideoOnly.filter { it.ext == "mp4" && it.height in 360..720 }.maxByOrNull { it.height }
                ?: progVideoOnly.filter { it.ext == "mp4" && it.height in 1..1080 }.maxByOrNull { it.height }
                ?: progVideoOnly.maxByOrNull { it.height }

            val hlsFallbackMuxed = anyMuxed.filter { it.isHls }
                .sortedWith(compareByDescending<RawPreviewCandidate> { it.originalAudioRank() }.thenByDescending { it.height })
                .firstOrNull()
                ?: candidates.filter { it.isHls && it.vcodec != "none" }.maxByOrNull { it.height }
            val mediaHasAnyAudio = audioOnly.isNotEmpty() || anyMuxed.isNotEmpty()

            // Multi-audio YouTube videos can carry an unverified/region-dubbed audio track inside single muxed itags (e.g. 18);
            // prefer pairing split H.264 video with the verified original-language audio track whenever multi-audio dubs exist.
            val splitVideoOriginalAudioReady = chosenProgVideoOnly != null && chosenAudioOnly != null && chosenAudioOnly.originalAudioRank() >= 3
            val preferSplitOriginalOverMuxed = hasMultiAudioTracks &&
                splitVideoOriginalAudioReady &&
                (chosenProgMuxed == null || chosenProgMuxed.originalAudioRank() < 3)
            val muxedIsOriginalPreferred = !hasMultiAudioTracks ||
                (chosenProgMuxed != null && chosenProgMuxed.originalAudioRank() >= 3)

            val (resolvedVideo, resolvedCompanionAudio) = when {
                chosenProgVideoOnly != null && chosenAudioOnly != null && preferSplitOriginalOverMuxed -> {
                    chosenProgVideoOnly.url to chosenAudioOnly.url
                }
                chosenProgMuxed != null -> chosenProgMuxed.url to null
                chosenProgVideoOnly != null -> chosenProgVideoOnly.url to chosenAudioOnly?.url
                hlsFallbackMuxed != null -> {
                    val comp = if (hlsFallbackMuxed.acodec == "none") (hlsAudioOnly ?: chosenAudioOnly)?.url else null
                    hlsFallbackMuxed.url to comp
                }
                else -> topUrl to chosenAudioOnly?.url
            }
            val resolvedAudio = chosenAudioOnly?.url ?: resolvedVideo
            val resolvedHeaders = when {
                chosenProgVideoOnly != null && preferSplitOriginalOverMuxed -> chosenProgVideoOnly.headers
                else -> chosenProgMuxed?.headers
                    ?: chosenProgVideoOnly?.headers
                    ?: hlsFallbackMuxed?.headers
                    ?: chosenAudioOnly?.headers
                    ?: baseHeaders
            }

            fun buildSplitVideoOriginalCandidates(): List<PreviewStreamCandidate> {
                if (chosenProgVideoOnly == null) return emptyList()
                val pairingAudios = orderedProgAudios.take(3).ifEmpty { listOfNotNull(chosenAudioOnly) }
                return pairingAudios.map { audioCand ->
                    PreviewStreamCandidate(
                        url = chosenProgVideoOnly.url,
                        companionAudioUrl = audioCand.url,
                        headers = chosenProgVideoOnly.headers,
                        companionAudioHeaders = audioCand.headers,
                        companionAudioIsHls = audioCand.isHls,
                        isHls = false,
                        hasAudio = true,
                        isOriginalAudioPreferred = !hasMultiAudioTracks || audioCand.originalAudioRank() >= 3
                    )
                }
            }

            val videoCandidateList = buildList {
                if (preferSplitOriginalOverMuxed) {
                    addAll(buildSplitVideoOriginalCandidates())
                }
                chosenProgMuxed?.let {
                    add(
                        PreviewStreamCandidate(
                            url = it.url,
                            headers = it.headers,
                            isHls = false,
                            hasAudio = true,
                            isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                        )
                    )
                }
                if (!preferSplitOriginalOverMuxed) {
                    addAll(buildSplitVideoOriginalCandidates())
                }
                altProgMuxed?.let {
                    add(
                        PreviewStreamCandidate(
                            url = it.url,
                            headers = it.headers,
                            isHls = false,
                            hasAudio = true,
                            isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                        )
                    )
                }
                hlsFallbackMuxed?.let { h ->
                    val needsCompanion = h.acodec == "none" || (hasMultiAudioTracks && h.originalAudioRank() < 3 && hlsAudioOnly != null)
                    val hlsCompanion = if (needsCompanion) (hlsAudioOnly ?: chosenAudioOnly) else null
                    val hlsHasAudio = h.acodec != "none" || hlsCompanion != null
                    val hlsOrigPref = if (!hasMultiAudioTracks) {
                        true
                    } else if (hlsCompanion != null) {
                        hlsCompanion.originalAudioRank() >= 3
                    } else {
                        h.originalAudioRank() >= 3
                    }
                    if (hlsHasAudio || !mediaHasAnyAudio) {
                        add(
                            PreviewStreamCandidate(
                                url = h.url,
                                companionAudioUrl = hlsCompanion?.url,
                                headers = h.headers,
                                companionAudioHeaders = hlsCompanion?.headers ?: h.headers,
                                companionAudioIsHls = hlsCompanion?.isHls == true,
                                isHls = true,
                                hasAudio = hlsHasAudio,
                                isOriginalAudioPreferred = hlsOrigPref
                            )
                        )
                    }
                }
                if (topUrl != null) {
                    val topIsHls = topUrl.contains(".m3u8", ignoreCase = true) || topUrl.contains("/hls_playlist/", ignoreCase = true)
                    val topComp = if (topIsHls) null else chosenAudioOnly
                    val topHasAudio = topIsHls || topComp != null || !mediaHasAnyAudio
                    if (topHasAudio || !mediaHasAnyAudio) {
                        add(
                            PreviewStreamCandidate(
                                url = topUrl,
                                companionAudioUrl = topComp?.url,
                                headers = baseHeaders,
                                companionAudioHeaders = topComp?.headers ?: baseHeaders,
                                companionAudioIsHls = topComp?.isHls == true,
                                isHls = topIsHls,
                                hasAudio = topHasAudio,
                                isOriginalAudioPreferred = muxedIsOriginalPreferred || (topComp != null && topComp.originalAudioRank() >= 3)
                            )
                        )
                    }
                }
                if (!mediaHasAnyAudio && chosenProgVideoOnly != null) {
                    add(
                        PreviewStreamCandidate(
                            url = chosenProgVideoOnly.url,
                            companionAudioUrl = null,
                            headers = chosenProgVideoOnly.headers,
                            isHls = false,
                            hasAudio = false,
                            isOriginalAudioPreferred = true
                        )
                    )
                }
            }.distinctBy { it.url to it.companionAudioUrl }.take(8)

            val audioCandidateList = buildList {
                for (audioCand in orderedProgAudios.take(3)) {
                    add(
                        PreviewStreamCandidate(
                            url = audioCand.url,
                            headers = audioCand.headers,
                            isHls = audioCand.isHls,
                            hasAudio = true,
                            isOriginalAudioPreferred = !hasMultiAudioTracks || audioCand.originalAudioRank() >= 3
                        )
                    )
                }
                if (orderedProgAudios.isEmpty()) {
                    chosenAudioOnly?.let {
                        add(
                            PreviewStreamCandidate(
                                url = it.url,
                                headers = it.headers,
                                isHls = it.isHls,
                                hasAudio = true,
                                isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                            )
                        )
                    }
                }
                if (!hasMultiAudioTracks || !hasExplicitOriginalTrack) {
                    chosenProgMuxed?.let {
                        add(
                            PreviewStreamCandidate(
                                url = it.url,
                                headers = it.headers,
                                isHls = false,
                                hasAudio = true,
                                isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                            )
                        )
                    }
                    altProgMuxed?.let {
                        add(
                            PreviewStreamCandidate(
                                url = it.url,
                                headers = it.headers,
                                isHls = false,
                                hasAudio = true,
                                isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                            )
                        )
                    }
                }
                hlsAudioOnly?.let {
                    add(
                        PreviewStreamCandidate(
                            url = it.url,
                            headers = it.headers,
                            isHls = true,
                            hasAudio = true,
                            isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                        )
                    )
                }
                if (!hasMultiAudioTracks || !hasExplicitOriginalTrack) {
                    hlsFallbackMuxed?.let {
                        add(
                            PreviewStreamCandidate(
                                url = it.url,
                                headers = it.headers,
                                isHls = true,
                                hasAudio = true,
                                isOriginalAudioPreferred = !hasMultiAudioTracks || it.originalAudioRank() >= 3
                            )
                        )
                    }
                }
                if (topUrl != null) {
                    val topIsHls = topUrl.contains(".m3u8", ignoreCase = true) || topUrl.contains("/hls_playlist/", ignoreCase = true)
                    add(
                        PreviewStreamCandidate(
                            url = topUrl,
                            headers = baseHeaders,
                            isHls = topIsHls,
                            hasAudio = true,
                            isOriginalAudioPreferred = !hasMultiAudioTracks
                        )
                    )
                }
            }.distinctBy { it.url }.take(8)

            return PreviewStreams(
                audioUrl = resolvedAudio,
                videoUrl = resolvedVideo,
                companionAudioUrl = resolvedCompanionAudio,
                headers = resolvedHeaders,
                videoCandidates = videoCandidateList,
                audioCandidates = audioCandidateList
            )
        }

        private fun extractHeadersMap(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key, "").trim()
                if (value.isNotEmpty()) {
                    map[key] = value
                }
            }
            return map
        }

        private val REQUIRED_FFMPEG_LIB_NAMES = listOf(
            "libavcodec.so",
            "libavdevice.so",
            "libavfilter.so",
            "libavformat.so",
            "libavutil.so",
            "libswresample.so",
            "libswscale.so",
            "libpostproc.so",
            "libmp3lame.so",
            "libsoxr.so",
            "libx264.so"
        )

        private val EXCLUDED_MEDIA_ARTIFACT_EXTS = setOf(
            "part", "ytdl", "tmp", "temp", "aria2", "json", "txt", "description",
            "m3u8", "mpd", "vtt", "srt", "ass", "jpg", "jpeg", "webp", "png", "avif"
        )

        internal fun areFfmpegLibsIntact(ffLibDir: File): Boolean {
            if (!ffLibDir.isDirectory) return false
            val entries = ffLibDir.listFiles() ?: return false
            if (entries.size < 30) return false
            return REQUIRED_FFMPEG_LIB_NAMES.all { libName ->
                File(ffLibDir, libName).exists()
            }
        }

        internal fun isDownloadMediaArtifact(file: File): Boolean {
            if (!file.isFile || file.length() <= 0L) return false
            val lower = file.name.lowercase(Locale.US)
            if (".part" in lower || lower.endsWith(".info.json")) return false
            val ext = file.extension.lowercase(Locale.US)
            if (ext in EXCLUDED_MEDIA_ARTIFACT_EXTS) return false
            return true
        }

        internal fun summarizeFfmpegFailureTail(tail: String, exitCode: Int): String {
            val criticalLine = tail.lineSequence()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .lastOrNull { line ->
                    val l = line.lowercase(Locale.US)
                    "error" in l || "invalid" in l || "cannot" in l ||
                        "permission" in l || "no such" in l || "failed" in l || "unable" in l
                }
            val cleaned = criticalLine?.replace(Regex("""\s+"""), " ")?.take(140)
            return if (!cleaned.isNullOrBlank()) {
                "exit $exitCode: $cleaned"
            } else {
                "exit $exitCode"
            }
        }

        internal fun parseYtdlpZipAppVersion(ytdlpBinary: File): String? {
            if (!ytdlpBinary.isFile || ytdlpBinary.length() <= 0L) return null
            return runCatching {
                ZipFile(ytdlpBinary).use { zip ->
                    val entry = zip.getEntry("yt_dlp/version.py") ?: return@use null
                    val text = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                    Regex("""__version__\s*=\s*['"]([^'"]+)['"]""")
                        .find(text)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
        }

        private const val MAX_IMAGE_DOWNLOAD_BYTES = 20L * 1024L * 1024L

        internal val PHOTO_FALLBACK_PLATFORMS = setOf(
            PlatformSource.INSTAGRAM,
            PlatformSource.PINTEREST,
            PlatformSource.X,
            PlatformSource.FACEBOOK
        )

        internal fun shouldAttemptPhotoFallback(platform: PlatformSource, rawError: String?): Boolean {
            if (platform !in PHOTO_FALLBACK_PLATFORMS) return false
            val lower = rawError.orEmpty().lowercase(Locale.US)
            if ("private" in lower ||
                "login required" in lower ||
                "drm" in lower ||
                "is_live" in lower ||
                "suspended" in lower ||
                "does not exist" in lower ||
                "not found" in lower ||
                "http error 404" in lower ||
                "deleted" in lower
            ) {
                return false
            }
            return "no video formats found" in lower ||
                "there is no video in this post" in lower ||
                "no video could be found" in lower ||
                "no video" in lower ||
                "unsupported url" in lower ||
                "cannot parse data" in lower ||
                "requested format is not available" in lower ||
                "cannot link executable" in lower ||
                "em_aarch64" in lower ||
                "em_x86_64" in lower
        }

        internal fun isAllowedPlatformPageHost(platform: PlatformSource, host: String): Boolean {
            val h = host.lowercase(Locale.US).trimEnd('.')
            return when (platform) {
                PlatformSource.INSTAGRAM ->
                    h == "instagram.com" || h == "www.instagram.com" || h.endsWith(".instagram.com")
                PlatformSource.PINTEREST ->
                    h == "pin.it" || h == "pinterest.com" || h.endsWith(".pinterest.com")
                PlatformSource.X ->
                    h == "x.com" || h == "www.x.com" || h == "mobile.x.com" ||
                        h == "twitter.com" || h == "www.twitter.com" || h == "mobile.twitter.com"
                PlatformSource.FACEBOOK ->
                    h == "facebook.com" || h.endsWith(".facebook.com") || h == "fb.watch"
                else -> false
            }
        }

        internal fun extractInstagramPostShortcode(url: String): String? {
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
            if (!isAllowedPlatformPageHost(PlatformSource.INSTAGRAM, host)) {
                return null
            }
            val segments = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
            val idx = segments.indexOfFirst { it.equals("p", ignoreCase = true) || it.equals("reel", ignoreCase = true) }
            if (idx < 0 || idx + 1 >= segments.size) return null
            return segments[idx + 1].takeIf { Regex("""^[A-Za-z0-9_-]{5,32}$""").matches(it) }
        }

        internal fun isAllowedPhotoImageUrl(platform: PlatformSource, rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true) || !uri.userInfo.isNullOrEmpty()) {
                return false
            }
            val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
            val path = uri.path.orEmpty().lowercase(Locale.US)
            return when (platform) {
                PlatformSource.INSTAGRAM ->
                    host.endsWith(".cdninstagram.com") ||
                        host.endsWith(".fbcdn.net") ||
                        host == "instagram.com" ||
                        host == "www.instagram.com"
                PlatformSource.PINTEREST ->
                    host.endsWith(".pinimg.com")
                PlatformSource.X ->
                    host == "pbs.twimg.com" && path.startsWith("/media/")
                PlatformSource.FACEBOOK ->
                    (host.endsWith(".fbcdn.net") || host.endsWith(".fbsbx.com")) &&
                        !host.startsWith("static.") &&
                        "/rsrc.php" !in path &&
                        "safe_image.php" !in path &&
                        "/emoji" !in path
                else -> false
            }
        }

        internal fun upgradePhotoImageUrl(platform: PlatformSource, rawUrl: String): String {
            return when (platform) {
                PlatformSource.PINTEREST -> rawUrl.replace(
                    Regex("""https://i\.pinimg\.com/(?:236x|474x|564x)/""", RegexOption.IGNORE_CASE),
                    "https://i.pinimg.com/originals/"
                )
                PlatformSource.X -> {
                    if (Regex("""[?&]name=""", RegexOption.IGNORE_CASE).containsMatchIn(rawUrl)) {
                        rawUrl.replace(Regex("""([?&]name=)[^&]+""", RegexOption.IGNORE_CASE), "$1orig")
                    } else if ('?' in rawUrl) {
                        "$rawUrl&name=orig"
                    } else {
                        "$rawUrl?name=orig"
                    }
                }
                else -> rawUrl
            }
        }

        internal fun buildPhotoImageCandidates(platform: PlatformSource, rawUrl: String): List<String> {
            return when (platform) {
                PlatformSource.PINTEREST -> buildList {
                    val orig = upgradePhotoImageUrl(platform, rawUrl)
                    val m736 = rawUrl.replace(
                        Regex("""https://i\.pinimg\.com/(?:originals|236x|474x|564x)/""", RegexOption.IGNORE_CASE),
                        "https://i.pinimg.com/736x/"
                    )
                    add(orig)
                    add(m736)
                    add(rawUrl)
                }.distinct()
                PlatformSource.X -> buildList {
                    add(upgradePhotoImageUrl(platform, rawUrl))
                    add(rawUrl)
                }.distinct()
                else -> listOf(rawUrl)
            }
        }

        internal fun hasOgVideoMeta(html: String): Boolean {
            return Regex("""<meta\b[^>]+(?:property|name)\s*=\s*["']og:video["']""", RegexOption.IGNORE_CASE)
                .containsMatchIn(html)
        }

        internal fun extractMetaTags(html: String): Map<String, String> {
            val metaMap = LinkedHashMap<String, String>()
            val tagRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
            val keyRegex = Regex("""(?:property|name)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            val contentRegex = Regex("""content\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
            for (tagMatch in tagRegex.findAll(html)) {
                val tag = tagMatch.value
                val keyMatch = keyRegex.find(tag) ?: continue
                val contentMatch = contentRegex.find(tag) ?: continue
                val key = keyMatch.groupValues[1].lowercase(Locale.US).trim()
                if (key !in metaMap) {
                    metaMap[key] = decodeHtmlEntities(contentMatch.groupValues[1]).trim()
                }
            }
            return metaMap
        }

        private fun extractJsonStringField(jsonText: String, key: String): String? {
            val match = Regex(""""${Regex.escape(key)}"\s*:\s*"((?:\\.|[^"\\])*)"""").find(jsonText)
                ?: return null
            val raw = match.groupValues[1]
            val sb = StringBuilder(raw.length)
            var i = 0
            while (i < raw.length) {
                val ch = raw[i]
                if (ch == '\\' && i + 1 < raw.length) {
                    when (val next = raw[i + 1]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 5 < raw.length) {
                                val code = raw.substring(i + 2, i + 6).toIntOrNull(16)
                                if (code != null) {
                                    sb.append(code.toChar())
                                    i += 4
                                }
                            }
                        }
                        else -> sb.append(next)
                    }
                    i += 2
                } else {
                    sb.append(ch)
                    i += 1
                }
            }
            return sb.toString()
        }

        internal fun parsePinterestOembedJson(canonicalUrl: String, jsonText: String): MediaPreview? {
            val thumb = extractJsonStringField(jsonText, "thumbnail_url")
                ?.trim()
                ?.takeIf { isAllowedPhotoImageUrl(PlatformSource.PINTEREST, it) }
                ?: return null
            val title = extractJsonStringField(jsonText, "title")
                ?.trim()
                ?.take(90)
                ?.ifBlank { "Foto Pinterest" }
                ?: "Foto Pinterest"
            val author = extractJsonStringField(jsonText, "author_name")?.trim().orEmpty()
            return MediaPreview(
                canonicalUrl = canonicalUrl,
                platform = PlatformSource.PINTEREST,
                title = title,
                creator = author,
                thumbnailUrl = thumb,
                durationSeconds = 0,
                videoQualities = emptyList(),
                isImageOnly = true,
                imageDownloadUrl = thumb
            )
        }

        internal fun parsePhotoMetaFromHtml(
            canonicalUrl: String,
            platform: PlatformSource,
            html: String
        ): MediaPreview? {
            if (platform !in PHOTO_FALLBACK_PLATFORMS || hasOgVideoMeta(html)) {
                return null
            }
            val metaMap = extractMetaTags(html)
            val metaImageUrl = (metaMap["og:image"] ?: metaMap["og:image:secure_url"] ?: metaMap["twitter:image"])
                ?.takeIf { isAllowedPhotoImageUrl(platform, it) }
            val imageUrl = metaImageUrl ?: if (platform == PlatformSource.PINTEREST) {
                Regex("""https://i\.pinimg\.com/(?:originals|736x)/[^"'\\<>\s)]+\.(?:jpg|jpeg|png|webp)""", RegexOption.IGNORE_CASE)
                    .find(html)
                    ?.value
                    ?.takeIf { isAllowedPhotoImageUrl(PlatformSource.PINTEREST, it) }
            } else {
                null
            } ?: return null

            val twitterTitle = metaMap["twitter:title"].orEmpty()
            val ogTitle = metaMap["og:title"].orEmpty()
            val ogDesc = metaMap["og:description"].orEmpty()
            val ogUrl = metaMap["og:url"].orEmpty()

            val displayCreator = when (platform) {
                PlatformSource.INSTAGRAM -> {
                    val igHandle = Regex("""\(@([A-Za-z0-9._]+)\)""").find(twitterTitle)?.groupValues?.getOrNull(1)
                        ?: Regex("""instagram\.com/([A-Za-z0-9._]+)/p/""").find(ogUrl)?.groupValues?.getOrNull(1)
                    igHandle?.let { "@$it" }.orEmpty()
                }
                PlatformSource.X -> {
                    metaMap["twitter:creator"].orEmpty().trim().takeIf { it.startsWith("@") }
                        ?: Regex("""\(@([A-Za-z0-9_]+)\)""").find(ogTitle)?.groupValues?.getOrNull(1)?.let { "@$it" }.orEmpty()
                }
                PlatformSource.FACEBOOK -> ""
                PlatformSource.PINTEREST -> ""
                else -> ""
            }

            val captionTitle = when (platform) {
                PlatformSource.INSTAGRAM ->
                    Regex("""on Instagram:\s*"(.*)"\s*$""", RegexOption.DOT_MATCHES_ALL)
                        .find(ogTitle)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?.replace(Regex("""\s+"""), " ")
                        ?.trim()
                        ?.take(90)
                        ?.takeIf { it.isNotBlank() }
                        ?: twitterTitle.substringBefore(" • ").trim().takeIf { it.isNotBlank() }
                        ?: "Foto Instagram"
                PlatformSource.X ->
                    ogDesc.replace(Regex("""\s+"""), " ").trim().take(90).takeIf { it.isNotBlank() }
                        ?: ogTitle.take(90).takeIf { it.isNotBlank() }
                        ?: "Foto X"
                PlatformSource.FACEBOOK ->
                    ogDesc.replace(Regex("""\s+"""), " ").trim().take(90).takeIf { it.isNotBlank() }
                        ?: ogTitle.take(90).takeIf { it.isNotBlank() }
                        ?: "Foto Facebook"
                PlatformSource.PINTEREST ->
                    ogTitle.take(90).takeIf { it.isNotBlank() }
                        ?: ogDesc.take(90).takeIf { it.isNotBlank() }
                        ?: "Foto Pinterest"
                else -> "Foto ${platform.displayName}"
            }

            return MediaPreview(
                canonicalUrl = canonicalUrl,
                platform = platform,
                title = captionTitle,
                creator = displayCreator,
                thumbnailUrl = imageUrl,
                durationSeconds = 0,
                videoQualities = emptyList(),
                isImageOnly = true,
                imageDownloadUrl = imageUrl
            )
        }

        private fun decodeHtmlEntities(raw: String): String {
            val basic = raw
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
            return Regex("""&#(x?[0-9A-Fa-f]+);""").replace(basic) { match ->
                val token = match.groupValues[1]
                val codePoint = if (token.startsWith("x", ignoreCase = true)) {
                    token.substring(1).toIntOrNull(16)
                } else {
                    token.toIntOrNull(10)
                }
                if (codePoint != null && codePoint in 0..0x10FFFF) {
                    String(Character.toChars(codePoint))
                } else {
                    match.value
                }
            }
        }
    }
}
