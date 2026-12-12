package com.grabox.downloader.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.grabox.downloader.R
import com.grabox.downloader.domain.LocalAppStrings
import com.grabox.downloader.ui.theme.LocalGrabOxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun GrabOxSplashOverlay(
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

    val titleScale = remember { Animatable(if (reduceMotion) 1f else 0.84f) }
    val titleAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val titleOffsetY = remember { Animatable(if (reduceMotion) 0f else 18f) }

    LaunchedEffect(Unit) {
        if (reduceMotion) {
            delay(250)
            onFinished()
            return@LaunchedEffect
        }
        launch {
            titleAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        launch {
            titleScale.animateTo(
                1f,
                spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            titleOffsetY.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        }
        delay(1050)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.graphicsLayer {
                scaleX = titleScale.value
                scaleY = titleScale.value
                alpha = titleAlpha.value
                translationY = titleOffsetY.value
            }
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_box_logo),
                contentDescription = LocalAppStrings.current.splashLogoDesc,
                modifier = Modifier.size(64.dp)
            )
            Text(
                text = "GrabOx",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 36.sp,
                    lineHeight = 42.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp
                ),
                color = colors.accentPrimary
            )
        }
    }
}
