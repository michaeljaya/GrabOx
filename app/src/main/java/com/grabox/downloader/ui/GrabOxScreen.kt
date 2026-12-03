package com.grabox.downloader.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.grabox.downloader.R
import com.grabox.downloader.domain.AudioBitrate
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.FilenameSanitizer
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.ui.theme.LocalGrabOxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabOxScreen(
    state: GrabOxUiState,
    customFileName: TextFieldValue,
    customCreator: TextFieldValue,
    onUrlChange: (String) -> Unit,
    onClearUrl: () -> Unit,
    onAnalyzeUrl: () -> Unit,
    onCancelMetadata: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onSelectBitrate: (AudioBitrate) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectCarouselClip: (Int) -> Unit,
    onCustomFileNameChange: (TextFieldValue) -> Unit,
    onClearCustomFileName: () -> Unit,
    onResetCustomFileName: () -> Unit,
    onCustomCreatorChange: (TextFieldValue) -> Unit,
    onClearCustomCreator: () -> Unit,
    onResetCustomCreator: () -> Unit,
    onStartDownload: () -> Unit,
    onCancelJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onRemoveJob: (String) -> Unit,
    onOpenMedia: (DownloadJob) -> Unit,
    onToggleTheme: () -> Unit,
    onUpdateEngine: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    var showInfoSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            GrabOxTopBar(
                isDarkTheme = state.isDarkTheme,
                onToggleTheme = onToggleTheme,
                onOpenInfo = { showInfoSheet = true }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isWideLayout = maxWidth >= 720.dp
            val scrollState = rememberScrollState()
            val scrollTopMarginPx = with(LocalDensity.current) { 8.dp.roundToPx() }
            var previewCardTopPx by remember { mutableIntStateOf(0) }
            var downloadsCardTopPx by remember { mutableIntStateOf(0) }
            var previewScrollToken by remember { mutableIntStateOf(0) }
            var lastHandledPreviewScrollToken by remember { mutableIntStateOf(0) }
            var downloadScrollToken by remember { mutableIntStateOf(0) }
            var lastHandledDownloadScrollToken by remember { mutableIntStateOf(0) }
            var previousPreviewState by remember { mutableStateOf(state.previewState) }

            LaunchedEffect(state.previewState, previewScrollToken, isWideLayout) {
                val movedFromLoading = previousPreviewState is PreviewPanelState.Loading &&
                    (state.previewState is PreviewPanelState.Ready || state.previewState is PreviewPanelState.Error)
                val explicitRequest = previewScrollToken != lastHandledPreviewScrollToken &&
                    (state.previewState is PreviewPanelState.Ready || state.previewState is PreviewPanelState.Error)
                previousPreviewState = state.previewState

                if (!isWideLayout && (movedFromLoading || explicitRequest)) {
                    lastHandledPreviewScrollToken = previewScrollToken
                    waitForScrollLayoutSettle(scrollState)
                    val targetY = (previewCardTopPx - scrollTopMarginPx).coerceIn(0, scrollState.maxValue)
                    scrollState.animateScrollTo(
                        value = targetY,
                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                    )
                }
            }

            LaunchedEffect(state.jobs.firstOrNull()?.id, downloadScrollToken, isWideLayout) {
                if (!isWideLayout &&
                    downloadScrollToken != lastHandledDownloadScrollToken &&
                    state.jobs.isNotEmpty()
                ) {
                    lastHandledDownloadScrollToken = downloadScrollToken
                    waitForScrollLayoutSettle(scrollState)
                    val targetY = (downloadsCardTopPx - scrollTopMarginPx).coerceIn(0, scrollState.maxValue)
                    scrollState.animateScrollTo(
                        value = targetY,
                        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AnimatedVisibility(visible = state.engineBannerMessage != null) {
                    state.engineBannerMessage?.let { msg ->
                        BannerNotice(message = msg, onDismiss = onDismissBanner)
                    }
                }

                if (isWideLayout) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1.08f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            UrlInputCard(
                                urlInput = state.urlInput,
                                isFetching = state.previewState is PreviewPanelState.Loading,
                                onUrlChange = onUrlChange,
                                onClearUrl = onClearUrl,
                                onAnalyzeUrl = onAnalyzeUrl
                            )
                            PreviewStateContainer(
                                previewState = state.previewState,
                                customFileName = customFileName,
                                customCreator = customCreator,
                                onCancelMetadata = onCancelMetadata,
                                onRetryMetadata = onAnalyzeUrl,
                                onClearUrl = onClearUrl,
                                onSelectFormat = onSelectFormat,
                                onSelectBitrate = onSelectBitrate,
                                onSelectVideoQuality = onSelectVideoQuality,
                                onSelectCarouselClip = onSelectCarouselClip,
                                onCustomFileNameChange = onCustomFileNameChange,
                                onClearCustomFileName = onClearCustomFileName,
                                onResetCustomFileName = onResetCustomFileName,
                                onCustomCreatorChange = onCustomCreatorChange,
                                onClearCustomCreator = onClearCustomCreator,
                                onResetCustomCreator = onResetCustomCreator,
                                onStartDownload = onStartDownload
                            )
                        }
                        Column(
                            modifier = Modifier.weight(0.92f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SimplifiedQueueHistoryCard(
                                jobs = state.jobs,
                                onCancelJob = onCancelJob,
                                onRetryJob = onRetryJob,
                                onRemoveJob = onRemoveJob,
                                onOpenMedia = onOpenMedia
                            )
                        }
                    }
                } else {
                    UrlInputCard(
                        urlInput = state.urlInput,
                        isFetching = state.previewState is PreviewPanelState.Loading,
                        onUrlChange = onUrlChange,
                        onClearUrl = onClearUrl,
                        onAnalyzeUrl = {
                            previewScrollToken++
                            onAnalyzeUrl()
                        }
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                previewCardTopPx = coords.positionInParent().y.toInt()
                            }
                    ) {
                        PreviewStateContainer(
                            previewState = state.previewState,
                            customFileName = customFileName,
                            customCreator = customCreator,
                            onCancelMetadata = onCancelMetadata,
                            onRetryMetadata = {
                                previewScrollToken++
                                onAnalyzeUrl()
                            },
                            onClearUrl = onClearUrl,
                            onSelectFormat = onSelectFormat,
                            onSelectBitrate = onSelectBitrate,
                            onSelectVideoQuality = onSelectVideoQuality,
                            onSelectCarouselClip = onSelectCarouselClip,
                            onCustomFileNameChange = onCustomFileNameChange,
                            onClearCustomFileName = onClearCustomFileName,
                            onResetCustomFileName = onResetCustomFileName,
                            onCustomCreatorChange = onCustomCreatorChange,
                            onClearCustomCreator = onClearCustomCreator,
                            onResetCustomCreator = onResetCustomCreator,
                            onStartDownload = {
                                downloadScrollToken++
                                onStartDownload()
                            }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                downloadsCardTopPx = coords.positionInParent().y.toInt()
                            }
                    ) {
                        SimplifiedQueueHistoryCard(
                            jobs = state.jobs,
                            onCancelJob = onCancelJob,
                            onRetryJob = onRetryJob,
                            onRemoveJob = onRemoveJob,
                            onOpenMedia = onOpenMedia
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showInfoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Tentang GrabOx",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Unduh MP3 dan MP4 dari YouTube, Instagram, dan TikTok langsung di perangkat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                val engineStatusText = state.extractorVersion?.let {
                    "yt-dlp v$it · Pembaruan otomatis aktif"
                } ?: "yt-dlp · Pembaruan otomatis aktif"
                Text(
                    text = engineStatusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accentPrimary,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                TactilePrimaryButton(
                    label = if (state.isUpdatingEngine) "Memeriksa pembaruan..." else "Periksa Pembaruan",
                    enabled = !state.isUpdatingEngine,
                    onClick = {
                        onUpdateEngine()
                        showInfoSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun GrabOxTopBar(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenInfo: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GrabOxMark(
                accent = colors.accentPrimary,
                ink = colors.textPrimary
            )
            Text(
                text = "GrabOx",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = colors.surface,
                shape = CircleShape
            ) {
                IconButton(
                    onClick = onOpenInfo,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = "Info dan pembaruan engine",
                        tint = colors.textPrimary
                    )
                }
            }

            Surface(
                color = colors.surface,
                shape = CircleShape
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    AnimatedContent(
                        targetState = isDarkTheme,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                        label = "themeIcon"
                    ) { dark ->
                        Icon(
                            painter = painterResource(
                                id = if (dark) R.drawable.ic_light_mode else R.drawable.ic_dark_mode
                            ),
                            contentDescription = if (dark) "Beralih ke mode terang" else "Beralih ke mode gelap",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GrabOxMark(accent: Color, ink: Color) {
    Canvas(modifier = Modifier.size(30.dp)) {
        val stroke = 2.6.dp.toPx()
        val inset = stroke / 2f
        val radius = 7.dp.toPx()
        drawRoundRect(
            color = accent,
            topLeft = Offset(inset, inset),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(width = stroke)
        )
        val cx = size.width / 2f
        val top = size.height * 0.28f
        val bottom = size.height * 0.68f
        drawLine(
            color = ink,
            start = Offset(cx, top),
            end = Offset(cx, bottom),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        val wing = size.width * 0.16f
        drawLine(
            color = ink,
            start = Offset(cx - wing, bottom - wing),
            end = Offset(cx, bottom),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = ink,
            start = Offset(cx + wing, bottom - wing),
            end = Offset(cx, bottom),
            strokeWidth = 2.4.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun BannerNotice(
    message: String,
    onDismiss: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Tutup pemberitahuan",
                    tint = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun UrlInputCard(
    urlInput: String,
    isFetching: Boolean,
    onUrlChange: (String) -> Unit,
    onClearUrl: () -> Unit,
    onAnalyzeUrl: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tautan Video",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )

            TextField(
                value = urlInput,
                onValueChange = onUrlChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp)),
                placeholder = {
                    Text(
                        text = "Tempel tautan YouTube, Instagram, atau TikTok",
                        color = colors.textSecondary
                    )
                },
                trailingIcon = {
                    if (urlInput.isNotEmpty()) {
                        IconButton(
                            onClick = onClearUrl,
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Bersihkan tautan",
                                tint = colors.textSecondary
                            )
                        }
                    }
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        onAnalyzeUrl()
                    }
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceMuted,
                    unfocusedContainerColor = colors.surfaceMuted,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.accentPrimary
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileTintedButton(
                    label = "Tempel",
                    iconRes = R.drawable.ic_paste,
                    onClick = {
                        val text = clipboard.getText()?.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            onUrlChange(text)
                            focusManager.clearFocus()
                        }
                    },
                    modifier = Modifier.weight(0.42f)
                )

                TactilePrimaryButton(
                    label = if (isFetching) "Memeriksa..." else "Periksa",
                    enabled = urlInput.isNotBlank() && !isFetching,
                    onClick = {
                        focusManager.clearFocus()
                        onAnalyzeUrl()
                    },
                    leadingVector = Icons.Rounded.Search,
                    modifier = Modifier.weight(0.58f)
                )
            }
        }
    }
}

@Composable
private fun PreviewStateContainer(
    previewState: PreviewPanelState,
    customFileName: TextFieldValue,
    customCreator: TextFieldValue,
    onCancelMetadata: () -> Unit,
    onRetryMetadata: () -> Unit,
    onClearUrl: () -> Unit,
    onSelectFormat: (OutputFormat) -> Unit,
    onSelectBitrate: (AudioBitrate) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectCarouselClip: (Int) -> Unit,
    onCustomFileNameChange: (TextFieldValue) -> Unit,
    onClearCustomFileName: () -> Unit,
    onResetCustomFileName: () -> Unit,
    onCustomCreatorChange: (TextFieldValue) -> Unit,
    onClearCustomCreator: () -> Unit,
    onResetCustomCreator: () -> Unit,
    onStartDownload: () -> Unit
) {
    AnimatedContent(
        targetState = previewState,
        contentKey = { state ->
            when (state) {
                PreviewPanelState.Empty -> "empty"
                is PreviewPanelState.Loading -> "loading_${state.canonicalUrl}"
                is PreviewPanelState.Error -> "error_${state.retryUrl}_${state.code}"
                is PreviewPanelState.Ready -> "ready_${state.preview.canonicalUrl}"
            }
        },
        transitionSpec = {
            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
        },
        modifier = Modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        ),
        label = "previewStateTransition"
    ) { target ->
        when (target) {
            PreviewPanelState.Empty -> SupportedPlatformsStrip()
            is PreviewPanelState.Loading -> LoadingPreviewCard(
                canonicalUrl = target.canonicalUrl,
                onCancel = onCancelMetadata
            )
            is PreviewPanelState.Error -> ErrorPreviewCard(
                message = target.message,
                onRetry = onRetryMetadata,
                onClear = onClearUrl
            )
            is PreviewPanelState.Ready -> ReadyPreviewCard(
                state = target,
                customFileName = customFileName,
                customCreator = customCreator,
                onSelectFormat = onSelectFormat,
                onSelectBitrate = onSelectBitrate,
                onSelectVideoQuality = onSelectVideoQuality,
                onSelectCarouselClip = onSelectCarouselClip,
                onCustomFileNameChange = onCustomFileNameChange,
                onClearCustomFileName = onClearCustomFileName,
                onResetCustomFileName = onResetCustomFileName,
                onCustomCreatorChange = onCustomCreatorChange,
                onClearCustomCreator = onClearCustomCreator,
                onResetCustomCreator = onResetCustomCreator,
                onStartDownload = onStartDownload
            )
        }
    }
}

@Composable
private fun SupportedPlatformsStrip() {
    val colors = LocalGrabOxColors.current
    Text(
        text = "Mendukung YouTube, Instagram, dan TikTok",
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun LoadingPreviewCard(
    canonicalUrl: String,
    onCancel: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mengambil informasi media...",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = "Batal", color = colors.accentPrimary)
                }
            }
            LinearProgressIndicator(
                color = colors.accentPrimary,
                trackColor = colors.surfaceMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
            Text(
                text = canonicalUrl,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ErrorPreviewCard(
    message: String,
    onRetry: () -> Unit,
    onClear: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    Surface(
        color = colors.errorContainer,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Kesalahan",
                    tint = colors.onError,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onError
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRetry,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surface,
                        contentColor = colors.onError
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = "Coba Lagi")
                }
                TextButton(
                    onClick = onClear,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = "Bersihkan", color = colors.onError)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReadyPreviewCard(
    state: PreviewPanelState.Ready,
    customFileName: TextFieldValue,
    customCreator: TextFieldValue,
    onSelectFormat: (OutputFormat) -> Unit,
    onSelectBitrate: (AudioBitrate) -> Unit,
    onSelectVideoQuality: (VideoQualityOption) -> Unit,
    onSelectCarouselClip: (Int) -> Unit,
    onCustomFileNameChange: (TextFieldValue) -> Unit,
    onClearCustomFileName: () -> Unit,
    onResetCustomFileName: () -> Unit,
    onCustomCreatorChange: (TextFieldValue) -> Unit,
    onClearCustomCreator: () -> Unit,
    onResetCustomCreator: () -> Unit,
    onStartDownload: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val focusManager = LocalFocusManager.current
    val preview: MediaPreview = state.preview
    val activeClip = preview.carouselClips.getOrNull(preview.selectedClipIndex)
    val displayTitle = activeClip?.title ?: preview.title
    val displayThumb = activeClip?.thumbnailUrl ?: preview.thumbnailUrl
    val displayDuration = activeClip?.durationSeconds ?: preview.durationSeconds
    val availableQualities = remember(activeClip, preview.videoQualities) {
        (activeClip?.videoQualities ?: preview.videoQualities)
            .sortedByDescending { it.height }
    }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!displayThumb.isNullOrBlank()) {
                AsyncImage(
                    model = displayThumb,
                    contentDescription = "Thumbnail $displayTitle",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceMuted)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${preview.platform.displayName} · ${formatDuration(displayDuration)}",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accentPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (preview.creator.isNotBlank()) {
                    Text(
                        text = preview.creator,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (preview.isCarousel) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Pilih Klip (${preview.carouselClips.size} video)",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        preview.carouselClips.forEachIndexed { idx, _ ->
                            ChoiceChipPill(
                                label = "Klip ${idx + 1}",
                                selected = idx == preview.selectedClipIndex,
                                onClick = { onSelectCarouselClip(idx) }
                            )
                        }
                    }
                }
            }

            // Smooth Apple-style sliding segmented control
            SlidingFormatToggle(
                selectedFormat = state.selectedFormat,
                onSelect = onSelectFormat
            )

            AnimatedContent(
                targetState = state.selectedFormat,
                contentKey = { it },
                transitionSpec = {
                    val toVideo = targetState == OutputFormat.MP4
                    val enterAnim = slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) { fullWidth ->
                        if (toVideo) fullWidth / 3 else -fullWidth / 3
                    } + fadeIn(tween(220))
                    val exitAnim = slideOutHorizontally(
                        animationSpec = tween(180)
                    ) { fullWidth ->
                        if (toVideo) -fullWidth / 3 else fullWidth / 3
                    } + fadeOut(tween(150))
                    (enterAnim togetherWith exitAnim).using(
                        SizeTransform(clip = false)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds(),
                label = "formatOptionSwitcher"
            ) { format ->
                if (format == OutputFormat.MP3) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioBitrate.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { bitrate ->
                                    ChoiceChipPill(
                                        label = bitrate.label,
                                        selected = state.selectedAudioBitrate == bitrate,
                                        onClick = { onSelectBitrate(bitrate) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Text(
                            text = state.selectedAudioBitrate.usageNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (availableQualities.isEmpty()) {
                            Text(
                                text = "Tidak ada resolusi MP4 yang tersedia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onError
                            )
                        } else {
                            val context = LocalContext.current
                            availableQualities.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { option ->
                                        val resTitle = if ((option.fps ?: 0) >= 50) {
                                            "${option.height}p${option.fps}"
                                        } else {
                                            "${option.height}p"
                                        }
                                        val codecTag = if (option.hasNativeH264) "H.264" else "VP9/HEVC"
                                        val sizePart = option.estimatedBytes?.let {
                                            " · ${Formatter.formatShortFileSize(context, it)}"
                                        }.orEmpty()
                                        VideoQualityChip(
                                            resolutionTitle = resTitle,
                                            subtitle = "$codecTag$sizePart",
                                            selected = state.selectedVideoQuality?.height == option.height,
                                            onClick = { onSelectVideoQuality(option) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val defaultBaseName = remember(displayTitle) {
                FilenameSanitizer.sanitizeBaseName(displayTitle)
            }
            val originalCreator = remember(preview.creator) {
                preview.creator.trim()
            }
            val selectedQualityTag = when (state.selectedFormat) {
                OutputFormat.MP3 -> "${state.selectedAudioBitrate.kbps}kbps"
                OutputFormat.MP4 -> state.selectedVideoQuality?.label?.replace(" ", "_") ?: "video"
            }
            val previewTargetFile = FilenameSanitizer.buildTargetFileName(
                customName = customFileName.text,
                originalTitle = displayTitle,
                qualityTag = selectedQualityTag,
                extension = state.selectedFormat.extension
            )

            MetadataInputField(
                label = "Nama Berkas",
                value = customFileName,
                placeholder = "Masukkan nama berkas",
                isModified = customFileName.text != defaultBaseName,
                clearContentDescription = "Hapus nama berkas",
                caption = "Disimpan sebagai: $previewTargetFile",
                imeAction = ImeAction.Next,
                onValueChange = onCustomFileNameChange,
                onClear = onClearCustomFileName,
                onReset = onResetCustomFileName,
                onDone = { focusManager.clearFocus() }
            )

            MetadataInputField(
                label = "Artis atau Kreator",
                value = customCreator,
                placeholder = "Masukkan nama artis atau kreator",
                isModified = originalCreator.isNotBlank() && customCreator.text != originalCreator,
                clearContentDescription = "Hapus nama artis atau kreator",
                imeAction = ImeAction.Done,
                onValueChange = onCustomCreatorChange,
                onClear = onClearCustomCreator,
                onReset = onResetCustomCreator,
                onDone = { focusManager.clearFocus() }
            )

            val ctaText = when (state.selectedFormat) {
                OutputFormat.MP3 -> "Unduh MP3 · ${state.selectedAudioBitrate.label}"
                OutputFormat.MP4 -> "Unduh MP4 · ${state.selectedVideoQuality?.let { if ((it.fps ?: 0) >= 50) "${it.height}p${it.fps}" else "${it.height}p" } ?: "Video"}"
            }

            TactilePrimaryButton(
                label = ctaText,
                enabled = state.selectedFormat == OutputFormat.MP3 || availableQualities.isNotEmpty(),
                onClick = {
                    focusManager.clearFocus()
                    onStartDownload()
                },
                iconRes = R.drawable.ic_download,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MetadataInputField(
    label: String,
    value: TextFieldValue,
    placeholder: String,
    isModified: Boolean,
    clearContentDescription: String,
    caption: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    onValueChange: (TextFieldValue) -> Unit,
    onClear: () -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    val colors = LocalGrabOxColors.current

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            if (isModified) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Gunakan asli",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                }
            }
        }

        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp)),
            placeholder = {
                Text(
                    text = placeholder,
                    color = colors.textSecondary
                )
            },
            trailingIcon = {
                if (value.text.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = clearContentDescription,
                            tint = colors.textSecondary
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceMuted,
                unfocusedContainerColor = colors.surfaceMuted,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                cursorColor = colors.accentPrimary
            )
        )

        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoQualityChip(
    resolutionTitle: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGrabOxColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "videoChipScale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accentPrimary else colors.surfaceMuted,
        animationSpec = tween(180),
        label = "videoChipBg"
    )
    val titleColor by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textPrimary,
        animationSpec = tween(180),
        label = "videoChipTitle"
    )
    val subColor by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textSecondary,
        animationSpec = tween(180),
        label = "videoChipSub"
    )

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = titleColor
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = modifier
            .heightIn(min = 56.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = resolutionTitle,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = subColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SlidingFormatToggle(
    selectedFormat: OutputFormat,
    onSelect: (OutputFormat) -> Unit
) {
    val colors = LocalGrabOxColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedFormat == OutputFormat.MP3) 0.dp else segmentWidth,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "segmentSlide"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(colors.surface)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            SegmentTabItem(
                label = "Audio MP3",
                iconRes = R.drawable.ic_audio,
                selected = selectedFormat == OutputFormat.MP3,
                onClick = { onSelect(OutputFormat.MP3) },
                modifier = Modifier.weight(1f)
            )
            SegmentTabItem(
                label = "Video MP4",
                iconRes = R.drawable.ic_video,
                selected = selectedFormat == OutputFormat.MP4,
                onClick = { onSelect(OutputFormat.MP4) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SegmentTabItem(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGrabOxColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed && !selected) 0.65f else 1f,
        animationSpec = tween(110),
        label = "segmentPressAlpha"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
        animationSpec = tween(180),
        label = "segmentText"
    )

    Row(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .graphicsLayer { alpha = pressAlpha },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun ChoiceChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalGrabOxColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "chipScale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) colors.accentPrimary else colors.surfaceMuted,
        animationSpec = tween(180),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textPrimary,
        animationSpec = tween(180),
        label = "chipFg"
    )

    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TactilePrimaryButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    leadingVector: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val colors = LocalGrabOxColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "primaryScale"
    )
    val bg by animateColorAsState(
        targetValue = if (enabled) colors.accentPrimary else colors.surfaceMuted,
        animationSpec = tween(200),
        label = "primaryBg"
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) colors.onAccent else colors.textSecondary,
        animationSpec = tween(200),
        label = "primaryFg"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = bg,
            contentColor = fg,
            disabledContainerColor = colors.surfaceMuted,
            disabledContentColor = colors.textSecondary
        ),
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else if (leadingVector != null) {
            Icon(
                imageVector = leadingVector,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TactileTintedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconRes: Int? = null
) {
    val colors = LocalGrabOxColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "tintedScale"
    )

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accentTint,
            contentColor = colors.onAccentTint,
            disabledContainerColor = colors.surfaceMuted,
            disabledContentColor = colors.textSecondary
        ),
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SimplifiedQueueHistoryCard(
    jobs: List<DownloadJob>,
    onCancelJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onRemoveJob: (String) -> Unit,
    onOpenMedia: (DownloadJob) -> Unit
) {
    val colors = LocalGrabOxColors.current

    if (jobs.isEmpty()) {
        return
    }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Unduhan",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .semantics { heading() }
            )

            jobs.forEachIndexed { index, job ->
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = colors.divider,
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                    )
                }
                CompactJobRow(
                    job = job,
                    onCancel = { onCancelJob(job.id) },
                    onRetry = { onRetryJob(job.id) },
                    onRemove = { onRemoveJob(job.id) },
                    onOpen = { onOpenMedia(job) }
                )
            }
        }
    }
}

@Composable
private fun CompactJobRow(
    job: DownloadJob,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val badgeBg = when (job.status) {
            JobStatus.COMPLETED -> colors.successContainer
            JobStatus.FAILED -> colors.errorContainer
            else -> colors.accentTint
        }
        val badgeTint = when (job.status) {
            JobStatus.COMPLETED -> colors.onSuccess
            JobStatus.FAILED -> colors.onError
            else -> colors.onAccentTint
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            when (job.status) {
                JobStatus.COMPLETED -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selesai",
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
                JobStatus.FAILED -> Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = "Gagal",
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
                else -> Icon(
                    painter = painterResource(
                        id = if (job.outputFormat == OutputFormat.MP3) R.drawable.ic_audio else R.drawable.ic_video
                    ),
                    contentDescription = job.outputFormat.extension,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = job.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            when {
                !job.status.isTerminal -> {
                    Text(
                        text = "${job.outputFormat.extension.uppercase()} ${job.qualityLabel} · ${job.statusDetail}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (job.status == JobStatus.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { (job.progressPercent / 100f).coerceIn(0f, 1f) },
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceMuted,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }
                job.status == JobStatus.COMPLETED -> {
                    val creatorPrefix = job.creator.takeIf { it.isNotBlank() }?.let { "$it · " }.orEmpty()
                    val sizeText = job.fileSizeBytes?.let {
                        " · ${Formatter.formatShortFileSize(context, it)}"
                    }.orEmpty()
                    Text(
                        text = "$creatorPrefix${job.outputFormat.extension.uppercase()} ${job.qualityLabel}$sizeText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                job.status == JobStatus.FAILED -> {
                    Text(
                        text = job.errorMessage ?: "Unduhan gagal",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onError,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    Text(
                        text = "${job.outputFormat.extension.uppercase()} · Dibatalkan",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            when {
                !job.status.isTerminal -> {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Batalkan ${job.title}",
                            tint = colors.onError
                        )
                    }
                }
                job.status == JobStatus.COMPLETED -> {
                    IconButton(
                        onClick = onOpen,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_open_external),
                            contentDescription = "Buka ${job.title}",
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Hapus ${job.title}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                else -> {
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Coba lagi ${job.title}",
                            tint = colors.accentPrimary
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Hapus ${job.title}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

private suspend fun waitForScrollLayoutSettle(scrollState: ScrollState) {
    withTimeoutOrNull(1000L) {
        var stableFrames = 0
        var previousMax = -1
        while (true) {
            withFrameNanos { }
            val currentMax = scrollState.maxValue
            if (currentMax > 0 && currentMax == previousMax) {
                stableFrames++
                if (stableFrames >= 3) break
            } else {
                stableFrames = 0
                previousMax = currentMax
            }
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "--:--"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
