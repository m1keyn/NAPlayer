package com.noagenda.archive.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.graphics.drawable.toBitmap
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fast, Coil-cached BitmapLoader for Media3 MediaLibrarySession / Android Auto.
 * Enforces a short per-image timeout and returns a clean branded fallback bitmap on 404/error
 * so Android Auto browse lists never hang waiting on missing vintage episode covers.
 */
@OptIn(UnstableApi::class)
class CoilBitmapLoader(private val context: Context) : BitmapLoader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val fallbackBitmap: Bitmap by lazy { createFallbackBitmap() }

    override fun supportsMimeType(mimeType: String): Boolean {
        return mimeType.startsWith("image/")
    }

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = scope.future {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: fallbackBitmap
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = scope.future {
        val loaded = withTimeoutOrNull(2_500L) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(uri)
                    .size(256, 256)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                (result as? SuccessResult)?.drawable?.toBitmap(256, 256, Bitmap.Config.ARGB_8888)
            }.getOrNull()
        }
        loaded ?: fallbackBitmap
    }

    private fun createFallbackBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#FF141E28"))

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF457B9D")
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawCircle(size / 2f, size / 2f, size * 0.38f, ringPaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 56f
            isFakeBoldText = true
        }
        canvas.drawText("NA", size / 2f, size / 2f + 20f, textPaint)
        return bmp
    }
}
