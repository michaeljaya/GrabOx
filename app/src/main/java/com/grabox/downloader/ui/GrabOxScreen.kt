package com.grabox.downloader.ui

import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaLibraryInfo
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.grabox.downloader.BuildConfig
import com.grabox.downloader.R
import com.grabox.downloader.domain.AppLanguage
import com.grabox.downloader.domain.AppReleaseChecker
import com.grabox.downloader.domain.AudioBitrate
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.EngineBannerNotice
import com.grabox.downloader.domain.EngineComponentVersion
import com.grabox.downloader.domain.FilenameSanitizer
import com.grabox.downloader.domain.GrabOxErrorCode
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.LocalAppStrings
import com.grabox.downloader.domain.MediaPreview
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.PreviewSectionTab
import com.grabox.downloader.domain.PreviewStreamCandidate
import com.grabox.downloader.domain.ReleaseNoteBlock
import com.grabox.downloader.domain.VideoQualityOption
import com.grabox.downloader.domain.splitStatusActionAndMetric
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

private val LocalImeBottomPx = compositionLocalOf { 0 }
private val LocalViewportHeightPx = compositionLocalOf { 0 }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabOxScreen(
    state: GrabOxUiState,
    urlField: TextFieldValue,
    customFileName: TextFieldValue,
    customCreator: TextFieldValue,
    onUrlFieldChange: (TextFieldValue) -> Unit,
    onResetUrlCursorToStart: () -> Unit,
    onClearUrl: () -> Unit,
    onAnalyzeUrl: () -> Unit,
    onCancelMetadata: () -> Unit,
    onSelectPreviewTab: (PreviewSectionTab) -> Unit,
    onSelectEditTargetFormat: (OutputFormat) -> Unit,
    onDiscoveredPreviewDuration: (Long) -> Unit,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onUpdateFadeIn: (Int) -> Unit,
    onUpdateFadeOut: (Int) -> Unit,
    onUpdateVolumePercent: (Int) -> Unit,
    onResetEditConfig: () -> Unit,
    onCompleteEdit: () -> Unit,
    onSelectCustomThumbnail: (String?) -> Unit,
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
    onClearHistory: () -> Unit,
    onOpenMedia: (DownloadJob) -> Unit,
    onToggleTheme: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUpdateEngine: () -> Unit,
    onRefreshUpdateStatus: () -> Unit,
    onRequestReleaseNotes: () -> Unit = {},
    onDismissBanner: () -> Unit,
    onRefreshPreviewStream: ((Boolean) -> Unit) -> Unit = { onFinished -> onFinished(false) }
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    var showInfoSheet by rememberSaveable { mutableStateOf(false) }
    var showReleaseNotesSheet by rememberSaveable { mutableStateOf(false) }
    var selectedJobDetailId by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedJobDetail = selectedJobDetailId?.let { id -> state.jobs.firstOrNull { it.id == id } }
    var latestBannerNotice by remember { mutableStateOf(state.bannerNotice) }
    var latestBannerUpdating by remember { mutableStateOf(state.isUpdatingEngine) }
    if (state.bannerNotice != null) {
        latestBannerNotice = state.bannerNotice
        latestBannerUpdating = state.isUpdatingEngine
    }

    LaunchedEffect(state.bannerNotice, state.isUpdatingEngine) {
        val activeNotice = state.bannerNotice
        if (activeNotice != null && !state.isUpdatingEngine) {
            val displayDurationMs = if (activeNotice is EngineBannerNotice.ComponentsUpdated) 5200L else 4200L
            delay(displayDurationMs)
            onDismissBanner()
        }
    }

    BackHandler(enabled = selectedJobDetail != null || showReleaseNotesSheet) {
        if (showReleaseNotesSheet) {
            showReleaseNotesSheet = false
        } else {
            selectedJobDetailId = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = colors.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                GrabOxTopBar(
                    isDarkTheme = state.isDarkTheme,
                    hasAppUpdate = state.appUpdateInfo != null,
                    onToggleTheme = onToggleTheme,
                    onOpenInfo = { showInfoSheet = true }
                )
            }
        ) { innerPadding ->
            val outerDensity = LocalDensity.current
            val imeBottomPx = WindowInsets.ime.getBottom(outerDensity)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                val viewportHeightPx = with(outerDensity) { maxHeight.roundToPx() }
                CompositionLocalProvider(
                    LocalImeBottomPx provides imeBottomPx,
                    LocalViewportHeightPx provides viewportHeightPx
                ) {
                val isWideLayout = maxWidth >= 720.dp
                val scrollState = rememberScrollState()
                val density = LocalDensity.current
                val cardTopGapPx = with(density) { 4.dp.roundToPx() }
                val editTopGapPx = with(density) { 10.dp.roundToPx() }
                var scrollContentRoot by remember { mutableStateOf<LayoutCoordinates?>(null) }
                var previewCardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                var editControlsCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                var downloadsCardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                var previewScrollToken by remember { mutableIntStateOf(0) }
                var lastHandledPreviewScrollToken by remember { mutableIntStateOf(0) }
                var previewScrollReqId by remember { mutableIntStateOf(0) }
                var previewScrollTarget by remember { mutableStateOf(PreviewScrollTarget.CARD_TOP) }
                var downloadScrollToken by remember { mutableIntStateOf(0) }
                var lastHandledDownloadScrollToken by remember { mutableIntStateOf(0) }
                var downloadScrollTriggerId by remember { mutableIntStateOf(0) }

                val requestPreviewCardScroll: () -> Unit = {
                    previewScrollTarget = PreviewScrollTarget.CARD_TOP
                    previewScrollReqId++
                }
                val requestEditControlsScroll: () -> Unit = {
                    previewScrollTarget = PreviewScrollTarget.EDIT_CONTROLS
                    previewScrollReqId++
                }

                // Key preview identity only by card kind/source so waveformState or duration updates never cancel active scroll
                val previewPanelIdentity = when (val ps = state.previewState) {
                    PreviewPanelState.Empty -> "empty"
                    is PreviewPanelState.Loading -> "loading|${ps.canonicalUrl}|${ps.startedAtMillis}"
                    is PreviewPanelState.Error -> "error|${ps.retryUrl}|${ps.code}|${ps.message}"
                    is PreviewPanelState.Ready -> "ready|${ps.preview.canonicalUrl}"
                }
                val isPreviewTerminalPanel = state.previewState is PreviewPanelState.Ready ||
                    state.previewState is PreviewPanelState.Error
                var previousPreviewPanelIdentity by remember { mutableStateOf(previewPanelIdentity) }

                SideEffect {
                    val movedFromLoading = previousPreviewPanelIdentity.startsWith("loading|") && isPreviewTerminalPanel
                    val explicitPreviewRequest = previewScrollToken != lastHandledPreviewScrollToken && isPreviewTerminalPanel
                    if (previousPreviewPanelIdentity != previewPanelIdentity) {
                        previousPreviewPanelIdentity = previewPanelIdentity
                    }
                    if (movedFromLoading || explicitPreviewRequest) {
                        lastHandledPreviewScrollToken = previewScrollToken
                        previewScrollTarget = PreviewScrollTarget.CARD_TOP
                        previewScrollReqId++
                    }

                    if (!isWideLayout &&
                        downloadScrollToken != lastHandledDownloadScrollToken &&
                        state.jobs.isNotEmpty()
                    ) {
                        lastHandledDownloadScrollToken = downloadScrollToken
                        downloadScrollTriggerId++
                    }
                }

                LaunchedEffect(previewScrollReqId) {
                    if (previewScrollReqId <= 0) return@LaunchedEffect
                    val activeTarget = previewScrollTarget
                    scrollState.animateScrollToLiveTarget(
                        durationMillis = 420,
                        easing = FastOutSlowInEasing
                    ) {
                        when (activeTarget) {
                            PreviewScrollTarget.CARD_TOP -> computeScrollTargetY(
                                root = scrollContentRoot,
                                target = previewCardCoords,
                                topMarginPx = cardTopGapPx
                            )
                            PreviewScrollTarget.EDIT_CONTROLS -> computeScrollTargetY(
                                root = scrollContentRoot,
                                target = editControlsCoords ?: previewCardCoords,
                                topMarginPx = if (editControlsCoords?.isAttached == true) editTopGapPx else cardTopGapPx
                            )
                        }
                    }
                }

                LaunchedEffect(downloadScrollTriggerId) {
                    if (downloadScrollTriggerId <= 0 || isWideLayout) return@LaunchedEffect
                    scrollState.animateScrollToLiveTarget(
                        durationMillis = 420,
                        easing = FastOutSlowInEasing
                    ) {
                        computeScrollTargetY(
                            root = scrollContentRoot,
                            target = downloadsCardCoords,
                            topMarginPx = cardTopGapPx
                        )
                    }
                }

                val latestState by rememberUpdatedState(state)
                val latestUrlField by rememberUpdatedState(urlField)
                val latestCustomFileName by rememberUpdatedState(customFileName)
                val latestCustomCreator by rememberUpdatedState(customCreator)
                val latestIsWideLayout by rememberUpdatedState(isWideLayout)
                val latestOnAnalyzeUrl by rememberUpdatedState(onAnalyzeUrl)
                val latestOnStartDownload by rememberUpdatedState(onStartDownload)
                val latestOnOpenMedia by rememberUpdatedState(onOpenMedia)

                // Preserve active card, player, and fullscreen state across portrait <-> landscape layout switches
                val urlInputSlot = remember {
                    movableContentOf {
                        UrlInputCard(
                            urlField = latestUrlField,
                            isFetching = latestState.previewState is PreviewPanelState.Loading,
                            onUrlFieldChange = onUrlFieldChange,
                            onResetUrlCursorToStart = onResetUrlCursorToStart,
                            onClearUrl = onClearUrl,
                            onAnalyzeUrl = {
                                previewScrollToken++
                                latestOnAnalyzeUrl()
                            }
                        )
                    }
                }
                val previewCardSlot = remember {
                    movableContentOf {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    previewCardCoords = coords
                                }
                        ) {
                            PreviewStateContainer(
                                previewState = latestState.previewState,
                                customFileName = latestCustomFileName,
                                customCreator = latestCustomCreator,
                                onCancelMetadata = onCancelMetadata,
                                onRetryMetadata = {
                                    previewScrollToken++
                                    latestOnAnalyzeUrl()
                                },
                                onClearUrl = onClearUrl,
                                onSelectPreviewTab = onSelectPreviewTab,
                                onSelectEditTargetFormat = onSelectEditTargetFormat,
                                onDiscoveredPreviewDuration = onDiscoveredPreviewDuration,
                                onUpdateTrimRange = onUpdateTrimRange,
                                onUpdateFadeIn = onUpdateFadeIn,
                                onUpdateFadeOut = onUpdateFadeOut,
                                onUpdateVolumePercent = onUpdateVolumePercent,
                                onResetEditConfig = onResetEditConfig,
                                onCompleteEdit = onCompleteEdit,
                                onRefreshPreviewStream = onRefreshPreviewStream,
                                onRequestScrollToPreviewPlayer = requestPreviewCardScroll,
                                onRequestScrollToReadyDownload = requestPreviewCardScroll,
                                onRequestScrollToPreviewSectionStay = requestPreviewCardScroll,
                                onRequestScrollToEditControls = requestEditControlsScroll,
                                onEditControlsPositioned = { coords -> editControlsCoords = coords },
                                onSelectCustomThumbnail = onSelectCustomThumbnail,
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
                                    if (!latestIsWideLayout) {
                                        downloadScrollToken++
                                    }
                                    latestOnStartDownload()
                                }
                            )
                        }
                    }
                }
                val downloadsCardSlot = remember {
                    movableContentOf {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    downloadsCardCoords = coords
                                }
                        ) {
                            SimplifiedQueueHistoryCard(
                                jobs = latestState.jobs,
                                onCancelJob = onCancelJob,
                                onRetryJob = onRetryJob,
                                onRemoveJob = onRemoveJob,
                                onClearHistory = onClearHistory,
                                onOpenMedia = latestOnOpenMedia,
                                onInspectJob = { selectedJobDetailId = it.id }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords -> scrollContentRoot = coords }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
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
                                urlInputSlot()
                                previewCardSlot()
                            }
                            Column(
                                modifier = Modifier.weight(0.92f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                downloadsCardSlot()
                            }
                        }
                    } else {
                        urlInputSlot()
                        previewCardSlot()
                        downloadsCardSlot()
                    }

                    val imeSpacerHeight by animateDpAsState(
                        targetValue = if (imeBottomPx > 0) 72.dp else 16.dp,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "imeSpacerHeight"
                    )
                    Spacer(modifier = Modifier.height(imeSpacerHeight))
                }
                }
                }

                // Keep last banner notice mounted through exit so fade + slide + scale animate out cleanly
                AnimatedVisibility(
                    visible = state.bannerNotice != null,
                    enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) { height -> -(height + height / 4) } +
                        scaleIn(initialScale = 0.96f, animationSpec = tween(240, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                        slideOutVertically(
                            animationSpec = tween(220, easing = FastOutSlowInEasing)
                        ) { height -> -height } +
                        scaleOut(targetScale = 0.96f, animationSpec = tween(200, easing = FastOutSlowInEasing)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    latestBannerNotice?.let { notice ->
                        BannerNotice(
                            notice = notice,
                            isUpdating = latestBannerUpdating,
                            onDismiss = onDismissBanner
                        )
                    }
                }
            }
        }

        DownloadJobDetailOverlay(
            job = selectedJobDetail,
            onDismiss = { selectedJobDetailId = null },
            onOpenMedia = { job ->
                selectedJobDetailId = null
                onOpenMedia(job)
            },
            onRetryJob = { job ->
                selectedJobDetailId = null
                onRetryJob(job.id)
            }
        )

        ReleaseNotesOverlay(
            visible = showReleaseNotesSheet,
            latestRelease = state.latestReleaseInfo,
            updateInfo = state.appUpdateInfo,
            isLoading = state.isLoadingReleaseNotes,
            language = state.language,
            onDismiss = { showReleaseNotesSheet = false }
        )
    }

    if (showInfoSheet) {
        LaunchedEffect(Unit) {
            onRefreshUpdateStatus()
        }
        val infoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showInfoSheet = false },
            sheetState = infoSheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary
        ) {
            val updateInfo = state.appUpdateInfo
            val engineStatus = state.engineStatus
            val activeComponents = remember(engineStatus, state.extractorVersion) {
                val list = engineStatus.allActiveComponents()
                if (list.isNotEmpty()) {
                    list
                } else {
                    buildList {
                        state.extractorVersion?.takeIf { it.isNotBlank() }?.let {
                            add(EngineComponentVersion("yt-dlp", "yt-dlp", it, isOtaUpdatable = true))
                        }
                        add(EngineComponentVersion("media3", "Media3 Player", bundledMedia3Version(), isOtaUpdatable = false))
                    }
                }
            }
            val updatedIds = remember(engineStatus.updatedComponents) {
                engineStatus.updatedComponents.map { it.id }.toSet()
            }
            var showPackageDetails by remember { mutableStateOf(false) }
            val chevronRotation by animateFloatAsState(
                targetValue = if (showPackageDetails) 180f else 0f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "packageChevron"
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.aboutTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    val appContext = LocalContext.current
                    val appVersionName = remember(appContext) {
                        runCatching {
                            val pm = appContext.packageManager
                            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pm.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(0))
                            } else {
                                @Suppress("DEPRECATION")
                                pm.getPackageInfo(appContext.packageName, 0)
                            }
                            info.versionName?.takeIf { it.isNotBlank() }
                        }.getOrNull() ?: BuildConfig.VERSION_NAME
                    }
                    Surface(
                        color = colors.accentTint,
                        shape = CircleShape
                    ) {
                        Text(
                            text = "v$appVersionName",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onAccentTint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (updateInfo != null) {
                        Surface(
                            color = colors.errorPrimary,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${strings.newReleasePillPrefix} ${updateInfo.tagName}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = strings.aboutDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.languageSettingTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    LanguageSlidingSwitch(
                        language = state.language,
                        onSelectLanguage = onSelectLanguage
                    )
                }

                Surface(
                    color = colors.surfaceMuted,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.5.dp, colors.divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        )
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showPackageDetails = !showPackageDetails }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.packageComponentsTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = String.format(strings.packageComponentsSubtitle, activeComponents.size),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.textSecondary
                                )
                                if (engineStatus.updatedComponents.isNotEmpty()) {
                                    val updatedText = engineStatus.updatedComponents
                                        .joinToString(", ") { "${it.displayName} v${it.version}" }
                                    Text(
                                        text = "${strings.packageComponentUpdatedPrefix} $updatedText",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = colors.accentPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = chevronRotation }
                            )
                        }

                        AnimatedVisibility(
                            visible = showPackageDetails,
                            enter = expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) + fadeIn(tween(200)),
                            exit = shrinkVertically(tween(170)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .padding(bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                activeComponents.forEach { component ->
                                    val wasUpdated = component.id in updatedIds
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = component.displayName,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (wasUpdated) colors.accentPrimary else colors.textPrimary
                                            )
                                            Surface(
                                                color = if (wasUpdated) colors.accentTint else colors.surface,
                                                shape = CircleShape
                                            ) {
                                                Text(
                                                    text = if (component.isOtaUpdatable) strings.otaTag else strings.appBundleTag,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                                    color = if (wasUpdated) colors.onAccentTint else colors.textSecondary,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (component.isOtaUpdatable) {
                                            Text(
                                                text = "v${component.version}",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = if (wasUpdated) colors.accentPrimary else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = strings.packageAutoUpdateChannelNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }

                val releaseInteractionSource = remember { MutableInteractionSource() }
                val releasePressed by releaseInteractionSource.collectIsPressedAsState()
                val releaseScale by animateFloatAsState(
                    targetValue = if (releasePressed) 0.97f else 1f,
                    animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
                    label = "releaseScale"
                )
                val releaseContainerColor = if (updateInfo != null) colors.errorContainer else colors.accentTint
                val releaseContentColor = if (updateInfo != null) colors.onError else colors.onAccentTint
                val releaseButtonLabel = if (updateInfo != null) {
                    strings.viewReleaseDetailsButton
                } else {
                    strings.appReleasesButton
                }
                Button(
                    onClick = {
                        showInfoSheet = false
                        showReleaseNotesSheet = true
                        onRequestReleaseNotes()
                    },
                    interactionSource = releaseInteractionSource,
                    shape = CircleShape,
                    elevation = null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = releaseContainerColor,
                        contentColor = releaseContentColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .graphicsLayer {
                            scaleX = releaseScale
                            scaleY = releaseScale
                        }
                ) {
                    Text(
                        text = releaseButtonLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (updateInfo != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(colors.errorPrimary, CircleShape)
                        )
                    }
                }
                TactilePrimaryButton(
                    label = if (state.isUpdatingEngine) strings.checkingUpdatesButton else strings.checkUpdatesButton,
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
    hasAppUpdate: Boolean,
    onToggleTheme: () -> Unit,
    onOpenInfo: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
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
            Image(
                painter = painterResource(id = R.drawable.ic_box_logo),
                contentDescription = null,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "GrabOx",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.semantics { heading() }
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Surface(
                color = colors.surface,
                shape = CircleShape,
                modifier = Modifier.clip(CircleShape)
            ) {
                Box(modifier = Modifier.size(48.dp)) {
                    IconButton(
                        onClick = onOpenInfo,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = if (hasAppUpdate) {
                                strings.infoBadgeDescUpdate
                            } else {
                                strings.infoBadgeDescDefault
                            },
                            tint = colors.textPrimary
                        )
                    }
                    if (hasAppUpdate) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 8.dp)
                                .size(11.dp)
                                .background(colors.surface, CircleShape)
                                .padding(1.5.dp)
                                .background(colors.errorPrimary, CircleShape)
                        )
                    }
                }
            }

            Surface(
                color = colors.surface,
                shape = CircleShape,
                modifier = Modifier.clip(CircleShape)
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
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
                            contentDescription = if (dark) strings.switchToLightDesc else strings.switchToDarkDesc,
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
private fun LanguageSlidingSwitch(
    language: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val colors = LocalGrabOxColors.current
    Box(
        modifier = Modifier.heightIn(min = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .width(96.dp)
                .height(40.dp)
                .clip(CircleShape)
                .background(colors.surfaceMuted)
                .padding(3.dp)
        ) {
            val segmentWidth = maxWidth / 2
            val thumbOffset by animateDpAsState(
                targetValue = segmentWidth * language.ordinal,
                animationSpec = spring(
                    dampingRatio = 0.88f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "langSwitchSlide"
            )

            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.accentPrimary)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                AppLanguage.entries.forEach { option ->
                    val selected = language == option
                    val interactionSource = remember { MutableInteractionSource() }
                    val isPressed by interactionSource.collectIsPressedAsState()
                    val pressAlpha by animateFloatAsState(
                        targetValue = if (isPressed && !selected) 0.65f else 1f,
                        animationSpec = tween(110),
                        label = "langPressAlpha"
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (selected) colors.onAccent else colors.textSecondary,
                        animationSpec = tween(180),
                        label = "langText"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = { onSelectLanguage(option) }
                            )
                            .graphicsLayer { alpha = pressAlpha },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = textColor,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BannerNotice(
    notice: EngineBannerNotice,
    isUpdating: Boolean,
    onDismiss: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val message = strings.formatBannerNotice(notice)
    val isFailure = !isUpdating && (notice is EngineBannerNotice.UpdateFailed || notice is EngineBannerNotice.StorageLow)
    val isSuccess = !isUpdating && !isFailure && (
        notice is EngineBannerNotice.ComponentsUpdated || notice is EngineBannerNotice.PackageUpToDate
        )

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 6.dp,
        border = BorderStroke(0.5.dp, colors.divider),
        modifier = Modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedContent(
                targetState = Triple(isUpdating, isSuccess, isFailure),
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.88f, animationSpec = tween(200)))
                        .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.88f, animationSpec = tween(150)))
                },
                label = "bannerStatusIcon"
            ) { (updating, success, failed) ->
                when {
                    updating -> CircularProgressIndicator(
                        color = colors.accentPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    success -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = colors.onSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    failed -> Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = colors.onError,
                        modifier = Modifier.size(20.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            AnimatedContent(
                targetState = message,
                transitionSpec = {
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) + slideInVertically(tween(220)) { it / 6 })
                        .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 6 })
                },
                modifier = Modifier.weight(1f),
                label = "bannerMessageText"
            ) { currentMsg ->
                Text(
                    text = currentMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.closeNotificationDesc,
                    tint = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun UrlInputCard(
    urlField: TextFieldValue,
    isFetching: Boolean,
    onUrlFieldChange: (TextFieldValue) -> Unit,
    onResetUrlCursorToStart: () -> Unit,
    onClearUrl: () -> Unit,
    onAnalyzeUrl: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboard.current
    val clipboardScope = rememberCoroutineScope()
    val urlContext = LocalContext.current
    val focusManager = LocalFocusManager.current
    val urlFocusRequester = remember { FocusRequester() }
    var isUrlExpanded by remember { mutableStateOf(true) }
    var previousFetching by remember { mutableStateOf(isFetching) }

    val submitAnalyze: () -> Unit = {
        isUrlExpanded = false
        focusManager.clearFocus()
        onResetUrlCursorToStart()
        onAnalyzeUrl()
    }

    LaunchedEffect(isFetching) {
        if (isFetching && !previousFetching && urlField.text.isNotBlank()) {
            isUrlExpanded = false
            focusManager.clearFocus()
            onResetUrlCursorToStart()
        }
        previousFetching = isFetching
    }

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
                text = strings.linkInputTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )

            Surface(
                color = colors.surfaceMuted,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val inputTextStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = colors.textPrimary
                    )
                    BasicTextField(
                        value = urlField,
                        onValueChange = { next ->
                            isUrlExpanded = true
                            onUrlFieldChange(next)
                        },
                        textStyle = inputTextStyle,
                        cursorBrush = SolidColor(colors.accentPrimary),
                        singleLine = false,
                        maxLines = if (isUrlExpanded) Int.MAX_VALUE else 2,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = { submitAnalyze() }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(urlFocusRequester)
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    isUrlExpanded = true
                                }
                            },
                        decorationBox = { innerTextField ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
                                contentAlignment = Alignment.TopStart
                            ) {
                                if (urlField.text.isEmpty()) {
                                    Text(
                                        text = strings.linkInputPlaceholder,
                                        style = inputTextStyle,
                                        color = colors.textSecondary,
                                        modifier = Modifier.padding(start = 2.dp)
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )

                    if (urlField.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                isUrlExpanded = true
                                onClearUrl()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.clearLinkDesc,
                                tint = colors.textSecondary
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(width = 10.dp, height = 48.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileTintedButton(
                    label = strings.pasteLabel,
                    iconRes = R.drawable.ic_paste,
                    onClick = {
                        clipboardScope.launch {
                            val text = runCatching {
                                val clip = clipboard.getClipEntry()?.clipData
                                if (clip != null && clip.itemCount > 0) {
                                    clip.getItemAt(0).coerceToText(urlContext)?.toString()?.trim().orEmpty()
                                } else {
                                    ""
                                }
                            }.getOrDefault("")
                            if (text.isNotEmpty()) {
                                isUrlExpanded = true
                                onUrlFieldChange(TextFieldValue(text, TextRange(text.length)))
                                focusManager.clearFocus()
                            }
                        }
                    },
                    modifier = Modifier.weight(0.42f)
                )

                TactilePrimaryButton(
                    label = if (isFetching) strings.inspectingLabel else strings.inspectLabel,
                    enabled = urlField.text.isNotBlank() && !isFetching,
                    onClick = submitAnalyze,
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
    onSelectPreviewTab: (PreviewSectionTab) -> Unit,
    onSelectEditTargetFormat: (OutputFormat) -> Unit,
    onDiscoveredPreviewDuration: (Long) -> Unit,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onUpdateFadeIn: (Int) -> Unit,
    onUpdateFadeOut: (Int) -> Unit,
    onUpdateVolumePercent: (Int) -> Unit,
    onResetEditConfig: () -> Unit,
    onCompleteEdit: () -> Unit,
    onRefreshPreviewStream: ((Boolean) -> Unit) -> Unit,
    onRequestScrollToPreviewPlayer: () -> Unit,
    onRequestScrollToReadyDownload: () -> Unit,
    onRequestScrollToPreviewSectionStay: () -> Unit,
    onRequestScrollToEditControls: () -> Unit,
    onEditControlsPositioned: (LayoutCoordinates) -> Unit,
    onSelectCustomThumbnail: (String?) -> Unit,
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
            (fadeIn(tween(220, easing = FastOutSlowInEasing)) togetherWith fadeOut(tween(170, easing = FastOutSlowInEasing)))
                .using(
                    SizeTransform(clip = false) { _, _ ->
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    }
                )
        },
        label = "previewStateTransition"
    ) { target ->
        when (target) {
            PreviewPanelState.Empty -> SupportedPlatformsStrip()
            is PreviewPanelState.Loading -> LoadingPreviewCard(
                canonicalUrl = target.canonicalUrl,
                platform = target.platform,
                startedAtMillis = target.startedAtMillis,
                onCancel = onCancelMetadata
            )
            is PreviewPanelState.Error -> ErrorPreviewCard(
                code = target.code,
                message = target.message,
                onRetry = onRetryMetadata,
                onClear = onClearUrl
            )
            is PreviewPanelState.Ready -> ReadyPreviewCard(
                state = target,
                customFileName = customFileName,
                customCreator = customCreator,
                onSelectPreviewTab = onSelectPreviewTab,
                onSelectEditTargetFormat = onSelectEditTargetFormat,
                onDiscoveredPreviewDuration = onDiscoveredPreviewDuration,
                onUpdateTrimRange = onUpdateTrimRange,
                onUpdateFadeIn = onUpdateFadeIn,
                onUpdateFadeOut = onUpdateFadeOut,
                onUpdateVolumePercent = onUpdateVolumePercent,
                onResetEditConfig = onResetEditConfig,
                onCompleteEdit = onCompleteEdit,
                onRefreshPreviewStream = onRefreshPreviewStream,
                onRequestScrollToPreviewPlayer = onRequestScrollToPreviewPlayer,
                onRequestScrollToReadyDownload = onRequestScrollToReadyDownload,
                onRequestScrollToPreviewSectionStay = onRequestScrollToPreviewSectionStay,
                onRequestScrollToEditControls = onRequestScrollToEditControls,
                onEditControlsPositioned = onEditControlsPositioned,
                onSelectCustomThumbnail = onSelectCustomThumbnail,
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
    val strings = LocalAppStrings.current
    Text(
        text = strings.supportedPlatformsLine,
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun LoadingPreviewCard(
    canonicalUrl: String,
    platform: PlatformSource?,
    startedAtMillis: Long,
    onCancel: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    var elapsedMillis by remember(canonicalUrl, startedAtMillis) {
        mutableIntStateOf(((System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)).toInt())
    }

    LaunchedEffect(canonicalUrl, startedAtMillis) {
        while (true) {
            elapsedMillis = ((System.currentTimeMillis() - startedAtMillis).coerceAtLeast(0L)).toInt()
            delay(250L)
        }
    }

    val elapsedSeconds = elapsedMillis / 1000
    val (minEstSec, maxEstSec) = when (platform) {
        PlatformSource.YOUTUBE,
        PlatformSource.TWITCH,
        PlatformSource.PINTEREST -> 3 to 7
        PlatformSource.DAILYMOTION -> 4 to 9
        PlatformSource.X,
        PlatformSource.INSTAGRAM,
        PlatformSource.TIKTOK,
        PlatformSource.FACEBOOK -> 4 to 10
        null -> 3 to 8
    }
    val remainingMax = (maxEstSec - elapsedSeconds).coerceAtLeast(1)
    val phaseStatus = when {
        elapsedSeconds == 0 -> strings.verifyingLink
        elapsedSeconds <= 2 -> "${strings.fetchingMetadataPrefix} ${platform?.displayName ?: strings.mediaGenericWord}..."
        elapsedSeconds <= maxEstSec -> strings.preparingAudioVideoOptions
        else -> strings.waitingSourceServer
    }
    val timingText = strings.formatLoadingEta(elapsedSeconds, remainingMax, elapsedSeconds <= maxEstSec)

    val expectedMidMs = ((minEstSec + maxEstSec) * 500f).coerceAtLeast(2500f)
    val rawProgress = (1.0 - exp(-elapsedMillis.toDouble() / expectedMidMs)).toFloat().coerceIn(0.08f, 0.92f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "periksaEtaProgress"
    )

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = phaseStatus,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(text = strings.cancelLabel, color = colors.accentPrimary)
                }
            }
            LinearProgressIndicator(
                progress = { animatedProgress },
                color = colors.accentPrimary,
                trackColor = colors.surfaceMuted,
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
            )
            Text(
                text = timingText,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = colors.accentPrimary,
                fontWeight = FontWeight.Medium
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
    code: GrabOxErrorCode,
    message: String,
    onRetry: () -> Unit,
    onClear: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val isUrlGuide = code == GrabOxErrorCode.ERR_URL_INVALID
    val isUnsupported = code == GrabOxErrorCode.ERR_TIKTOK_PHOTO_UNSUPPORTED ||
        code == GrabOxErrorCode.ERR_IG_STORIES_UNSUPPORTED
    val isInfoStyle = isUrlGuide || isUnsupported
    val badgeBg = if (isInfoStyle) colors.accentTint else colors.errorContainer
    val badgeTint = if (isInfoStyle) colors.onAccentTint else colors.onError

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isInfoStyle) Icons.Rounded.Info else Icons.Rounded.Warning,
                        contentDescription = if (isInfoStyle) strings.linkGuideIconDesc else strings.errorIconDesc,
                        tint = badgeTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = when {
                            isUrlGuide -> strings.unrecognizedLinkTitle
                            isUnsupported -> strings.unsupportedContentTitle
                            else -> strings.failedLoadMediaTitle
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isUrlGuide) {
                            strings.unrecognizedLinkDesc
                        } else {
                            message
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }

            if (isInfoStyle) {
                Button(
                    onClick = onClear,
                    shape = CircleShape,
                    elevation = null,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceMuted,
                        contentColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        text = strings.clearLinkButton,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onClear,
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceMuted,
                            contentColor = colors.textPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = strings.clearLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = strings.retryLabel,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadyPreviewCard(
    state: PreviewPanelState.Ready,
    customFileName: TextFieldValue,
    customCreator: TextFieldValue,
    onSelectPreviewTab: (PreviewSectionTab) -> Unit,
    onSelectEditTargetFormat: (OutputFormat) -> Unit,
    onDiscoveredPreviewDuration: (Long) -> Unit,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onUpdateFadeIn: (Int) -> Unit,
    onUpdateFadeOut: (Int) -> Unit,
    onUpdateVolumePercent: (Int) -> Unit,
    onResetEditConfig: () -> Unit,
    onCompleteEdit: () -> Unit,
    onRefreshPreviewStream: ((Boolean) -> Unit) -> Unit,
    onRequestScrollToPreviewPlayer: () -> Unit,
    onRequestScrollToReadyDownload: () -> Unit,
    onRequestScrollToPreviewSectionStay: () -> Unit,
    onRequestScrollToEditControls: () -> Unit,
    onEditControlsPositioned: (LayoutCoordinates) -> Unit,
    onSelectCustomThumbnail: (String?) -> Unit,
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
    val strings = LocalAppStrings.current
    val focusManager = LocalFocusManager.current
    val preview: MediaPreview = state.preview
    val activeClip = preview.carouselClips.getOrNull(preview.selectedClipIndex)
    val displayTitle = activeClip?.title ?: preview.title
    val displayThumb = activeClip?.thumbnailUrl ?: preview.thumbnailUrl
    val hasCustomThumbnail = !state.customThumbnailUriString.isNullOrBlank()
    val activeThumbnailModel: Any? = state.customThumbnailUriString ?: displayThumb
    val displayDuration = activeClip?.durationSeconds ?: preview.durationSeconds
    val availableQualities = remember(activeClip, preview.videoQualities) {
        (activeClip?.videoQualities ?: preview.videoQualities)
            .sortedByDescending { it.height }
    }

    val galleryCoverLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { pickedUri ->
        if (pickedUri != null) {
            onSelectCustomThumbnail(pickedUri.toString())
        }
    }
    val openGalleryCoverPicker = {
        runCatching {
            galleryCoverLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }
        Unit
    }

    val activeAudioStreamUrl = activeClip?.audioPreviewUrl ?: preview.audioPreviewUrl
    val activeVideoStreamUrl = activeClip?.videoPreviewUrl ?: preview.videoPreviewUrl
    val activeCompanionAudioUrl = activeClip?.companionAudioUrl ?: preview.companionAudioUrl
    val activeStreamHeaders = activeClip?.previewHeaders?.takeIf { it.isNotEmpty() } ?: preview.previewHeaders
    val activeEditTarget = state.editTargetSelection
    val isEditingMediaPreview = state.selectedTab == PreviewSectionTab.EDIT && activeEditTarget != null
    val activeAudioCandidates = remember(activeClip, preview) {
        val raw = activeClip?.audioPreviewCandidates?.takeIf { it.isNotEmpty() }
            ?: preview.audioPreviewCandidates.takeIf { it.isNotEmpty() }
        raw ?: listOfNotNull(activeAudioStreamUrl, activeVideoStreamUrl)
            .filter { it.isNotBlank() }
            .distinct()
            .map { u ->
                PreviewStreamCandidate(
                    url = u,
                    headers = activeStreamHeaders,
                    isHls = u.contains(".m3u8", ignoreCase = true) || u.contains("/hls_playlist/", ignoreCase = true)
                )
            }
    }
    val activeVideoCandidates = remember(activeClip, preview) {
        val raw = activeClip?.videoPreviewCandidates?.takeIf { it.isNotEmpty() }
            ?: preview.videoPreviewCandidates.takeIf { it.isNotEmpty() }
        raw ?: buildList {
            if (!activeVideoStreamUrl.isNullOrBlank()) {
                add(
                    PreviewStreamCandidate(
                        url = activeVideoStreamUrl,
                        companionAudioUrl = activeCompanionAudioUrl,
                        headers = activeStreamHeaders,
                        isHls = activeVideoStreamUrl.contains(".m3u8", ignoreCase = true) ||
                            activeVideoStreamUrl.contains("/hls_playlist/", ignoreCase = true)
                    )
                )
            }
            if (!activeAudioStreamUrl.isNullOrBlank() && activeAudioStreamUrl != activeVideoStreamUrl) {
                add(
                    PreviewStreamCandidate(
                        url = activeAudioStreamUrl,
                        headers = activeStreamHeaders,
                        isHls = activeAudioStreamUrl.contains(".m3u8", ignoreCase = true) ||
                            activeAudioStreamUrl.contains("/hls_playlist/", ignoreCase = true)
                    )
                )
            }
        }
    }
    val targetCandidates = when (activeEditTarget) {
        OutputFormat.MP3 -> activeAudioCandidates.ifEmpty { activeVideoCandidates }
        OutputFormat.MP4 -> activeVideoCandidates.ifEmpty { activeAudioCandidates }
        OutputFormat.JPG, null -> emptyList()
    }
    val previewSessionKey = "${preview.canonicalUrl}|${preview.selectedClipIndex}"
    val totalDurationMs = state.activeDurationMs()
    val controllerRef = remember { arrayOfNulls<GrabOxPreviewController>(1) }
    val triggerRefreshStream: () -> Unit = {
        onRefreshPreviewStream { refreshedOk ->
            val ctrl = controllerRef[0] ?: return@onRefreshPreviewStream
            if (!refreshedOk) {
                ctrl.markStreamUnavailableAfterRefresh()
            } else {
                ctrl.reloadIfStillWaitingAfterRefresh()
            }
        }
    }
    val previewController = rememberGrabOxPreviewController(
        sessionKey = previewSessionKey,
        mode = activeEditTarget,
        candidates = targetCandidates,
        editConfig = state.editConfig,
        totalDurationMs = totalDurationMs,
        isActive = isEditingMediaPreview,
        onDurationDiscovered = onDiscoveredPreviewDuration,
        onAutoRefreshStreams = triggerRefreshStream
    ).also { controllerRef[0] = it }
    val resolvedDurationMs = totalDurationMs.takeIf { it > 0L } ?: previewController.durationMs
    val appliedEditForFormat = state.editConfig.takeIf {
        it.isApplied && it.targetFormat == state.selectedFormat && it.hasAnyEdits(resolvedDurationMs)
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
            if (preview.isImageOnly) {
                val thumbContext = LocalContext.current
                val photoUrl = preview.imageDownloadUrl ?: displayThumb
                if (!photoUrl.isNullOrBlank()) {
                    var photoLoadFailed by remember(photoUrl) { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 320.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        if (photoLoadFailed) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_gallery),
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                                Text(
                                    text = strings.photoPreviewUnavailable,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            AsyncImage(
                                model = ImageRequest.Builder(thumbContext)
                                    .data(photoUrl)
                                    .crossfade(220)
                                    .build(),
                                contentDescription = "${strings.thumbnailDescPrefix} $displayTitle",
                                contentScale = ContentScale.Fit,
                                onError = { photoLoadFailed = true },
                                onSuccess = { photoLoadFailed = false },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "${preview.platform.displayName} · ${strings.photoBadgeLabel}",
                        style = MaterialTheme.typography.bodySmall,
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
                val defaultPhotoBase = remember(displayTitle) {
                    FilenameSanitizer.sanitizeBaseName(displayTitle)
                }
                val previewPhotoFile = FilenameSanitizer.buildTargetFileName(
                    customName = customFileName.text,
                    originalTitle = displayTitle,
                    qualityTag = "photo",
                    extension = OutputFormat.JPG.extension
                )
                MetadataInputField(
                    label = strings.fileNameLabel,
                    value = customFileName,
                    placeholder = strings.fileNamePlaceholder,
                    isModified = customFileName.text != defaultPhotoBase,
                    clearContentDescription = strings.clearFileNameDesc,
                    caption = "${strings.savedAsPrefix} $previewPhotoFile",
                    imeAction = ImeAction.Done,
                    onValueChange = onCustomFileNameChange,
                    onClear = onClearCustomFileName,
                    onReset = onResetCustomFileName,
                    onDone = { focusManager.clearFocus() }
                )
                TactilePrimaryButton(
                    label = strings.downloadPhotoLabel,
                    enabled = !photoUrl.isNullOrBlank(),
                    onClick = {
                        focusManager.clearFocus()
                        onStartDownload()
                    },
                    iconRes = R.drawable.ic_download,
                    modifier = Modifier.fillMaxWidth()
                )
                return@Column
            }

            if (activeThumbnailModel != null || isEditingMediaPreview) {
                val thumbContext = LocalContext.current
                AnimatedContent(
                    targetState = Triple(isEditingMediaPreview, activeEditTarget, activeThumbnailModel),
                    contentKey = { (isEdit, mode, _) -> if (isEdit && mode != null) "player_${mode.name}" else "thumb" },
                    transitionSpec = {
                        fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                    },
                    label = "previewMediaSlotTransition"
                ) { (showPlayer, editMode, thumbModel) ->
                    if (showPlayer && editMode != null) {
                        EditMediaPlayerSurface(
                            mode = editMode,
                            controller = previewController,
                            thumbnailUrl = thumbModel?.toString(),
                            title = displayTitle,
                            editConfig = state.editConfig,
                            totalDurationMs = resolvedDurationMs,
                            onRetryStream = {
                                previewController.beginManualRefresh()
                                onRefreshPreviewStream { refreshedOk ->
                                    if (!refreshedOk) {
                                        previewController.resetRetryAndReload(
                                            sessionKey = previewSessionKey,
                                            mode = editMode,
                                            candidates = targetCandidates,
                                            initialPositionMs = state.editConfig.trimStartMs,
                                            onDurationDiscovered = onDiscoveredPreviewDuration,
                                            onAutoRefreshStreams = triggerRefreshStream
                                        )
                                    } else {
                                        previewController.reloadIfStillWaitingAfterRefresh()
                                    }
                                }
                            }
                        )
                    } else if (thumbModel != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(142.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceMuted)
                        ) {
                            AnimatedContent(
                                targetState = preview.selectedClipIndex to thumbModel,
                                contentKey = { it },
                                transitionSpec = {
                                    val forward = targetState.first >= initialState.first
                                    val enterAnim = slideInHorizontally(
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) { width -> if (forward) width / 5 else -width / 5 } +
                                        fadeIn(tween(240)) +
                                        scaleIn(initialScale = 0.96f, animationSpec = tween(240))
                                    val exitAnim = slideOutHorizontally(
                                        animationSpec = tween(200)
                                    ) { width -> if (forward) -width / 5 else width / 5 } +
                                        fadeOut(tween(180))
                                    (enterAnim togetherWith exitAnim).using(
                                        SizeTransform(clip = true)
                                    )
                                },
                                modifier = Modifier.fillMaxSize(),
                                label = "clipThumbTransition"
                            ) { (_, activeThumb) ->
                                AsyncImage(
                                    model = ImageRequest.Builder(thumbContext)
                                        .data(activeThumb)
                                        .crossfade(220)
                                        .build(),
                                    contentDescription = "${strings.thumbnailDescPrefix} $displayTitle",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = colors.accentPrimary,
                                    shape = CircleShape,
                                    shadowElevation = 2.dp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(onClick = openGalleryCoverPicker)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_gallery),
                                            contentDescription = null,
                                            tint = colors.onAccent,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (hasCustomThumbnail) strings.galleryCoverActiveBadge else strings.changeCoverLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.onAccent
                                        )
                                    }
                                }
                                if (hasCustomThumbnail) {
                                    Surface(
                                        color = colors.surface.copy(alpha = 0.94f),
                                        shape = CircleShape,
                                        border = BorderStroke(0.8.dp, colors.divider),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { onSelectCustomThumbnail(null) }
                                    ) {
                                        Text(
                                            text = strings.originalLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
                        text = "${strings.chooseClipPrefix} (${preview.carouselClips.size} ${strings.videosWord})",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    val clipIndices = remember(preview.carouselClips.size) {
                        preview.carouselClips.indices.toList()
                    }
                    SlidingGridSelector(
                        items = clipIndices,
                        selectedIndex = preview.selectedClipIndex,
                        rowHeight = 48.dp,
                        columns = minOf(3, preview.carouselClips.size),
                        onSelect = onSelectCarouselClip
                    ) { clipIdx, isSelected ->
                        val clipColor by animateColorAsState(
                            targetValue = if (isSelected) colors.onAccent else colors.textPrimary,
                            animationSpec = spring(
                                dampingRatio = 0.85f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "clipFg"
                        )
                        Text(
                            text = "${strings.clipWord} ${clipIdx + 1}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = clipColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // 3-section sliding control filled with Cobalt Blue theme accent
            SlidingSectionToggle(
                selectedTab = state.selectedTab,
                onSelect = { tab ->
                    if (tab != PreviewSectionTab.EDIT) {
                        previewController.pause()
                    }
                    onSelectPreviewTab(tab)
                    onRequestScrollToPreviewSectionStay()
                }
            )

            AnimatedContent(
                targetState = state.selectedTab,
                contentKey = { it },
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enterAnim = slideInHorizontally(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) { fullWidth ->
                        if (forward) fullWidth / 3 else -fullWidth / 3
                    } + fadeIn(tween(220))
                    val exitAnim = slideOutHorizontally(
                        animationSpec = tween(180)
                    ) { fullWidth ->
                        if (forward) -fullWidth / 3 else fullWidth / 3
                    } + fadeOut(tween(150))
                    (enterAnim togetherWith exitAnim).using(
                        SizeTransform(clip = false)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds(),
                label = "sectionOptionSwitcher"
            ) { tab ->
                when (tab) {
                    PreviewSectionTab.MP3 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (appliedEditForFormat != null) {
                                ActiveEditAppliedChip(
                                    summary = appliedEditForFormat.buildSummaryLabel(resolvedDurationMs, strings),
                                    onEditAgain = {
                                        onSelectPreviewTab(PreviewSectionTab.EDIT)
                                        onRequestScrollToPreviewSectionStay()
                                    }
                                )
                            }
                            val selectedBitrateIdx = AudioBitrate.entries.indexOf(state.selectedAudioBitrate)
                            SlidingGridSelector(
                                items = AudioBitrate.entries,
                                selectedIndex = selectedBitrateIdx,
                                rowHeight = 48.dp,
                                onSelect = onSelectBitrate
                            ) { bitrate, isSelected ->
                                val textColor by animateColorAsState(
                                    targetValue = if (isSelected) colors.onAccent else colors.textPrimary,
                                    animationSpec = spring(
                                        dampingRatio = 0.85f,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "bitrateFg"
                                )
                                Text(
                                    text = bitrate.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = textColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val audioContext = LocalContext.current
                            val effectiveAudioSecs = appliedEditForFormat
                                ?.effectiveClipDurationMs(resolvedDurationMs)
                                ?.div(1000L)
                                ?.toInt()
                                ?.takeIf { it > 0 }
                                ?: displayDuration
                            AnimatedContent(
                                targetState = Triple(state.selectedAudioBitrate, effectiveAudioSecs, strings.language),
                                transitionSpec = {
                                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                                },
                                label = "usageNoteAnim"
                            ) { (bitrate, durSeconds, _) ->
                                val usageText = if (durSeconds > 0) {
                                    val estimatedAudioBytes = durSeconds.toLong() * bitrate.kbps.toLong() * 125L
                                    val formattedEstimate = Formatter.formatShortFileSize(audioContext, estimatedAudioBytes)
                                    strings.formatEstimateNote(formattedEstimate, bitrate)
                                } else {
                                    strings.usageNote(bitrate)
                                }
                                Text(
                                    text = usageText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    PreviewSectionTab.MP4 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (appliedEditForFormat != null) {
                                ActiveEditAppliedChip(
                                    summary = appliedEditForFormat.buildSummaryLabel(resolvedDurationMs, strings),
                                    onEditAgain = {
                                        onSelectPreviewTab(PreviewSectionTab.EDIT)
                                        onRequestScrollToPreviewSectionStay()
                                    }
                                )
                            }
                            if (availableQualities.isEmpty()) {
                                Text(
                                    text = strings.noMp4Resolution,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onError
                                )
                            } else {
                                val context = LocalContext.current
                                val selectedQualityIdx = availableQualities.indexOfFirst {
                                    it.height == state.selectedVideoQuality?.height
                                }.coerceAtLeast(0)
                                SlidingGridSelector(
                                    items = availableQualities,
                                    selectedIndex = selectedQualityIdx,
                                    rowHeight = 58.dp,
                                    onSelect = onSelectVideoQuality
                                ) { option, isSelected ->
                                    val resTitle = if ((option.fps ?: 0) >= 50) {
                                        "${option.height}p${option.fps}"
                                    } else {
                                        "${option.height}p"
                                    }
                                    val codecTag = if (option.hasNativeH264) "H.264" else "VP9/HEVC"
                                    val scaledBytes = if (option.estimatedBytes != null &&
                                        appliedEditForFormat != null &&
                                        resolvedDurationMs > 0L
                                    ) {
                                        ((option.estimatedBytes * appliedEditForFormat.effectiveClipDurationMs(resolvedDurationMs)) / resolvedDurationMs)
                                            .coerceAtLeast(100_000L)
                                    } else {
                                        option.estimatedBytes
                                    }
                                    val sizePart = scaledBytes?.let {
                                        " · ~${Formatter.formatShortFileSize(context, it)}"
                                    }.orEmpty()
                                    val titleColor by animateColorAsState(
                                        targetValue = if (isSelected) colors.onAccent else colors.textPrimary,
                                        animationSpec = spring(
                                            dampingRatio = 0.85f,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        label = "resTitleFg"
                                    )
                                    val subColor by animateColorAsState(
                                        targetValue = if (isSelected) colors.onAccent else colors.textSecondary,
                                        animationSpec = spring(
                                            dampingRatio = 0.85f,
                                            stiffness = Spring.StiffnessMediumLow
                                        ),
                                        label = "resSubFg"
                                    )
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = resTitle,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                            color = titleColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$codecTag$sizePart",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = subColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PreviewSectionTab.EDIT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords -> onEditControlsPositioned(coords) }
                        ) {
                            EditSectionPanel(
                                selectedTarget = activeEditTarget,
                                editConfig = state.editConfig,
                                totalDurationMs = resolvedDurationMs,
                                currentPositionProvider = { previewController.currentPositionMs },
                                isPlaying = previewController.isPlaying,
                                waveformState = state.waveformState,
                                activeThumbnailModel = activeThumbnailModel,
                                hasCustomThumbnail = hasCustomThumbnail,
                                onSelectTargetFormat = { format ->
                                    if (format != activeEditTarget) {
                                        previewController.pause()
                                    }
                                    onSelectEditTargetFormat(format)
                                    onRequestScrollToEditControls()
                                },
                                onTogglePlayPause = {
                                    val willStartPlaying = !previewController.isPlaying
                                    val norm = state.editConfig.normalized(resolvedDurationMs)
                                    previewController.togglePlayPause(norm.trimStartMs, norm.trimEndMs)
                                    if (willStartPlaying) {
                                        onRequestScrollToPreviewPlayer()
                                    }
                                },
                                onSeekTo = { targetMs -> previewController.seekTo(targetMs) },
                                onUpdateTrimRange = onUpdateTrimRange,
                                onUpdateFadeIn = onUpdateFadeIn,
                                onUpdateFadeOut = onUpdateFadeOut,
                                onUpdateVolumePercent = onUpdateVolumePercent,
                                onPickCustomThumbnail = openGalleryCoverPicker,
                                onResetCustomThumbnail = { onSelectCustomThumbnail(null) },
                                onResetEdit = {
                                    previewController.seekTo(0L)
                                    onResetEditConfig()
                                },
                                onCompleteEdit = {
                                    previewController.pause()
                                    onCompleteEdit()
                                    onRequestScrollToReadyDownload()
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = state.selectedTab != PreviewSectionTab.EDIT,
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val defaultBaseName = remember(displayTitle) {
                        FilenameSanitizer.sanitizeBaseName(displayTitle)
                    }
                    val originalCreator = remember(preview.creator) {
                        preview.creator.trim()
                    }
                    val baseQualityTag = when (state.selectedFormat) {
                        OutputFormat.MP3 -> "${state.selectedAudioBitrate.kbps}kbps"
                        OutputFormat.MP4 -> state.selectedVideoQuality?.label?.replace(" ", "_") ?: "video"
                        OutputFormat.JPG -> "photo"
                    }
                    val selectedQualityTag = if (appliedEditForFormat != null) {
                        "${baseQualityTag}_edit"
                    } else {
                        baseQualityTag
                    }
                    val previewTargetFile = FilenameSanitizer.buildTargetFileName(
                        customName = customFileName.text,
                        originalTitle = displayTitle,
                        qualityTag = selectedQualityTag,
                        extension = state.selectedFormat.extension
                    )

                    MetadataInputField(
                        label = strings.fileNameLabel,
                        value = customFileName,
                        placeholder = strings.fileNamePlaceholder,
                        isModified = customFileName.text != defaultBaseName,
                        clearContentDescription = strings.clearFileNameDesc,
                        caption = "${strings.savedAsPrefix} $previewTargetFile",
                        imeAction = ImeAction.Next,
                        onValueChange = onCustomFileNameChange,
                        onClear = onClearCustomFileName,
                        onReset = onResetCustomFileName,
                        onDone = { focusManager.clearFocus() }
                    )

                    MetadataInputField(
                        label = strings.artistCreatorLabel,
                        value = customCreator,
                        placeholder = strings.artistCreatorPlaceholder,
                        isModified = originalCreator.isNotBlank() && customCreator.text != originalCreator,
                        clearContentDescription = strings.clearArtistDesc,
                        imeAction = ImeAction.Done,
                        onValueChange = onCustomCreatorChange,
                        onClear = onClearCustomCreator,
                        onReset = onResetCustomCreator,
                        onDone = { focusManager.clearFocus() }
                    )

                    val ctaText = when (state.selectedFormat) {
                        OutputFormat.MP3 -> {
                            val suffix = if (appliedEditForFormat != null) " ${strings.editSuffix}" else ""
                            "${strings.downloadMp3Prefix} · ${state.selectedAudioBitrate.label}$suffix"
                        }
                        OutputFormat.MP4 -> {
                            val resText = state.selectedVideoQuality?.let {
                                if ((it.fps ?: 0) >= 50) "${it.height}p${it.fps}" else "${it.height}p"
                            } ?: strings.videoFallbackWord
                            val suffix = if (appliedEditForFormat != null) " ${strings.editSuffix}" else ""
                            "${strings.downloadMp4Prefix} · $resText$suffix"
                        }
                        OutputFormat.JPG -> strings.downloadPhotoLabel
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
    }
}

@Composable
private fun ActiveEditAppliedChip(
    summary: String,
    onEditAgain: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    Surface(
        color = colors.accentTint,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = strings.editActiveChipTitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.onAccentTint
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = colors.accentPrimary,
                shape = CircleShape,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onEditAgain)
            ) {
                Text(
                    text = strings.changeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onAccent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    val density = LocalDensity.current
    val localFocusManager = LocalFocusManager.current
    val localView = LocalView.current
    val imeBottomPx = LocalImeBottomPx.current
    val viewportHeightPx = LocalViewportHeightPx.current
    val focusRequester = remember { FocusRequester() }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var fieldSizePx by remember { mutableStateOf(IntSize.Zero) }
    var fieldTopWindowPx by remember { mutableFloatStateOf(0f) }
    var fieldBottomWindowPx by remember { mutableFloatStateOf(0f) }
    var isFieldFocused by remember { mutableStateOf(false) }
    var focusBringToken by remember { mutableIntStateOf(0) }
    val isImeVisible = imeBottomPx > 0
    val latestImeBottomPx by rememberUpdatedState(imeBottomPx)
    val latestViewportHeightPx by rememberUpdatedState(viewportHeightPx)

    // Scroll reliably into view when focus begins, IME opens, or field sits near/under IME without disrupting pin drags
    LaunchedEffect(isFieldFocused, isImeVisible, focusBringToken) {
        if (!isFieldFocused) return@LaunchedEffect
        val topPadCapPx = with(density) { 24.dp.toPx() }
        val bottomPadCapPx = with(density) { 112.dp.toPx() }
        var lastIme = latestImeBottomPx
        if (lastIme == 0) {
            delay(160L)
            lastIme = latestImeBottomPx
        }
        var stableFrames = 0
        var ticks = 0
        while (ticks < 14) {
            ticks++
            delay(36L)
            val currentIme = latestImeBottomPx
            if (currentIme == lastIme && currentIme > 0) {
                stableFrames++
                if (stableFrames >= 2) break
            } else {
                stableFrames = 0
                lastIme = currentIme
            }
        }
        // Let expanded IME spacer & imePadding finish laying out before computing target rect
        withFrameNanos { }
        val targetW = fieldSizePx.width.toFloat().coerceAtLeast(1f)
        val targetH = fieldSizePx.height.toFloat().coerceAtLeast(1f)
        val availableMargin = (latestViewportHeightPx - targetH).coerceAtLeast(0f)
        val topPad = minOf(topPadCapPx, availableMargin * 0.2f)
        val bottomPad = minOf(bottomPadCapPx, (availableMargin - topPad).coerceAtLeast(0f))
        bringIntoViewRequester.bringIntoView(
            Rect(
                left = 0f,
                top = -topPad,
                right = targetW,
                bottom = targetH + bottomPad
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester)
            .onSizeChanged { fieldSizePx = it }
            .onGloballyPositioned { coords ->
                val win = coords.boundsInWindow()
                fieldTopWindowPx = win.top
                fieldBottomWindowPx = win.bottom
            },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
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
                        text = LocalAppStrings.current.useOriginalLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.accentPrimary
                    )
                }
            }
        }

        Surface(
            color = colors.surfaceMuted,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val metaTextStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                    color = colors.textPrimary
                )
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = metaTextStyle,
                    cursorBrush = SolidColor(colors.accentPrimary),
                    singleLine = false,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = imeAction),
                    keyboardActions = KeyboardActions(
                        onNext = { localFocusManager.moveFocus(FocusDirection.Next) },
                        onDone = { onDone() }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 10.dp)
                        .focusRequester(focusRequester)
                        .pointerInput(Unit) {
                            val clearMarginPx = with(density) { 24.dp.toPx() }
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                val visibleRect = android.graphics.Rect()
                                localView.getWindowVisibleDisplayFrame(visibleRect)
                                val obscuredByViewport = fieldBottomWindowPx > (visibleRect.bottom - clearMarginPx) ||
                                    fieldTopWindowPx < visibleRect.top
                                if (!isFieldFocused || !isImeVisible || obscuredByViewport) {
                                    focusBringToken++
                                }
                            }
                        }
                        .onFocusChanged { focusState ->
                            val wasFocused = isFieldFocused
                            isFieldFocused = focusState.isFocused
                            if (focusState.isFocused && !wasFocused) {
                                focusBringToken++
                            }
                        },
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (value.text.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = metaTextStyle,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 3.dp)
                                )
                            }
                            innerTextField()
                        }
                    }
                )

                if (value.text.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            onClear()
                            focusRequester.requestFocus()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = clearContentDescription,
                            tint = colors.textSecondary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(width = 10.dp, height = 48.dp))
                }
            }
        }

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
private fun <T> SlidingGridSelector(
    items: List<T>,
    selectedIndex: Int,
    rowHeight: Dp,
    columns: Int = 2,
    onSelect: (T) -> Unit,
    cellContent: @Composable (item: T, selected: Boolean) -> Unit
) {
    if (items.isEmpty()) return
    val colors = LocalGrabOxColors.current
    val colCount = columns.coerceAtLeast(1)
    val hGap = 8.dp
    val vGap = 8.dp
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val selectedRow = safeIndex / colCount
    val selectedCol = safeIndex % colCount
    val rows = items.chunked(colCount)

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val colWidth = (maxWidth - hGap * (colCount - 1)) / colCount
        val thumbX by animateDpAsState(
            targetValue = (colWidth + hGap) * selectedCol,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "gridThumbX"
        )
        val thumbY by animateDpAsState(
            targetValue = (rowHeight + vGap) * selectedRow,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "gridThumbY"
        )

        // Base neutral pill slots
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(vGap)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    rowItems.forEach { _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(rowHeight)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceMuted)
                        )
                    }
                    repeat(colCount - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Gliding accent pill indicator behind labels
        Box(
            modifier = Modifier
                .offset(x = thumbX, y = thumbY)
                .width(colWidth)
                .height(rowHeight)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.accentPrimary)
        )

        // Interactive foreground labels without harsh Material click shadow
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(vGap)
        ) {
            rows.forEachIndexed { rowIdx, rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(hGap)
                ) {
                    rowItems.forEachIndexed { colIdx, item ->
                        val itemIndex = rowIdx * colCount + colIdx
                        val isSelected = itemIndex == safeIndex
                        val interactionSource = remember(itemIndex) { MutableInteractionSource() }
                        val isPressed by interactionSource.collectIsPressedAsState()
                        val pressAlpha by animateFloatAsState(
                            targetValue = if (isPressed && !isSelected) 0.65f else 1f,
                            animationSpec = tween(110),
                            label = "gridPressAlpha"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(rowHeight)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(item) }
                                )
                                .graphicsLayer { alpha = pressAlpha }
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            cellContent(item, isSelected)
                        }
                    }
                    repeat(colCount - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SlidingSectionToggle(
    selectedTab: PreviewSectionTab,
    onSelect: (PreviewSectionTab) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted)
            .border(
                width = 1.dp,
                color = colors.accentPrimary.copy(alpha = 0.75f),
                shape = CircleShape
            )
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / 3
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedTab.ordinal,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "segmentSlide"
        )

        // Solid Cobalt Blue theme fill for active section pill
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(colors.accentPrimary)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            SegmentTabItem(
                label = strings.tabAudioMp3,
                iconRes = R.drawable.ic_audio,
                selected = selectedTab == PreviewSectionTab.MP3,
                onClick = { onSelect(PreviewSectionTab.MP3) },
                modifier = Modifier.weight(1f)
            )
            SegmentTabItem(
                label = strings.tabVideoMp4,
                iconRes = R.drawable.ic_video,
                selected = selectedTab == PreviewSectionTab.MP4,
                onClick = { onSelect(PreviewSectionTab.MP4) },
                modifier = Modifier.weight(1f)
            )
            SegmentTabItem(
                label = strings.tabEdit,
                iconRes = R.drawable.ic_edit,
                selected = selectedTab == PreviewSectionTab.EDIT,
                onClick = { onSelect(PreviewSectionTab.EDIT) },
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
        targetValue = if (selected) colors.onAccent else colors.textSecondary,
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
            .graphicsLayer { alpha = pressAlpha }
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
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
    iconRes: Int? = null,
    showBadgeDot: Boolean = false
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
        if (showBadgeDot) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .background(colors.errorPrimary, CircleShape)
            )
        }
    }
}

@Composable
private fun SimplifiedQueueHistoryCard(
    jobs: List<DownloadJob>,
    onCancelJob: (String) -> Unit,
    onRetryJob: (String) -> Unit,
    onRemoveJob: (String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenMedia: (DownloadJob) -> Unit,
    onInspectJob: (DownloadJob) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    var removingJobIds by remember { mutableStateOf(setOf<String>()) }
    var isClearingAll by remember { mutableStateOf(false) }

    val hasClearableHistory = jobs.any { it.status.isTerminal && it.id !in removingJobIds }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.downloadsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() }
                )

                AnimatedVisibility(
                    visible = hasClearableHistory && !isClearingAll,
                    enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.9f, animationSpec = tween(180)),
                    exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.9f, animationSpec = tween(150))
                ) {
                    Text(
                        text = strings.clearAllLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.onError,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                if (isClearingAll) return@clickable
                                isClearingAll = true
                                val targetIds = jobs.filter { it.status.isTerminal }.map { it.id }
                                scope.launch {
                                    // Smooth cascading collapse across visible history rows before bulk state purge
                                    for (id in targetIds.take(8)) {
                                        removingJobIds = removingJobIds + id
                                        delay(32L)
                                    }
                                    removingJobIds = removingJobIds + targetIds
                                    delay(250L)
                                    onClearHistory()
                                    removingJobIds = emptySet()
                                    isClearingAll = false
                                }
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            }

            if (jobs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceMuted),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_download),
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = strings.emptyHistoryTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = strings.emptyHistorySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                jobs.forEachIndexed { index, job ->
                    key(job.id) {
                        val isRemoving = job.id in removingJobIds
                        AnimatedVisibility(
                            visible = !isRemoving,
                            enter = fadeIn(tween(220)) + expandVertically(
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ),
                            exit = fadeOut(tween(190, easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 4 } +
                                shrinkVertically(tween(230, easing = FastOutSlowInEasing))
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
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
                                    onRemove = {
                                        if (job.id !in removingJobIds) {
                                            removingJobIds = removingJobIds + job.id
                                            scope.launch {
                                                delay(240L)
                                                onRemoveJob(job.id)
                                                removingJobIds = removingJobIds - job.id
                                            }
                                        }
                                    },
                                    onOpen = { onOpenMedia(job) },
                                    onInspect = { onInspectJob(job) }
                                )
                            }
                        }
                    }
                }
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
    onOpen: () -> Unit,
    onInspect: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onInspect)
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
                    contentDescription = strings.completedLabel,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
                JobStatus.FAILED -> Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = strings.failedLabel,
                    tint = badgeTint,
                    modifier = Modifier.size(20.dp)
                )
                else -> Icon(
                    painter = painterResource(
                        id = when (job.outputFormat) {
                            OutputFormat.MP3 -> R.drawable.ic_audio
                            OutputFormat.MP4 -> R.drawable.ic_video
                            OutputFormat.JPG -> R.drawable.ic_gallery
                        }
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
                    val isIndeterminate = (job.status == JobStatus.QUEUED && job.progressPercent < 0.5f) ||
                        (job.status == JobStatus.FETCHING_STREAM && job.progressPercent < 0.5f) ||
                        (job.status == JobStatus.DOWNLOADING && job.progressPercent < 0.5f) ||
                        (job.status == JobStatus.PROCESSING_FFMPEG && job.progressPercent < 0.5f)
                    val targetFraction = (job.progressPercent / 100f).coerceIn(0f, 1f)
                    val animatedProgress by animateFloatAsState(
                        targetValue = if (isIndeterminate) 0f else targetFraction.coerceAtLeast(0.02f),
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        label = "jobDownloadProgress"
                    )
                    val formattedStatus = strings.formatJobStatusDetail(job)
                    val (statusAction, statusMetric) = remember(formattedStatus) {
                        splitStatusActionAndMetric(formattedStatus)
                    }
                    val statusColor = if (job.status == JobStatus.DOWNLOADING || job.status == JobStatus.PROCESSING_FFMPEG) {
                        colors.accentPrimary
                    } else {
                        colors.textSecondary
                    }
                    Text(
                        text = "${job.outputFormat.extension.uppercase()} ${strings.formatQualityLabel(job.qualityLabel)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusAction,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = statusColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (statusMetric != null) {
                            Text(
                                text = statusMetric,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = statusColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    if (isIndeterminate) {
                        LinearProgressIndicator(
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceMuted,
                            gapSize = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            color = colors.accentPrimary,
                            trackColor = colors.surfaceMuted,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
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
                        text = "$creatorPrefix${job.outputFormat.extension.uppercase()} ${strings.formatQualityLabel(job.qualityLabel)}$sizeText",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                job.status == JobStatus.FAILED -> {
                    Text(
                        text = job.errorMessage ?: strings.downloadFailedDefault,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onError,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    Text(
                        text = "${job.outputFormat.extension.uppercase()} · ${strings.cancelledLabel}",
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
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "${strings.cancelJobDescPrefix} ${job.title}",
                            tint = colors.onError
                        )
                    }
                }
                job.status == JobStatus.COMPLETED -> {
                    IconButton(
                        onClick = onOpen,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_open_external),
                            contentDescription = "${strings.openJobDescPrefix} ${job.title}",
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "${strings.removeJobDescPrefix} ${job.title}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                else -> {
                    IconButton(
                        onClick = onRetry,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "${strings.retryJobDescPrefix} ${job.title}",
                            tint = colors.accentPrimary
                        )
                    }
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "${strings.removeJobDescPrefix} ${job.title}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ReleaseNotesOverlay(
    visible: Boolean,
    latestRelease: com.grabox.downloader.domain.LatestReleaseInfo?,
    updateInfo: com.grabox.downloader.domain.AppUpdateInfo?,
    isLoading: Boolean,
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val uriHandler = LocalUriHandler.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(170, easing = FastOutSlowInEasing))
    ) {
        val displayTag = latestRelease?.tagName ?: updateInfo?.tagName
        val isNewer = updateInfo != null || (latestRelease?.isNewerThanCurrent == true && latestRelease.hasApkAsset)
        val targetGitHubUrl = AppReleaseChecker.sanitizeReleasePageUrl(
            latestRelease?.releaseUrl ?: updateInfo?.releaseUrl
        )
        val formattedDate = remember(latestRelease?.publishedAt, language) {
            AppReleaseChecker.formatReleaseDate(latestRelease?.publishedAt, language)
        }
        val parsedBlocks = remember(latestRelease?.releaseNotes, updateInfo?.releaseNotes) {
            val raw = latestRelease?.releaseNotes?.takeIf { it.isNotBlank() }
                ?: updateInfo?.releaseNotes.orEmpty()
            AppReleaseChecker.parseReleaseNotes(raw)
        }

        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val cardInteraction = remember { MutableInteractionSource() }
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 12.dp,
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .animateEnterExit(
                        enter = scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(
                                dampingRatio = 0.84f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(190)),
                        exit = scaleOut(
                            targetScale = 0.94f,
                            animationSpec = tween(160)
                        ) + fadeOut(tween(140))
                    )
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.releaseNotesTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                if (!displayTag.isNullOrBlank()) {
                                    Surface(
                                        color = if (isNewer) colors.errorPrimary else colors.accentTint,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = displayTag,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            ),
                                            color = if (isNewer) Color.White else colors.onAccentTint,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (!formattedDate.isNullOrBlank()) {
                                Text(
                                    text = formattedDate,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.textSecondary
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .offset(x = 6.dp, y = (-6).dp)
                                .clip(CircleShape)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.closeButton,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        color = colors.surfaceMuted,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp, max = 320.dp)
                    ) {
                        when {
                            isLoading && parsedBlocks.isEmpty() -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.accentPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = strings.releaseNotesLoading,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                            parsedBlocks.isNotEmpty() -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    parsedBlocks.forEach { block ->
                                        when (block) {
                                            is ReleaseNoteBlock.Heading -> {
                                                Text(
                                                    text = block.text,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.padding(top = 2.dp)
                                                )
                                            }
                                            is ReleaseNoteBlock.Bullet -> {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.Top
                                                ) {
                                                    Text(
                                                        text = "•",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.accentPrimary
                                                    )
                                                    Text(
                                                        text = block.text,
                                                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            is ReleaseNoteBlock.Paragraph -> {
                                                Text(
                                                    text = block.text,
                                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 19.sp),
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            latestRelease != null -> {
                                Text(
                                    text = strings.releaseNotesEmpty,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                            else -> {
                                Text(
                                    text = strings.releaseNotesError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(14.dp),
                            elevation = null,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.surfaceMuted,
                                contentColor = colors.textPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 46.dp)
                        ) {
                            Text(
                                text = strings.closeButton,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = {
                                onDismiss()
                                runCatching { uriHandler.openUri(targetGitHubUrl) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            elevation = null,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentPrimary,
                                contentColor = colors.onAccent
                            ),
                            modifier = Modifier
                                .weight(1.25f)
                                .heightIn(min = 46.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_open_external),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isNewer) strings.downloadOnGitHubButton else strings.openOnGitHubButton,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadJobDetailOverlay(
    job: DownloadJob?,
    onDismiss: () -> Unit,
    onOpenMedia: (DownloadJob) -> Unit,
    onRetryJob: (DownloadJob) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var latestJob by remember { mutableStateOf(job) }
    if (job != null) {
        latestJob = job
    }
    val visible = job != null

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
        exit = fadeOut(tween(180, easing = FastOutSlowInEasing))
    ) {
        val current = latestJob ?: return@AnimatedVisibility
        val scrimInteraction = remember { MutableInteractionSource() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(
                    interactionSource = scrimInteraction,
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val cardInteraction = remember { MutableInteractionSource() }
            Surface(
                color = colors.surface,
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 12.dp,
                border = BorderStroke(0.5.dp, colors.divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateEnterExit(
                        enter = scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(
                                dampingRatio = 0.84f,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = scaleOut(
                            targetScale = 0.94f,
                            animationSpec = tween(170)
                        ) + fadeOut(tween(150))
                    )
                    .clickable(
                        interactionSource = cardInteraction,
                        indication = null,
                        onClick = {}
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val (statusBg, statusFg) = when (current.status) {
                        JobStatus.COMPLETED -> colors.successContainer to colors.onSuccess
                        JobStatus.FAILED -> colors.errorContainer to colors.onError
                        else -> colors.accentTint to colors.onAccentTint
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = statusBg,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${current.platform.displayName} · ${strings.statusLabel(current.status)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = statusFg,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = strings.closeDetailDesc,
                                tint = colors.textSecondary
                            )
                        }
                    }

                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    val defaultFile = current.targetFileName?.takeIf { it.isNotBlank() } ?: run {
                        val tag = when (current.outputFormat) {
                            OutputFormat.MP3 -> "${current.audioBitrate?.kbps ?: 320}kbps"
                            OutputFormat.MP4 -> current.videoQuality?.label?.replace(" ", "_") ?: "video"
                            OutputFormat.JPG -> "photo"
                        }
                        FilenameSanitizer.buildDownloadFileName(
                            title = current.title,
                            qualityTag = tag,
                            extension = current.outputFormat.extension
                        )
                    }
                    val timeText = strings.formatTimestamp(current.completedAtMillis ?: current.createdAtMillis)
                    val sizeText = current.fileSizeBytes?.let { Formatter.formatShortFileSize(context, it) } ?: "-"
                    val locationText = current.outputDisplayLocation ?: when (current.outputFormat) {
                        OutputFormat.MP3 -> "Music/GrabOx/$defaultFile"
                        OutputFormat.MP4 -> "Movies/GrabOx/$defaultFile"
                        OutputFormat.JPG -> "Pictures/GrabOx/$defaultFile"
                    }

                    Surface(
                        color = colors.surfaceMuted,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailInfoRow(label = strings.creatorDetailLabel, value = current.creator.ifBlank { "-" })
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            DetailInfoRow(
                                label = strings.formatQualityDetailLabel,
                                value = "${current.outputFormat.extension.uppercase()} · ${strings.formatQualityLabel(current.qualityLabel)}"
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            DetailInfoRow(label = strings.fileNameDetailLabel, value = defaultFile)
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            DetailInfoRow(label = strings.sizeDetailLabel, value = sizeText)
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            DetailInfoRow(label = strings.locationDetailLabel, value = locationText)
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            DetailInfoRow(label = strings.timeDetailLabel, value = timeText)
                        }
                    }

                    Text(
                        text = current.canonicalUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (current.status == JobStatus.FAILED && !current.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = colors.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = current.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onError,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TactileTintedButton(
                            label = strings.closeButton,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        )
                        when {
                            current.status == JobStatus.COMPLETED && !current.outputUriString.isNullOrBlank() -> {
                                TactilePrimaryButton(
                                    label = strings.openFileButton,
                                    enabled = true,
                                    onClick = { onOpenMedia(current) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            current.status == JobStatus.FAILED || current.status == JobStatus.CANCELLED -> {
                                TactilePrimaryButton(
                                    label = strings.retryLabel,
                                    enabled = true,
                                    onClick = { onRetryJob(current) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    val colors = LocalGrabOxColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(0.36f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFeatureSettings = "tnum",
                lineHeight = 18.sp
            ),
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.64f)
        )
    }
}

private enum class PreviewScrollTarget {
    CARD_TOP,
    EDIT_CONTROLS
}

private fun computeScrollTargetY(
    root: LayoutCoordinates?,
    target: LayoutCoordinates?,
    topMarginPx: Int
): Int? {
    if (root == null || !root.isAttached || target == null || !target.isAttached) {
        return null
    }
    val relativeTop = root.localPositionOf(target, Offset.Zero).y.roundToInt()
    return (relativeTop - topMarginPx).coerceAtLeast(0)
}

private suspend fun ScrollState.animateScrollToLiveTarget(
    durationMillis: Int,
    easing: Easing = FastOutSlowInEasing,
    targetProvider: () -> Int?
) {
    withFrameNanos { }
    withFrameNanos { }
    if (maxValue == 0) {
        withTimeoutOrNull(180L) {
            while (maxValue == 0) {
                withFrameNanos { }
            }
        }
    }

    val startY = value.toFloat()
    val startNanos = withFrameNanos { it }
    val durationNanos = durationMillis.coerceAtLeast(1).toLong() * 1_000_000L

    scroll {
        while (true) {
            val nowNanos = withFrameNanos { it }
            val fraction = ((nowNanos - startNanos).toFloat() / durationNanos.toFloat()).coerceIn(0f, 1f)
            val eased = easing.transform(fraction)
            val liveTarget = targetProvider()?.coerceIn(0, maxValue)?.toFloat() ?: value.toFloat()
            val desiredPx = (startY + (liveTarget - startY) * eased).roundToInt()
            val delta = (desiredPx - value).toFloat()
            if (delta != 0f) {
                scrollBy(delta)
            }
            if (fraction >= 1f) break
        }
    }

    // Wait briefly until layout/AnimatedVisibility height settles, then ease any residual delta
    var lastStableTarget = Int.MIN_VALUE
    var stableCount = 0
    for (frame in 0 until 8) {
        withFrameNanos { }
        val currentTarget = targetProvider()?.coerceIn(0, maxValue) ?: value
        if (abs(currentTarget - lastStableTarget) <= 1) {
            stableCount++
        } else {
            lastStableTarget = currentTarget
            stableCount = 0
        }
        if (stableCount >= 2 && frame >= 2) break
    }
    val finalTarget = targetProvider()?.coerceIn(0, maxValue)
    if (finalTarget != null && abs(finalTarget - value) >= 4) {
        animateScrollTo(
            value = finalTarget,
            animationSpec = tween(durationMillis = 160, easing = easing)
        )
    }
}

private fun formatDuration(totalSeconds: Int): String {
    if (totalSeconds <= 0) return "--:--"
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun bundledMedia3Version(): String = MediaLibraryInfo.VERSION
