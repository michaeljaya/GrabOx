package com.grabox.downloader.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.grabox.downloader.R
import com.grabox.downloader.domain.LocalAppStrings
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.WaveformState
import com.grabox.downloader.domain.formatEditTimestamp
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EditSectionPanel(
    selectedTarget: OutputFormat?,
    editConfig: MediaEditConfig,
    totalDurationMs: Long,
    currentPositionProvider: () -> Long,
    isPlaying: Boolean,
    waveformState: WaveformState,
    activeThumbnailModel: Any?,
    hasCustomThumbnail: Boolean,
    onSelectTargetFormat: (OutputFormat) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onUpdateFadeIn: (Int) -> Unit,
    onUpdateFadeOut: (Int) -> Unit,
    onUpdateVolumePercent: (Int) -> Unit,
    onPickCustomThumbnail: () -> Unit,
    onResetCustomThumbnail: () -> Unit,
    onResetEdit: () -> Unit,
    onCompleteEdit: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val isDark = colors.background.luminance() < 0.5f
    val studioContainerBg = if (isDark) Color(0xFF191B23) else Color(0xFFF6F8FC)
    val studioContainerBorder = if (isDark) Color(0xFF2D313E) else Color(0xFFDCE3EF)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SlidingEditTargetToggle(
                selectedTarget = selectedTarget,
                onSelect = onSelectTargetFormat
            )
            if (selectedTarget == null) {
                Text(
                    text = strings.editTargetHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        }

        AnimatedVisibility(
            visible = selectedTarget != null,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(220)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(150))
        ) {
            val activeMode = selectedTarget ?: OutputFormat.MP3
            val norm = remember(editConfig, totalDurationMs) {
                editConfig.normalized(totalDurationMs)
            }
            val clipDurationMs = remember(norm, totalDurationMs) {
                norm.effectiveClipDurationMs(totalDurationMs)
            }
            val maxFadeSec = remember(clipDurationMs) {
                if (clipDurationMs > 0L) {
                    (clipDurationMs / 2000L).toInt().coerceIn(0, MediaEditConfig.MAX_FADE_SECONDS)
                } else {
                    MediaEditConfig.MAX_FADE_SECONDS
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(
                    color = studioContainerBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, studioContainerBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedContent(
                            targetState = activeMode,
                            contentKey = { it },
                            transitionSpec = {
                                val toMp4 = targetState == OutputFormat.MP4
                                val enterAnim = slideInHorizontally(
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                ) { width -> if (toMp4) width / 3 else -width / 3 } + fadeIn(tween(210))
                                val exitAnim = slideOutHorizontally(
                                    animationSpec = tween(170)
                                ) { width -> if (toMp4) -width / 3 else width / 3 } + fadeOut(tween(140))
                                (enterAnim togetherWith exitAnim).using(SizeTransform(clip = false))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds(),
                            label = "editModeContentTransition"
                        ) { mode ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (mode == OutputFormat.MP3) strings.trimAudioTitle else strings.trimVideoTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                    if (totalDurationMs > 0L) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.accentTint
                                        ) {
                                            Text(
                                                text = "${strings.durationLabel} · ${formatEditTimestamp(clipDurationMs)}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFeatureSettings = "tnum",
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = colors.onAccentTint,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }

                                if (totalDurationMs > 0L) {
                                    InteractiveMediaTrimmerBar(
                                        isAudioWaveform = mode == OutputFormat.MP3,
                                        waveformState = waveformState,
                                        totalDurationMs = totalDurationMs,
                                        trimStartMs = norm.trimStartMs,
                                        trimEndMs = norm.trimEndMs,
                                        currentPositionProvider = currentPositionProvider,
                                        onUpdateTrimRange = onUpdateTrimRange,
                                        onSeekTo = onSeekTo
                                    )
                                    if (waveformState is WaveformState.Ready && !waveformState.hasAudio) {
                                        Text(
                                            text = strings.noAudioTrackNotice,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = colors.textSecondary
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TrimBoundaryStepperColumn(
                                            label = strings.startLabel,
                                            timeText = formatEditTimestamp(norm.trimStartMs),
                                            canDecrease = norm.trimStartMs > 0L,
                                            canIncrease = norm.trimStartMs < (norm.trimEndMs - MediaEditConfig.MIN_TRIM_MS).coerceAtLeast(0L),
                                            onNudgeMinus = {
                                                val nextStart = (norm.trimStartMs - 1000L).coerceAtLeast(0L)
                                                if (nextStart != norm.trimStartMs) {
                                                    onUpdateTrimRange(nextStart, norm.trimEndMs)
                                                    onSeekTo(nextStart)
                                                }
                                            },
                                            onNudgePlus = {
                                                val maxStart = (norm.trimEndMs - MediaEditConfig.MIN_TRIM_MS).coerceAtLeast(0L)
                                                val nextStart = (norm.trimStartMs + 1000L).coerceAtMost(maxStart)
                                                if (nextStart != norm.trimStartMs) {
                                                    onUpdateTrimRange(nextStart, norm.trimEndMs)
                                                    onSeekTo(nextStart)
                                                }
                                            }
                                        )

                                        val activeClipEndMs = norm.trimEndMs.takeIf { it > norm.trimStartMs } ?: totalDurationMs
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val targetBack = (currentPositionProvider() - 5_000L)
                                                            .coerceAtLeast(norm.trimStartMs)
                                                        onSeekTo(targetBack)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_skip_previous),
                                                    contentDescription = strings.skipBackwardDesc,
                                                    tint = colors.accentPrimary,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                            Surface(
                                                shape = CircleShape,
                                                color = colors.accentPrimary,
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(CircleShape)
                                                    .clickable(onClick = onTogglePlayPause)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    AnimatedContent(
                                                        targetState = isPlaying,
                                                        transitionSpec = {
                                                            (fadeIn(tween(150)) + scaleIn(initialScale = 0.8f, animationSpec = tween(150))) togetherWith
                                                                (fadeOut(tween(120)) + scaleOut(targetScale = 0.8f, animationSpec = tween(120)))
                                                        },
                                                        label = "playPauseIconAnim"
                                                    ) { playing ->
                                                        if (playing) {
                                                            Icon(
                                                                painter = painterResource(id = R.drawable.ic_pause),
                                                                contentDescription = strings.pauseLabel,
                                                                tint = colors.onAccent,
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        } else {
                                                            Icon(
                                                                imageVector = Icons.Rounded.PlayArrow,
                                                                contentDescription = strings.playClipDesc,
                                                                tint = colors.onAccent,
                                                                modifier = Modifier.size(24.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        val safeCapEnd = (activeClipEndMs - 400L).coerceAtLeast(norm.trimStartMs)
                                                        val targetForward = (currentPositionProvider() + 5_000L)
                                                            .coerceAtMost(safeCapEnd)
                                                        onSeekTo(targetForward)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.ic_skip_next),
                                                    contentDescription = strings.skipForwardDesc,
                                                    tint = colors.accentPrimary,
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }

                                        TrimBoundaryStepperColumn(
                                            label = strings.endLabel,
                                            timeText = formatEditTimestamp(norm.trimEndMs),
                                            canDecrease = norm.trimEndMs > (norm.trimStartMs + MediaEditConfig.MIN_TRIM_MS).coerceAtMost(totalDurationMs),
                                            canIncrease = norm.trimEndMs < totalDurationMs,
                                            onNudgeMinus = {
                                                val minEnd = (norm.trimStartMs + MediaEditConfig.MIN_TRIM_MS).coerceAtMost(totalDurationMs)
                                                val nextEnd = (norm.trimEndMs - 1000L).coerceAtLeast(minEnd)
                                                if (nextEnd != norm.trimEndMs) {
                                                    onUpdateTrimRange(norm.trimStartMs, nextEnd)
                                                    onSeekTo((nextEnd - 1500L).coerceAtLeast(norm.trimStartMs))
                                                }
                                            },
                                            onNudgePlus = {
                                                val nextEnd = (norm.trimEndMs + 1000L).coerceAtMost(totalDurationMs)
                                                if (nextEnd != norm.trimEndMs) {
                                                    onUpdateTrimRange(norm.trimStartMs, nextEnd)
                                                    onSeekTo((nextEnd - 1500L).coerceAtLeast(norm.trimStartMs))
                                                }
                                            }
                                        )
                                    }
                                } else {
                                    Text(
                                        text = strings.autoDurationHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.6.dp, color = studioContainerBorder)

                        // Fade In & Fade Out compact Pill Sliders (0..10s integer, full-width slim track)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = strings.fadeAudioTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                            PillSliderControlRow(
                                label = strings.fadeInLabel,
                                displayValue = strings.formatFadeSeconds(norm.fadeInSeconds),
                                isHighlighted = norm.fadeInSeconds > 0,
                                value = norm.fadeInSeconds,
                                maxValue = maxFadeSec,
                                sliderTrackHeight = 14.dp,
                                onValueChange = { next ->
                                    if (next != norm.fadeInSeconds) {
                                        onUpdateFadeIn(next)
                                    }
                                }
                            )
                            PillSliderControlRow(
                                label = strings.fadeOutLabel,
                                displayValue = strings.formatFadeSeconds(norm.fadeOutSeconds),
                                isHighlighted = norm.fadeOutSeconds > 0,
                                value = norm.fadeOutSeconds,
                                maxValue = maxFadeSec,
                                sliderTrackHeight = 14.dp,
                                onValueChange = { next ->
                                    if (next != norm.fadeOutSeconds) {
                                        onUpdateFadeOut(next)
                                    }
                                }
                            )
                        }

                        HorizontalDivider(thickness = 0.6.dp, color = studioContainerBorder)

                        // Volume Audio 0%..200% compact Pill Slider (wider than Fade In/Out)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.volumeAudioTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (norm.volumePercent != 100) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.surface,
                                            border = BorderStroke(0.8.dp, colors.accentPrimary.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onUpdateVolumePercent(100) }
                                        ) {
                                            Text(
                                                text = "100%",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = colors.accentPrimary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    val volLabel = when {
                                        norm.volumePercent == 0 -> "Bisu (0%)"
                                        norm.volumePercent > 100 -> {
                                            val db = MediaEditConfig.boostDbForPercent(norm.volumePercent)
                                            String.format(Locale.US, "%d%% (+%.1f dB)", norm.volumePercent, db)
                                        }
                                        else -> "${norm.volumePercent}%"
                                    }
                                    AnimatedValueReadoutChip(
                                        text = volLabel,
                                        numericValue = norm.volumePercent.toFloat(),
                                        isActive = norm.volumePercent > 100,
                                        filledAccent = norm.volumePercent > 100
                                    )
                                }
                            }

                            GrabOxPillSlider(
                                fraction = (norm.volumePercent.toFloat() / MediaEditConfig.MAX_VOLUME_PERCENT.toFloat()).coerceIn(0f, 1f),
                                showMidDetent = true,
                                trackHeight = 18.dp,
                                onFractionChange = { frac ->
                                    val raw = frac * MediaEditConfig.MAX_VOLUME_PERCENT
                                    val rounded = (raw / 5f).roundToInt() * 5
                                    val snapped = if (abs(rounded - 100) <= 3) 100 else rounded
                                    val clamped = snapped.coerceIn(0, MediaEditConfig.MAX_VOLUME_PERCENT)
                                    if (clamped != norm.volumePercent) {
                                        onUpdateVolumePercent(clamped)
                                    }
                                }
                            )

                            Text(
                                text = strings.volumeBoostHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textPrimary.copy(alpha = 0.72f)
                            )
                        }

                        HorizontalDivider(thickness = 0.6.dp, color = studioContainerBorder)

                        // Gallery Custom Cover / Thumbnail row (applies to MP3 & MP4)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.surface)
                                    .border(0.8.dp, studioContainerBorder, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (activeThumbnailModel != null) {
                                    AsyncImage(
                                        model = activeThumbnailModel,
                                        contentDescription = strings.coverPreviewDesc,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_gallery),
                                        contentDescription = null,
                                        tint = colors.accentPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.coverThumbnailTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (hasCustomThumbnail) strings.customGalleryCoverSubtitle else strings.originalThumbnailSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasCustomThumbnail) colors.accentPrimary else colors.textPrimary.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (hasCustomThumbnail) {
                                Surface(
                                    shape = CircleShape,
                                    color = colors.surface,
                                    border = BorderStroke(0.8.dp, studioContainerBorder),
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onResetCustomThumbnail)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = strings.restoreOriginalThumbDesc,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = colors.accentPrimary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onPickCustomThumbnail)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_gallery),
                                        contentDescription = null,
                                        tint = colors.onAccent,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (hasCustomThumbnail) strings.replaceLabel else strings.pickGalleryLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.onAccent
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Reset & Selesai Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onResetEdit,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, studioContainerBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = colors.surface,
                            contentColor = colors.textPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(0.34f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.resetLabel,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }

                    Button(
                        onClick = onCompleteEdit,
                        shape = RoundedCornerShape(14.dp),
                        elevation = null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentPrimary,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .weight(0.66f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${strings.doneContinuePrefix} ${activeMode.extension.uppercase()}",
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

@Composable
private fun PillSliderControlRow(
    label: String,
    displayValue: String,
    isHighlighted: Boolean,
    value: Int,
    maxValue: Int,
    sliderTrackHeight: Dp,
    onValueChange: (Int) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val effectiveMax = maxValue.coerceAtLeast(0)
    val enabled = effectiveMax >= 1
    val fraction = if (enabled) {
        (value.toFloat() / effectiveMax.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textPrimary.copy(alpha = 0.85f)
            )
            AnimatedValueReadoutChip(
                text = displayValue,
                numericValue = value.toFloat(),
                isActive = isHighlighted,
                filledAccent = false,
                minChipWidth = 54.dp
            )
        }
        GrabOxPillSlider(
            fraction = fraction,
            showMidDetent = false,
            trackHeight = sliderTrackHeight,
            enabled = enabled,
            onFractionChange = { frac ->
                if (enabled) {
                    val snapped = (frac * effectiveMax).roundToInt().coerceIn(0, effectiveMax)
                    onValueChange(snapped)
                }
            }
        )
    }
}

@Composable
private fun AnimatedValueReadoutChip(
    text: String,
    numericValue: Float,
    isActive: Boolean,
    filledAccent: Boolean,
    minChipWidth: Dp = 0.dp
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val isDark = colors.background.luminance() < 0.5f
    val chipBg = when {
        filledAccent -> colors.accentPrimary
        isActive -> colors.accentTint
        else -> if (isDark) Color(0xFF232631) else Color(0xFFE9EEF7)
    }
    val chipFg = when {
        filledAccent -> colors.onAccent
        isActive -> colors.onAccentTint
        else -> colors.textPrimary.copy(alpha = 0.78f)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = chipBg,
        modifier = Modifier
            .widthIn(min = minChipWidth)
            .clipToBounds()
    ) {
        AnimatedContent(
            targetState = numericValue to text,
            contentKey = { it.second },
            transitionSpec = {
                val increasing = targetState.first >= initialState.first
                val enterOffset: (Int) -> Int = { height -> if (increasing) height else -height }
                val exitOffset: (Int) -> Int = { height -> if (increasing) -height else height }
                (slideInVertically(tween(180, easing = FastOutSlowInEasing), enterOffset) + fadeIn(tween(150)))
                    .togetherWith(
                        slideOutVertically(tween(140, easing = FastOutSlowInEasing), exitOffset) + fadeOut(tween(110))
                    )
                    .using(SizeTransform(clip = true))
            },
            label = "pillSliderReadout"
        ) { (_, labelText) ->
            Text(
                text = labelText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold
                ),
                color = chipFg,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .widthIn(min = minChipWidth)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun GrabOxPillSlider(
    fraction: Float,
    showMidDetent: Boolean,
    trackHeight: Dp,
    enabled: Boolean = true,
    onFractionChange: (Float) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val isDark = colors.background.luminance() < 0.5f
    var isDragging by remember { mutableStateOf(false) }

    val smoothFraction by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = if (isDragging) {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "pillSliderProgress"
    )

    val trackBg = if (isDark) Color(0xFF262A36) else Color(0xFFE4E9F3)
    val trackBorder = if (isDark) Color(0xFF343949) else Color(0xFFC9D4E6)
    val fillStartColor = if (enabled) colors.accentPrimary else colors.accentPrimary.copy(alpha = 0.35f)
    val detentColor = if (isDark) Color.White.copy(alpha = 0.28f) else colors.textSecondary.copy(alpha = 0.35f)
    val endCapHighlight = Color.White.copy(alpha = 0.45f)

    val latestOnFraction by rememberUpdatedState(onFractionChange)
    val latestEnabled by rememberUpdatedState(enabled)

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val totalW = size.width.toFloat().coerceAtLeast(1f)
                    val slop = viewConfiguration.touchSlop
                    var totalDx = 0f
                    var totalDy = 0f
                    var mode = 0 // 0 = undecided, 1 = horizontal scrub, -1 = vertical scroll
                    var lastPos = down.position
                    var tapPos = down.position
                    var isTap = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.isConsumed && mode == 0) {
                            mode = -1
                            break
                        }
                        if (!change.pressed) {
                            tapPos = change.position
                            if (mode == 0 && !change.isConsumed) {
                                isTap = true
                            }
                            break
                        }
                        val delta = change.position - lastPos
                        lastPos = change.position
                        totalDx += delta.x
                        totalDy += delta.y

                        if (mode == 0) {
                            if (abs(totalDy) > slop && abs(totalDy) > abs(totalDx)) {
                                // Yield immediately to vertical page scrolling
                                mode = -1
                                break
                            } else if (abs(totalDx) > slop) {
                                mode = 1
                                isDragging = true
                                change.consume()
                                if (latestEnabled) {
                                    latestOnFraction((change.position.x / totalW).coerceIn(0f, 1f))
                                }
                            }
                        } else if (mode == 1) {
                            change.consume()
                            if (latestEnabled) {
                                latestOnFraction((change.position.x / totalW).coerceIn(0f, 1f))
                            }
                        }
                    }
                    if (isTap && latestEnabled) {
                        latestOnFraction((tapPos.x / totalW).coerceIn(0f, 1f))
                    }
                    isDragging = false
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(CircleShape)
                .background(trackBg)
                .border(0.8.dp, trackBorder, CircleShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val fillW = (smoothFraction * size.width).coerceIn(0f, size.width)
                if (fillW > 1f) {
                    drawRect(
                        color = fillStartColor,
                        topLeft = Offset.Zero,
                        size = Size(fillW, size.height)
                    )
                    val barX = (fillW - 4f).coerceAtLeast(2f)
                    drawRoundRect(
                        color = endCapHighlight,
                        topLeft = Offset(barX, size.height * 0.24f),
                        size = Size(2.5f, size.height * 0.52f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
                if (showMidDetent) {
                    val midX = size.width / 2f
                    drawLine(
                        color = if (smoothFraction >= 0.5f) Color.White.copy(alpha = 0.40f) else detentColor,
                        start = Offset(midX, size.height * 0.22f),
                        end = Offset(midX, size.height * 0.78f),
                        strokeWidth = 2f
                    )
                }
            }
        }
    }
}

@Composable
private fun SlidingEditTargetToggle(
    selectedTarget: OutputFormat?,
    onSelect: (OutputFormat) -> Unit
) {
    val colors = LocalGrabOxColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(CircleShape)
            .background(colors.surfaceMuted)
            .border(1.dp, colors.divider, CircleShape)
            .padding(4.dp)
    ) {
        val segmentWidth = maxWidth / 2
        val activeIndex = when (selectedTarget) {
            OutputFormat.MP3 -> 0
            OutputFormat.MP4 -> 1
            null -> 0
        }
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * activeIndex,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "editTargetSlide"
        )
        val thumbAlpha by animateFloatAsState(
            targetValue = if (selectedTarget != null) 1f else 0f,
            animationSpec = tween(200),
            label = "editTargetAlpha"
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .graphicsLayer { alpha = thumbAlpha }
                .clip(CircleShape)
                .background(colors.accentPrimary)
        )

        Row(modifier = Modifier.fillMaxSize()) {
            EditTargetCapsuleTab(
                label = "Edit MP3",
                iconRes = R.drawable.ic_audio,
                selected = selectedTarget == OutputFormat.MP3,
                onClick = { onSelect(OutputFormat.MP3) },
                modifier = Modifier.weight(1f)
            )
            EditTargetCapsuleTab(
                label = "Edit MP4",
                iconRes = R.drawable.ic_video,
                selected = selectedTarget == OutputFormat.MP4,
                onClick = { onSelect(OutputFormat.MP4) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EditTargetCapsuleTab(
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
        label = "editTabAlpha"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.onAccent else colors.textPrimary.copy(alpha = 0.72f),
        animationSpec = tween(200),
        label = "editTabFg"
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
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
private fun InteractiveMediaTrimmerBar(
    isAudioWaveform: Boolean,
    waveformState: WaveformState,
    totalDurationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionProvider: () -> Long,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val strings = LocalAppStrings.current
    val isDark = colors.background.luminance() < 0.5f
    val inactiveBarColor = if (isDark) Color.White.copy(alpha = 0.25f) else colors.textSecondary.copy(alpha = 0.30f)
    val videoBaseBarColor = if (isDark) Color.White.copy(alpha = 0.14f) else colors.divider.copy(alpha = 0.50f)
    val videoTickColor = if (isDark) Color.White.copy(alpha = 0.22f) else colors.textSecondary.copy(alpha = 0.24f)
    val playheadColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val playheadCoreColor = if (isDark) Color(0xFF0C1220) else Color.White

    val density = LocalDensity.current
    val handleHitSlopPx = with(density) { 28.dp.toPx() }
    val playheadPrioritySlopPx = with(density) { 18.dp.toPx() }
    val knobZoneFromBottomPx = with(density) { 30.dp.toPx() }
    val horizontalPadPx = with(density) { 12.dp.toPx() }
    val bandTopOffsetPx = with(density) { 4.dp.toPx() }
    val bandBottomPadPx = with(density) { 21.dp.toPx() }
    val knobOffsetFromBottomPx = with(density) { 10.5.dp.toPx() }

    val latestTotalMs by rememberUpdatedState(totalDurationMs)
    val latestStartMs by rememberUpdatedState(trimStartMs)
    val latestEndMs by rememberUpdatedState(trimEndMs)
    val latestCurrentPosProvider by rememberUpdatedState(currentPositionProvider)
    val latestOnUpdateTrim by rememberUpdatedState(onUpdateTrimRange)
    val latestOnSeek by rememberUpdatedState(onSeekTo)

    var isDraggingPlayhead by remember { mutableStateOf(false) }
    val animatedKnobRadiusDp by animateDpAsState(
        targetValue = if (isDraggingPlayhead) 8.5.dp else 6.8.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "playheadKnobRadius"
    )

    val safeTotal = totalDurationMs.coerceAtLeast(1L)
    val startFrac = (trimStartMs.toFloat() / safeTotal).coerceIn(0f, 1f)
    val endFrac = (trimEndMs.toFloat() / safeTotal).coerceIn(startFrac, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackW = (size.width.toFloat() - 2f * horizontalPadPx).coerceAtLeast(1f)
                    val total = latestTotalMs.coerceAtLeast(1L)
                    val curStartX = horizontalPadPx + (latestStartMs.toFloat() / total) * trackW
                    val curEndX = horizontalPadPx + (latestEndMs.toFloat() / total) * trackW
                    val curPlayX = horizontalPadPx +
                        (latestCurrentPosProvider().toFloat() / total).coerceIn(0f, 1f) * trackW

                    val distStart = abs(down.position.x - curStartX)
                    val distEnd = abs(down.position.x - curEndX)
                    val distPlay = abs(down.position.x - curPlayX)
                    val inKnobZone = down.position.y >= size.height - knobZoneFromBottomPx

                    val activeHandle = when {
                        inKnobZone && distPlay <= handleHitSlopPx -> 2
                        distPlay <= playheadPrioritySlopPx && distPlay < distStart && distPlay < distEnd -> 2
                        distStart <= handleHitSlopPx && distEnd <= handleHitSlopPx ->
                            if (distStart <= distEnd) 0 else 1
                        distStart <= handleHitSlopPx -> 0
                        distEnd <= handleHitSlopPx -> 1
                        else -> 2
                    }

                    fun xToMs(x: Float): Long {
                        val f = ((x - horizontalPadPx) / trackW).coerceIn(0f, 1f)
                        return (f * total).roundToInt().toLong().coerceIn(0L, total)
                    }

                    fun applyScrubAtX(x: Float) {
                        val targetMs = xToMs(x)
                        when (activeHandle) {
                            0 -> {
                                val maxStart = (latestEndMs - MediaEditConfig.MIN_TRIM_MS).coerceAtLeast(0L)
                                val nextStart = targetMs.coerceIn(0L, maxStart)
                                if (nextStart != latestStartMs) {
                                    latestOnUpdateTrim(nextStart, latestEndMs)
                                    latestOnSeek(nextStart)
                                }
                            }
                            1 -> {
                                val minEnd = (latestStartMs + MediaEditConfig.MIN_TRIM_MS).coerceAtMost(total)
                                val nextEnd = targetMs.coerceIn(minEnd, maxOf(minEnd, total))
                                if (nextEnd != latestEndMs) {
                                    latestOnUpdateTrim(latestStartMs, nextEnd)
                                    latestOnSeek((nextEnd - 1200L).coerceAtLeast(latestStartMs))
                                }
                            }
                            else -> latestOnSeek(targetMs)
                        }
                    }

                    val slop = viewConfiguration.touchSlop
                    var totalDx = 0f
                    var totalDy = 0f
                    var mode = 0
                    var lastPos = down.position
                    var tapPos = down.position
                    var isTap = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed && mode == 0) {
                                mode = -1
                                break
                            }
                            if (!change.pressed) {
                                tapPos = change.position
                                if (mode == 0 && !change.isConsumed) {
                                    isTap = true
                                }
                                break
                            }
                            val delta = change.position - lastPos
                            lastPos = change.position
                            totalDx += delta.x
                            totalDy += delta.y

                            if (mode == 0) {
                                if (abs(totalDy) > slop && abs(totalDy) > abs(totalDx)) {
                                    mode = -1
                                    break
                                } else if (abs(totalDx) > slop) {
                                    mode = 1
                                    if (activeHandle == 2) isDraggingPlayhead = true
                                    change.consume()
                                    applyScrubAtX(change.position.x)
                                }
                            } else if (mode == 1) {
                                change.consume()
                                applyScrubAtX(change.position.x)
                            }
                        }
                        if (isTap && activeHandle == 2) {
                            latestOnSeek(xToMs(tapPos.x))
                        }
                    } finally {
                        isDraggingPlayhead = false
                    }
                }
            }
    ) {
        val accent = colors.accentPrimary
        Canvas(modifier = Modifier.matchParentSize()) {
            val playPosMs = currentPositionProvider()
            val playFrac = (playPosMs.toFloat() / safeTotal).coerceIn(0f, 1f)
            val trackW = (size.width - 2f * horizontalPadPx).coerceAtLeast(1f)
            val startX = horizontalPadPx + startFrac * trackW
            val endX = horizontalPadPx + endFrac * trackW
            val playX = horizontalPadPx + playFrac * trackW
            val bandTop = bandTopOffsetPx
            val bandBottom = (size.height - bandBottomPadPx).coerceAtLeast(bandTop + 20f)
            val bandHeight = bandBottom - bandTop
            val bandCenterY = bandTop + bandHeight / 2f

            val amps: List<Float> = when (waveformState) {
                is WaveformState.Ready -> waveformState.peaks
                WaveformState.Loading,
                WaveformState.Idle,
                WaveformState.Unavailable -> List(48) { 0.14f }
            }
            val barAlphaMultiplier = 1f

            if (isAudioWaveform) {
                val barCount = amps.size.coerceAtLeast(1)
                val slotW = trackW / barCount
                val barW = (slotW * 0.54f).coerceAtLeast(2f)
                val maxBarH = bandHeight * 0.78f
                amps.forEachIndexed { idx, amp ->
                    val bx = horizontalPadPx + idx * slotW + (slotW - barW) / 2f
                    val centerBar = bx + barW / 2f
                    val inSelection = centerBar in startX..endX
                    val barH = (maxBarH * amp).coerceAtLeast(4f)
                    val baseColor = if (inSelection) accent else inactiveBarColor
                    drawRoundRect(
                        color = baseColor.copy(alpha = (baseColor.alpha * barAlphaMultiplier).coerceIn(0.08f, 1f)),
                        topLeft = Offset(bx, bandCenterY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            } else {
                val stripTop = bandTop + bandHeight * 0.10f
                val stripH = bandHeight * 0.80f
                val stripBottom = stripTop + stripH
                drawRoundRect(
                    color = videoBaseBarColor,
                    topLeft = Offset(horizontalPadPx, stripTop),
                    size = Size(trackW, stripH),
                    cornerRadius = CornerRadius(8f, 8f)
                )

                // Video timeline divider ticks in the upper strip
                val ticks = 18
                for (i in 1 until ticks) {
                    val tx = horizontalPadPx + (trackW * i / ticks)
                    drawLine(
                        color = videoTickColor,
                        start = Offset(tx, stripTop + 3f),
                        end = Offset(tx, stripTop + stripH * 0.30f),
                        strokeWidth = 1.4f
                    )
                }

                // Translucent continuous filled audio silhouette (distinct mountain contour vs MP3 capsule bars)
                if (amps.size >= 2) {
                    val waveBaseline = stripBottom - 2f
                    val waveMaxH = stripH * 0.82f
                    val stepX = trackW / (amps.size - 1).coerceAtLeast(1)
                    val points = List(amps.size) { i ->
                        Offset(
                            horizontalPadPx + i * stepX,
                            (waveBaseline - amps[i].coerceIn(0.04f, 1f) * waveMaxH).coerceAtLeast(stripTop + 3f)
                        )
                    }

                    val curvePath = Path().apply {
                        moveTo(points.first().x, points.first().y)
                        for (i in 0 until points.lastIndex) {
                            val curr = points[i]
                            val next = points[i + 1]
                            val midX = (curr.x + next.x) / 2f
                            val midY = (curr.y + next.y) / 2f
                            quadraticBezierTo(curr.x, curr.y, midX, midY)
                        }
                        lineTo(points.last().x, points.last().y)
                    }
                    val fillPath = Path().apply {
                        addPath(curvePath)
                        lineTo(points.last().x, waveBaseline)
                        lineTo(points.first().x, waveBaseline)
                        close()
                    }

                    val inactiveFillAlpha = (if (isDark) 0.20f else 0.18f) * barAlphaMultiplier
                    val inactiveStrokeAlpha = (if (isDark) 0.36f else 0.34f) * barAlphaMultiplier
                    val baseWaveColor = if (isDark) Color.White else colors.textSecondary
                    drawPath(path = fillPath, color = baseWaveColor.copy(alpha = inactiveFillAlpha))
                    drawPath(
                        path = curvePath,
                        color = baseWaveColor.copy(alpha = inactiveStrokeAlpha),
                        style = Stroke(width = 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    val clampedLeft = startX.coerceIn(horizontalPadPx, horizontalPadPx + trackW)
                    clipRect(
                        left = clampedLeft,
                        top = stripTop,
                        right = endX.coerceIn(clampedLeft, maxOf(clampedLeft, horizontalPadPx + trackW)),
                        bottom = stripBottom
                    ) {
                        drawRect(
                            color = accent.copy(alpha = if (isDark) 0.14f else 0.08f),
                            topLeft = Offset(startX, stripTop),
                            size = Size((endX - startX).coerceAtLeast(4f), stripH)
                        )
                        drawPath(
                            path = fillPath,
                            color = accent.copy(alpha = (if (isDark) 0.44f else 0.32f) * barAlphaMultiplier)
                        )
                        drawPath(
                            path = curvePath,
                            color = accent.copy(alpha = (if (isDark) 0.85f else 0.72f) * barAlphaMultiplier),
                            style = Stroke(width = 1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            // Active top and bottom selection rails
            drawRect(
                color = accent,
                topLeft = Offset(startX, bandTop),
                size = Size((endX - startX).coerceAtLeast(2f), 4f)
            )
            drawRect(
                color = accent,
                topLeft = Offset(startX, bandBottom - 4f),
                size = Size((endX - startX).coerceAtLeast(2f), 4f)
            )

            // Left and right blue trim boundary handles
            listOf(startX, endX).forEach { hx ->
                val hw = 14f
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(hx - hw / 2f, bandTop - 2f),
                    size = Size(hw, bandHeight + 4f),
                    cornerRadius = CornerRadius(hw / 2f, hw / 2f)
                )
                drawLine(
                    color = Color.White,
                    start = Offset(hx, bandCenterY - 10f),
                    end = Offset(hx, bandCenterY + 10f),
                    strokeWidth = 2.5f,
                    cap = StrokeCap.Round
                )
            }

            // Ergonomic Playhead Pin with circular knob ("pentolan") on bottom for unobstructed dragging
            val knobRadiusPx = animatedKnobRadiusDp.toPx()
            val stemWidthPx = 2.4.dp.toPx()
            val knobCenterYPx = size.height - knobOffsetFromBottomPx
            drawLine(
                color = playheadColor,
                start = Offset(playX, bandTop - 1.5f),
                end = Offset(playX, knobCenterYPx),
                strokeWidth = stemWidthPx,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = playheadColor.copy(alpha = if (isDraggingPlayhead) 0.24f else 0.14f),
                radius = knobRadiusPx + 3.dp.toPx(),
                center = Offset(playX, knobCenterYPx)
            )
            drawCircle(
                color = playheadColor,
                radius = knobRadiusPx,
                center = Offset(playX, knobCenterYPx)
            )
            drawCircle(
                color = playheadCoreColor,
                radius = (knobRadiusPx * 0.48f),
                center = Offset(playX, knobCenterYPx),
                style = Stroke(width = 1.6.dp.toPx())
            )
        }
    }
}

@Composable
private fun TrimBoundaryStepperColumn(
    label: String,
    timeText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onNudgeMinus: () -> Unit,
    onNudgePlus: () -> Unit
) {
    val colors = LocalGrabOxColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.widthIn(min = 74.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.textSecondary
            )
            Text(
                text = timeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold
                ),
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(
                    width = 0.8.dp,
                    color = colors.accentPrimary.copy(alpha = if (canDecrease) 0.65f else 0.25f)
                ),
                modifier = Modifier
                    .requiredSize(30.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canDecrease, onClick = onNudgeMinus)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "-",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (canDecrease) colors.accentPrimary else colors.textSecondary.copy(alpha = 0.45f)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(
                    width = 0.8.dp,
                    color = colors.accentPrimary.copy(alpha = if (canIncrease) 0.65f else 0.25f)
                ),
                modifier = Modifier
                    .requiredSize(30.dp)
                    .clip(CircleShape)
                    .clickable(enabled = canIncrease, onClick = onNudgePlus)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (canIncrease) colors.accentPrimary else colors.textSecondary.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}
