package com.grabox.downloader.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GrabOxSplashOverlay(
    onFinished: () -> Unit
) {
    val context = LocalContext.current

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.80f) }
    val logoAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textOffsetY = remember { Animatable(if (reduceMotion) 0f else 18f) }
    val arrowDrop = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(250)
            onFinished()
            return@LaunchedEffect
        }
        launch {
            logoAlpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        delay(140)
        launch {
            arrowDrop.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        delay(120)
        launch {
            textAlpha.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        }
        delay(560)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                }
            ) {
                Text(
                    text = "GO",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 46.sp,
                        lineHeight = 50.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1.2).sp
                    ),
                    color = Color(0xFF4DA3FF)
                )

                Canvas(modifier = Modifier.size(40.dp)) {
                    val strokeW = 4.2.dp.toPx()
                    val progress = arrowDrop.value
                    val cx = size.width / 2f
                    val topY = size.height * 0.14f
                    val targetArrowBottomY = size.height * 0.68f
                    val bottomY = topY + (targetArrowBottomY - topY) * progress

                    drawLine(
                        color = Color.White,
                        start = Offset(cx, topY),
                        end = Offset(cx, bottomY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )

                    if (progress > 0.35f) {
                        val wingProgress = ((progress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        val wingSpan = size.width * 0.24f * wingProgress
                        val arrowHead = Path().apply {
                            moveTo(cx - wingSpan, bottomY - wingSpan)
                            lineTo(cx, bottomY)
                            lineTo(cx + wingSpan, bottomY - wingSpan)
                        }
                        drawPath(
                            path = arrowHead,
                            color = Color.White,
                            style = Stroke(
                                width = strokeW,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    val trayAlpha = progress.coerceIn(0.2f, 1f)
                    val trayY = size.height * 0.86f
                    drawLine(
                        color = Color.White.copy(alpha = trayAlpha),
                        start = Offset(size.width * 0.16f, trayY),
                        end = Offset(size.width * 0.84f, trayY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "GrabOx",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.2.sp
                ),
                color = Color(0xFFF5F5F7),
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                }
            )
        }
    }
}
