/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.util.ArrayDeque
import java.util.Collections
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

/**
 * Multi-part byte-range DataSource for Media3 CacheDataSource.
 * Splits progressive media downloads into 512 KB HTTP Range chunks and prefetches
 * up to 3 chunks in parallel per track, bypassing YouTube CDN single-stream throttling.
 */
@OptIn(UnstableApi::class)
class ChunkedRangeDataSource(
    private val client: OkHttpClient,
    private val chunkExecutor: ExecutorService,
    private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
    private val prefetchCount: Int = DEFAULT_PREFETCH_COUNT,
) : BaseDataSource(/* isNetwork = */ true) {

    @OptIn(UnstableApi::class)
    class Factory(
        private val client: OkHttpClient,
        private val chunkExecutor: ExecutorService,
        private val chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES,
        private val prefetchCount: Int = DEFAULT_PREFETCH_COUNT,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedRangeDataSource(client, chunkExecutor, chunkSizeBytes, prefetchCount)
    }

    private var currentUri: Uri? = null
    private var currentUrl: String = ""
    private var opened = false

    // Fallback sequential stream if server ignores Range and responds with 200 OK
    private var fallbackResponse: Response? = null
    private var fallbackStream: InputStream? = null

    // Chunked parallel state
    private var currentChunk: ByteArray? = null
    private var currentChunkOffset = 0
    private var nextFetchPosition = 0L
    private var endPositionInclusive = -1L
    private val pendingChunks = ArrayDeque<Future<ByteArray>>()
    private val inFlightCalls: MutableSet<Call> = Collections.synchronizedSet(mutableSetOf())

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        currentUrl = dataSpec.uri.toString()

        val startPos = dataSpec.position.coerceAtLeast(0L)
        val requestedEnd = if (dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length > 0L) {
            startPos + dataSpec.length - 1L
        } else {
            -1L
        }

        val firstEnd = if (requestedEnd >= 0L) {
            minOf(startPos + chunkSizeBytes - 1L, requestedEnd)
        } else {
            startPos + chunkSizeBytes - 1L
        }

        val firstReq = Request.Builder()
            .url(currentUrl)
            .header("Range", "bytes=$startPos-$firstEnd")
            .build()

        val call = client.newCall(firstReq)
        inFlightCalls.add(call)
        val response = try {
            call.execute()
        } finally {
            inFlightCalls.remove(call)
        }

        if (response.code == 416) {
            response.close()
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }

        if (!response.isSuccessful) {
            val code = response.code
            response.close()
            throw IOException("HTTP $code while opening range $startPos-$firstEnd")
        }

        if (response.code == 206) {
            val contentRange = response.header("Content-Range")
            val totalLength = parseTotalLength(contentRange)
            val firstBytes = response.use { resp ->
                resp.body?.bytes() ?: ByteArray(0)
            }

            if (totalLength != null && totalLength > 0L) {
                endPositionInclusive = if (requestedEnd >= 0L) {
                    minOf(requestedEnd, totalLength - 1L)
                } else {
                    totalLength - 1L
                }
            } else {
                // Unknown total size: serve what we got and stop
                endPositionInclusive = startPos + firstBytes.size - 1L
            }

            currentChunk = firstBytes
            currentChunkOffset = 0
            nextFetchPosition = startPos + firstBytes.size

            if (firstBytes.isNotEmpty()) {
                schedulePrefetch()
            }

            opened = true
            transferStarted(dataSpec)
            val bytesToReturn = (endPositionInclusive - startPos + 1L).coerceAtLeast(0L)
            return bytesToReturn
        } else {
            // Server returned 200 OK (full stream without range support)
            val body = response.body ?: run {
                response.close()
                throw IOException("Empty response body for $currentUrl")
            }
            fallbackResponse = response
            fallbackStream = body.byteStream()
            val contentLen = body.contentLength()
            opened = true
            transferStarted(dataSpec)
            return if (contentLen >= 0L) contentLen else C.LENGTH_UNSET.toLong()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0

        val stream = fallbackStream
        if (stream != null) {
            val read = stream.read(buffer, offset, length)
            if (read == -1) return C.RESULT_END_OF_INPUT
            bytesTransferred(read)
            return read
        }

        while (currentChunk == null || currentChunkOffset >= currentChunk!!.size) {
            if (pendingChunks.isEmpty()) {
                return C.RESULT_END_OF_INPUT
            }
            val nextFuture = pendingChunks.removeFirst()
            schedulePrefetch()
            val bytes = try {
                nextFuture.get()
            } catch (e: ExecutionException) {
                val cause = e.cause
                throw (cause as? IOException) ?: IOException("Chunk download failed", cause)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Chunk download interrupted", e)
            }
            currentChunk = bytes
            currentChunkOffset = 0
            if (bytes.isEmpty()) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val chunk = currentChunk!!
        val bytesToCopy = minOf(length, chunk.size - currentChunkOffset)
        System.arraycopy(chunk, currentChunkOffset, buffer, offset, bytesToCopy)
        currentChunkOffset += bytesToCopy
        bytesTransferred(bytesToCopy)
        return bytesToCopy
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        while (pendingChunks.isNotEmpty()) {
            pendingChunks.removeFirst().cancel(true)
        }
        val callsToCancel = synchronized(inFlightCalls) { inFlightCalls.toList() }
        callsToCancel.forEach { runCatching { it.cancel() } }
        inFlightCalls.clear()

        runCatching { fallbackStream?.close() }
        runCatching { fallbackResponse?.close() }
        fallbackStream = null
        fallbackResponse = null
        currentChunk = null
        currentChunkOffset = 0
        nextFetchPosition = 0L
        endPositionInclusive = -1L
        currentUrl = ""
        currentUri = null

        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun schedulePrefetch() {
        while (pendingChunks.size < prefetchCount && nextFetchPosition <= endPositionInclusive) {
            val rangeStart = nextFetchPosition
            val rangeEnd = minOf(rangeStart + chunkSizeBytes - 1L, endPositionInclusive)
            nextFetchPosition = rangeEnd + 1L
            val urlSnapshot = currentUrl
            val future = chunkExecutor.submit<ByteArray> {
                fetchChunkWithRetry(urlSnapshot, rangeStart, rangeEnd)
            }
            pendingChunks.addLast(future)
        }
    }

    private fun fetchChunkWithRetry(url: String, start: Long, end: Long): ByteArray {
        var lastError: IOException? = null
        for (attempt in 0..2) {
            if (Thread.currentThread().isInterrupted) {
                throw IOException("Chunk fetch cancelled")
            }
            val req = Request.Builder()
                .url(url)
                .header("Range", "bytes=$start-$end")
                .build()
            val call = client.newCall(req)
            inFlightCalls.add(call)
            try {
                call.execute().use { resp ->
                    if (resp.isSuccessful) {
                        return resp.body?.bytes() ?: ByteArray(0)
                    }
                    lastError = IOException("HTTP ${resp.code} for chunk $start-$end")
                    // Don't spin on hard 403/404/410/416
                    if (resp.code == 403 || resp.code == 404 || resp.code == 410 || resp.code == 416) {
                        throw lastError!!
                    }
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt == 2) throw e
            } finally {
                inFlightCalls.remove(call)
            }
            try {
                Thread.sleep(200L * (attempt + 1))
            } catch (ie: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Interrupted during chunk retry", ie)
            }
        }
        throw lastError ?: IOException("Failed to fetch chunk $start-$end")
    }

    private fun parseTotalLength(contentRange: String?): Long? {
        if (contentRange.isNullOrBlank()) return null
        val slashIdx = contentRange.lastIndexOf('/')
        if (slashIdx == -1 || slashIdx == contentRange.lastIndex) return null
        return contentRange.substring(slashIdx + 1).trim().toLongOrNull()
    }

    companion object {
        const val DEFAULT_CHUNK_SIZE_BYTES = 512L * 1024L // 512 KB per chunk
        const val DEFAULT_PREFETCH_COUNT = 3 // 3 parallel chunks per song
    }
}
