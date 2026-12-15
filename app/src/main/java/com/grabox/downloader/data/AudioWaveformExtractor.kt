package com.grabox.downloader.data

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.grabox.downloader.domain.WaveformState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Extracts real audio amplitude waveform peaks from HTTPS preview audio/video streams
 * using Android's MediaExtractor + MediaCodec over the OS network security configuration.
 */
object AudioWaveformExtractor {

    const val DEFAULT_BIN_COUNT = 64
    private const val MAX_EXTRACT_WALL_MS = 8_000L
    private const val MAX_WAVEFORM_DOWNLOAD_BYTES = 2L * 1024L * 1024L
    private const val SHORT_AUDIO_MAX_DURATION_US = 45_000_000L // cache <= 45s audio locally; longer streams split across parallel workers
    private const val SEEK_SAMPLE_WINDOWS = 32
    private const val PARALLEL_WAVEFORM_WORKERS = 4
    private const val HLS_SAMPLE_WINDOWS = 16
    private const val MAX_PLAYLIST_BYTES = 262_144
    private const val RANGE_PAGE_SIZE = 65_536
    private const val MAX_CACHED_RANGE_PAGES = 128
    private val ipv4Regex = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
    private val controlCharRegex = Regex("""[\r\n\u0000-\u001F]""")
    private val contentRangeTotalRegex = Regex("""^bytes\s+\d+-\d+/(\d+)$""", RegexOption.IGNORE_CASE)

    suspend fun extractWaveform(
        streamUrl: String?,
        headers: Map<String, String>,
        expectedDurationMs: Long,
        preferSeekSampling: Boolean,
        cacheDir: File? = null,
        binCount: Int = DEFAULT_BIN_COUNT
    ): WaveformState = withContext(Dispatchers.IO) {
        val targetUrl = streamUrl?.trim()
        if (!isSafeHttpsStreamUrl(targetUrl)) {
            return@withContext WaveformState.Unavailable
        }
        val safeUrl = targetUrl!!
        val safeHeaders = sanitizeHeaders(headers)
        val count = binCount.coerceIn(16, 128)
        val deadlineMs = System.currentTimeMillis() + MAX_EXTRACT_WALL_MS

        return@withContext runCatching {
            val startedMs = System.currentTimeMillis()
            val state = if (safeUrl.contains(".m3u8", ignoreCase = true)) {
                extractFromHlsPlaylist(safeUrl, safeHeaders, count, deadlineMs)
            } else {
                extractFromMediaContainer(
                    streamUrl = safeUrl,
                    headers = safeHeaders,
                    expectedDurationUs = (expectedDurationMs.coerceAtLeast(0L) * 1000L),
                    preferSeekSampling = preferSeekSampling,
                    cacheDir = cacheDir,
                    binCount = count,
                    deadlineMs = deadlineMs
                )
            }
            Log.d(
                "GrabOxWave",
                "Extracted in ${System.currentTimeMillis() - startedMs}ms ready=${state is WaveformState.Ready}"
            )
            state
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            WaveformState.Unavailable
        }
    }

    private suspend fun extractFromMediaContainer(
        streamUrl: String,
        headers: Map<String, String>,
        expectedDurationUs: Long,
        preferSeekSampling: Boolean,
        cacheDir: File?,
        binCount: Int,
        deadlineMs: Long
    ): WaveformState {
        var localAudioFile: File? = null
        var rangeSource: PagedHttpMediaDataSource? = null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (!preferSeekSampling && cacheDir != null &&
                expectedDurationUs in 1L..SHORT_AUDIO_MAX_DURATION_US
            ) {
                localAudioFile = downloadBoundedAudioToTemp(
                    urlString = streamUrl,
                    headers = headers,
                    cacheDir = cacheDir,
                    deadlineMs = System.currentTimeMillis() + 3_000L
                )
            }

            if (localAudioFile != null && localAudioFile.exists() && localAudioFile.length() > 0L) {
                extractor.setDataSource(localAudioFile.absolutePath)
            } else {
                // Fast paged HTTP Range MediaDataSource avoids Android MediaHTTPConnection's ~6s open stall
                rangeSource = PagedHttpMediaDataSource.open(streamUrl, headers)
                if (rangeSource != null) {
                    extractor.setDataSource(rangeSource)
                } else {
                    extractor.setDataSource(streamUrl, headers)
                }
            }

            val audioTrackIndex = findAudioTrackIndex(extractor)
            if (audioTrackIndex < 0) {
                return WaveformState.Ready(
                    peaks = List(binCount) { 0.05f },
                    isRealAudio = true,
                    hasAudio = false
                )
            }

            extractor.selectTrack(audioTrackIndex)
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: return WaveformState.Unavailable
            val containerDurUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
            } else {
                0L
            }
            val durationUs = max(containerDurUs, expectedDurationUs)

            val decodeDeadlineMs = minOf(deadlineMs, System.currentTimeMillis() + MAX_EXTRACT_WALL_MS)
            val shouldUseContinuous = localAudioFile != null ||
                durationUs <= 0L ||
                (!preferSeekSampling && durationUs <= SHORT_AUDIO_MAX_DURATION_US)

            if (shouldUseContinuous) {
                codec = MediaCodec.createDecoderByType(mime)
                codec.configure(format, null, null, 0)
                codec.start()
                return decodeContinuously(
                    extractor = extractor,
                    codec = codec,
                    durationUs = durationUs,
                    binCount = binCount,
                    deadlineMs = decodeDeadlineMs
                )
            }

            val seekSamples = decodeBySeekWindowsParallel(
                streamUrl = streamUrl,
                headers = headers,
                rangeSource = rangeSource,
                primaryExtractor = extractor,
                primaryFormat = format,
                mime = mime,
                durationUs = durationUs,
                binCount = binCount,
                deadlineMs = decodeDeadlineMs
            )
            if (seekSamples is WaveformState.Ready) {
                runCatching {
                    val vCount = seekSamples.peaks.size
                    val tailFlat = seekSamples.peaks.takeLast(8).distinct().size
                    Log.d(
                        "GrabOxWave",
                        "Container stats durUs=$durationUs containerDurUs=$containerDurUs size=${rangeSource?.size ?: -1L} full=${seekSamples.hasFullCoverage} bins=$vCount tailDistinct=$tailFlat"
                    )
                }
            }
            return seekSamples
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { rangeSource?.close() }
            runCatching { localAudioFile?.delete() }
        }
    }

    private suspend fun downloadBoundedAudioToTemp(
        urlString: String,
        headers: Map<String, String>,
        cacheDir: File,
        deadlineMs: Long
    ): File? {
        val waveDir = File(cacheDir, "grabox_wave").apply { mkdirs() }
        val tempFile = File(waveDir, "wave_${System.nanoTime()}.tmp")
        var current = urlString
        var conn: HttpURLConnection? = null
        return try {
            repeat(4) { hop ->
                currentCoroutineContext().ensureActive()
                if (!isSafeHttpsStreamUrl(current) || System.currentTimeMillis() >= deadlineMs) {
                    tempFile.delete()
                    return null
                }
                val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    for ((k, v) in headers) {
                        setRequestProperty(k, v)
                    }
                }
                conn = connection
                val code = connection.responseCode
                if (code in 300..399 && hop < 3) {
                    val loc = connection.getHeaderField("Location").orEmpty()
                    connection.disconnect()
                    if (loc.isBlank()) {
                        tempFile.delete()
                        return null
                    }
                    current = URI(current).resolve(loc).toString()
                } else if (code in 200..299) {
                    val contentLen = connection.contentLengthLong
                    Log.i("GrabOxWave", "HTTP $code contentLen=$contentLen")
                    if (contentLen > MAX_WAVEFORM_DOWNLOAD_BYTES) {
                        connection.disconnect()
                        tempFile.delete()
                        return null
                    }
                    BufferedInputStream(connection.inputStream, 32 * 1024).use { input ->
                        tempFile.outputStream().use { out ->
                            val buf = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                if (System.currentTimeMillis() >= deadlineMs) {
                                    tempFile.delete()
                                    return null
                                }
                                val read = input.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > MAX_WAVEFORM_DOWNLOAD_BYTES) {
                                    tempFile.delete()
                                    return null
                                }
                                out.write(buf, 0, read)
                            }
                        }
                    }
                    return if (tempFile.exists() && tempFile.length() > 0L) tempFile else {
                        tempFile.delete()
                        null
                    }
                } else {
                    Log.i("GrabOxWave", "HTTP fail code=$code")
                    connection.disconnect()
                    tempFile.delete()
                    return null
                }
            }
            tempFile.delete()
            null
        } catch (e: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw e
        } catch (err: Throwable) {
            Log.i("GrabOxWave", "downloadBoundedAudioToTemp err=${err::class.simpleName}:${err.message}")
            tempFile.delete()
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private suspend fun decodeContinuously(
        extractor: MediaExtractor,
        codec: MediaCodec,
        durationUs: Long,
        binCount: Int,
        deadlineMs: Long
    ): WaveformState {
        val sumSq = DoubleArray(binCount)
        val counts = IntArray(binCount)
        val peaks = FloatArray(binCount)
        val visited = BooleanArray(binCount)
        val dynamicRms = if (durationUs <= 0L) ArrayList<Double>(256) else null
        val dynamicPeaks = if (durationUs <= 0L) ArrayList<Float>(256) else null

        val info = MediaCodec.BufferInfo()
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
        var inputDone = false
        var outputDone = false
        var iterationGuard = 0
        var lastPtsUs = 0L

        while (!outputDone && iterationGuard < 60_000) {
            currentCoroutineContext().ensureActive()
            if (System.currentTimeMillis() >= deadlineMs) break
            iterationGuard++

            var madeProgress = false
            var fedCount = 0
            while (!inputDone && fedCount < 4) {
                val inIdx = codec.dequeueInputBuffer(0L)
                if (inIdx < 0) break
                val inBuf = codec.getInputBuffer(inIdx) ?: break
                val sampleSize = extractor.readSampleData(inBuf, 0)
                if (sampleSize < 0) {
                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    inputDone = true
                } else {
                    val pts = extractor.sampleTime.coerceAtLeast(0L)
                    lastPtsUs = max(lastPtsUs, pts)
                    codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                    extractor.advance()
                }
                fedCount++
                madeProgress = true
            }

            var outIdx = codec.dequeueOutputBuffer(info, if (madeProgress) 0L else 1_500L)
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = codec.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = runCatching {
                            outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                    }
                } else if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val stats = measurePcmBuffer(outBuf, info.size, pcmEncoding, strideSamples = 4)
                        if (stats.sampleCount > 0) {
                            val frameRms = sqrt(stats.sumSquares / stats.sampleCount)
                            if (durationUs > 0L) {
                                val bin = ((info.presentationTimeUs.coerceAtLeast(0L) * binCount) / durationUs)
                                    .toInt()
                                    .coerceIn(0, binCount - 1)
                                sumSq[bin] += stats.sumSquares
                                counts[bin] += stats.sampleCount
                                peaks[bin] = max(peaks[bin], stats.maxAbs)
                                visited[bin] = true
                            } else {
                                dynamicRms?.add(frameRms)
                                dynamicPeaks?.add(stats.maxAbs)
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                        break
                    }
                }
                if (System.currentTimeMillis() >= deadlineMs) break
                outIdx = codec.dequeueOutputBuffer(info, 0L)
            }
        }

        if (durationUs <= 0L && dynamicRms != null && dynamicPeaks != null) {
            if (dynamicRms.isEmpty()) return WaveformState.Unavailable
            return WaveformState.Ready(
                peaks = bucketDynamicSamples(dynamicRms, dynamicPeaks, binCount),
                isRealAudio = true,
                hasAudio = true
            )
        }

        val visitedCount = visited.count { it }
        if (visitedCount == 0) return WaveformState.Unavailable
        val rmsArray = DoubleArray(binCount) { i ->
            if (counts[i] > 0) sqrt(sumSq[i] / counts[i]) else 0.0
        }
        return WaveformState.Ready(
            peaks = normalizeWaveformBins(rmsArray, peaks, visited, binCount),
            isRealAudio = true,
            hasAudio = true
        )
    }

    private suspend fun decodeBySeekWindowsParallel(
        streamUrl: String,
        headers: Map<String, String>,
        rangeSource: PagedHttpMediaDataSource?,
        primaryExtractor: MediaExtractor,
        primaryFormat: MediaFormat,
        mime: String,
        durationUs: Long,
        binCount: Int,
        deadlineMs: Long
    ): WaveformState = coroutineScope {
        val windows = minOf(SEEK_SAMPLE_WINDOWS, binCount)
        val windowOrder = interleavedIndices(windows)
        val workerCount = minOf(PARALLEL_WAVEFORM_WORKERS, windowOrder.size.coerceAtLeast(1))
        val buckets = List(workerCount) { SeekSampleBucket.empty(binCount) }
        val timeoutBudgetMs = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1_200L)

        (0 until workerCount).map { workerId ->
            val assignedWindows = windowOrder.filterIndexed { idx, _ -> idx % workerCount == workerId }
            val workerBucket = buckets[workerId]
            async(Dispatchers.IO) {
                withTimeoutOrNull(timeoutBudgetMs) {
                    if (workerId == 0) {
                        decodeWindowSubsetWithPrimary(
                            extractor = primaryExtractor,
                            format = primaryFormat,
                            mime = mime,
                            windowIndices = assignedWindows,
                            totalWindows = windows,
                            durationUs = durationUs,
                            binCount = binCount,
                            deadlineMs = deadlineMs,
                            bucket = workerBucket
                        )
                    } else {
                        decodeWindowSubsetDedicated(
                            streamUrl = streamUrl,
                            headers = headers,
                            rangeSource = rangeSource,
                            windowIndices = assignedWindows,
                            totalWindows = windows,
                            durationUs = durationUs,
                            binCount = binCount,
                            deadlineMs = deadlineMs,
                            bucket = workerBucket
                        )
                    }
                }
            }
        }.awaitAll()

        finalizeSeekBuckets(buckets, binCount)
    }

    private suspend fun decodeWindowSubsetDedicated(
        streamUrl: String,
        headers: Map<String, String>,
        rangeSource: PagedHttpMediaDataSource?,
        windowIndices: List<Int>,
        totalWindows: Int,
        durationUs: Long,
        binCount: Int,
        deadlineMs: Long,
        bucket: SeekSampleBucket
    ) {
        if (windowIndices.isEmpty()) return
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (rangeSource != null) {
                extractor.setDataSource(rangeSource)
            } else {
                extractor.setDataSource(streamUrl, headers)
            }
            val audioTrack = findAudioTrackIndex(extractor)
            if (audioTrack < 0) return
            extractor.selectTrack(audioTrack)
            val fmt = extractor.getTrackFormat(audioTrack)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(fmt, null, null, 0)
            codec.start()
            decodeWindowList(extractor, codec, windowIndices, totalWindows, durationUs, binCount, deadlineMs, bucket)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun decodeWindowSubsetWithPrimary(
        extractor: MediaExtractor,
        format: MediaFormat,
        mime: String,
        windowIndices: List<Int>,
        totalWindows: Int,
        durationUs: Long,
        binCount: Int,
        deadlineMs: Long,
        bucket: SeekSampleBucket
    ) {
        if (windowIndices.isEmpty()) return
        var codec: MediaCodec? = null
        try {
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            decodeWindowList(extractor, codec, windowIndices, totalWindows, durationUs, binCount, deadlineMs, bucket)
        } catch (err: Throwable) {
            if (err is kotlinx.coroutines.CancellationException) throw err
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
        }
    }

    private suspend fun decodeWindowList(
        extractor: MediaExtractor,
        codec: MediaCodec,
        windowIndices: List<Int>,
        totalWindows: Int,
        durationUs: Long,
        binCount: Int,
        deadlineMs: Long,
        bucket: SeekSampleBucket
    ) {
        val info = MediaCodec.BufferInfo()
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        for ((stepIdx, w) in windowIndices.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (System.currentTimeMillis() >= deadlineMs && stepIdx >= 1) break

            val frac = (w + 0.5) / totalWindows.toDouble()
            val seekTargetUs = (frac * durationUs).toLong().coerceIn(0L, (durationUs - 50_000L).coerceAtLeast(0L))
            val targetBin = (frac * binCount).toInt().coerceIn(0, binCount - 1)

            extractor.seekTo(seekTargetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec.flush()

            val windowDeadlineMs = minOf(deadlineMs, System.currentTimeMillis() + 900L)
            var packetsQueued = 0
            var framesDecoded = 0
            var loops = 0
            while (framesDecoded < 2 && loops < 72) {
                currentCoroutineContext().ensureActive()
                if (System.currentTimeMillis() >= windowDeadlineMs && stepIdx >= 1) break
                loops++

                var fed = 0
                while (packetsQueued < 6 && fed < 4) {
                    val inIdx = codec.dequeueInputBuffer(0L)
                    if (inIdx < 0) break
                    val inBuf = codec.getInputBuffer(inIdx) ?: break
                    val sz = extractor.readSampleData(inBuf, 0)
                    if (sz < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        packetsQueued = 6
                    } else {
                        codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime.coerceAtLeast(0L), 0)
                        extractor.advance()
                        packetsQueued++
                    }
                    fed++
                }

                var outIdx = codec.dequeueOutputBuffer(info, if (fed > 0) 0L else 8_000L)
                while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = runCatching {
                                outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                        }
                    } else if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val stats = measurePcmBuffer(outBuf, info.size, pcmEncoding, strideSamples = 2)
                            if (stats.sampleCount > 0) {
                                bucket.accumulate(targetBin, stats)
                                framesDecoded++
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            framesDecoded = 6
                            break
                        }
                    }
                    outIdx = codec.dequeueOutputBuffer(info, 0L)
                }
            }
        }
    }

    internal fun finalizeSeekBuckets(buckets: List<SeekSampleBucket>, binCount: Int): WaveformState {
        val merged = mergeSeekSampleBuckets(buckets, binCount)
        if (merged.visited.none { it }) return WaveformState.Unavailable
        val rmsArray = DoubleArray(binCount) { i ->
            if (merged.counts[i] > 0) sqrt(merged.sumSq[i] / merged.counts[i]) else 0.0
        }
        val visitedCount = merged.visited.count { it }
        val firstVisitedBin = merged.visited.indexOfFirst { it }
        val lastVisitedBin = merged.visited.indexOfLast { it }
        val hasFullCoverage = lastVisitedBin >= (binCount * 3) / 4 &&
            firstVisitedBin <= binCount / 4 &&
            visitedCount >= 6
        return WaveformState.Ready(
            peaks = normalizeWaveformBins(rmsArray, merged.peaks, merged.visited, binCount),
            isRealAudio = true,
            hasAudio = true,
            hasFullCoverage = hasFullCoverage
        )
    }

    private suspend fun extractFromHlsPlaylist(
        playlistUrl: String,
        headers: Map<String, String>,
        binCount: Int,
        deadlineMs: Long
    ): WaveformState {
        var resolvedUrl = playlistUrl
        var playlistBody = fetchPlaylistText(resolvedUrl, headers) ?: return WaveformState.Unavailable
        var segmentUrls = parseHlsMediaSegmentUrls(playlistBody, resolvedUrl)

        if (playlistBody.contains("#EXT-X-STREAM-INF")) {
            val variantUrl = parseFirstHlsVariantUrl(playlistBody, resolvedUrl) ?: return WaveformState.Unavailable
            resolvedUrl = variantUrl
            playlistBody = fetchPlaylistText(resolvedUrl, headers) ?: return WaveformState.Unavailable
            segmentUrls = parseHlsMediaSegmentUrls(playlistBody, resolvedUrl)
        }

        if (segmentUrls.isEmpty()) return WaveformState.Unavailable
        val sampleCount = minOf(HLS_SAMPLE_WINDOWS, segmentUrls.size)
        val workerCount = minOf(PARALLEL_WAVEFORM_WORKERS, sampleCount.coerceAtLeast(1))
        val buckets = coroutineScope {
            (0 until workerCount).map { workerId ->
                async(Dispatchers.IO) {
                    val bucket = SeekSampleBucket.empty(binCount)
                    for (i in workerId until sampleCount step workerCount) {
                        currentCoroutineContext().ensureActive()
                        if (System.currentTimeMillis() >= deadlineMs && i >= workerCount) break
                        val segIdx = if (sampleCount == 1) 0 else ((i.toDouble() / (sampleCount - 1)) * (segmentUrls.size - 1)).toInt()
                        val segUrl = segmentUrls[segIdx]
                        val targetBin = if (sampleCount == 1) binCount / 2 else ((i + 0.5) / sampleCount * binCount).toInt().coerceIn(0, binCount - 1)
                        val stats = sampleFirstAudioOfSegment(segUrl, headers)
                        if (stats != null && stats.sampleCount > 0) {
                            bucket.accumulate(targetBin, stats)
                        }
                    }
                    bucket
                }
            }.awaitAll()
        }

        return finalizeSeekBuckets(buckets, binCount)
    }

    private fun sampleFirstAudioOfSegment(segmentUrl: String, headers: Map<String, String>): PcmStats? {
        if (!isSafeHttpsStreamUrl(segmentUrl)) return null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(segmentUrl, headers)
            val trackIdx = findAudioTrackIndex(extractor)
            if (trackIdx < 0) return null
            extractor.selectTrack(trackIdx)
            val format = extractor.getTrackFormat(trackIdx)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }
            val info = MediaCodec.BufferInfo()
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT
            var totalSq = 0.0
            var totalCount = 0
            var maxPeak = 0f
            var packets = 0
            var decoded = 0
            var guard = 0
            while (decoded < 6 && guard < 36) {
                guard++
                if (packets < 6) {
                    val inIdx = codec.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sz = extractor.readSampleData(inBuf, 0)
                            if (sz < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                packets = 6
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime.coerceAtLeast(0L), 0)
                                extractor.advance()
                                packets++
                            }
                        }
                    }
                }
                var outIdx = codec.dequeueOutputBuffer(info, 8_000L)
                while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val fmt = codec.outputFormat
                        if (fmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            pcmEncoding = runCatching {
                                fmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }.getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
                        }
                    } else if (outIdx >= 0) {
                        val buf = codec.getOutputBuffer(outIdx)
                        if (buf != null && info.size > 0) {
                            buf.position(info.offset)
                            buf.limit(info.offset + info.size)
                            val stats = measurePcmBuffer(buf, info.size, pcmEncoding, strideSamples = 2)
                            totalSq += stats.sumSquares
                            totalCount += stats.sampleCount
                            maxPeak = max(maxPeak, stats.maxAbs)
                            decoded++
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decoded = 6
                            break
                        }
                    }
                    outIdx = codec.dequeueOutputBuffer(info, 0L)
                }
            }
            if (totalCount > 0) PcmStats(totalSq, totalCount, maxPeak) else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun fetchPlaylistText(urlString: String, headers: Map<String, String>): String? {
        if (!isSafeHttpsStreamUrl(urlString)) return null
        var current = urlString
        return runCatching {
            repeat(4) { hop ->
                if (!isSafeHttpsStreamUrl(current)) return@runCatching null
                val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    for ((k, v) in headers) {
                        setRequestProperty(k, v)
                    }
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399 && hop < 3) {
                        val loc = conn.getHeaderField("Location").orEmpty()
                        if (loc.isBlank()) return@runCatching null
                        current = URI(current).resolve(loc).toString()
                    } else if (code in 200..299) {
                        val sb = StringBuilder()
                        BufferedReader(InputStreamReader(conn.inputStream)).use { br ->
                            var readChars = 0
                            while (readChars < MAX_PLAYLIST_BYTES) {
                                val line = br.readLine() ?: break
                                sb.append(line).append('\n')
                                readChars += line.length + 1
                            }
                        }
                        return@runCatching sb.toString()
                    } else {
                        return@runCatching null
                    }
                } finally {
                    conn.disconnect()
                }
            }
            null
        }.getOrNull()
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    internal data class PcmStats(
        val sumSquares: Double,
        val sampleCount: Int,
        val maxAbs: Float
    )

    internal class SeekSampleBucket(
        val sumSq: DoubleArray,
        val counts: IntArray,
        val peaks: FloatArray,
        val visited: BooleanArray
    ) {
        fun accumulate(bin: Int, stats: PcmStats) {
            if (bin !in sumSq.indices || stats.sampleCount <= 0) return
            sumSq[bin] += stats.sumSquares
            counts[bin] += stats.sampleCount
            peaks[bin] = max(peaks[bin], stats.maxAbs)
            visited[bin] = true
        }

        companion object {
            fun empty(binCount: Int): SeekSampleBucket = SeekSampleBucket(
                sumSq = DoubleArray(binCount),
                counts = IntArray(binCount),
                peaks = FloatArray(binCount),
                visited = BooleanArray(binCount)
            )
        }
    }

    internal fun mergeSeekSampleBuckets(buckets: List<SeekSampleBucket>, binCount: Int): SeekSampleBucket {
        val merged = SeekSampleBucket.empty(binCount)
        for (bucket in buckets) {
            val limit = minOf(binCount, bucket.sumSq.size)
            for (i in 0 until limit) {
                if (!bucket.visited[i]) continue
                merged.sumSq[i] += bucket.sumSq[i]
                merged.counts[i] += bucket.counts[i]
                merged.peaks[i] = max(merged.peaks[i], bucket.peaks[i])
                merged.visited[i] = true
            }
        }
        return merged
    }

    internal fun measurePcmBuffer(
        buffer: ByteBuffer,
        byteCount: Int,
        pcmEncoding: Int = AudioFormat.ENCODING_PCM_16BIT,
        strideSamples: Int = 4
    ): PcmStats {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val safeStride = strideSamples.coerceAtLeast(1)
        var sumSq = 0.0
        var count = 0
        var maxAbs = 0f

        if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val totalFloats = minOf(byteCount / 4, dup.remaining() / 4)
            var idx = 0
            while (idx < totalFloats) {
                val sample = dup.getFloat(dup.position() + idx * 4)
                val clean = if (sample.isNaN()) 0f else sample.coerceIn(-1f, 1f)
                val a = abs(clean)
                sumSq += clean.toDouble() * clean.toDouble()
                if (a > maxAbs) maxAbs = a
                count++
                idx += safeStride
            }
        } else {
            val totalShorts = minOf(byteCount / 2, dup.remaining() / 2)
            var idx = 0
            while (idx < totalShorts) {
                val sample = dup.getShort(dup.position() + idx * 2) / 32768.0
                val a = abs(sample).toFloat()
                sumSq += sample * sample
                if (a > maxAbs) maxAbs = a
                count++
                idx += safeStride
            }
        }
        return PcmStats(sumSq, count, maxAbs)
    }

    internal fun isSafeHttpsStreamUrl(url: String?): Boolean {
        val trimmed = url?.trim() ?: return false
        if (!trimmed.startsWith("https://")) return false
        if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) return false
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host.isBlank() ||
            host == "localhost" ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".arpa") ||
            ipv4Regex.matches(host) ||
            host.contains(":")
        ) {
            return false
        }
        return true
    }

    internal fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> {
        if (headers.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, String>(headers.size)
        for ((k, v) in headers) {
            val cleanKey = controlCharRegex.replace(k, "").trim()
            val cleanVal = controlCharRegex.replace(v, "").trim()
            if (cleanKey.isNotEmpty() && cleanVal.isNotEmpty()) {
                result[cleanKey] = cleanVal
            }
        }
        return result
    }

    internal fun parseFirstHlsVariantUrl(playlistBody: String, baseUrl: String): String? {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return null
        val lines = playlistBody.lineSequence().map { it.trim() }.toList()
        var expectUri = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF")) {
                expectUri = true
                continue
            }
            if (expectUri && line.isNotEmpty() && !line.startsWith("#")) {
                val resolved = runCatching { baseUri.resolve(line).toString() }.getOrNull()
                if (isSafeHttpsStreamUrl(resolved)) return resolved
                expectUri = false
            }
        }
        return null
    }

    internal fun parseHlsMediaSegmentUrls(playlistBody: String, baseUrl: String): List<String> {
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return emptyList()
        return playlistBody.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { seg ->
                runCatching { baseUri.resolve(seg).toString() }
                    .getOrNull()
                    ?.takeIf { isSafeHttpsStreamUrl(it) }
            }
            .toList()
    }

    internal fun bucketDynamicSamples(
        rmsSamples: List<Double>,
        peakSamples: List<Float>,
        binCount: Int
    ): List<Float> {
        val outRms = DoubleArray(binCount)
        val outCounts = IntArray(binCount)
        val outPeaks = FloatArray(binCount)
        val n = rmsSamples.size.coerceAtLeast(1)
        for (i in rmsSamples.indices) {
            val bin = ((i.toLong() * binCount) / n).toInt().coerceIn(0, binCount - 1)
            outRms[bin] += rmsSamples[i]
            outCounts[bin]++
            outPeaks[bin] = max(outPeaks[bin], peakSamples.getOrElse(i) { 0f })
        }
        val avgRms = DoubleArray(binCount) { b ->
            if (outCounts[b] > 0) outRms[b] / outCounts[b] else 0.0
        }
        val visited = BooleanArray(binCount) { b -> outCounts[b] > 0 }
        return normalizeWaveformBins(avgRms, outPeaks, visited, binCount)
    }

    internal fun normalizeWaveformBins(
        rmsValues: DoubleArray,
        peakValues: FloatArray,
        visitedBins: BooleanArray? = null,
        binCount: Int = rmsValues.size
    ): List<Float> {
        val raw = DoubleArray(binCount) { i ->
            val r = rmsValues.getOrElse(i) { 0.0 }.coerceAtLeast(0.0)
            val p = peakValues.getOrElse(i) { 0f }.toDouble().coerceAtLeast(0.0)
            0.70 * r + 0.30 * p
        }

        if (visitedBins != null) {
            val visitedIndices = (0 until binCount).filter { visitedBins.getOrElse(it) { true } }
            if (visitedIndices.isEmpty()) {
                return List(binCount) { 0.06f }
            }
            for (i in 0 until binCount) {
                if (!visitedBins.getOrElse(i) { true }) {
                    val left = visitedIndices.lastOrNull { it < i }
                    val right = visitedIndices.firstOrNull { it > i }
                    raw[i] = when {
                        left != null && right != null -> {
                            val t = (i - left).toDouble() / (right - left).toDouble()
                            raw[left] * (1.0 - t) + raw[right] * t
                        }
                        left != null -> raw[left]
                        else -> raw[right!!]
                    }
                }
            }
        }

        val maxPositive = raw.maxOrNull()?.coerceAtLeast(1e-4) ?: return List(binCount) { 0.06f }
        if (maxPositive <= 1e-4 && raw.all { it <= 1e-5 }) {
            return List(binCount) { 0.06f }
        }
        val scale = maxPositive

        return List(binCount) { i ->
            val ratio = (raw[i] / scale).coerceIn(0.0, 1.0)
            val shaped = ratio.pow(0.72)
            (0.06f + 0.94f * shaped.toFloat()).coerceIn(0.06f, 1.0f)
        }
    }

    internal fun parseContentRangeTotalBytes(contentRange: String?): Long {
        val raw = contentRange?.trim() ?: return -1L
        val m = contentRangeTotalRegex.matchEntire(raw) ?: return -1L
        return m.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: -1L
    }

    internal fun shouldStripCredentialHeaderOnRedirect(fromUrl: String, toUrl: String): Boolean {
        val h1 = runCatching { URI(fromUrl).host?.lowercase()?.trimEnd('.') }.getOrNull().orEmpty()
        val h2 = runCatching { URI(toUrl).host?.lowercase()?.trimEnd('.') }.getOrNull().orEmpty()
        if (h1.isBlank() || h2.isBlank()) return true
        return h1 != h2
    }

    private class PagedHttpMediaDataSource private constructor(
        @Volatile private var resolvedUrl: String,
        private val headers: Map<String, String>,
        private val totalSize: Long,
        firstPageBytes: ByteArray
    ) : MediaDataSource() {

        private val closed = AtomicBoolean(false)
        private val pages = ConcurrentHashMap<Long, ByteArray>()
        private val pageLocks = ConcurrentHashMap<Long, Any>()
        private val evictLock = Any()
        private val pageOrder = ArrayDeque<Long>()

        init {
            pages[0L] = firstPageBytes
        }

        override fun getSize(): Long = totalSize

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (closed.get() || position < 0L || position >= totalSize) return -1
            if (size <= 0 || offset < 0 || offset >= buffer.size) return 0
            val toRead = minOf(size.toLong(), totalSize - position, (buffer.size - offset).toLong()).toInt()
            if (toRead <= 0) return 0

            var copied = 0
            while (copied < toRead && !closed.get()) {
                val absPos = position + copied
                val pageIdx = absPos / RANGE_PAGE_SIZE
                val pageStart = pageIdx * RANGE_PAGE_SIZE
                val pageData = getOrFetchPage(pageIdx) ?: break
                val inPageOffset = (absPos - pageStart).toInt()
                if (inPageOffset < 0 || inPageOffset >= pageData.size) break
                val chunk = minOf(toRead - copied, pageData.size - inPageOffset)
                if (chunk <= 0) break
                System.arraycopy(pageData, inPageOffset, buffer, offset + copied, chunk)
                copied += chunk
            }
            return if (copied > 0) copied else -1
        }

        override fun close() {
            if (closed.compareAndSet(false, true)) {
                pages.clear()
                pageLocks.clear()
                synchronized(evictLock) {
                    pageOrder.clear()
                }
            }
        }

        private fun getOrFetchPage(pageIdx: Long): ByteArray? {
            if (closed.get()) return null
            pages[pageIdx]?.let { return it }
            val lock = pageLocks.computeIfAbsent(pageIdx) { Any() }
            synchronized(lock) {
                if (closed.get()) return null
                pages[pageIdx]?.let { return it }
                val startByte = pageIdx * RANGE_PAGE_SIZE
                if (startByte >= totalSize) return null
                val endByte = minOf(totalSize - 1L, startByte + RANGE_PAGE_SIZE - 1L)
                val expectedLen = (endByte - startByte + 1L).toInt()
                val fetched = fetchByteRange(startByte, endByte, expectedLen) ?: return null
                pages[pageIdx] = fetched
                if (pageIdx != 0L && (totalSize - 1L) / RANGE_PAGE_SIZE != pageIdx) {
                    synchronized(evictLock) {
                        pageOrder.addLast(pageIdx)
                        while (pageOrder.size > MAX_CACHED_RANGE_PAGES) {
                            val oldest = pageOrder.removeFirst()
                            pages.remove(oldest)
                        }
                    }
                }
                return fetched
            }
        }

        private fun fetchByteRange(startByte: Long, endByte: Long, expectedLen: Int): ByteArray? {
            var currentUrl = resolvedUrl
            var activeHeaders = headers
            val out = ByteArrayOutputStream(expectedLen.coerceAtLeast(1024))
            var cursor = startByte
            var retries = 0

            while (cursor <= endByte && retries < 3 && !closed.get()) {
                val res = executeRangeGet(currentUrl, activeHeaders, cursor, endByte)
                if (res == null) {
                    retries++
                    continue
                }
                currentUrl = res.finalUrl
                resolvedUrl = res.finalUrl
                activeHeaders = res.effectiveHeaders
                if (res.bytes.isEmpty()) {
                    retries++
                    continue
                }
                out.write(res.bytes)
                cursor += res.bytes.size
            }

            val combined = out.toByteArray()
            return if (combined.size >= expectedLen) combined else null
        }

        companion object {
            private data class RangeResponse(
                val finalUrl: String,
                val effectiveHeaders: Map<String, String>,
                val totalSize: Long,
                val bytes: ByteArray
            )

            private fun executeRangeGet(
                urlString: String,
                headers: Map<String, String>,
                startByte: Long,
                endByte: Long
            ): RangeResponse? {
                var current = urlString
                var currentHeaders = headers
                return runCatching {
                    repeat(4) { hop ->
                        if (!isSafeHttpsStreamUrl(current)) return@runCatching null
                        val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = false
                            connectTimeout = 5_000
                            readTimeout = 6_000
                            setRequestProperty("Range", "bytes=$startByte-$endByte")
                            setRequestProperty("Accept-Encoding", "identity")
                            for ((k, v) in currentHeaders) {
                                if (!k.equals("Range", ignoreCase = true) &&
                                    !k.equals("Accept-Encoding", ignoreCase = true)
                                ) {
                                    setRequestProperty(k, v)
                                }
                            }
                        }
                        try {
                            val code = conn.responseCode
                            if (code in 300..399 && hop < 3) {
                                val loc = conn.getHeaderField("Location").orEmpty()
                                if (loc.isBlank()) return@runCatching null
                                val nextUrl = URI(current).resolve(loc).toString()
                                if (shouldStripCredentialHeaderOnRedirect(current, nextUrl)) {
                                    currentHeaders = currentHeaders.filterKeys { k ->
                                        !k.equals("Cookie", ignoreCase = true) &&
                                            !k.equals("Authorization", ignoreCase = true)
                                    }
                                }
                                current = nextUrl
                            } else if (code == HttpURLConnection.HTTP_PARTIAL) {
                                val total = parseContentRangeTotalBytes(conn.getHeaderField("Content-Range"))
                                if (total <= 0L) return@runCatching null
                                val maxNeed = (endByte - startByte + 1L).toInt().coerceAtLeast(1)
                                val buf = ByteArrayOutputStream(minOf(maxNeed, RANGE_PAGE_SIZE))
                                conn.inputStream.use { input ->
                                    val chunk = ByteArray(16 * 1024)
                                    var readTotal = 0
                                    while (readTotal < maxNeed) {
                                        val r = input.read(chunk, 0, minOf(chunk.size, maxNeed - readTotal))
                                        if (r <= 0) break
                                        buf.write(chunk, 0, r)
                                        readTotal += r
                                    }
                                }
                                return@runCatching RangeResponse(current, currentHeaders, total, buf.toByteArray())
                            } else {
                                return@runCatching null
                            }
                        } finally {
                            conn.disconnect()
                        }
                    }
                    null
                }.getOrNull()
            }

            fun open(urlString: String, headers: Map<String, String>): PagedHttpMediaDataSource? {
                val res = executeRangeGet(
                    urlString = urlString,
                    headers = headers,
                    startByte = 0L,
                    endByte = (RANGE_PAGE_SIZE - 1).toLong()
                ) ?: return null
                val expectedFirstLen = minOf(RANGE_PAGE_SIZE.toLong(), res.totalSize).toInt()
                if (res.bytes.size < expectedFirstLen) return null
                return PagedHttpMediaDataSource(
                    resolvedUrl = res.finalUrl,
                    headers = res.effectiveHeaders,
                    totalSize = res.totalSize,
                    firstPageBytes = res.bytes
                )
            }
        }
    }

    internal fun interleavedIndices(count: Int): List<Int> {
        if (count <= 0) return emptyList()
        val result = ArrayList<Int>(count)
        val queue = ArrayDeque<Pair<Int, Int>>()
        queue.add(0 to (count - 1))
        while (queue.isNotEmpty()) {
            val (lo, hi) = queue.removeFirst()
            if (lo > hi) continue
            val mid = (lo + hi) ushr 1
            result.add(mid)
            if (lo <= mid - 1) queue.add(lo to (mid - 1))
            if (mid + 1 <= hi) queue.add((mid + 1) to hi)
        }
        return result
    }
}
