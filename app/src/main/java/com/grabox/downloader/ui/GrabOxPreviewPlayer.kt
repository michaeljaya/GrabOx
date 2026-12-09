package com.grabox.downloader.ui

import android.content.Context
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.view.LayoutInflater
import android.view.ViewGroup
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.grabox.downloader.R
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.formatEditTimestamp
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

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
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var loadedStreamKey: String? = null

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
    var errorMessage by mutableStateOf<String?>(null)
        private set

    private var onDurationDiscoveredCallback: ((Long) -> Unit)? = null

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
                isInitialPreparing = false
                errorMessage = null
                val dur = player.duration
                if (dur > 0L && dur != C.TIME_UNSET) {
                    durationMs = dur
                    onDurationDiscoveredCallback?.invoke(dur)
                }
            } else if (playbackState == Player.STATE_ENDED) {
                isPlaying = false
                isInitialPreparing = false
                player.pause()
            }
        }

        @OptIn(UnstableApi::class)
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            rebuildLoudnessEnhancer(audioSessionId)
        }

        override fun onRenderedFirstFrame() {
            hasRenderedFirstFrame = true
        }

        override fun onPlayerError(error: PlaybackException) {
            isBuffering = false
            isInitialPreparing = false
            isPlaying = false
            errorMessage = "Preview streaming tidak tersedia dari server sumber. Pengaturan pangkas, fade, dan volume tetap aktif secara manual."
        }
    }

    init {
        player.addListener(playerListener)
    }

    @OptIn(UnstableApi::class)
    fun bindStream(
        mode: OutputFormat,
        streamUrl: String?,
        companionAudioUrl: String?,
        headers: Map<String, String>,
        initialPositionMs: Long,
        autoPlayOnSwitch: Boolean = false,
        onDurationDiscovered: (Long) -> Unit
    ) {
        onDurationDiscoveredCallback = onDurationDiscovered
        if (streamUrl.isNullOrBlank() || !streamUrl.startsWith("https://")) {
            loadedStreamKey = null
            player.stop()
            player.clearMediaItems()
            isInitialPreparing = false
            errorMessage = "Tautan preview aman (HTTPS) belum tersedia untuk media ini. Gunakan kontrol editor manual di bawah."
            return
        }

        val sortedHeaders = headers.entries.sortedBy { it.key }.joinToString("&") { "${it.key}=${it.value}" }
        val key = "${mode.name}|$streamUrl|${companionAudioUrl.orEmpty()}|$sortedHeaders"
        if (loadedStreamKey == key && errorMessage == null) return

        loadedStreamKey = key
        errorMessage = null
        isBuffering = true
        isInitialPreparing = true
        hasRenderedFirstFrame = false

        val cleanHeaderPairs = headers.entries.mapNotNull { (k, v) ->
            val ck = k.replace(Regex("""[\r\n\u0000-\u001F]"""), "").trim()
            val cv = v.replace(Regex("""[\r\n\u0000-\u001F]"""), "").trim()
            if (ck.isNotEmpty() && cv.isNotEmpty()) ck to cv else null
        }.toMap()

        val userAgent = cleanHeaderPairs.entries
            .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value
            ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

        val filteredHeaders = cleanHeaderPairs.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(userAgent)
            .setDefaultRequestProperties(filteredHeaders)
            .setAllowCrossProtocolRedirects(false)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(15_000)

        val mediaSourceFactory = DefaultMediaSourceFactory(httpFactory)
        val primarySource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(streamUrl))
        val finalSource = if (mode == OutputFormat.MP4 &&
            !companionAudioUrl.isNullOrBlank() &&
            companionAudioUrl.startsWith("https://") &&
            companionAudioUrl != streamUrl
        ) {
            val audioSource = mediaSourceFactory.createMediaSource(MediaItem.fromUri(companionAudioUrl))
            MergingMediaSource(true, primarySource, audioSource)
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

    fun reload(
        mode: OutputFormat,
        streamUrl: String?,
        companionAudioUrl: String?,
        headers: Map<String, String>,
        initialPositionMs: Long,
        onDurationDiscovered: (Long) -> Unit
    ) {
        loadedStreamKey = null
        errorMessage = null
        bindStream(mode, streamUrl, companionAudioUrl, headers, initialPositionMs, autoPlayOnSwitch = false, onDurationDiscovered)
    }

    fun togglePlayPause(trimStartMs: Long, trimEndMs: Long) {
        if (errorMessage != null) return
        if (player.isPlaying) {
            pause()
        } else {
            val pos = player.currentPosition.coerceAtLeast(0L)
            if (trimEndMs > trimStartMs && (pos < trimStartMs || pos >= trimEndMs - 150L)) {
                player.seekTo(trimStartMs)
                currentPositionMs = trimStartMs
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
            setEnhancerGainMb(0, false)
        } else if (clampedVol <= 100) {
            player.volume = ((clampedVol / 100f) * envelope).coerceIn(0f, 1f)
            setEnhancerGainMb(0, false)
        } else {
            player.volume = envelope.coerceIn(0f, 1f)
            val gainDb = MediaEditConfig.boostDbForPercent(clampedVol)
            val millibels = (gainDb * 100.0).roundToInt().coerceIn(0, 1200)
            setEnhancerGainMb(millibels, true)
        }
    }

    @OptIn(UnstableApi::class)
    private fun rebuildLoudnessEnhancer(sessionId: Int) {
        releaseLoudnessEnhancer()
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId == 0) return
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(sessionId)
        }
    }

    private fun setEnhancerGainMb(gainMb: Int, enable: Boolean) {
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            enhancer.setTargetGain(if (enable) gainMb else 0)
            enhancer.enabled = enable
        }
    }

    private fun releaseLoudnessEnhancer() {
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
        releaseLoudnessEnhancer()
        player.removeListener(playerListener)
        player.release()
    }
}

@Composable
fun rememberGrabOxPreviewController(
    mode: OutputFormat?,
    streamUrl: String?,
    companionAudioUrl: String?,
    headers: Map<String, String>,
    editConfig: MediaEditConfig,
    totalDurationMs: Long,
    isActive: Boolean,
    onDurationDiscovered: (Long) -> Unit
): GrabOxPreviewController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context) { GrabOxPreviewController(context) }
    val latestOnDuration by rememberUpdatedState(onDurationDiscovered)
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

    LaunchedEffect(isActive, mode, streamUrl, companionAudioUrl, headers) {
        if (isActive && mode != null) {
            controller.bindStream(
                mode = mode,
                streamUrl = streamUrl,
                companionAudioUrl = companionAudioUrl,
                headers = headers,
                initialPositionMs = latestEditConfig.trimStartMs,
                autoPlayOnSwitch = false,
                onDurationDiscovered = { latestOnDuration(it) }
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
    val effectiveTotalMs = totalDurationMs.takeIf { it > 0L } ?: controller.durationMs
    var showSpinner by remember { mutableStateOf(false) }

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
        if (mode == OutputFormat.MP4 && controller.errorMessage == null) {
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
                        player = controller.player
                    }
                },
                update = { view ->
                    if (view.player !== controller.player) {
                        view.player = controller.player
                    }
                },
                onReset = { view ->
                    view.player = null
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

        if (controller.errorMessage != null) {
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
                    text = controller.errorMessage ?: "Preview tidak tersedia.",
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
                            text = "Muat Ulang Preview",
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
                                        contentDescription = "Putar Preview",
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
                    text = if (mode == OutputFormat.MP3) "Preview Audio MP3" else "Preview Video MP4",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onAccent,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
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
}
