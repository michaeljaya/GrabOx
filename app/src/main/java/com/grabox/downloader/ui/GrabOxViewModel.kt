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
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.grabox.downloader.BuildConfig
import com.grabox.downloader.data.AudioWaveformExtractor
import com.grabox.downloader.data.DownloadHistoryStore
import com.grabox.downloader.data.MediaStoreSaver
import com.grabox.downloader.domain.AppLanguage
import com.grabox.downloader.domain.AppReleaseChecker
import com.grabox.downloader.domain.AppUpdateInfo
import com.grabox.downloader.domain.LatestReleaseInfo
import com.grabox.downloader.domain.AudioBitrate
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.EngineBannerNotice
import com.grabox.downloader.domain.EngineStatusInfo
import com.grabox.downloader.domain.ErrorMapper
import com.grabox.downloader.domain.FilenameSanitizer
import com.grabox.downloader.domain.GrabOxErrorCode
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.MediaEngine
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.PreviewSectionTab
import com.grabox.downloader.domain.UrlValidationResult
import com.grabox.downloader.domain.UrlValidator
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.domain.WaveformState
import com.grabox.downloader.domain.grabOxStringsFor
import com.grabox.downloader.service.DownloadForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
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
        val platform: PlatformSource? = null,
        val startedAtMillis: Long = System.currentTimeMillis()
    ) : PreviewPanelState
    data class Error(
        val code: GrabOxErrorCode,
        val message: String,
        val retryUrl: String,
        val rawErrorMessage: String? = null,
        val isValidationError: Boolean = false
    ) : PreviewPanelState
    data class Ready(
        val preview: MediaPreview,
        val selectedTab: PreviewSectionTab = PreviewSectionTab.MP3,
        val selectedFormat: OutputFormat = OutputFormat.MP3,
        val selectedAudioBitrate: AudioBitrate = AudioBitrate.KBPS_320,
        val selectedVideoQuality: VideoQualityOption? = preview.videoQualities.firstOrNull(),
        val editTargetSelection: OutputFormat? = null,
        val editConfig: MediaEditConfig = MediaEditConfig.defaultFor(preview.durationSeconds),
        val customThumbnailUriString: String? = null,
        val discoveredDurationMs: Long = 0L,
        val waveformState: WaveformState = WaveformState.Idle
    ) : PreviewPanelState {
        fun activeDurationMs(): Long {
            if (discoveredDurationMs > 0L) return discoveredDurationMs
            val activeClip = preview.carouselClips.getOrNull(preview.selectedClipIndex)
            val secs = (activeClip?.durationSeconds ?: preview.durationSeconds).coerceAtLeast(0)
            return secs * 1000L
        }
    }
}

data class GrabOxUiState(
    val urlInput: String = "",
    val isDarkTheme: Boolean = false,
    val language: AppLanguage = AppLanguage.ID,
    val previewState: PreviewPanelState = PreviewPanelState.Empty,
    val jobs: List<DownloadJob> = emptyList(),
    val isUpdatingEngine: Boolean = false,
    val bannerNotice: EngineBannerNotice? = null,
    val extractorVersion: String? = null,
    val engineStatus: EngineStatusInfo = EngineStatusInfo(),
    val appUpdateInfo: AppUpdateInfo? = null,
    val latestReleaseInfo: LatestReleaseInfo? = null,
    val isLoadingReleaseNotes: Boolean = false
)

class GrabOxViewModel(
    application: Application,
    private val mediaEngine: MediaEngine,
    private val historyStore: DownloadHistoryStore
) : AndroidViewModel(application) {

    var urlInputField by mutableStateOf(TextFieldValue(""))
        private set

    var customFileNameField by mutableStateOf(TextFieldValue(""))
        private set

    var customCreatorField by mutableStateOf(TextFieldValue(""))
        private set

    private val initialLanguage = historyStore.loadLanguagePreference()

    private val _uiState = MutableStateFlow(
        GrabOxUiState(
            isDarkTheme = historyStore.loadDarkModePreference(),
            language = initialLanguage,
            jobs = historyStore.loadHistory()
        )
    )
    val uiState: StateFlow<GrabOxUiState> = _uiState.asStateFlow()

    private val downloadSemaphore = Semaphore(2)
    private val activeCoroutines = ConcurrentHashMap<String, Job>()
    private val waveformCache = ConcurrentHashMap<String, WaveformState>()
    private var metadataJob: Job? = null
    private var waveformJob: Job? = null
    private var refreshPreviewJob: Job? = null
    private var releaseCheckJob: Job? = null
    @Volatile
    private var lastReleaseCheckMs: Long = 0L

    init {
        mediaEngine.setLanguage(initialLanguage)
        cleanupStaleWorkDirs()
        viewModelScope.launch {
            val initResult = mediaEngine.ensureInitialized()
            if (initResult.isSuccess) {
                val statusSnap = mediaEngine.getEngineStatus()
                _uiState.update { state ->
                    state.copy(
                        extractorVersion = statusSnap.ytDlpVersion ?: mediaEngine.getExtractorVersion(),
                        engineStatus = statusSnap,
                        bannerNotice = if (statusSnap.updatedComponents.isNotEmpty()) {
                            EngineBannerNotice.ComponentsUpdated(
                                components = statusSnap.updatedComponents,
                                apkUpdateTag = state.appUpdateInfo?.tagName
                            )
                        } else {
                            state.bannerNotice
                        }
                    )
                }
                val autoResult = mediaEngine.autoUpdateStableIfNeeded()
                autoResult.onSuccess { updated ->
                    val latestStatus = mediaEngine.getEngineStatus()
                    val latestVersion = latestStatus.ytDlpVersion ?: mediaEngine.getExtractorVersion()
                    _uiState.update { state ->
                        val nextBanner = if (updated && latestStatus.updatedComponents.isNotEmpty()) {
                            EngineBannerNotice.ComponentsUpdated(
                                components = latestStatus.updatedComponents,
                                apkUpdateTag = state.appUpdateInfo?.tagName
                            )
                        } else {
                            state.bannerNotice
                        }
                        state.copy(
                            extractorVersion = latestVersion ?: state.extractorVersion,
                            engineStatus = latestStatus,
                            bannerNotice = nextBanner
                        )
                    }
                }
            }
        }
        checkForAppReleaseUpdate(force = true)
    }

    fun onUrlInputChanged(value: TextFieldValue) {
        val cleanText = value.text.replace("\r", "").replace("\n", "")
        urlInputField = if (cleanText != value.text) {
            val cursor = value.selection.start.coerceIn(0, cleanText.length)
            TextFieldValue(text = cleanText, selection = TextRange(cursor))
        } else {
            value
        }
        _uiState.update { state ->
            val resetPreview = if (cleanText.isBlank() && state.previewState is PreviewPanelState.Error) {
                PreviewPanelState.Empty
            } else {
                state.previewState
            }
            state.copy(urlInput = cleanText, previewState = resetPreview)
        }
    }

    fun resetUrlCursorToStart() {
        if (urlInputField.selection != TextRange(0)) {
            urlInputField = urlInputField.copy(selection = TextRange(0))
        }
    }

    fun onClearUrl() {
        metadataJob?.cancel()
        waveformJob?.cancel()
        refreshPreviewJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        urlInputField = TextFieldValue("")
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

    fun onSelectLanguage(language: AppLanguage) {
        if (_uiState.value.language == language) return
        historyStore.saveLanguagePreference(language)
        mediaEngine.setLanguage(language)
        _uiState.update { state ->
            val relocalizedPreview = when (val p = state.previewState) {
                is PreviewPanelState.Error -> {
                    if (p.isValidationError) {
                        when (val v = UrlValidator.validateAndNormalize(p.retryUrl, language)) {
                            is UrlValidationResult.Invalid -> p.copy(code = v.code, message = v.message)
                            is UrlValidationResult.Valid -> p
                        }
                    } else if (p.rawErrorMessage == null && p.code == GrabOxErrorCode.ERR_IG_IMAGE_ONLY) {
                        p.copy(message = grabOxStringsFor(language).errorNoVideoStreamForMp4)
                    } else {
                        val mapped = ErrorMapper.mapExtractorException(
                            rawMessage = p.rawErrorMessage,
                            isDuringDownload = false,
                            language = language
                        )
                        p.copy(code = mapped.code, message = mapped.userMessage)
                    }
                }
                else -> p
            }
            state.copy(
                language = language,
                previewState = relocalizedPreview
            )
        }
    }

    fun onExternalSharedText(sharedText: String?) {
        if (sharedText.isNullOrBlank()) return
        val extracted = extractHttpsUrl(sharedText) ?: sharedText.trim()
        urlInputField = TextFieldValue(extracted, TextRange(0))
        _uiState.update { it.copy(urlInput = extracted) }
        analyzeUrl(extracted)
    }

    fun analyzeCurrentUrl() {
        analyzeUrl(_uiState.value.urlInput)
    }

    fun analyzeUrl(rawInput: String) {
        metadataJob?.cancel()
        waveformJob?.cancel()
        refreshPreviewJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        val lang = _uiState.value.language
        val str = grabOxStringsFor(lang)
        when (val validation = UrlValidator.validateAndNormalize(rawInput, lang)) {
            is UrlValidationResult.Invalid -> {
                _uiState.update {
                    it.copy(
                        previewState = PreviewPanelState.Error(
                            code = validation.code,
                            message = validation.message,
                            retryUrl = rawInput,
                            isValidationError = true
                        )
                    )
                }
            }
            is UrlValidationResult.Valid -> {
                urlInputField = TextFieldValue(validation.canonicalUrl, TextRange(0))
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
                    val activeLang = _uiState.value.language
                    val activeStr = grabOxStringsFor(activeLang)
                    val initRes = mediaEngine.ensureInitialized()
                    if (initRes.isFailure) {
                        val rawMsg = initRes.exceptionOrNull()?.message
                        val mapped = ErrorMapper.mapExtractorException(rawMsg, language = activeLang)
                        _uiState.update {
                            it.copy(
                                previewState = PreviewPanelState.Error(
                                    code = mapped.code,
                                    message = activeStr.errorInitLocalModule,
                                    retryUrl = validation.canonicalUrl,
                                    rawErrorMessage = rawMsg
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
                            val latestVersion = mediaEngine.getExtractorVersion()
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
                            val initialDurationSecs = preview.carouselClips.firstOrNull()?.durationSeconds
                                ?: preview.durationSeconds
                            val initialFormat = if (preview.isImageOnly) OutputFormat.JPG else OutputFormat.MP3
                            _uiState.update {
                                it.copy(
                                    extractorVersion = latestVersion ?: it.extractorVersion,
                                    previewState = PreviewPanelState.Ready(
                                        preview = preview,
                                        selectedTab = PreviewSectionTab.MP3,
                                        selectedFormat = initialFormat,
                                        selectedAudioBitrate = AudioBitrate.KBPS_320,
                                        selectedVideoQuality = initialClipQualities.firstOrNull(),
                                        editTargetSelection = null,
                                        editConfig = MediaEditConfig.defaultFor(initialDurationSecs)
                                    )
                                )
                            }
                            if (!preview.isImageOnly) {
                                ensureWaveformExtractedForReady()
                            }
                        },
                        onFailure = { err ->
                            if (err is CancellationException) return@fold
                            val curLang = _uiState.value.language
                            val mapped = ErrorMapper.mapExtractorException(err.message, language = curLang)
                            _uiState.update {
                                it.copy(
                                    previewState = PreviewPanelState.Error(
                                        code = mapped.code,
                                        message = mapped.userMessage,
                                        retryUrl = validation.canonicalUrl,
                                        rawErrorMessage = err.message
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
        waveformJob?.cancel()
        refreshPreviewJob?.cancel()
        mediaEngine.cancelMetadataFetch()
        _uiState.update { it.copy(previewState = PreviewPanelState.Empty) }
    }

    fun onSelectPreviewTab(tab: PreviewSectionTab) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val nextFormat = when (tab) {
                PreviewSectionTab.MP3 -> OutputFormat.MP3
                PreviewSectionTab.MP4 -> OutputFormat.MP4
                PreviewSectionTab.EDIT -> ready.selectedFormat
            }
            state.copy(
                previewState = ready.copy(
                    selectedTab = tab,
                    selectedFormat = nextFormat
                )
            )
        }
        if (tab == PreviewSectionTab.EDIT) {
            ensureWaveformExtractedForReady()
        }
    }

    fun onSelectEditTargetFormat(format: OutputFormat) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val totalMs = ready.activeDurationMs()
            val normalized = ready.editConfig
                .copy(targetFormat = format)
                .normalized(totalMs)
            state.copy(
                previewState = ready.copy(
                    editTargetSelection = format,
                    editConfig = normalized
                )
            )
        }
        ensureWaveformExtractedForReady()
    }

    private fun ensureWaveformExtractedForReady() {
        val ready = _uiState.value.previewState as? PreviewPanelState.Ready ?: return
        val activeClip = ready.preview.carouselClips.getOrNull(ready.preview.selectedClipIndex)
        val audioUrl = activeClip?.audioPreviewUrl ?: ready.preview.audioPreviewUrl
        val companionAudioUrl = activeClip?.companionAudioUrl ?: ready.preview.companionAudioUrl
        val videoUrl = activeClip?.videoPreviewUrl ?: ready.preview.videoPreviewUrl
        val rawAudioCandidates = (
            (activeClip?.audioPreviewCandidates ?: emptyList()) +
                ready.preview.audioPreviewCandidates
            ).filter { it.url.isNotBlank() && !it.isHls && it.hasAudio }
        val rawVideoCandidates = (
            (activeClip?.videoPreviewCandidates ?: emptyList()) +
                ready.preview.videoPreviewCandidates
            ).filter { it.url.isNotBlank() && !it.isHls && it.hasAudio }
        val fallbackCandidates = (
            rawAudioCandidates.filter { it.isOriginalAudioPreferred } +
                rawVideoCandidates.filter { it.isOriginalAudioPreferred && it.companionAudioUrl == null } +
                rawAudioCandidates.filter { !it.isOriginalAudioPreferred }
            )
        val orderedAttempts = buildList {
            listOfNotNull(companionAudioUrl, audioUrl, videoUrl.takeIf { companionAudioUrl.isNullOrBlank() })
                .filter { it.isNotBlank() }
                .forEach { u ->
                    add(u to (activeClip?.previewHeaders?.takeIf { it.isNotEmpty() } ?: ready.preview.previewHeaders))
                }
            fallbackCandidates.forEach { cand ->
                val hdrs = cand.headers.ifEmpty {
                    activeClip?.previewHeaders?.takeIf { it.isNotEmpty() } ?: ready.preview.previewHeaders
                }
                add(cand.url to hdrs)
            }
        }.distinctBy { it.first }.take(6)

        val dedicatedAudioUrl = listOfNotNull(companionAudioUrl, audioUrl)
            .firstOrNull { it.isNotBlank() && it != videoUrl }
        val targetStreamUrl = orderedAttempts.firstOrNull()?.first
        val preferSeekSampling = dedicatedAudioUrl == null
        val durationMs = ready.activeDurationMs()
        val expectedUrl = ready.preview.canonicalUrl
        val expectedClipIdx = ready.preview.selectedClipIndex
        val cacheKey = "$expectedUrl|$expectedClipIdx|${targetStreamUrl.orEmpty()}"

        val cached = waveformCache[cacheKey]
        if (cached is WaveformState.Ready) {
            if (ready.waveformState != cached) {
                _uiState.update { st ->
                    val r = st.previewState as? PreviewPanelState.Ready ?: return@update st
                    if (r.preview.canonicalUrl == expectedUrl && r.preview.selectedClipIndex == expectedClipIdx) {
                        st.copy(previewState = r.copy(waveformState = cached))
                    } else st
                }
            }
            return
        }
        if (ready.waveformState is WaveformState.Loading && waveformJob?.isActive == true) {
            return
        }

        waveformJob?.cancel()
        _uiState.update { st ->
            val r = st.previewState as? PreviewPanelState.Ready ?: return@update st
            if (r.preview.canonicalUrl == expectedUrl && r.preview.selectedClipIndex == expectedClipIdx) {
                st.copy(previewState = r.copy(waveformState = WaveformState.Loading))
            } else st
        }

        waveformJob = viewModelScope.launch {
            var extracted: WaveformState = WaveformState.Unavailable
            var bestPartial: WaveformState.Ready? = null
            for ((idx, pair) in orderedAttempts.withIndex()) {
                val (attemptUrl, attemptHeaders) = pair
                val candidateState = AudioWaveformExtractor.extractWaveform(
                    streamUrl = attemptUrl,
                    headers = attemptHeaders,
                    expectedDurationMs = durationMs,
                    preferSeekSampling = preferSeekSampling,
                    cacheDir = getApplication<Application>().cacheDir
                )
                android.util.Log.d(
                    "GrabOxWave",
                    "Attempt #$idx urlHost=${runCatching { java.net.URI(attemptUrl).host }.getOrNull()} state=$candidateState"
                )
                if (candidateState is WaveformState.Ready) {
                    if (!candidateState.hasAudio) {
                        continue
                    }
                    if (candidateState.hasFullCoverage) {
                        extracted = candidateState
                        break
                    }
                    if (bestPartial == null) {
                        bestPartial = candidateState
                    }
                }
            }
            if (extracted !is WaveformState.Ready && bestPartial != null) {
                extracted = bestPartial
            }
            if (extracted is WaveformState.Ready) {
                if (waveformCache.size >= 16) {
                    waveformCache.keys.firstOrNull()?.let { waveformCache.remove(it) }
                }
                waveformCache[cacheKey] = extracted
            }
            _uiState.update { st ->
                val r = st.previewState as? PreviewPanelState.Ready ?: return@update st
                if (r.preview.canonicalUrl == expectedUrl && r.preview.selectedClipIndex == expectedClipIdx) {
                    st.copy(previewState = r.copy(waveformState = extracted))
                } else st
            }
        }
    }

    fun refreshPreviewStreamsForReady(onFinished: (Boolean) -> Unit = {}) {
        val ready = _uiState.value.previewState as? PreviewPanelState.Ready ?: run {
            onFinished(false)
            return
        }
        if (refreshPreviewJob?.isActive == true) return
        val expectedUrl = ready.preview.canonicalUrl
        val platform = ready.preview.platform

        refreshPreviewJob = viewModelScope.launch {
            val refreshed = mediaEngine.fetchPreview(
                canonicalUrl = expectedUrl,
                platform = platform,
                bypassCache = true
            ).getOrNull()
            if (refreshed == null) {
                onFinished(false)
                return@launch
            }
            _uiState.update { state ->
                val cur = state.previewState as? PreviewPanelState.Ready ?: return@update state
                if (cur.preview.canonicalUrl != expectedUrl) return@update state
                val mergedClips = cur.preview.carouselClips.mapIndexed { idx, oldClip ->
                    val freshClip = refreshed.carouselClips.getOrNull(idx) ?: return@mapIndexed oldClip
                    oldClip.copy(
                        audioPreviewUrl = freshClip.audioPreviewUrl ?: oldClip.audioPreviewUrl,
                        videoPreviewUrl = freshClip.videoPreviewUrl ?: oldClip.videoPreviewUrl,
                        companionAudioUrl = freshClip.companionAudioUrl,
                        previewHeaders = freshClip.previewHeaders.ifEmpty { oldClip.previewHeaders },
                        audioPreviewCandidates = freshClip.audioPreviewCandidates.ifEmpty { oldClip.audioPreviewCandidates },
                        videoPreviewCandidates = freshClip.videoPreviewCandidates.ifEmpty { oldClip.videoPreviewCandidates }
                    )
                }
                val updatedPreview = cur.preview.copy(
                    cachedInfoJsonPath = refreshed.cachedInfoJsonPath ?: cur.preview.cachedInfoJsonPath,
                    audioPreviewUrl = refreshed.audioPreviewUrl ?: cur.preview.audioPreviewUrl,
                    videoPreviewUrl = refreshed.videoPreviewUrl ?: cur.preview.videoPreviewUrl,
                    companionAudioUrl = refreshed.companionAudioUrl,
                    previewHeaders = refreshed.previewHeaders.ifEmpty { cur.preview.previewHeaders },
                    audioPreviewCandidates = refreshed.audioPreviewCandidates.ifEmpty { cur.preview.audioPreviewCandidates },
                    videoPreviewCandidates = refreshed.videoPreviewCandidates.ifEmpty { cur.preview.videoPreviewCandidates },
                    carouselClips = mergedClips
                )
                state.copy(previewState = cur.copy(preview = updatedPreview))
            }
            val latestWaveform = (_uiState.value.previewState as? PreviewPanelState.Ready)?.waveformState
            if (latestWaveform !is WaveformState.Ready) {
                ensureWaveformExtractedForReady()
            }
            onFinished(true)
        }
    }

    fun onDiscoveredPreviewDuration(durationMs: Long) {
        if (durationMs <= 0L) return
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val discSeconds = ((durationMs + 500L) / 1000L).toInt().coerceAtLeast(1)
            val clips = ready.preview.carouselClips
            val activeIdx = ready.preview.selectedClipIndex
            val updatedPreview = if (clips.isNotEmpty() && activeIdx in clips.indices) {
                val clip = clips[activeIdx]
                if (clip.durationSeconds > 0) ready.preview else {
                    val updatedClips = clips.toMutableList().apply {
                        this[activeIdx] = clip.copy(durationSeconds = discSeconds)
                    }
                    ready.preview.copy(
                        carouselClips = updatedClips,
                        durationSeconds = if (ready.preview.durationSeconds <= 0) discSeconds else ready.preview.durationSeconds
                    )
                }
            } else if (ready.preview.durationSeconds <= 0) {
                ready.preview.copy(durationSeconds = discSeconds)
            } else {
                ready.preview
            }

            val previousDefaultMs = ready.activeDurationMs()
            val wasAtFullEnd = ready.editConfig.trimEndMs <= 0L ||
                (previousDefaultMs > 0L && kotlin.math.abs(ready.editConfig.trimEndMs - previousDefaultMs) <= 950L)
            val updatedEdit = if (wasAtFullEnd) {
                ready.editConfig.copy(trimEndMs = durationMs).normalized(durationMs)
            } else {
                ready.editConfig.normalized(durationMs)
            }
            state.copy(
                previewState = ready.copy(
                    preview = updatedPreview,
                    discoveredDurationMs = durationMs,
                    editConfig = updatedEdit
                )
            )
        }
        if ((_uiState.value.previewState as? PreviewPanelState.Ready)?.waveformState is WaveformState.Idle) {
            ensureWaveformExtractedForReady()
        }
    }

    fun onUpdateTrimRange(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val totalMs = ready.activeDurationMs()
            val updated = ready.editConfig
                .copy(trimStartMs = startMs, trimEndMs = endMs, isApplied = false)
                .normalized(totalMs)
            if (updated == ready.editConfig) return@update state
            state.copy(previewState = ready.copy(editConfig = updated))
        }
    }

    fun onUpdateFadeIn(seconds: Int) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val totalMs = ready.activeDurationMs()
            val updated = ready.editConfig
                .copy(fadeInSeconds = seconds, isApplied = false)
                .normalized(totalMs)
            if (updated == ready.editConfig) return@update state
            state.copy(previewState = ready.copy(editConfig = updated))
        }
    }

    fun onUpdateFadeOut(seconds: Int) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val totalMs = ready.activeDurationMs()
            val updated = ready.editConfig
                .copy(fadeOutSeconds = seconds, isApplied = false)
                .normalized(totalMs)
            if (updated == ready.editConfig) return@update state
            state.copy(previewState = ready.copy(editConfig = updated))
        }
    }

    fun onUpdateVolumePercent(percent: Int) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val totalMs = ready.activeDurationMs()
            val updated = ready.editConfig
                .copy(volumePercent = percent, isApplied = false)
                .normalized(totalMs)
            if (updated == ready.editConfig) return@update state
            state.copy(previewState = ready.copy(editConfig = updated))
        }
    }

    fun onSelectCustomThumbnail(uriString: String?) {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            state.copy(previewState = ready.copy(customThumbnailUriString = uriString?.takeIf { it.isNotBlank() }))
        }
    }

    fun onResetEditConfig() {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val activeClip = ready.preview.carouselClips.getOrNull(ready.preview.selectedClipIndex)
            val secs = (activeClip?.durationSeconds ?: ready.preview.durationSeconds).coerceAtLeast(0)
            val targetFmt = ready.editTargetSelection ?: ready.selectedFormat
            state.copy(
                previewState = ready.copy(
                    editConfig = MediaEditConfig.defaultFor(secs, targetFmt)
                )
            )
        }
    }

    fun onCompleteEdit() {
        _uiState.update { state ->
            val ready = state.previewState as? PreviewPanelState.Ready ?: return@update state
            val targetFormat = ready.editTargetSelection ?: ready.selectedFormat
            val totalMs = ready.activeDurationMs()
            val norm = ready.editConfig.copy(targetFormat = targetFormat).normalized(totalMs)
            val hasEdits = norm.hasAnyEdits(totalMs)
            val targetTab = if (targetFormat == OutputFormat.MP3) {
                PreviewSectionTab.MP3
            } else {
                PreviewSectionTab.MP4
            }
            state.copy(
                previewState = ready.copy(
                    selectedTab = targetTab,
                    selectedFormat = targetFormat,
                    editTargetSelection = targetFormat,
                    editConfig = norm.copy(isApplied = hasEdits)
                )
            )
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
        var switched = false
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
            val nextFormat = ready.editTargetSelection ?: ready.selectedFormat
            switched = true
            state.copy(
                previewState = ready.copy(
                    preview = ready.preview.copy(selectedClipIndex = clipIndex),
                    selectedVideoQuality = chosenClip.videoQualities.firstOrNull()
                        ?: ready.preview.videoQualities.firstOrNull(),
                    discoveredDurationMs = 0L,
                    waveformState = WaveformState.Idle,
                    editConfig = MediaEditConfig.defaultFor(chosenClip.durationSeconds, nextFormat)
                )
            )
        }
        if (switched) {
            waveformJob?.cancel()
            ensureWaveformExtractedForReady()
        }
    }

    fun onCustomFileNameChanged(value: TextFieldValue) {
        val noNewline = value.text.replace("\r", "").replace("\n", " ")
        customFileNameField = when {
            noNewline.length > 100 -> value.copy(text = noNewline.take(100))
            noNewline != value.text -> value.copy(text = noNewline)
            else -> value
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
        val noNewline = value.text.replace("\r", "").replace("\n", " ")
        customCreatorField = when {
            noNewline.length > 80 -> value.copy(text = noNewline.take(80))
            noNewline != value.text -> value.copy(text = noNewline)
            else -> value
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

        val format = if (preview.isImageOnly) OutputFormat.JPG else ready.selectedFormat
        val selectedQuality = ready.selectedVideoQuality
            ?: activeClip?.videoQualities?.firstOrNull()
            ?: preview.videoQualities.firstOrNull()

        val curLang = _uiState.value.language
        val str = grabOxStringsFor(curLang)
        if (format == OutputFormat.MP4 && selectedQuality == null) {
            _uiState.update {
                it.copy(
                    previewState = PreviewPanelState.Error(
                        code = GrabOxErrorCode.ERR_IG_IMAGE_ONLY,
                        message = str.errorNoVideoStreamForMp4,
                        retryUrl = preview.canonicalUrl
                    )
                )
            }
            return
        }

        val totalDurationMs = ready.activeDurationMs()
        val appliedEdit = ready.editConfig.takeIf {
            it.isApplied && it.targetFormat == format && it.hasAnyEdits(totalDurationMs)
        }

        val rawEstimatedBytes = if (format == OutputFormat.MP4) selectedQuality?.estimatedBytes else null
        val estimatedBytes = if (rawEstimatedBytes != null && appliedEdit != null && totalDurationMs > 0L) {
            val clipMs = appliedEdit.effectiveClipDurationMs(totalDurationMs)
            ((rawEstimatedBytes * clipMs) / totalDurationMs).coerceAtLeast(100_000L)
        } else {
            rawEstimatedBytes
        }
        if (!MediaStoreSaver.hasMinimumFreeSpace(getApplication(), estimatedBytes)) {
            _uiState.update {
                it.copy(bannerNotice = EngineBannerNotice.StorageLow)
            }
            return
        }

        val baseQualityLabel = when (format) {
            OutputFormat.MP3 -> ready.selectedAudioBitrate.label
            OutputFormat.MP4 -> selectedQuality?.label ?: str.bestLabel
            OutputFormat.JPG -> str.photoBadgeLabel
        }
        val editSummary = appliedEdit?.buildSummaryLabel(totalDurationMs, str).orEmpty()
        val qualityLabel = if (editSummary.isNotBlank()) {
            "$baseQualityLabel • $editSummary"
        } else {
            baseQualityLabel
        }
        val baseQualityTag = when (format) {
            OutputFormat.MP3 -> "${ready.selectedAudioBitrate.kbps}kbps"
            OutputFormat.MP4 -> selectedQuality?.label?.replace(" ", "_") ?: "video"
            OutputFormat.JPG -> "photo"
        }
        val qualityTag = if (appliedEdit != null) "${baseQualityTag}_edit" else baseQualityTag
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
            editConfig = appliedEdit,
            customThumbnailUriString = ready.customThumbnailUriString,
            playlistIndex = targetIndex,
            cachedInfoJsonPath = preview.cachedInfoJsonPath,
            status = JobStatus.QUEUED,
            progressPercent = 0f,
            statusDetail = str.statusQueued,
            targetFileName = targetFileName,
            imageDownloadUrl = preview.imageDownloadUrl
        )

        _uiState.update { state ->
            state.copy(jobs = listOf(job) + state.jobs, bannerNotice = null)
        }
        launchJobWorker(job)
    }

    fun cancelJob(jobId: String) {
        val str = grabOxStringsFor(_uiState.value.language)
        mediaEngine.cancelJob(jobId)
        activeCoroutines.remove(jobId)?.cancel()
        updateJob(jobId) {
            it.copy(
                status = JobStatus.CANCELLED,
                statusDetail = str.cancelledByUserLabel,
                completedAtMillis = System.currentTimeMillis()
            )
        }
        syncForegroundService()
        persistHistory()
    }

    fun retryJob(jobId: String) {
        val str = grabOxStringsFor(_uiState.value.language)
        val existing = _uiState.value.jobs.firstOrNull { it.id == jobId } ?: return
        activeCoroutines.remove(jobId)?.cancel()
        mediaEngine.cancelJob(jobId)
        val reset = existing.copy(
            status = JobStatus.QUEUED,
            progressPercent = 0f,
            statusDetail = str.statusQueued,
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

    fun clearAllHistory() {
        _uiState.update { state ->
            // Only remove completed/failed/cancelled history while keeping any active queue job intact
            state.copy(jobs = state.jobs.filterNot { it.status.isTerminal })
        }
        persistHistory()
    }

    fun updateExtractorEngine() {
        if (_uiState.value.isUpdatingEngine) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isUpdatingEngine = true,
                    bannerNotice = EngineBannerNotice.CheckingUpdates
                )
            }
            val result = mediaEngine.updateExtractor()
            val statusSnap = mediaEngine.getEngineStatus()
            val refreshedVersion = statusSnap.ytDlpVersion ?: mediaEngine.getExtractorVersion()
            val appReleaseRes = withContext(Dispatchers.IO) {
                AppReleaseChecker.fetchLatestReleaseInfo(BuildConfig.VERSION_NAME)
            }
            lastReleaseCheckMs = System.currentTimeMillis()
            val latestInfo = appReleaseRes.getOrNull()
            val foundUpdate = latestInfo?.takeIf { it.isNewerThanCurrent && it.hasApkAsset }?.let {
                AppUpdateInfo(
                    latestVersion = it.version,
                    tagName = it.tagName,
                    releaseUrl = it.releaseUrl,
                    hasApkAsset = true,
                    releaseNotes = it.releaseNotes,
                    publishedAt = it.publishedAt
                )
            }
            _uiState.update { state ->
                val resolvedUpdate = if (appReleaseRes.isSuccess) foundUpdate else state.appUpdateInfo
                val resolvedLatest = if (appReleaseRes.isSuccess && latestInfo != null) latestInfo else state.latestReleaseInfo
                val bannerNotice = result.fold(
                    onSuccess = {
                        if (statusSnap.updatedComponents.isNotEmpty()) {
                            EngineBannerNotice.ComponentsUpdated(
                                components = statusSnap.updatedComponents,
                                apkUpdateTag = resolvedUpdate?.tagName
                            )
                        } else {
                            EngineBannerNotice.PackageUpToDate(
                                packageSummary = statusSnap.compactSummaryLabel(),
                                apkUpdateTag = resolvedUpdate?.tagName,
                                hasNewerBundledUpstream = statusSnap.hasNewerUpstreamBundle || statusSnap.hasNewerUpstreamMedia3
                            )
                        }
                    },
                    onFailure = { EngineBannerNotice.UpdateFailed }
                )
                state.copy(
                    isUpdatingEngine = false,
                    extractorVersion = refreshedVersion ?: state.extractorVersion,
                    engineStatus = statusSnap,
                    appUpdateInfo = resolvedUpdate,
                    latestReleaseInfo = resolvedLatest,
                    bannerNotice = bannerNotice
                )
            }
        }
    }

    fun refreshUpdateStatus() {
        checkForAppReleaseUpdate(force = false)
    }

    fun loadLatestReleaseNotesIfNeeded(force: Boolean = false) {
        val isFresh = (System.currentTimeMillis() - lastReleaseCheckMs) < 60_000L
        if (!force && _uiState.value.latestReleaseInfo != null && isFresh) return
        checkForAppReleaseUpdate(force = true, showNotesLoading = true)
    }

    private fun checkForAppReleaseUpdate(force: Boolean, showNotesLoading: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastReleaseCheckMs) < 15_000L) return
        if (releaseCheckJob?.isActive == true) return
        if (showNotesLoading) {
            _uiState.update { it.copy(isLoadingReleaseNotes = true) }
        }
        releaseCheckJob = viewModelScope.launch(Dispatchers.IO) {
            val res = AppReleaseChecker.fetchLatestReleaseInfo(BuildConfig.VERSION_NAME)
            lastReleaseCheckMs = System.currentTimeMillis()
            if (res.isSuccess) {
                val latest = res.getOrNull()
                val update = latest?.takeIf { it.isNewerThanCurrent && it.hasApkAsset }?.let {
                    AppUpdateInfo(
                        latestVersion = it.version,
                        tagName = it.tagName,
                        releaseUrl = it.releaseUrl,
                        hasApkAsset = true,
                        releaseNotes = it.releaseNotes,
                        publishedAt = it.publishedAt
                    )
                }
                _uiState.update {
                    it.copy(
                        appUpdateInfo = update,
                        latestReleaseInfo = latest ?: it.latestReleaseInfo,
                        isLoadingReleaseNotes = false
                    )
                }
            } else {
                _uiState.update { it.copy(isLoadingReleaseNotes = false) }
            }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerNotice = null) }
    }

    fun openDownloadedMedia(context: Context, job: DownloadJob) {
        val str = grabOxStringsFor(_uiState.value.language)
        val uriString = job.outputUriString ?: return
        val rawUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return
        val scheme = rawUri.scheme?.lowercase() ?: return
        val safeUri = when (scheme) {
            "file" -> {
                val filePath = rawUri.path ?: return
                runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(filePath))
                }.getOrNull() ?: return
            }
            "content" -> rawUri
            else -> return
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(safeUri, job.outputFormat.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(viewIntent, str.openFileChooserTitle))
        }.onFailure {
            val folder = job.outputDisplayLocation ?: "Music/Movies"
            Toast.makeText(
                context,
                String.format(str.noPlayerToastTemplate, folder),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun launchJobWorker(job: DownloadJob) {
        var workerJob: Job? = null
        workerJob = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val currentJob = workerJob
            fun isCurrentWorker(): Boolean = currentJob == null || activeCoroutines[job.id] === currentJob
            downloadSemaphore.withPermit {
                val appContext = getApplication<Application>()
                val attemptWorkDir = File(appContext.cacheDir, "grabox_work/${job.id}_${System.nanoTime()}").apply { mkdirs() }
                try {
                    if (!isCurrentWorker()) return@withPermit
                    val initStr = grabOxStringsFor(_uiState.value.language)
                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.FETCHING_STREAM,
                            statusDetail = initStr.statusPreparingLocal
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
                        if (!isCurrentWorker()) return@executeDownload
                        updateJob(job.id) {
                            val clamped = pct.coerceIn(0f, 100f)
                            val monotonicPct = if (!it.status.isTerminal && !stage.isTerminal) {
                                maxOf(it.progressPercent, clamped)
                            } else {
                                clamped
                            }
                            it.copy(
                                status = stage,
                                progressPercent = monotonicPct,
                                statusDetail = detail
                            )
                        }
                        val now = System.currentTimeMillis()
                        if (stage != lastServiceStage || (now - lastServiceUpdateMs) >= 450L) {
                            lastServiceStage = stage
                            lastServiceUpdateMs = now
                            val notifProgress = if (
                                (stage == JobStatus.QUEUED && pct < 0.5f) ||
                                (stage == JobStatus.FETCHING_STREAM && pct < 0.5f) ||
                                (stage == JobStatus.DOWNLOADING && pct < 0.5f) ||
                                (stage == JobStatus.PROCESSING_FFMPEG && pct < 0.5f)
                            ) {
                                -1
                            } else {
                                pct.toInt()
                            }
                            DownloadForegroundService.startOrUpdate(
                                context = appContext,
                                title = job.title,
                                detail = detail,
                                progressPercent = notifProgress,
                                language = _uiState.value.language
                            )
                        }
                    }

                    val localOutput = outputResult.getOrThrow()
                    val qualityTag = when (job.outputFormat) {
                        OutputFormat.MP3 -> "${job.audioBitrate?.kbps ?: 320}kbps"
                        OutputFormat.MP4 -> job.videoQuality?.label?.replace(" ", "_") ?: "video"
                        OutputFormat.JPG -> "photo"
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

                    if (!isCurrentWorker()) return@withPermit
                    val doneStr = grabOxStringsFor(_uiState.value.language)
                    updateJob(job.id) {
                        it.copy(
                            status = JobStatus.COMPLETED,
                            progressPercent = 100f,
                            statusDetail = "${doneStr.statusSavedInPrefix} ${saved.displayLocation}",
                            outputUriString = saved.contentUri.toString(),
                            outputDisplayLocation = saved.displayLocation,
                            fileSizeBytes = saved.fileSizeBytes,
                            completedAtMillis = System.currentTimeMillis()
                        )
                    }
                } catch (e: CancellationException) {
                    if (isCurrentWorker()) {
                        val cancelStr = grabOxStringsFor(_uiState.value.language)
                        updateJob(job.id) {
                            it.copy(
                                status = JobStatus.CANCELLED,
                                statusDetail = cancelStr.cancelledLabel,
                                completedAtMillis = System.currentTimeMillis()
                            )
                        }
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("GrabOxEngine", "Download failed [${e::class.simpleName}]: ${e.message}")
                    if (isCurrentWorker()) {
                        val failLang = _uiState.value.language
                        val mapped = ErrorMapper.mapExtractorException(e.message, isDuringDownload = true, language = failLang)
                        updateJob(job.id) {
                            it.copy(
                                status = JobStatus.FAILED,
                                statusDetail = mapped.userMessage,
                                errorCode = mapped.code,
                                errorMessage = mapped.userMessage,
                                completedAtMillis = System.currentTimeMillis()
                            )
                        }
                    }
                } finally {
                    if (currentJob != null) {
                        activeCoroutines.remove(job.id, currentJob)
                    } else {
                        activeCoroutines.remove(job.id)
                    }
                    runCatching { attemptWorkDir.deleteRecursively() }
                    syncForegroundService()
                    persistHistory()
                }
            }
        }
        activeCoroutines[job.id] = workerJob
        workerJob.start()
    }

    override fun onCleared() {
        metadataJob?.cancel()
        waveformJob?.cancel()
        refreshPreviewJob?.cancel()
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
                progressPercent = active.progressPercent.toInt(),
                language = _uiState.value.language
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
                File(getApplication<Application>().cacheDir, "grabox_wave").deleteRecursively()
            }
        }
    }

    private fun extractHttpsUrl(text: String): String? {
        val match = Regex("""https://\S+""").find(text)
        return match?.value?.trimEnd('.', ',', ')', ']')
    }
}
