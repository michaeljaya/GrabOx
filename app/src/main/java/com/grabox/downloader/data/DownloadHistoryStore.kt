package com.grabox.downloader.data

import android.content.Context
import com.grabox.downloader.domain.AppLanguage
import com.grabox.downloader.domain.AudioBitrate
import com.grabox.downloader.domain.DownloadJob
import com.grabox.downloader.domain.GrabOxErrorCode
import com.grabox.downloader.domain.JobStatus
import com.grabox.downloader.domain.MediaEditConfig
import com.grabox.downloader.domain.OutputFormat
import com.grabox.downloader.domain.PlatformSource
import com.grabox.downloader.domain.VideoQualityOption
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

class DownloadHistoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("grabox_local_store", Context.MODE_PRIVATE)

    fun loadDarkModePreference(): Boolean {
        return prefs.getBoolean(KEY_DARK_MODE, false)
    }

    fun saveDarkModePreference(isDark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, isDark).apply()
    }

    fun loadLanguagePreference(): AppLanguage {
        val raw = prefs.getString(KEY_LANGUAGE, AppLanguage.ID.name)
        return runCatching { AppLanguage.valueOf(raw ?: AppLanguage.ID.name) }
            .getOrDefault(AppLanguage.ID)
    }

    fun saveLanguagePreference(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    fun loadHistory(): List<DownloadJob> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val statusName = obj.optString("status", JobStatus.COMPLETED.name)
                    val status = runCatching { JobStatus.valueOf(statusName) }.getOrDefault(JobStatus.COMPLETED)
                    val platform = runCatching {
                        PlatformSource.valueOf(obj.optString("platform", PlatformSource.YOUTUBE.name))
                    }.getOrDefault(PlatformSource.YOUTUBE)
                    val format = runCatching {
                        OutputFormat.valueOf(obj.optString("outputFormat", OutputFormat.MP3.name))
                    }.getOrDefault(OutputFormat.MP3)
                    val errCodeName = obj.optString("errorCode", "")
                    val errCode = if (errCodeName.isNotEmpty()) {
                        runCatching { GrabOxErrorCode.valueOf(errCodeName) }.getOrNull()
                    } else null
                    val bitrateName = obj.optString("audioBitrate", "")
                    val audioBitrate = if (bitrateName.isNotEmpty()) {
                        runCatching { AudioBitrate.valueOf(bitrateName) }.getOrNull()
                    } else null
                    val formatSelector = obj.optString("videoFormatSelector", "")
                    val videoQuality = if (formatSelector.isNotEmpty()) {
                        VideoQualityOption(
                            height = obj.optInt("videoHeight", 0),
                            label = obj.optString("qualityLabel", "Video"),
                            formatSelector = formatSelector,
                            estimatedBytes = obj.optLong("videoEstimatedBytes", -1L).takeIf { it >= 0L },
                            hasNativeH264 = obj.optBoolean("videoHasNativeH264", true)
                        )
                    } else null

                    val editApplied = obj.optBoolean("editApplied", false)
                    val editConfig = if (editApplied) {
                        MediaEditConfig(
                            targetFormat = format,
                            trimStartMs = obj.optLong("editTrimStartMs", 0L),
                            trimEndMs = obj.optLong("editTrimEndMs", 0L),
                            fadeInSeconds = obj.optDouble("editFadeInSec", 0.0).roundToInt().coerceAtLeast(0),
                            fadeOutSeconds = obj.optDouble("editFadeOutSec", 0.0).roundToInt().coerceAtLeast(0),
                            volumePercent = obj.optInt("editVolumePercent", 100),
                            isApplied = true
                        )
                    } else null

                    add(
                        DownloadJob(
                            id = obj.getString("id"),
                            canonicalUrl = obj.getString("canonicalUrl"),
                            platform = platform,
                            title = obj.getString("title"),
                            creator = obj.optString("creator", ""),
                            thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                            outputFormat = format,
                            qualityLabel = obj.getString("qualityLabel"),
                            audioBitrate = audioBitrate,
                            videoQuality = videoQuality,
                            editConfig = editConfig,
                            customThumbnailUriString = obj.optString("customThumbnailUriString").takeIf { it.isNotBlank() },
                            playlistIndex = obj.optInt("playlistIndex", -1).takeIf { it > 0 },
                            status = status,
                            progressPercent = if (status == JobStatus.COMPLETED) 100f else 0f,
                            statusDetail = obj.optString("statusDetail", status.label),
                            outputUriString = obj.optString("outputUriString").takeIf { it.isNotBlank() },
                            outputDisplayLocation = obj.optString("outputDisplayLocation").takeIf { it.isNotBlank() },
                            fileSizeBytes = obj.optLong("fileSizeBytes", -1L).takeIf { it >= 0L },
                            errorCode = errCode,
                            errorMessage = obj.optString("errorMessage").takeIf { it.isNotBlank() },
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                            completedAtMillis = obj.optLong("completedAtMillis", -1L).takeIf { it >= 0L },
                            targetFileName = obj.optString("targetFileName").takeIf { it.isNotBlank() },
                            imageDownloadUrl = obj.optString("imageDownloadUrl").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHistory(jobs: List<DownloadJob>) {
        val terminalJobs = jobs.filter { it.status.isTerminal }.take(50)
        val array = JSONArray()
        for (job in terminalJobs) {
            val obj = JSONObject().apply {
                put("id", job.id)
                put("canonicalUrl", job.canonicalUrl)
                put("platform", job.platform.name)
                put("title", job.title)
                put("creator", job.creator)
                put("thumbnailUrl", job.thumbnailUrl ?: "")
                put("outputFormat", job.outputFormat.name)
                put("qualityLabel", job.qualityLabel)
                put("audioBitrate", job.audioBitrate?.name ?: "")
                put("videoFormatSelector", job.videoQuality?.formatSelector ?: "")
                put("videoHeight", job.videoQuality?.height ?: 0)
                put("videoEstimatedBytes", job.videoQuality?.estimatedBytes ?: -1L)
                put("videoHasNativeH264", job.videoQuality?.hasNativeH264 ?: true)
                put("editApplied", job.editConfig?.isApplied == true)
                put("editTrimStartMs", job.editConfig?.trimStartMs ?: 0L)
                put("editTrimEndMs", job.editConfig?.trimEndMs ?: 0L)
                put("editFadeInSec", job.editConfig?.fadeInSeconds ?: 0)
                put("editFadeOutSec", job.editConfig?.fadeOutSeconds ?: 0)
                put("editVolumePercent", job.editConfig?.volumePercent ?: 100)
                put("customThumbnailUriString", job.customThumbnailUriString ?: "")
                put("playlistIndex", job.playlistIndex ?: -1)
                put("status", job.status.name)
                put("statusDetail", job.statusDetail)
                put("outputUriString", job.outputUriString ?: "")
                put("outputDisplayLocation", job.outputDisplayLocation ?: "")
                put("fileSizeBytes", job.fileSizeBytes ?: -1L)
                put("errorCode", job.errorCode?.name ?: "")
                put("errorMessage", job.errorMessage ?: "")
                put("createdAtMillis", job.createdAtMillis)
                put("completedAtMillis", job.completedAtMillis ?: -1L)
                put("targetFileName", job.targetFileName ?: "")
                put("imageDownloadUrl", job.imageDownloadUrl ?: "")
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    private companion object {
        const val KEY_DARK_MODE = "pref_dark_mode"
        const val KEY_LANGUAGE = "pref_app_language"
        const val KEY_HISTORY = "pref_download_history"
    }
}
