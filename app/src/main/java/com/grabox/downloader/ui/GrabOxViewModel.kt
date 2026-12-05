package com.grabox.downloader.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.grabox.downloader.data.DownloadHistoryStore
import com.grabox.downloader.data.MediaStoreSaver
import com.grabox.downloader.domain.AudioBitrate
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.ErrorMapper
import com.grabox.downloader.domain.FilenameSanitizer
import com.grabox.downloader.domain.GrabOxErrorCode
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaEngine
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.UrlValidationResult
import com.grabox.downloader.domain.UrlValidator
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.service.DownloadForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface PreviewPanelState {
    data object Empty : PreviewPanelState
    data class Loading(
        val canonicalUrl: String,
        val platform: PlatformSource? = null
    ) : PreviewPanelState
    data class Error(
        val code: GrabOxErrorCode,
        val message: String,
        val retryUrl: String
    ) : PreviewPanelState
    data class Ready(
        val preview: MediaPreview,
        val selectedFormat: OutputFormat = OutputFormat.MP3,
        val selectedAudioBitrate: AudioBitrate = AudioBitrate.KBPS_320,
        val selectedVideoQuality: VideoQualityOption? = preview.videoQualities.firstOrNull()
    ) : PreviewPanelState
}

data class GrabOxUiState(
    val urlInput: String = "",
    val isDarkTheme: Boolean = false,
    val previewState: PreviewPanelState = PreviewPanelState.Empty,
    val jobs: List<DownloadJob> = emptyList(),
    val isUpdatingEngine: Boolean = false,
    val engineBannerMessage: String? = null,
    val extractorVersion: String? = null
)

class GrabOxViewModel(
    application: Application,
    private val mediaEngine: MediaEngine,
    private val historyStore: DownloadHistoryStore
) : AndroidViewModel(application) {

    var customFileNameField by mutableStateOf(TextFieldValue(""))
        private set

    var customCreatorField by mutableStateOf(TextFieldValue(""))
        private set

    private val _uiState = MutableStateFlow(
        GrabOxUiState(
            isDarkTheme = historyStore.loadDarkModePreference(),
            jobs = historyStore.loadHistory()
        )
    )
    val uiState: StateFlow<GrabOxUiState> = _uiState.asStateFlow()

    private val downloadSemaphore = Semaphore(2)
    private val activeCoroutines = ConcurrentHashMap<String, Job>()
    private var metadataJob: Job? = null

    init {
        cleanupStaleWorkDirs()
        viewModelScope.launch {
            val initResult = mediaEngine.ensureInitialized()
            if (initResult.isSuccess) {
                _uiState.update { it.copy(extractorVersion = mediaEngine.getExtractorVersion()) }
                val autoResult = mediaEngine.autoUpdateStableIfNeeded()
                autoResult.onSuccess { updated ->
                    val latestVersion = mediaEngine.getExtractorVersion()
                    _uiState.update { state ->
                        state.copy(
                            extractorVersion = latestVersion ?: state.extractorVersion,
                            engineBannerMessage = if (updated) {
                                val verText = latestVersion?.let { " (v$it)" }.orEmpty()
                                "Engine yt-dlp otomatis diperbarui ke versi stable$verText."
                            } else {
                                state.engineBannerMessage
                            }
                        )
                    }
                }
            }
        }
    }

    fun onUrlInputChanged(value: String) {
        _uiState.update { state ->
            val resetPreview = if (value.isBlank() && state.previewState is PreviewPanelState.Error) {
                PreviewPanelState.Empty
            } else {
                state.previewState
            }
            state.copy(urlInput = value, previewState = resetPreview)
        }
    }

    fun onClearUrl() {
        metadataJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        _uiState.update {
            it.copy(urlInput = "", previewState = PreviewPanelState.Empty)
        }
    }

    fun onToggleTheme() {
        _uiState.update { state ->
            val next = !state.isDarkTheme
            historyStore.saveDarkModePreference(next)
            state.copy(isDarkTheme = next)
        }
    }

    fun onExternalSharedText(sharedText: String?) {
        if (sharedText.isNullOrBlank()) return
        val extracted = extractHttpsUrl(sharedText) ?: sharedText.trim()
        _uiState.update { it.copy(urlInput = extracted) }
        analyzeUrl(extracted)
    }

    fun analyzeCurrentUrl() {
        analyzeUrl(_uiState.value.urlInput)
    }

    fun analyzeUrl(rawInput: String) {
        metadataJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        when (val validation = UrlValidator.validateAndNormalize(rawInput)) {
            is UrlValidationResult.Invalid -> {
                _uiState.update {
                    it.copy(
                        previewState = PreviewPanelState.Error(
                            code = validation.code,
                            message = validation.message,
                            retryUrl = rawInput
                        )
                    )
                }
            }
            is UrlValidationResult.Valid -> {
                _uiState.update {
                    it.copy(
                        urlInput = validation.canonicalUrl,
                        previewState = PreviewPanelState.Loading(
                            canonicalUrl = validation.canonicalUrl,
                            platform = validation.platform
                        )
                    )
                }
                metadataJob = viewModelScope.launch {
                    val initRes = mediaEngine.ensureInitialized()
                    if (initRes.isFailure) {
                        val mapped = ErrorMapper.mapExtractorException(initRes.exceptionOrNull()?.message)
                        _uiState.update {
                            it.copy(
                                previewState = PreviewPanelState.Error(
                                    code = mapped.code,
                                    message = "Gagal menyiapkan modul pengunduh lokal di perangkat.",
                                    retryUrl = validation.canonicalUrl
                                )
                            )
                        }
                        return@launch
                    }

                    val previewResult = mediaEngine.fetchPreview(
                        canonicalUrl = validation.canonicalUrl,
                        platform = validation.platform
                    )
                    previewResult.fold(
                        onSuccess = { preview ->
                            val initialClipQualities = if (preview.carouselClips.isNotEmpty()) {
                                preview.carouselClips.first().videoQualities
                            } else {
                                preview.videoQualities
                            }
                            val initialTitle = preview.carouselClips.firstOrNull()?.title ?: preview.title
                            val defaultBaseName = FilenameSanitizer.sanitizeBaseName(initialTitle)
                            val defaultCreator = preview.creator.trim()
                            customFileNameField = TextFieldValue(
                                text = defaultBaseName,
                                selection = TextRange(defaultBaseName.length)
                            )
                            customCreatorField = TextFieldValue(
                                text = defaultCreator,
                                selection = TextRange(defaultCreator.length)
                            )
                            _uiState.update {
                                it.copy(
                                    previewState = PreviewPanelState.Ready(
                                        preview = preview,
                                        selectedFormat = OutputFormat.MP3,
                                        selectedAudioBitrate = AudioBitrate.KBPS_320,
                                        selectedVideoQuality = initialClipQualities.firstOrNull()
                                    )
                                )
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) return@fold
                            val mapped = ErrorMapper.mapExtractorException(err.message)
                            _uiState.update {
                                it.copy(
                                    previewState = PreviewPanelState.Error(
                                        code = mapped.code,
                                        message = mapped.userMessage,
                                        retryUrl = validation.canonicalUrl
                                    )
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    fun cancelMetadataFetch() {
        metadataJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        _uiState.update { it.copy(previewState = PreviewPanelState.Empty) }
    }

    fun onSelectOutputFormat(format: OutputFormat) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            state.copy(previewState = ready.copy(selectedFormat = format))
        }
    }

    fun onSelectAudioBitrate(bitrate: AudioBitrate) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            state.copy(previewState = ready.copy(selectedAudioBitrate = bitrate))
        }
    }

    fun onSelectVideoQuality(quality: VideoQualityOption) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            state.copy(previewState = ready.copy(selectedVideoQuality = quality))
        }
    }

    fun onSelectCarouselClip(clipIndex: Int) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val clips = ready.preview.carouselClips
            if (clipIndex !in clips.indices) return@update state
            val chosenClip = clips[clipIndex]
            val previousTitle = clips.getOrNull(ready.preview.selectedClipIndex)?.title ?: ready.preview.title
            val prevDefaultName = FilenameSanitizer.sanitizeBaseName(previousTitle)
            val nextDefaultName = FilenameSanitizer.sanitizeBaseName(chosenClip.title)
            if (customFileNameField.text == prevDefaultName) {
                customFileNameField = TextFieldValue(
                    text = nextDefaultName,
                    selection = TextRange(nextDefaultName.length)
                )
            }
            state.copy(
                previewState = ready.copy(
                    preview = ready.preview.copy(selectedClipIndex = clipIndex),
                    selectedVideoQuality = chosenClip.videoQualities.firstOrNull()
                        ?: ready.preview.videoQualities.firstOrNull()
                )
            )
        }
    }

    fun onCustomFileNameChanged(value: TextFieldValue) {
        customFileNameField = if (value.text.length > 100) {
            value.copy(text = value.text.take(100))
        } else {
            value
        }
    }

    fun onClearCustomFileName() {
        customFileNameField = TextFieldValue("")
    }

    fun onResetCustomFileName() {
        val ready = _uiState.value.previewState as? PreviewPanelState.Ready ?: return
        val activeClip = ready.preview.carouselClips.getOrNull(ready.preview.selectedClipIndex)
        val originalTitle = activeClip?.title ?: ready.preview.title
        val defaultName = FilenameSanitizer.sanitizeBaseName(originalTitle)
        customFileNameField = TextFieldValue(
            text = defaultName,
            selection = TextRange(defaultName.length)
        )
    }

    fun onCustomCreatorChanged(value: TextFieldValue) {
        customCreatorField = if (value.text.length > 80) {
            value.copy(text = value.text.take(80))
        } else {
            value
        }
    }

    fun onClearCustomCreator() {
        customCreatorField = TextFieldValue("")
    }

    fun onResetCustomCreator() {
        val ready = _uiState.value.previewState as? PreviewPanelState.Ready ?: return
        val defaultCreator = ready.preview.creator.trim()
        customCreatorField = TextFieldValue(
            text = defaultCreator,
            selection = TextRange(defaultCreator.length)
        )
    }

    fun enqueueCurrentSelection() {
        val ready = _uiState.value.previewState as? PreviewPanelState.Ready ?: return
        val preview = ready.preview
        val activeClip = preview.carouselClips.getOrNull(preview.selectedClipIndex)

        val targetUrl = activeClip?.clipUrl ?: preview.canonicalUrl
        val originalTitle = activeClip?.title ?: preview.title
        val rawCustomName = customFileNameField.text
        val effectiveTitle = FilenameSanitizer.sanitizeBaseName(
            rawTitle = rawCustomName,
            fallback = FilenameSanitizer.sanitizeBaseName(originalTitle)
        )
        val effectiveCreator = customCreatorField.text.trim()
        val targetThumb = activeClip?.thumbnailUrl ?: preview.thumbnailUrl
        val targetIndex = if (preview.isCarousel) {
            activeClip?.index ?: (preview.selectedClipIndex + 1)
        } else {
            null
        }

        val format = ready.selectedFormat
        val selectedQuality = ready.selectedVideoQuality
            ?: activeClip?.videoQualities?.firstOrNull()
            ?: preview.videoQualities.firstOrNull()

        if (format == OutputFormat.MP4 && selectedQuality == null) {
            _uiState.update {
                it.copy(
                    previewState = PreviewPanelState.Error(
                        code = GrabOxErrorCode.ERR_IG_IMAGE_ONLY,
                        message = "Tidak ada stream video yang tersedia untuk diunduh sebagai MP4.",
                        retryUrl = preview.canonicalUrl
                    )
                )
            }
            return
        }

        val estimatedBytes = if (format == OutputFormat.MP4) selectedQuality?.estimatedBytes else null
        if (!MediaStoreSaver.hasMinimumFreeSpace(getApplication(), estimatedBytes)) {
            _uiState.update {
                it.copy(
                    engineBannerMessage = "Ruang penyimpanan perangkat hampir penuh. Kosongkan minimal 50 MB sebelum mengunduh."
                )
            }
            return
        }

        val qualityLabel = when (format) {
            OutputFormat.MP3 -> ready.selectedAudioBitrate.label
            OutputFormat.MP4 -> selectedQuality?.label ?: "Terbaik"
        }
        val qualityTag = when (format) {
            OutputFormat.MP3 -> "${ready.selectedAudioBitrate.kbps}kbps"
            OutputFormat.MP4 -> selectedQuality?.label?.replace(" ", "_") ?: "video"
        }
        val targetFileName = FilenameSanitizer.buildTargetFileName(
            customName = rawCustomName,
            originalTitle = originalTitle,
            qualityTag = qualityTag,
            extension = format.extension
        )

        val job = DownloadJob(
            id = "grabox_${UUID.randomUUID().toString().take(12)}",
            canonicalUrl = targetUrl,
            platform = preview.platform,
            title = effectiveTitle,
            creator = effectiveCreator,
            thumbnailUrl = targetThumb,
            outputFormat = format,
            qualityLabel = qualityLabel,
            audioBitrate = if (format == OutputFormat.MP3) ready.selectedAudioBitrate else null,
            videoQuality = if (format == OutputFormat.MP4) selectedQuality else null,
            playlistIndex = targetIndex,
            cachedInfoJsonPath = preview.cachedInfoJsonPath,
            status = JobStatus.QUEUED,
            progressPercent = 0f,
            statusDetail = "Menunggu giliran antrean",
            targetFileName = targetFileName
        )

        _uiState.update { state ->
            state.copy(jobs = listOf(job) + state.jobs, engineBannerMessage = null)
        }
        launchJobWorker(job)
    }

    fun cancelJob(jobId: String) {
        mediaEngine.cancelJob(jobId)
        activeCoroutines.remove(jobId)?.cancel()
        updateJob(jobId) {
            it.copy(
                status = JobStatus.CANCELLED,
                statusDetail = "Dibatalkan oleh pengguna",
                completedAtMillis = System.currentTimeMillis()
            )
        }
        syncForegroundService()
        persistHistory()
    }

    fun retryJob(jobId: String) {
        val existing = _uiState.value.jobs.firstOrNull { it.id == jobId } ?: return
        activeCoroutines.remove(jobId)?.cancel()
        mediaEngine.cancelJob(jobId)
        val reset = existing.copy(
            status = JobStatus.QUEUED,
            progressPercent = 0f,
            statusDetail = "Menunggu giliran antrean",
            errorCode = null,
            errorMessage = null,
            completedAtMillis = null
        )
        updateJob(jobId) { reset }
        launchJobWorker(reset)
    }

    fun removeJob(jobId: String) {
        _uiState.update { state ->
            state.copy(jobs = state.jobs.filterNot { it.id == jobId })
        }
        persistHistory()
    }

    fun updateExtractorEngine() {
        if (_uiState.value.isUpdatingEngine) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isUpdatingEngine = true, engineBannerMessage = "Memeriksa pembaruan yt-dlp stable...")
            }
            val result = mediaEngine.updateExtractor()
            val refreshedVersion = mediaEngine.getExtractorVersion()
            _uiState.update { state ->
                state.copy(
                    isUpdatingEngine = false,
                    extractorVersion = refreshedVersion ?: state.extractorVersion,
                    engineBannerMessage = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { "Gagal memperbarui yt-dlp saat ini. Coba lagi nanti." }
                    )
                )
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(engineBannerMessage = null) }
    }

    fun openDownloadedMedia(context: Context, job: DownloadJob) {
        val uriString = job.outputUriString ?: return
        val uri = Uri.parse(uriString)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, job.outputFormat.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(viewIntent, "Buka berkas dengan"))
        }.onFailure {
            Toast.makeText(
                context,
                "Tidak ada aplikasi pemutar yang terpasang. Cek folder ${job.outputDisplayLocation ?: "Music/Movies"}.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun launchJobWorker(job: DownloadJob) {
        var workerJob: Job? = null
        val coroutine = viewModelScope.launch {
            downloadSemaphore.withPermit {
                val appContext = getApplication<Application>()
                val attemptWorkDir = File(appContext.cacheDir, "grabox_work/${job.id}_${System.nanoTime()}").apply { mkdirs() }
                try {
                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.FETCHING_STREAM,
                            statusDetail = "Menyiapkan unduhan lokal..."
                        )
                    }
                    syncForegroundService()

                    val initResult = mediaEngine.ensureInitialized()
                    if (initResult.isFailure) {
                        throw IllegalStateException("Inisialisasi engine lokal gagal")
                    }

                    var lastServiceUpdateMs = 0L
                    var lastServiceStage: JobStatus? = null
                    val outputResult = mediaEngine.executeDownload(
                        job = job,
                        workDir = attemptWorkDir
                    ) { pct, stage, detail ->
                        updateJob(job.id) {
                            it.copy(
                                status = stage,
                                progressPercent = pct.coerceIn(0f, 100f),
                                statusDetail = detail
                            )
                        }
                        val now = System.currentTimeMillis()
                        if (stage != lastServiceStage || (now - lastServiceUpdateMs) >= 450L) {
                            lastServiceStage = stage
                            lastServiceUpdateMs = now
                            DownloadForegroundService.startOrUpdate(
                                context = appContext,
                                title = job.title,
                                detail = detail,
                                progressPercent = if (stage == JobStatus.PROCESSING_FFMPEG) -1 else pct.toInt()
                            )
                        }
                    }

                    val localOutput = outputResult.getOrThrow()
                    val qualityTag = when (job.outputFormat) {
                        OutputFormat.MP3 -> "${job.audioBitrate?.kbps ?: 320}kbps"
                        OutputFormat.MP4 -> job.videoQuality?.label?.replace(" ", "_") ?: "video"
                    }
                    val targetName = job.targetFileName?.takeIf { it.isNotBlank() }
                        ?: FilenameSanitizer.buildDownloadFileName(
                            title = job.title,
                            qualityTag = qualityTag,
                            extension = job.outputFormat.extension
                        )

                    val saved = withContext(Dispatchers.IO) {
                        MediaStoreSaver.saveToDeviceMedia(
                            context = appContext,
                            sourceFile = localOutput,
                            targetFileName = targetName,
                            outputFormat = job.outputFormat,
                            mediaTitle = job.title,
                            mediaArtist = job.creator
                        )
                    }

                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.COMPLETED,
                            progressPercent = 100f,
                            statusDetail = "Tersimpan di ${saved.displayLocation}",
                            outputUriString = saved.contentUri.toString(),
                            outputDisplayLocation = saved.displayLocation,
                            fileSizeBytes = saved.fileSizeBytes,
                            completedAtMillis = System.currentTimeMillis()
                        )
                    }
                } catch (e: CancellationException) {
                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.CANCELLED,
                            statusDetail = "Dibatalkan",
                            completedAtMillis = System.currentTimeMillis()
                        )
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("GrabOxEngine", "Download failed [${e::class.simpleName}]: ${e.message}")
                    val mapped = ErrorMapper.mapExtractorException(e.message, isDuringDownload = true)
                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.FAILED,
                            statusDetail = mapped.userMessage,
                            errorCode = mapped.code,
                            errorMessage = mapped.userMessage,
                            completedAtMillis = System.currentTimeMillis()
                        )
                    }
                } finally {
                    workerJob?.let { current ->
                        activeCoroutines.remove(job.id, current)
                    } ?: activeCoroutines.remove(job.id)
                    runCatching { attemptWorkDir.deleteRecursively() }
                    syncForegroundService()
                    persistHistory()
                }
            }
        }
        workerJob = coroutine
        activeCoroutines[job.id] = coroutine
    }

    override fun onCleared() {
        metadataJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        activeCoroutines.keys.toList().forEach { id ->
            mediaEngine.cancelJob(id)
            activeCoroutines.remove(id)?.cancel()
        }
        DownloadForegroundService.stop(getApplication())
        super.onCleared()
    }

    private fun updateJob(jobId: String, transform: (DownloadJob) -> DownloadJob) {
        _uiState.update { state ->
            state.copy(
                jobs = state.jobs.map { if (it.id == jobId) transform(it) else it }
            )
        }
    }

    private fun syncForegroundService() {
        val active = _uiState.value.jobs.firstOrNull { !it.status.isTerminal }
        val appContext = getApplication<Application>()
        if (active == null) {
            DownloadForegroundService.stop(appContext)
        } else {
            DownloadForegroundService.startOrUpdate(
                context = appContext,
                title = active.title,
                detail = active.statusDetail,
                progressPercent = active.progressPercent.toInt()
            )
        }
    }

    private fun persistHistory() {
        historyStore.saveHistory(_uiState.value.jobs)
    }

    private fun cleanupStaleWorkDirs() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                File(getApplication<Application>().cacheDir, "grabox_work").deleteRecursively()
                File(getApplication<Application>().cacheDir, "grabox_meta").deleteRecursively()
            }
        }
    }

    private fun extractHttpsUrl(text: String): String? {
        val match = Regex("""https://\S+""").find(text)
        return match?.value?.trimEnd('.', ',', ')', ']')
    }
}
