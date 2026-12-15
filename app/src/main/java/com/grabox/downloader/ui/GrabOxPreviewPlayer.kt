package com.grabox.downloader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.grabox.downloader.R
import com.grabox.downloader.data.AudioWaveformExtractor
import com.grabox.downloader.domain.GrabOxStrings
import com.grabox.downloader.domain.LocalAppStrings
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PreviewStreamCandidate
import com.grabox.downloader.domain.formatEditTimestamp
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private enum class PreviewErrorKind {
    STREAM_UNAVAILABLE,
    UNSAFE_URL
}

@Stable
class GrabOxPreviewController @OptIn(UnstableApi::class) constructor(
    context: Context
) {
    internal val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            false
        )
        .build()

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loadedStreamKey: String? = null
    private var loadedSessionKey: String? = null
    private var activeCandidates: List<PreviewStreamCandidate> = emptyList()
    private var activeCandidateIndex: Int = 0
    private var activeMode: OutputFormat = OutputFormat.MP3
    private var activeInitialPosMs: Long = 0L
    private var autoRefreshRequestedForSession: String? = null
    private var onDurationDiscoveredCallback: ((Long) -> Unit)? = null
    private var onAutoRefreshStreamsCallback: (() -> Unit)? = null

    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var isInitialPreparing by mutableStateOf(false)
        private set
    var currentPositionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var hasRenderedFirstFrame by mutableStateOf(false)
        private set
    private var errorKind by mutableStateOf<PreviewErrorKind?>(null)
    val hasError: Boolean
        get() = errorKind != null

    fun localizedErrorMessage(strings: GrabOxStrings): String? = when (errorKind) {
        PreviewErrorKind.STREAM_UNAVAILABLE -> strings.streamUnavailableMsg
        PreviewErrorKind.UNSAFE_URL -> strings.secureStreamUnavailableMsg
        null -> null
    }

    internal fun markAwaitingVideoFrame() {
        hasRenderedFirstFrame = false
    }

    internal fun nudgeFrameRefresh() {
        val state = player.playbackState
        if ((state == Player.STATE_READY || state == Player.STATE_ENDED) && !player.isPlaying) {
            player.seekTo(player.currentPosition.coerceAtLeast(0L))
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS ||
            change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            pause()
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            isBuffering = playbackState == Player.STATE_BUFFERING
            if (playbackState == Player.STATE_READY) {
                if (activeMode == OutputFormat.MP4 &&
                    activeCandidates.getOrNull(activeCandidateIndex)?.hasAudio == true &&
                    !hasAudibleTrackSelected()
                ) {
                    Log.w("GrabOxPreview", "MP4 candidate #$activeCandidateIndex had no audio track, trying next candidate")
                    advanceToNextCandidateOrRefresh(player.playWhenReady)
                    return
                }
                isInitialPreparing = false
                errorKind = null
                val dur = player.duration
                if (dur > 0L && dur != C.TIME_UNSET) {
                    durationMs = dur
                    onDurationDiscoveredCallback?.invoke(dur)
                }
            } else if (playbackState == Player.STATE_ENDED) {
                isPlaying = false
                isInitialPreparing = false
                player.pause()
                abandonAudioFocus()
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (activeMode == OutputFormat.MP4 &&
                player.playbackState == Player.STATE_READY &&
                activeCandidates.getOrNull(activeCandidateIndex)?.hasAudio == true &&
                tracks.groups.isNotEmpty() &&
                !hasAudibleTrackSelected(tracks)
            ) {
                Log.w("GrabOxPreview", "MP4 candidate #$activeCandidateIndex lost audio track on track change")
                advanceToNextCandidateOrRefresh(player.playWhenReady)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            rebuildAudioEffects(audioSessionId)
        }

        override fun onRenderedFirstFrame() {
            hasRenderedFirstFrame = true
        }

        override fun onPlayerError(error: PlaybackException) {
            val wasTryingToPlay = isPlaying || player.playWhenReady
            Log.w("GrabOxPreview", "Candidate #$activeCandidateIndex playback error (${error.errorCodeName}): ${error.message}")
            advanceToNextCandidateOrRefresh(wasTryingToPlay)
        }
    }

    private fun hasAudibleTrackSelected(tracks: Tracks = player.currentTracks): Boolean {
        val groups = tracks.groups
        if (groups.isEmpty()) return true
        return groups.any { it.type == C.TRACK_TYPE_AUDIO && it.isSupported }
    }

    private fun advanceToNextCandidateOrRefresh(wasTryingToPlay: Boolean) {
        val nextIdx = activeCandidateIndex + 1
        if (nextIdx < activeCandidates.size) {
            activeCandidateIndex = nextIdx
            prepareCandidate(
                mode = activeMode,
                candidate = activeCandidates[nextIdx],
                initialPositionMs = currentPositionMs.takeIf { it > 0L } ?: activeInitialPosMs,
                autoPlayOnSwitch = wasTryingToPlay
            )
            return
        }

        val sessionKey = loadedSessionKey
        val refreshCb = onAutoRefreshStreamsCallback
        if (sessionKey != null && refreshCb != null && autoRefreshRequestedForSession != sessionKey) {
            autoRefreshRequestedForSession = sessionKey
            isBuffering = true
            isInitialPreparing = true
            isPlaying = false
            errorKind = null
            refreshCb()
            return
        }

        isBuffering = false
        isInitialPreparing = false
        isPlaying = false
        errorKind = PreviewErrorKind.STREAM_UNAVAILABLE
    }

    init {
        player.addListener(playerListener)
    }

    @OptIn(UnstableApi::class)
    fun bindCandidates(
        sessionKey: String,
        mode: OutputFormat,
        candidates: List<PreviewStreamCandidate>,
        initialPositionMs: Long,
        autoPlayOnSwitch: Boolean = false,
        onDurationDiscovered: (Long) -> Unit,
        onAutoRefreshStreams: (() -> Unit)? = null
    ) {
        onDurationDiscoveredCallback = onDurationDiscovered
        onAutoRefreshStreamsCallback = onAutoRefreshStreams

        val safeCandidates = candidates.filter { AudioWaveformExtractor.isSafeHttpsStreamUrl(it.url) }
        if (safeCandidates.isEmpty()) {
            pause()
            loadedStreamKey = null
            activeCandidates = emptyList()
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
            isBuffering = false
            isInitialPreparing = false
            errorKind = PreviewErrorKind.UNSAFE_URL
            return
        }

        val candidatesKey = safeCandidates.joinToString("|") { c ->
            val hdrs = c.headers.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
            "${c.url}#${c.companionAudioUrl.orEmpty()}#${c.isHls}#$hdrs"
        }
        val key = "${mode.name}|$candidatesKey"
        if (loadedStreamKey == key && errorKind == null) return

        val nextSessionKey = "$sessionKey|${mode.name}"
        val prevBaseSessionKey = loadedSessionKey?.substringBeforeLast('|')
        if (prevBaseSessionKey != null && prevBaseSessionKey != sessionKey) {
            durationMs = 0L
            currentPositionMs = 0L
            autoRefreshRequestedForSession = null
        }

        val resumeAutoPlay = resolveAutoPlayOnBind(
            autoPlayOnSwitch = autoPlayOnSwitch,
            previousSessionKey = loadedSessionKey,
            nextSessionKey = nextSessionKey,
            wasTryingToPlay = isPlaying || player.playWhenReady,
            isErrorRecovery = errorKind != null
        )
        if (!resumeAutoPlay) {
            // Stop previous mode/session playback synchronously so switching Edit MP3 -> Edit MP4 never auto-plays
            pause()
            player.playWhenReady = false
        }

        loadedStreamKey = key
        loadedSessionKey = nextSessionKey
        activeCandidates = safeCandidates
        activeCandidateIndex = 0
        activeMode = mode
        activeInitialPosMs = initialPositionMs

        prepareCandidate(
            mode = mode,
            candidate = safeCandidates[0],
            initialPositionMs = initialPositionMs,
            autoPlayOnSwitch = resumeAutoPlay
        )
    }

    @OptIn(UnstableApi::class)
    private fun buildHttpFactory(rawHeaders: Map<String, String>): DefaultHttpDataSource.Factory {
        val cleanHeaderPairs = rawHeaders.entries.mapNotNull { (k, v) ->
            val ck = k.replace(Regex("""[\r\n\u0000-\u001F]"""), "").trim()
            val cv = v.replace(Regex("""[\r\n\u0000-\u001F]"""), "").trim()
            if (ck.isNotEmpty() && cv.isNotEmpty()) ck to cv else null
        }.toMap()

        val userAgent = cleanHeaderPairs.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

        val filteredHeaders = cleanHeaderPairs.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        return DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(filteredHeaders)
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
    }

    @OptIn(UnstableApi::class)
    private fun prepareCandidate(
        mode: OutputFormat,
        candidate: PreviewStreamCandidate,
        initialPositionMs: Long,
        autoPlayOnSwitch: Boolean
    ) {
        errorKind = null
        isBuffering = true
        isInitialPreparing = true
        hasRenderedFirstFrame = false
        Log.d(
            "GrabOxPreview",
            "Preparing ${mode.name} idx=$activeCandidateIndex orig=${candidate.isOriginalAudioPreferred} hasComp=${candidate.companionAudioUrl != null} urlHint=${candidate.url.substringAfter("itag=", "").substringBefore('&')} compHint=${candidate.companionAudioUrl?.substringAfter("itag=", "")?.substringBefore('&').orEmpty()}"
        )

        val mediaSourceFactory = DefaultMediaSourceFactory(buildHttpFactory(candidate.headers))
        val primaryIsHls = candidate.isHls ||
            candidate.url.contains(".m3u8", ignoreCase = true) ||
            candidate.url.contains("/hls_playlist/", ignoreCase = true)
        val primaryItem = MediaItem.Builder()
            .setUri(candidate.url)
            .apply {
                if (primaryIsHls) {
                    setMimeType(MimeTypes.APPLICATION_M3U8)
                }
            }
            .build()
        val primarySource = mediaSourceFactory.createMediaSource(primaryItem)

        val companionUrl = candidate.companionAudioUrl
        val finalSource = if (mode == OutputFormat.MP4 &&
            companionUrl != null &&
            AudioWaveformExtractor.isSafeHttpsStreamUrl(companionUrl) &&
            companionUrl != candidate.url
        ) {
            val companionIsHls = candidate.companionAudioIsHls ||
                companionUrl.contains(".m3u8", ignoreCase = true) ||
                companionUrl.contains("/hls_playlist/", ignoreCase = true)
            val audioItem = MediaItem.Builder()
                .setUri(companionUrl)
                .apply {
                    if (companionIsHls) {
                        setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                }
                .build()
            val audioFactory = DefaultMediaSourceFactory(
                buildHttpFactory(candidate.companionAudioHeaders.ifEmpty { candidate.headers })
            )
            val audioSource = audioFactory.createMediaSource(audioItem)
            MergingMediaSource(true, true, primarySource, audioSource)
        } else {
            primarySource
        }

        player.playWhenReady = autoPlayOnSwitch
        player.setMediaSource(finalSource)
        player.prepare()
        if (initialPositionMs > 0L) {
            player.seekTo(initialPositionMs)
            currentPositionMs = initialPositionMs
        } else {
            currentPositionMs = 0L
        }
    }

    fun resetRetryAndReload(
        sessionKey: String,
        mode: OutputFormat,
        candidates: List<PreviewStreamCandidate>,
        initialPositionMs: Long,
        onDurationDiscovered: (Long) -> Unit,
        onAutoRefreshStreams: (() -> Unit)? = null
    ) {
        loadedStreamKey = null
        autoRefreshRequestedForSession = null
        errorKind = null
        bindCandidates(
            sessionKey = sessionKey,
            mode = mode,
            candidates = candidates,
            initialPositionMs = initialPositionMs,
            autoPlayOnSwitch = false,
            onDurationDiscovered = onDurationDiscovered,
            onAutoRefreshStreams = onAutoRefreshStreams
        )
    }

    internal fun beginManualRefresh() {
        loadedStreamKey = null
        errorKind = null
        isBuffering = true
        isInitialPreparing = true
    }

    internal fun markStreamUnavailableAfterRefresh() {
        isBuffering = false
        isInitialPreparing = false
        isPlaying = false
        errorKind = PreviewErrorKind.STREAM_UNAVAILABLE
    }

    internal fun reloadIfStillWaitingAfterRefresh() {
        if (errorKind == null && isInitialPreparing && loadedStreamKey == null && activeCandidates.isNotEmpty()) {
            activeCandidateIndex = 0
            prepareCandidate(
                mode = activeMode,
                candidate = activeCandidates[0],
                initialPositionMs = activeInitialPosMs,
                autoPlayOnSwitch = false
            )
        }
    }

    fun togglePlayPause(trimStartMs: Long, trimEndMs: Long) {
        if (errorKind != null) return
        if (player.isPlaying) {
            pause()
        } else {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val safeStart = trimStartMs.coerceAtLeast(0L)
            val atEnded = player.playbackState == Player.STATE_ENDED
            val outsideTrim = pos < safeStart || (trimEndMs > safeStart && pos >= trimEndMs - 150L)
            if (atEnded || outsideTrim) {
                player.seekTo(safeStart)
                currentPositionMs = safeStart
            }
            requestAudioFocus()
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        currentPositionMs = safePos
        if (player.playbackState != Player.STATE_IDLE) {
            player.seekTo(safePos)
        }
    }

    fun pause() {
        player.playWhenReady = false
        player.pause()
        isPlaying = false
        abandonAudioFocus()
    }

    internal fun tickAndApplyEffects(editConfig: MediaEditConfig, totalDurationMs: Long) {
        if (player.playbackState == Player.STATE_IDLE) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        currentPositionMs = pos

        val norm = editConfig.normalized(totalDurationMs)
        val effectiveEnd = norm.trimEndMs.takeIf { it > norm.trimStartMs }
            ?: durationMs.takeIf { it > norm.trimStartMs }
            ?: totalDurationMs

        if (player.isPlaying && effectiveEnd > norm.trimStartMs + 250L && pos >= effectiveEnd - 40L) {
            player.seekTo(norm.trimStartMs)
            currentPositionMs = norm.trimStartMs
        }

        applyEnvelopeAndVolume(
            positionMs = currentPositionMs,
            trimStartMs = norm.trimStartMs,
            trimEndMs = effectiveEnd,
            fadeInSeconds = norm.fadeInSeconds,
            fadeOutSeconds = norm.fadeOutSeconds,
            volumePercent = norm.volumePercent
        )
    }

    internal fun applyEnvelopeOnly(editConfig: MediaEditConfig, totalDurationMs: Long) {
        val norm = editConfig.normalized(totalDurationMs)
        val effectiveEnd = norm.trimEndMs.takeIf { it > norm.trimStartMs }
            ?: durationMs.takeIf { it > norm.trimStartMs }
            ?: totalDurationMs
        applyEnvelopeAndVolume(
            positionMs = currentPositionMs,
            trimStartMs = norm.trimStartMs,
            trimEndMs = effectiveEnd,
            fadeInSeconds = norm.fadeInSeconds,
            fadeOutSeconds = norm.fadeOutSeconds,
            volumePercent = norm.volumePercent
        )
    }

    private fun applyEnvelopeAndVolume(
        positionMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        fadeInSeconds: Int,
        fadeOutSeconds: Int,
        volumePercent: Int
    ) {
        val fadeInMs = fadeInSeconds * 1000f
        val fadeOutMs = fadeOutSeconds * 1000f
        val relMs = (positionMs - trimStartMs).coerceAtLeast(0L).toFloat()
        val remMs = if (trimEndMs > positionMs) (trimEndMs - positionMs).toFloat() else Float.MAX_VALUE

        val inFactor = if (fadeInMs > 50f && relMs < fadeInMs) {
            (relMs / fadeInMs).coerceIn(0f, 1f)
        } else 1f
        val outFactor = if (fadeOutMs > 50f && trimEndMs > trimStartMs && remMs < fadeOutMs) {
            (remMs / fadeOutMs).coerceIn(0f, 1f)
        } else 1f
        val envelope = inFactor * outFactor

        val clampedVol = volumePercent.coerceIn(0, MediaEditConfig.MAX_VOLUME_PERCENT)
        if (clampedVol == 0) {
            player.volume = 0f
            setPreviewBoostDb(0.0, false)
        } else if (clampedVol <= 100) {
            player.volume = ((clampedVol / 100f) * envelope).coerceIn(0f, 1f)
            setPreviewBoostDb(0.0, false)
        } else {
            player.volume = envelope.coerceIn(0f, 1f)
            val gainDb = MediaEditConfig.boostDbForPercent(clampedVol)
            setPreviewBoostDb(gainDb, true)
        }
    }

    @OptIn(UnstableApi::class)
    private fun rebuildAudioEffects(sessionId: Int) {
        releaseAudioEffects()
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val dpCreated = runCatching {
                val dpConfig = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    false, 0,
                    false, 0,
                    false, 0,
                    true
                )
                    .setPreferredFrameDuration(20f)
                    .setInputGainAllChannelsTo(0f)
                    .setLimiterAllChannelsTo(
                        DynamicsProcessing.Limiter(
                            true,
                            true,
                            0,
                            10f,
                            220f,
                            10f,
                            -1.5f,
                            0f
                        )
                    )
                    .build()
                dynamicsProcessing = DynamicsProcessing(0, sessionId, dpConfig)
                true
            }.getOrDefault(false)
            if (dpCreated && dynamicsProcessing != null) return
            runCatching { dynamicsProcessing?.release() }
            dynamicsProcessing = null
        }
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
        }
    }

    private fun setPreviewBoostDb(boostDb: Double, enable: Boolean) {
        val dp = dynamicsProcessing
        if (dp != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val clampedGainDb = if (enable) {
                    boostDb.toFloat().coerceIn(0f, MediaEditConfig.MAX_BOOST_DB.toFloat())
                } else {
                    0f
                }
                dp.setInputGainAllChannelsTo(clampedGainDb)
                dp.enabled = enable
                return
            }
        }
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            val gentleMb = if (enable) (boostDb * 80.0).roundToInt().coerceIn(0, 720) else 0
            enhancer.setTargetGain(gentleMb)
            enhancer.enabled = enable
        }
    }

    private fun releaseAudioEffects() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                dynamicsProcessing?.enabled = false
                dynamicsProcessing?.release()
            }
        }
        dynamicsProcessing = null
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
    }

    private fun requestAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AndroidAudioAttributes.Builder()
                        .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
                        .setContentType(AndroidAudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
                .also { focusRequest = it }
            am.requestAudioFocus(req)
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
        }
    }

    fun release() {
        abandonAudioFocus()
        releaseAudioEffects()
        player.removeListener(playerListener)
        player.release()
    }

    companion object {
        internal fun resolveAutoPlayOnBind(
            autoPlayOnSwitch: Boolean,
            previousSessionKey: String?,
            nextSessionKey: String,
            wasTryingToPlay: Boolean,
            isErrorRecovery: Boolean
        ): Boolean {
            if (previousSessionKey != null && previousSessionKey != nextSessionKey) {
                return false
            }
            return autoPlayOnSwitch || (isErrorRecovery && wasTryingToPlay)
        }
    }
}

@Composable
fun rememberGrabOxPreviewController(
    sessionKey: String,
    mode: OutputFormat?,
    candidates: List<PreviewStreamCandidate>,
    editConfig: MediaEditConfig,
    totalDurationMs: Long,
    isActive: Boolean,
    onDurationDiscovered: (Long) -> Unit,
    onAutoRefreshStreams: (() -> Unit)? = null
): GrabOxPreviewController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context) { GrabOxPreviewController(context) }
    val latestOnDuration by rememberUpdatedState(onDurationDiscovered)
    val latestOnRefresh by rememberUpdatedState(onAutoRefreshStreams)
    val latestEditConfig by rememberUpdatedState(editConfig)
    val latestTotalDurationMs by rememberUpdatedState(totalDurationMs)

    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                controller.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }

    LaunchedEffect(isActive, sessionKey, mode, candidates) {
        if (isActive && mode != null) {
            controller.bindCandidates(
                sessionKey = sessionKey,
                mode = mode,
                candidates = candidates,
                initialPositionMs = latestEditConfig.trimStartMs,
                autoPlayOnSwitch = false,
                onDurationDiscovered = { latestOnDuration(it) },
                onAutoRefreshStreams = { latestOnRefresh?.invoke() }
            )
        } else {
            controller.pause()
        }
    }

    LaunchedEffect(isActive, latestEditConfig, latestTotalDurationMs) {
        if (isActive) {
            controller.applyEnvelopeOnly(latestEditConfig, latestTotalDurationMs)
        }
    }

    LaunchedEffect(isActive, controller.isPlaying) {
        if (!isActive) return@LaunchedEffect
        while (controller.isPlaying) {
            controller.tickAndApplyEffects(latestEditConfig, latestTotalDurationMs)
            delay(33L)
        }
    }

    return controller
}

@OptIn(UnstableApi::class)
@Composable
fun EditMediaPlayerSurface(
    mode: OutputFormat,
    controller: GrabOxPreviewController,
    thumbnailUrl: String?,
    title: String,
    editConfig: MediaEditConfig,
    totalDurationMs: Long,
    onRetryStream: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val currentOrientation = LocalConfiguration.current.orientation
    val effectiveTotalMs = totalDurationMs.takeIf { it > 0L } ?: controller.durationMs
    var showSpinner by remember { mutableStateOf(false) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var inlinePlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var fullscreenPlayerView by remember { mutableStateOf<PlayerView?>(null) }

    val exitFullscreenCleanly: () -> Unit = {
        fullscreenPlayerView?.player = null
        controller.markAwaitingVideoFrame()
        isFullscreen = false
    }

    DisposableEffect(Unit) {
        onDispose {
            fullscreenPlayerView?.player = null
        }
    }

    LaunchedEffect(mode, controller.hasError) {
        if (mode != OutputFormat.MP4 || controller.hasError) {
            exitFullscreenCleanly()
        }
    }

    // Rebind the inline TextureView cleanly after exiting fullscreen or rotating back across layout containers
    LaunchedEffect(isFullscreen, currentOrientation, mode, controller.hasError) {
        if (mode == OutputFormat.MP4 && !isFullscreen && !controller.hasError) {
            controller.markAwaitingVideoFrame()
            withFrameNanos { }
            inlinePlayerView?.let { pv ->
                pv.post {
                    if (!isFullscreen && !controller.hasError) {
                        pv.player = null
                        pv.player = controller.player
                        controller.nudgeFrameRefresh()
                    }
                }
            }
        }
    }

    // Debounce seek buffering so trimming or nudging never flashes a loading indicator
    LaunchedEffect(controller.isBuffering, controller.isInitialPreparing) {
        if (controller.isInitialPreparing && controller.isBuffering) {
            delay(280L)
            showSpinner = controller.isBuffering
        } else {
            showSpinner = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B111C))
            .border(
                width = 1.dp,
                color = colors.divider,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        if (mode == OutputFormat.MP4 && !controller.hasError) {
            if (!thumbnailUrl.isNullOrBlank() && !controller.hasRenderedFirstFrame) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.grabox_player_view, null, false) as PlayerView).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = if (isFullscreen) null else controller.player
                    }.also { inlinePlayerView = it }
                },
                update = { view ->
                    inlinePlayerView = view
                    val targetPlayer = if (isFullscreen) null else controller.player
                    if (view.player !== targetPlayer) {
                        view.player = targetPlayer
                    }
                },
                onReset = { view ->
                    view.player = null
                },
                onRelease = { view ->
                    view.player = null
                    if (inlinePlayerView === view) {
                        inlinePlayerView = null
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            if (!thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC090D16),
                                Color(0x990D1524),
                                Color(0xDD090D16)
                            )
                        )
                    )
            )
        }

        if (controller.hasError) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = colors.errorPrimary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = controller.localizedErrorMessage(strings) ?: strings.previewGenericUnavailable,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = CircleShape,
                    color = colors.accentPrimary,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onRetryStream)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = colors.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.reloadPreviewLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onAccent
                        )
                    }
                }
            }
        } else {
            // Tap video surface to play/pause
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        val norm = editConfig.normalized(effectiveTotalMs)
                        controller.togglePlayPause(norm.trimStartMs, norm.trimEndMs)
                    }
            )

            // Center transport badge
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (showSpinner) {
                    CircularProgressIndicator(
                        color = colors.onAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(34.dp)
                    )
                } else {
                    AnimatedVisibility(
                        visible = !controller.isPlaying || mode == OutputFormat.MP3,
                        enter = fadeIn(),
                        exit = fadeOut()
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier
                                .size(54.dp)
                                .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clip(CircleShape)
                        ) {
                            IconButton(
                                onClick = {
                                    val norm = editConfig.normalized(effectiveTotalMs)
                                    controller.togglePlayPause(norm.trimStartMs, norm.trimEndMs)
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            ) {
                                if (controller.isPlaying) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 4.dp, height = 16.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Color.White)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(width = 4.dp, height = 16.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(Color.White)
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = strings.playPreviewDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = colors.accentPrimary.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = if (mode == OutputFormat.MP3) strings.previewAudioMp3Tag else strings.previewVideoMp4Tag,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            if (mode == OutputFormat.MP4 && !controller.hasError) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { isFullscreen = true },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.64f),
                        modifier = Modifier
                            .size(34.dp)
                            .border(0.8.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_fullscreen),
                                contentDescription = strings.expandFullscreenDesc,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                Text(
                    text = if (effectiveTotalMs > 0L) {
                        "${formatEditTimestamp(controller.currentPositionMs)} / ${formatEditTimestamp(effectiveTotalMs)}"
                    } else {
                        formatEditTimestamp(controller.currentPositionMs)
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }

    if (isFullscreen && mode == OutputFormat.MP4 && !controller.hasError) {
        FullscreenVideoPreviewDialog(
            controller = controller,
            title = title,
            editConfig = editConfig,
            effectiveTotalMs = effectiveTotalMs,
            onRegisterPlayerView = { pv -> fullscreenPlayerView = pv },
            onDismiss = exitFullscreenCleanly
        )
    }
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullscreenVideoPreviewDialog(
    controller: GrabOxPreviewController,
    title: String,
    editConfig: MediaEditConfig,
    effectiveTotalMs: Long,
    onRegisterPlayerView: (PlayerView?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    var showOverlay by rememberSaveable { mutableStateOf(true) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val norm = editConfig.normalized(effectiveTotalMs)
    val activeClipEndMs = norm.trimEndMs.takeIf { it > norm.trimStartMs } ?: effectiveTotalMs
    val seekStepBack: () -> Unit = {
        val targetBack = (controller.currentPositionMs - 5_000L).coerceAtLeast(norm.trimStartMs)
        controller.seekTo(targetBack)
    }
    val seekStepForward: () -> Unit = {
        val targetForward = if (activeClipEndMs > 0L) {
            val safeCap = (activeClipEndMs - 400L).coerceAtLeast(norm.trimStartMs)
            (controller.currentPositionMs + 5_000L).coerceAtMost(safeCap)
        } else {
            controller.currentPositionMs + 5_000L
        }
        controller.seekTo(targetForward)
    }
    val activePosMs = if (isScrubbing && effectiveTotalMs > 0L) {
        (scrubFraction * effectiveTotalMs.toFloat()).roundToInt().toLong().coerceIn(0L, effectiveTotalMs)
    } else {
        controller.currentPositionMs.coerceIn(0L, effectiveTotalMs.coerceAtLeast(controller.currentPositionMs))
    }
    val sliderFraction = if (effectiveTotalMs > 0L) {
        if (isScrubbing) scrubFraction else (activePosMs.toFloat() / effectiveTotalMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    DisposableEffect(Unit) {
        onDispose {
            context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler {
            onDismiss()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070C))
        ) {
            AndroidView(
                factory = { ctx ->
                    (LayoutInflater.from(ctx).inflate(R.layout.grabox_player_view, null, false) as PlayerView).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        player = controller.player
                        keepScreenOn = true
                    }.also { onRegisterPlayerView(it) }
                },
                update = { view ->
                    onRegisterPlayerView(view)
                    if (view.player !== controller.player) {
                        view.player = controller.player
                    }
                    view.keepScreenOn = controller.isPlaying
                },
                onReset = { view ->
                    view.player = null
                    view.keepScreenOn = false
                },
                onRelease = { view ->
                    view.player = null
                    view.keepScreenOn = false
                    onRegisterPlayerView(null)
                },
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { showOverlay = !showOverlay }
            )

            AnimatedVisibility(
                visible = showOverlay,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xAA05070C),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color(0xCC05070C)
                                )
                            )
                        )
                        .systemBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = title.ifBlank { strings.previewFallbackTitle },
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (norm.hasTrim(effectiveTotalMs)) {
                                Text(
                                    text = "${strings.clipWord} ${formatEditTimestamp(norm.trimStartMs)} – ${formatEditTimestamp(norm.trimEndMs)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = Color(0xFF93C5FD)
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .size(48.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clip(CircleShape)
                            ) {
                                IconButton(
                                    onClick = {
                                        context.findActivity()?.requestedOrientation = if (isLandscape) {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                        } else {
                                            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_screen_rotation),
                                        contentDescription = strings.rotateScreenDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .size(48.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                    .clip(CircleShape)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_fullscreen_exit),
                                        contentDescription = strings.collapseFullscreenDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clip(CircleShape)
                        ) {
                            IconButton(
                                onClick = seekStepBack,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_skip_previous),
                                    contentDescription = strings.skipBackwardDesc,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.60f),
                            modifier = Modifier
                                .size(64.dp)
                                .border(1.2.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                .clip(CircleShape)
                        ) {
                            IconButton(
                                onClick = { controller.togglePlayPause(norm.trimStartMs, norm.trimEndMs) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            ) {
                                if (controller.isPlaying) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_pause),
                                        contentDescription = strings.pausePreviewDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = strings.playPreviewDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            modifier = Modifier
                                .size(48.dp)
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .clip(CircleShape)
                        ) {
                            IconButton(
                                onClick = seekStepForward,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_skip_next),
                                    contentDescription = strings.skipForwardDesc,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val sliderColors = SliderDefaults.colors(
                            thumbColor = colors.accentPrimary,
                            activeTrackColor = colors.accentPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        )
                        Slider(
                            value = sliderFraction,
                            onValueChange = { next ->
                                isScrubbing = true
                                scrubFraction = next.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                if (effectiveTotalMs > 0L) {
                                    val seekPos = (scrubFraction * effectiveTotalMs.toFloat()).roundToInt().toLong()
                                    controller.seekTo(seekPos)
                                }
                                isScrubbing = false
                            },
                            enabled = effectiveTotalMs > 0L,
                            colors = sliderColors,
                            track = { sliderState ->
                                SliderDefaults.Track(
                                    sliderState = sliderState,
                                    enabled = effectiveTotalMs > 0L,
                                    colors = sliderColors,
                                    drawStopIndicator = {},
                                    thumbTrackGapSize = 0.dp
                                )
                            }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = seekStepBack,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_skip_previous),
                                        contentDescription = strings.skipBackwardDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { controller.togglePlayPause(norm.trimStartMs, norm.trimEndMs) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                ) {
                                    if (controller.isPlaying) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_pause),
                                            contentDescription = strings.pauseLabel,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = strings.playLabel,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = seekStepForward,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_skip_next),
                                        contentDescription = strings.skipForwardDesc,
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (effectiveTotalMs > 0L) {
                                    "${formatEditTimestamp(activePosMs)} / ${formatEditTimestamp(effectiveTotalMs)}"
                                } else {
                                    formatEditTimestamp(activePosMs)
                                },
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
