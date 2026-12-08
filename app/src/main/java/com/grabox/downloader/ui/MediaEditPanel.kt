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
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.formatEditTimestamp
import com.grabox.downloader.domain.formatFadeSeconds
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EditSectionPanel(
    selectedTarget: OutputFormat?,
    editConfig: MediaEditConfig,
    totalDurationMs: Long,
    currentPositionProvider: () -> Long,
    isPlaying: Boolean,
    seedKey: String,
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
                    text = "Pilih Edit MP3 atau Edit MP4 untuk membuka pemutar preview, pemangkas klip, fade, volume, dan ganti cover galeri.",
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
                                        text = if (mode == OutputFormat.MP3) "Pangkas Audio" else "Pangkas Video",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = colors.textPrimary
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .clickable { onSeekTo(norm.trimStartMs) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                painter = painterResource(id = R.drawable.ic_skip_previous),
                                                contentDescription = "Ke awal klip",
                                                tint = colors.accentPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .clickable(onClick = onTogglePlayPause),
                                            contentAlignment = Alignment.Center
                                        ) {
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
                                                        contentDescription = "Jeda",
                                                        tint = colors.accentPrimary,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PlayArrow,
                                                        contentDescription = "Putar klip",
                                                        tint = colors.accentPrimary,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (totalDurationMs > 0L) {
                                    InteractiveMediaTrimmerBar(
                                        isAudioWaveform = mode == OutputFormat.MP3,
                                        seedKey = seedKey,
                                        totalDurationMs = totalDurationMs,
                                        trimStartMs = norm.trimStartMs,
                                        trimEndMs = norm.trimEndMs,
                                        currentPositionProvider = currentPositionProvider,
                                        onUpdateTrimRange = onUpdateTrimRange,
                                        onSeekTo = onSeekTo
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TrimBoundaryStepperColumn(
                                            label = "Mulai",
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

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.accentTint,
                                            border = BorderStroke(0.8.dp, colors.accentPrimary.copy(alpha = 0.30f))
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .widthIn(min = 74.dp)
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "Durasi",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium
                                                    ),
                                                    color = colors.onAccentTint
                                                )
                                                Text(
                                                    text = formatEditTimestamp(clipDurationMs),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFeatureSettings = "tnum",
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = colors.onAccentTint,
                                                    textAlign = TextAlign.Center,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }

                                        TrimBoundaryStepperColumn(
                                            label = "Akhir",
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
                                        text = "Durasi total akan terdeteksi otomatis saat preview dimuat.",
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
                                text = "Fade Audio (Masuk & Keluar)",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                            PillSliderControlRow(
                                label = "Fade In (Awal)",
                                displayValue = formatFadeSeconds(norm.fadeInSeconds),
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
                                label = "Fade Out (Akhir)",
                                displayValue = formatFadeSeconds(norm.fadeOutSeconds),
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
                                    text = "Volume Audio",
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
                                            val db = 20.0 * log10(norm.volumePercent / 100.0)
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
                                text = "Bawaan 100%. Naik hingga 200% dengan limiter 32-bit float agar suara lantang tanpa menurunkan kualitas.",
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
                                        contentDescription = "Pratinjau Cover",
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
                                    text = "Cover / Thumbnail",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (hasCustomThumbnail) "Gambar galeri kustom aktif" else "Mengikuti thumbnail asli",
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
                                            contentDescription = "Kembalikan thumbnail asli",
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = colors.accentTint,
                                border = BorderStroke(0.8.dp, colors.accentPrimary.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(onClick = onPickCustomThumbnail)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_gallery),
                                        contentDescription = null,
                                        tint = colors.onAccentTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (hasCustomThumbnail) "Ganti" else "Pilih Galeri",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = colors.onAccentTint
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
                            text = "Reset",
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
                            text = "Selesai · Lanjut ${activeMode.extension.uppercase()}",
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
    seedKey: String,
    totalDurationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPositionProvider: () -> Long,
    onUpdateTrimRange: (Long, Long) -> Unit,
    onSeekTo: (Long) -> Unit
) {
    val colors = LocalGrabOxColors.current
    val isDark = colors.background.luminance() < 0.5f
    val trackBg = if (isDark) Color(0xFF0C1220) else colors.surface
    val inactiveBarColor = if (isDark) Color.White.copy(alpha = 0.25f) else colors.textSecondary.copy(alpha = 0.30f)
    val videoBaseBarColor = if (isDark) Color.White.copy(alpha = 0.14f) else colors.divider.copy(alpha = 0.55f)
    val videoTickColor = if (isDark) Color.White.copy(alpha = 0.20f) else colors.textSecondary.copy(alpha = 0.24f)
    val playheadColor = if (isDark) Color.White else colors.textPrimary

    val density = LocalDensity.current
    val handleHitSlopPx = with(density) { 28.dp.toPx() }
    val horizontalPadPx = with(density) { 12.dp.toPx() }

    val latestTotalMs by rememberUpdatedState(totalDurationMs)
    val latestStartMs by rememberUpdatedState(trimStartMs)
    val latestEndMs by rememberUpdatedState(trimEndMs)
    val latestOnUpdateTrim by rememberUpdatedState(onUpdateTrimRange)
    val latestOnSeek by rememberUpdatedState(onSeekTo)

    val waveformAmps = remember(seedKey) {
        val baseHash = seedKey.hashCode()
        List(48) { idx ->
            val v = sin((idx * 0.62) + (baseHash and 0xFF) * 0.13) * 0.45 +
                sin((idx * 1.45) + ((baseHash shr 8) and 0xFF) * 0.07) * 0.35 +
                0.55
            v.absoluteValue.toFloat().coerceIn(0.18f, 1.0f)
        }
    }

    val safeTotal = totalDurationMs.coerceAtLeast(1L)
    val startFrac = (trimStartMs.toFloat() / safeTotal).coerceIn(0f, 1f)
    val endFrac = (trimEndMs.toFloat() / safeTotal).coerceIn(startFrac, 1f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(trackBg)
            .border(1.dp, colors.divider, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackW = (size.width.toFloat() - 2f * horizontalPadPx).coerceAtLeast(1f)
                    val total = latestTotalMs.coerceAtLeast(1L)
                    val curStartX = horizontalPadPx + (latestStartMs.toFloat() / total) * trackW
                    val curEndX = horizontalPadPx + (latestEndMs.toFloat() / total) * trackW

                    val distStart = abs(down.position.x - curStartX)
                    val distEnd = abs(down.position.x - curEndX)

                    val activeHandle = when {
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
                                val nextEnd = targetMs.coerceIn(minEnd, total)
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
            val centerY = size.height / 2f

            if (isAudioWaveform) {
                val barCount = waveformAmps.size
                val slotW = trackW / barCount
                val barW = (slotW * 0.56f).coerceAtLeast(2f)
                val maxBarH = size.height * 0.66f
                waveformAmps.forEachIndexed { idx, amp ->
                    val bx = horizontalPadPx + idx * slotW + (slotW - barW) / 2f
                    val centerBar = bx + barW / 2f
                    val inSelection = centerBar in startX..endX
                    val barH = maxBarH * amp
                    drawRoundRect(
                        color = if (inSelection) accent else inactiveBarColor,
                        topLeft = Offset(bx, centerY - barH / 2f),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            } else {
                val stripH = size.height * 0.54f
                val stripTop = centerY - stripH / 2f
                drawRoundRect(
                    color = videoBaseBarColor,
                    topLeft = Offset(horizontalPadPx, stripTop),
                    size = Size(trackW, stripH),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                val ticks = 18
                for (i in 1 until ticks) {
                    val tx = horizontalPadPx + (trackW * i / ticks)
                    drawLine(
                        color = videoTickColor,
                        start = Offset(tx, stripTop + 4f),
                        end = Offset(tx, stripTop + stripH - 4f),
                        strokeWidth = 1.5f
                    )
                }
                drawRoundRect(
                    color = accent.copy(alpha = if (isDark) 0.36f else 0.25f),
                    topLeft = Offset(startX, stripTop),
                    size = Size((endX - startX).coerceAtLeast(4f), stripH),
                    cornerRadius = CornerRadius(8f, 8f)
                )
            }

            drawRect(
                color = accent,
                topLeft = Offset(startX, 6f),
                size = Size((endX - startX).coerceAtLeast(2f), 4f)
            )
            drawRect(
                color = accent,
                topLeft = Offset(startX, size.height - 10f),
                size = Size((endX - startX).coerceAtLeast(2f), 4f)
            )

            drawLine(
                color = playheadColor,
                start = Offset(playX, 6f),
                end = Offset(playX, size.height - 6f),
                strokeWidth = 3f
            )
            drawCircle(
                color = playheadColor,
                radius = 5f,
                center = Offset(playX, 8f)
            )

            listOf(startX, endX).forEach { hx ->
                val hw = 14f
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(hx - hw / 2f, 4f),
                    size = Size(hw, size.height - 8f),
                    cornerRadius = CornerRadius(hw / 2f, hw / 2f)
                )
                drawLine(
                    color = Color.White,
                    start = Offset(hx, centerY - 10f),
                    end = Offset(hx, centerY + 10f),
                    strokeWidth = 2.5f
                )
            }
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
        modifier = Modifier.widthIn(min = 82.dp)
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
