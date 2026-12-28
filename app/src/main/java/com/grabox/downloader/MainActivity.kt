package com.grabox.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.grabox.downloader.domain.LocalAppStrings
import com.grabox.downloader.domain.grabOxStringsFor
import com.grabox.downloader.ui.GrabOxScreen
import com.grabox.downloader.ui.GrabOxSplashOverlay
import com.grabox.downloader.ui.GrabOxViewModel
import com.grabox.downloader.ui.theme.GrabOxTheme

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    private val viewModel: GrabOxViewModel by viewModels {
        val app = application as GrabOxApplication
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return GrabOxViewModel(
                    application = app,
                    mediaEngine = app.mediaEngine,
                    historyStore = app.historyStore
                ) as T
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launchedWithShare = handleIncomingShareIntent(intent)
        val initialDarkTheme = (application as GrabOxApplication).historyStore.loadDarkModePreference()
        window.setBackgroundDrawable(
            ColorDrawable(if (initialDarkTheme) 0xFF050507.toInt() else 0xFFF2F2F7.toInt())
        )
        enableEdgeToEdge(
            statusBarStyle = if (initialDarkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            },
            navigationBarStyle = if (initialDarkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
        )
        requestNecessaryRuntimePermissions()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(!launchedWithShare) }

            LaunchedEffect(state.isDarkTheme) {
                val useDarkBars = state.isDarkTheme
                window.setBackgroundDrawable(
                    ColorDrawable(if (useDarkBars) 0xFF050507.toInt() else 0xFFF2F2F7.toInt())
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching {
                        val uiModeManager = getSystemService(android.app.UiModeManager::class.java)
                        uiModeManager?.setApplicationNightMode(
                            if (useDarkBars) android.app.UiModeManager.MODE_NIGHT_YES
                            else android.app.UiModeManager.MODE_NIGHT_NO
                        )
                    }
                }
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    }
                )
            }

            GrabOxTheme(darkTheme = state.isDarkTheme) {
                CompositionLocalProvider(LocalAppStrings provides grabOxStringsFor(state.language)) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        GrabOxScreen(
                        state = state,
                        urlField = viewModel.urlInputField,
                        customFileName = viewModel.customFileNameField,
                        customCreator = viewModel.customCreatorField,
                        onUrlFieldChange = viewModel::onUrlInputChanged,
                        onResetUrlCursorToStart = viewModel::resetUrlCursorToStart,
                        onClearUrl = viewModel::onClearUrl,
                        onAnalyzeUrl = viewModel::analyzeCurrentUrl,
                        onCancelMetadata = viewModel::cancelMetadataFetch,
                        onSelectPreviewTab = viewModel::onSelectPreviewTab,
                        onSelectEditTargetFormat = viewModel::onSelectEditTargetFormat,
                        onDiscoveredPreviewDuration = viewModel::onDiscoveredPreviewDuration,
                        onUpdateTrimRange = viewModel::onUpdateTrimRange,
                        onUpdateFadeIn = viewModel::onUpdateFadeIn,
                        onUpdateFadeOut = viewModel::onUpdateFadeOut,
                        onUpdateVolumePercent = viewModel::onUpdateVolumePercent,
                        onResetEditConfig = viewModel::onResetEditConfig,
                        onCompleteEdit = viewModel::onCompleteEdit,
                        onSelectCustomThumbnail = viewModel::onSelectCustomThumbnail,
                        onSelectBitrate = viewModel::onSelectAudioBitrate,
                        onSelectVideoQuality = viewModel::onSelectVideoQuality,
                        onSelectCarouselClip = viewModel::onSelectCarouselClip,
                        onCustomFileNameChange = viewModel::onCustomFileNameChanged,
                        onClearCustomFileName = viewModel::onClearCustomFileName,
                        onResetCustomFileName = viewModel::onResetCustomFileName,
                        onCustomCreatorChange = viewModel::onCustomCreatorChanged,
                        onClearCustomCreator = viewModel::onClearCustomCreator,
                        onResetCustomCreator = viewModel::onResetCustomCreator,
                        onStartDownload = viewModel::enqueueCurrentSelection,
                        onCancelJob = viewModel::cancelJob,
                        onRetryJob = viewModel::retryJob,
                        onRemoveJob = viewModel::removeJob,
                        onClearHistory = viewModel::clearAllHistory,
                        onOpenMedia = { job -> viewModel.openDownloadedMedia(this@MainActivity, job) },
                        onToggleTheme = viewModel::onToggleTheme,
                        onSelectLanguage = viewModel::onSelectLanguage,
                        onUpdateEngine = viewModel::updateExtractorEngine,
                        onRefreshUpdateStatus = viewModel::refreshUpdateStatus,
                        onRequestReleaseNotes = { viewModel.loadLatestReleaseNotesIfNeeded(force = false) },
                        onDismissBanner = viewModel::dismissBanner,
                        onRefreshPreviewStream = viewModel::refreshPreviewStreamsForReady
                    )

                        AnimatedVisibility(
                            visible = showSplash,
                            enter = fadeIn(tween(120)),
                            exit = fadeOut(tween(320))
                        ) {
                            GrabOxSplashOverlay(onFinished = { showSplash = false })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?): Boolean {
        val action = intent?.action ?: return false
        val type = intent.type ?: return false
        if (action == Intent.ACTION_SEND && type.startsWith("text/", ignoreCase = true)) {
            val rawText = intent.getStringExtra(Intent.EXTRA_TEXT)
                ?.take(4096)
                ?.replace(Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F]"""), " ")
            if (!rawText.isNullOrBlank()) {
                viewModel.onExternalSharedText(rawText)
                return true
            }
        }
        return false
    }

    private fun requestNecessaryRuntimePermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED
            ) {
                needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (needed.isNotEmpty()) {
            requestPermissionLauncher.launch(needed.toTypedArray())
        }
    }
}
