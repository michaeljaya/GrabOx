package com.grabox.downloader.domain

import java.io.File

interface MediaEngine {
    fun setLanguage(language: AppLanguage) {}
    suspend fun ensureInitialized(): Result<Unit>
    suspend fun fetchPreview(
        canonicalUrl: String,
        platform: PlatformSource,
        bypassCache: Boolean = false
    ): Result<MediaPreview>
    suspend fun executeDownload(
        job: DownloadJob,
        workDir: File,
        onProgress: (progressPercent: Float, status: JobStatus, detail: String) -> Unit
    ): Result<File>
    fun cancelJob(jobId: String)
    fun cancelMetadataFetch()
    fun getExtractorVersion(): String?
    fun getEngineStatus(): EngineStatusInfo = EngineStatusInfo(ytDlpVersion = getExtractorVersion())
    suspend fun updateExtractor(): Result<String>
    suspend fun autoUpdateStableIfNeeded(): Result<Boolean>
}
