package com.grabox.downloader.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GrabOxSplashOverlay(
    isDarkTheme: Boolean,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalGrabOxColors.current

    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }

    val logoScale = remember { Animatable(if (reduceMotion) 1f else 0.82f) }
    val logoAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val textOffsetY = remember { Animatable(if (reduceMotion) 0f else 18f) }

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
        delay(180)
        launch {
            textAlpha.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        }
        delay(950)
        onFinished()
    }

    val frameBg = if (isDarkTheme) Color(0xFF0D192D) else colors.surface
    val frameBorder = colors.accentPrimary
    val goColor = if (isDarkTheme) Color.White else colors.accentPrimary

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                color = frameBg,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(3.dp, frameBorder),
                shadowElevation = if (isDarkTheme) 0.dp else 4.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                }
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "GO",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 42.sp,
                            lineHeight = 46.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-1.0).sp
                        ),
                        color = goColor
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
                color = colors.textPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                }
            )
        }
    }
}
