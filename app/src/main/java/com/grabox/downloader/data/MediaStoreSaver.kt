package com.grabox.downloader.data

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.grabox.downloader.domain.OutputFormat
import java.io.File
import java.io.IOException

data class SavedMediaResult(
    val contentUri: Uri,
    val displayLocation: String,
    val fileSizeBytes: Long
)

object MediaStoreSaver {

    private const val MIN_SAFETY_BUFFER_BYTES = 50L * 1024L * 1024L

    fun hasMinimumFreeSpace(context: Context, estimatedBytes: Long?): Boolean {
        val needed = (estimatedBytes ?: 0L) + MIN_SAFETY_BUFFER_BYTES
        val cacheAvailable = runCatching { StatFs(context.cacheDir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val extAvailable = runCatching {
            val extDir = Environment.getExternalStorageDirectory()
            if (extDir != null && extDir.exists()) StatFs(extDir.absolutePath).availableBytes else cacheAvailable
        }.getOrDefault(cacheAvailable)
        return minOf(cacheAvailable, extAvailable) >= needed
    }

    fun saveToDeviceMedia(
        context: Context,
        sourceFile: File,
        targetFileName: String,
        outputFormat: OutputFormat,
        mediaTitle: String = "",
        mediaArtist: String = ""
    ): SavedMediaResult {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            throw IOException("Berkas hasil konversi kosong atau tidak ditemukan.")
        }
        val safeFileName = File(targetFileName).name
            .takeIf { it.isNotBlank() && !it.contains("..") && it != "." }
            ?: throw IOException("Nama berkas tujuan tidak valid.")

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreQ(
                context = context,
                sourceFile = sourceFile,
                targetFileName = safeFileName,
                outputFormat = outputFormat,
                mediaTitle = mediaTitle,
                mediaArtist = mediaArtist
            )
        } else {
            saveLegacyPreQ(context, sourceFile, safeFileName, outputFormat)
        }
    }

    private fun saveViaMediaStoreQ(
        context: Context,
        sourceFile: File,
        targetFileName: String,
        outputFormat: OutputFormat,
        mediaTitle: String,
        mediaArtist: String
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val (collectionUri, relativeFolder) = when (outputFormat) {
            OutputFormat.MP3 -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/GrabOx"
            OutputFormat.MP4 -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/GrabOx"
            OutputFormat.JPG -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/GrabOx"
        }

        val dot = targetFileName.lastIndexOf('.')
        val stem = if (dot > 0) targetFileName.substring(0, dot) else targetFileName
        val ext = if (dot > 0) targetFileName.substring(dot) else ""

        var chosenName = targetFileName
        var itemUri: Uri? = null

        for (attempt in 0..12) {
            chosenName = when (attempt) {
                0 -> targetFileName
                in 1..10 -> "${stem}_($attempt)$ext"
                else -> "${stem}_${System.currentTimeMillis() % 100000}$ext"
            }
            val values = ContentValues().apply {
                val resolvedTitle = mediaTitle.ifBlank { stem }
                put(MediaStore.MediaColumns.DISPLAY_NAME, chosenName)
                put(MediaStore.MediaColumns.MIME_TYPE, outputFormat.mimeType)
                if (resolvedTitle.isNotBlank()) {
                    put(MediaStore.MediaColumns.TITLE, resolvedTitle)
                }
                if (outputFormat == OutputFormat.MP3) {
                    if (mediaArtist.isNotBlank()) {
                        put(MediaStore.Audio.AudioColumns.ARTIST, mediaArtist)
                    }
                    put(MediaStore.Audio.AudioColumns.ALBUM, resolvedTitle)
                    put(MediaStore.Audio.AudioColumns.IS_MUSIC, 1)
                } else if (outputFormat == OutputFormat.MP4 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mediaArtist.isNotBlank()) {
                    put(MediaStore.MediaColumns.ARTIST, mediaArtist)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativeFolder)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            itemUri = runCatching { resolver.insert(collectionUri, values) }.getOrNull()
            if (itemUri != null) break
        }

        val resolvedUri = itemUri
            ?: throw IOException("Gagal membuat entri MediaStore di $relativeFolder")

        try {
            resolver.openOutputStream(resolvedUri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IOException("Tidak dapat membuka aliran output MediaStore.")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(resolvedUri, publishValues, null, null)
                triggerMediaScanForPublishedUri(context, resolvedUri, outputFormat, relativeFolder, chosenName)
            }

            return SavedMediaResult(
                contentUri = resolvedUri,
                displayLocation = "$relativeFolder/$chosenName",
                fileSizeBytes = sourceFile.length()
            )
        } catch (e: Exception) {
            resolver.delete(resolvedUri, null, null)
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyPreQ(
        context: Context,
        sourceFile: File,
        targetFileName: String,
        outputFormat: OutputFormat
    ): SavedMediaResult {
        val baseDirType = when (outputFormat) {
            OutputFormat.MP3 -> Environment.DIRECTORY_MUSIC
            OutputFormat.MP4 -> Environment.DIRECTORY_MOVIES
            OutputFormat.JPG -> Environment.DIRECTORY_PICTURES
        }
        val baseDir = Environment.getExternalStoragePublicDirectory(baseDirType)
        val grabOxDir = File(baseDir, "GrabOx").apply { mkdirs() }
        val destination = uniqueDestination(grabOxDir, targetFileName)

        sourceFile.inputStream().use { input ->
            destination.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(destination.absolutePath),
            arrayOf(outputFormat.mimeType),
            null
        )

        val safeContentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destination)
        }.getOrElse { err ->
            throw IOException("Gagal membuat URI berkas aman untuk penyimpanan perangkat.", err)
        }

        return SavedMediaResult(
            contentUri = safeContentUri,
            displayLocation = "$baseDirType/GrabOx/${destination.name}",
            fileSizeBytes = destination.length()
        )
    }

    private fun uniqueDestination(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val stem = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$index$ext")
            index++
        }
        return candidate
    }

    @Suppress("DEPRECATION")
    private fun triggerMediaScanForPublishedUri(
        context: Context,
        contentUri: Uri,
        outputFormat: OutputFormat,
        relativeFolder: String,
        fileName: String
    ) {
        val queriedPath = runCatching {
            context.contentResolver.query(
                contentUri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()

        val fallbackFile = File(Environment.getExternalStoragePublicDirectory(relativeFolder), fileName)
        val scanPath = queriedPath?.takeIf { it.isNotBlank() && File(it).exists() }
            ?: fallbackFile.takeIf { it.exists() }?.absolutePath
            ?: return

        MediaScannerConnection.scanFile(
            context,
            arrayOf(scanPath),
            arrayOf(outputFormat.mimeType),
            null
        )
    }
}
