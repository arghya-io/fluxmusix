/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.guava.future
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            if (data.isEmpty()) throw IllegalArgumentException("Empty image data")
            BitmapFactory.decodeByteArray(data, 0, data.size)
                ?: throw IllegalStateException("Could not decode image data")
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val rawUrl = uri.toString()
            val urlString = upgradeArtworkUrl(rawUrl)
            val maxIconSizePx = 512
            val attempts = if (NetworkConnectivityObserver.isOfflineMode) 1 else 3

            for (attempt in 1..attempts) {
                try {
                    val request = ImageRequest.Builder(context)
                        .data(urlString)
                        .allowHardware(false)
                        .size(maxIconSizePx, maxIconSizePx)
                        .build()

                    val result = context.imageLoader.execute(request)
                    when (result) {
                        is SuccessResult -> {
                            scaleBitmap(result.image.toBitmap(), maxIconSizePx)?.let {
                                return@future it
                            }
                        }
                        is ErrorResult -> result.throwable?.let { reportException(it) }
                    }
                } catch (e: Exception) {
                    reportException(e)
                }

                if (!NetworkConnectivityObserver.isOfflineMode &&
                    (urlString.startsWith("http://") || urlString.startsWith("https://"))
                ) {
                    val candidates = if (urlString != rawUrl) listOf(urlString, rawUrl) else listOf(urlString)
                    for (candidate in candidates) {
                        try {
                            val conn = (URL(candidate).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 6000
                                readTimeout = 6000
                                instanceFollowRedirects = true
                                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                            }
                            conn.inputStream.use { stream ->
                                BitmapFactory.decodeStream(stream)?.let { bitmap ->
                                    scaleBitmap(bitmap, maxIconSizePx)?.let {
                                        return@future it
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            reportException(e)
                        }
                    }
                }

                if (attempt < attempts) delay(250L * attempt)
            }

            throw IOException("Failed to load artwork bitmap for $rawUrl")
        }

    private fun upgradeArtworkUrl(url: String): String {
        return if (url.contains("lh3.googleusercontent.com") && url.contains("=w")) {
            url.replace(Regex("=w\\d+-h\\d+[^&]*"), "=w544-h544-l90-rj")
        } else {
            url
        }
    }

    private fun scaleBitmap(bitmap: Bitmap, maxPx: Int): Bitmap? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val scaled = if (bitmap.width <= maxPx && bitmap.height <= maxPx) {
            bitmap
        } else {
            val scale = minOf(maxPx.toFloat() / bitmap.width, maxPx.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
        }
        return scaled.copy(Bitmap.Config.ARGB_8888, false)
    }
}
