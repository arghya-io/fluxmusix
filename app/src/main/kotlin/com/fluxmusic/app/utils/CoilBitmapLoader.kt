/*
 * FluxMusix
 * Licensed Under GPL-3.0
 */

package com.fluxmusic.app.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.graphics.createBitmap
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
            try {
                if (data.isEmpty()) throw IllegalArgumentException("Empty image data")
                BitmapFactory.decodeByteArray(data, 0, data.size)
                    ?: throw IllegalStateException("Could not decode image data")
            } catch (e: Exception) {
                reportException(e)
                createBitmap(64, 64)
            }
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val urlString = uri.toString()
            val density = context.resources.displayMetrics.density
            val maxIconSizePx = (density * 256f).roundToInt().coerceIn(256, 512)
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
                            val bitmap = result.image.toBitmap()
                            scaleBitmap(bitmap, maxIconSizePx)?.let {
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
                    try {
                        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 5000
                            instanceFollowRedirects = true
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

                if (attempt < attempts) delay(250L * attempt)
            }

            createBitmap(64, 64)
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
