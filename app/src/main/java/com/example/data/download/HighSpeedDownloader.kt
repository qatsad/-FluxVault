package com.example.data.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

data class DownloadProgressUpdate(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val progress: Float,
    val speedBytesPerSec: Long,
    val activeThreads: Int
)

data class DownloadResult(
    val file: File,
    val totalBytes: Long,
    val mimeType: String
)

class HighSpeedDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private const val CHUNK_THRESHOLD_BYTES = 512L * 1024L // 512 KB
        private const val BUFFER_SIZE = 64 * 1024
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    }

    suspend fun downloadFile(
        url: String,
        targetFile: File,
        maxThreads: Int = 4,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        targetFile.parentFile?.mkdirs()

        val probe = probeServerCapabilities(url)
        val totalBytes = probe.contentLength
        val effectiveThreads = if (probe.supportsRange && totalBytes >= CHUNK_THRESHOLD_BYTES && maxThreads > 1) {
            maxThreads.coerceIn(2, 8)
        } else {
            1
        }

        if (effectiveThreads > 1) {
            downloadSegmented(
                url = url,
                targetFile = targetFile,
                totalBytes = totalBytes,
                threadCount = effectiveThreads,
                mimeType = probe.mimeType,
                onProgress = onProgress
            )
        } else {
            downloadSingleStream(
                url = url,
                targetFile = targetFile,
                knownTotalBytes = totalBytes,
                fallbackMime = probe.mimeType,
                onProgress = onProgress
            )
        }
    }

    private data class ProbeInfo(
        val contentLength: Long,
        val supportsRange: Boolean,
        val mimeType: String
    )

    private fun probeServerCapabilities(url: String): ProbeInfo {
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", USER_AGENT)
            .build()

        runCatching {
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val length = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val mime = resp.header("Content-Type")?.substringBefore(";")?.trim().orEmpty()
                    if (length > 0) {
                        return ProbeInfo(length, acceptRanges, mime)
                    }
                }
            }
        }

        // Fallback Range 0-0 probe
        val rangeReq = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Range", "bytes=0-0")
            .build()
        runCatching {
            client.newCall(rangeReq).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val total = contentRange?.substringAfter("/")?.toLongOrNull()
                    ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val supportsRange = resp.code == 206 || contentRange != null
                val mime = resp.header("Content-Type")?.substringBefore(";")?.trim().orEmpty()
                return ProbeInfo(total, supportsRange, mime)
            }
        }
        return ProbeInfo(-1L, false, "")
    }

    private suspend fun downloadSegmented(
        url: String,
        targetFile: File,
        totalBytes: Long,
        threadCount: Int,
        mimeType: String,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): DownloadResult = coroutineScope {
        val partSize = totalBytes / threadCount
        val downloadedAtomic = AtomicLong(0L)
        val lastSampleTime = AtomicLong(System.currentTimeMillis())
        val lastSampleBytes = AtomicLong(0L)
        val lastEmitTime = AtomicLong(0L)

        val partFiles = List(threadCount) { index ->
            File(targetFile.parentFile, "${targetFile.name}.part$index")
        }

        try {
            val jobs = (0 until threadCount).map { index ->
                val start = index * partSize
                val end = if (index == threadCount - 1) totalBytes - 1 else (start + partSize - 1)
                val partFile = partFiles[index]

                async(Dispatchers.IO) {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", USER_AGENT)
                        .header("Range", "bytes=$start-$end")
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful && resp.code != 206) {
                            throw IllegalStateException("Segment $index HTTP ${resp.code}")
                        }
                        val stream = resp.body?.byteStream()
                            ?: throw IllegalStateException("Empty stream on segment $index")
                        FileOutputStream(partFile).use { out ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var read: Int
                            while (stream.read(buffer).also { read = it } != -1) {
                                coroutineContext.ensureActive()
                                out.write(buffer, 0, read)
                                val totalDown = downloadedAtomic.addAndGet(read.toLong())
                                emitProgressThrottled(
                                    downloaded = totalDown,
                                    total = totalBytes,
                                    threads = threadCount,
                                    lastSampleTime = lastSampleTime,
                                    lastSampleBytes = lastSampleBytes,
                                    lastEmitTime = lastEmitTime,
                                    onProgress = onProgress
                                )
                            }
                        }
                    }
                }
            }

            jobs.awaitAll()

            // Merge segments sequentially into targetFile
            FileOutputStream(targetFile).use { mergedOut ->
                val buffer = ByteArray(BUFFER_SIZE)
                for (partFile in partFiles) {
                    FileInputStream(partFile).use { partIn ->
                        var read: Int
                        while (partIn.read(buffer).also { read = it } != -1) {
                            mergedOut.write(buffer, 0, read)
                        }
                    }
                }
            }

            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = totalBytes,
                    totalBytes = totalBytes,
                    progress = 1f,
                    speedBytesPerSec = 0L,
                    activeThreads = threadCount
                )
            )

            DownloadResult(
                file = targetFile,
                totalBytes = targetFile.length(),
                mimeType = mimeType
            )
        } finally {
            partFiles.forEach { if (it.exists()) it.delete() }
        }
    }

    private suspend fun downloadSingleStream(
        url: String,
        targetFile: File,
        knownTotalBytes: Long,
        fallbackMime: String,
        onProgress: (DownloadProgressUpdate) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Download failed (HTTP ${resp.code})")
            }
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val contentLength = body.contentLength().takeIf { it > 0 } ?: knownTotalBytes
            val mime = resp.header("Content-Type")?.substringBefore(";")?.trim()
                ?.takeIf { it.isNotBlank() } ?: fallbackMime

            val downloadedAtomic = AtomicLong(0L)
            val lastSampleTime = AtomicLong(System.currentTimeMillis())
            val lastSampleBytes = AtomicLong(0L)
            val lastEmitTime = AtomicLong(0L)

            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        coroutineContext.ensureActive()
                        output.write(buffer, 0, read)
                        val down = downloadedAtomic.addAndGet(read.toLong())
                        emitProgressThrottled(
                            downloaded = down,
                            total = contentLength,
                            threads = 1,
                            lastSampleTime = lastSampleTime,
                            lastSampleBytes = lastSampleBytes,
                            lastEmitTime = lastEmitTime,
                            onProgress = onProgress
                        )
                    }
                }
            }

            val finalSize = targetFile.length()
            onProgress(
                DownloadProgressUpdate(
                    downloadedBytes = finalSize,
                    totalBytes = max(contentLength, finalSize),
                    progress = 1f,
                    speedBytesPerSec = 0L,
                    activeThreads = 1
                )
            )

            DownloadResult(
                file = targetFile,
                totalBytes = finalSize,
                mimeType = mime
            )
        }
    }

    private fun emitProgressThrottled(
        downloaded: Long,
        total: Long,
        threads: Int,
        lastSampleTime: AtomicLong,
        lastSampleBytes: AtomicLong,
        lastEmitTime: AtomicLong,
        onProgress: (DownloadProgressUpdate) -> Unit
    ) {
        val now = System.currentTimeMillis()
        val prevEmit = lastEmitTime.get()
        if (now - prevEmit < 160L) return
        if (!lastEmitTime.compareAndSet(prevEmit, now)) return

        val elapsedMs = max(1L, now - lastSampleTime.get())
        val deltaBytes = max(0L, downloaded - lastSampleBytes.get())
        val speed = (deltaBytes * 1000L) / elapsedMs
        if (elapsedMs > 800L) {
            lastSampleTime.set(now)
            lastSampleBytes.set(downloaded)
        }

        val progress = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 0.99f) else 0f
        onProgress(
            DownloadProgressUpdate(
                downloadedBytes = downloaded,
                totalBytes = total,
                progress = progress,
                speedBytesPerSec = speed,
                activeThreads = threads
            )
        )
    }
}
