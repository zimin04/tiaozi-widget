package io.github.barcodewidget.app.barcode

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.camera.core.ImageProxy
import com.google.zxing.PlanarYUVLuminanceSource
import io.github.barcodewidget.app.model.BarcodeType

object BarcodeBitmapHelper {

    fun createBarcodeBitmap(
        format: BarcodeType,
        code: String,
        width: Int = 720,
        height: Int = 240
    ): Bitmap? {
        val matrix = BarcodeCoreCodec.encode(format, code, width, height).getOrNull() ?: return null
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun createRoundedRectBitmap(
        width: Int,
        height: Int,
        radiusPx: Float,
        fillColor: Int,
        strokeColor: Int? = null,
        strokeWidthPx: Float = 2f
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val inset = if (strokeColor != null) strokeWidthPx / 2f else 0f
        val rect = RectF(inset, inset, width - inset, height - inset)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        canvas.drawRoundRect(rect, radiusPx, radiusPx, fillPaint)

        if (strokeColor != null && strokeWidthPx > 0f) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeWidthPx
                color = strokeColor
            }
            canvas.drawRoundRect(rect, radiusPx, radiusPx, strokePaint)
        }
        return bmp
    }

    fun decodeFromUri(context: Context, uri: Uri): DecodedBarcodeResult? {
        return try {
            val resolver = context.contentResolver
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
            val origW = boundsOpts.outWidth
            val origH = boundsOpts.outHeight
            if (origW <= 0 || origH <= 0) return null

            var sampleSize = 1
            val maxSide = 1400
            while (origW / sampleSize > maxSide || origH / sampleSize > maxSide) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            bitmap.recycle()

            BarcodeCoreCodec.decodeArgbPixels(pixels, w, h)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeFromCameraImage(imageProxy: ImageProxy): DecodedBarcodeResult? {
        return try {
            val plane = imageProxy.planes.firstOrNull() ?: return null
            val buffer = plane.buffer
            val data = ByteArray(buffer.remaining())
            buffer.get(data)
            val width = imageProxy.width
            val height = imageProxy.height
            val rowStride = plane.rowStride

            val packed = if (rowStride == width) {
                data
            } else {
                ByteArray(width * height).also { out ->
                    for (y in 0 until height) {
                        val srcOffset = y * rowStride
                        val dstOffset = y * width
                        val copyLen = minOf(width, data.size - srcOffset).coerceAtLeast(0)
                        if (copyLen > 0) System.arraycopy(data, srcOffset, out, dstOffset, copyLen)
                    }
                }
            }

            val source = PlanarYUVLuminanceSource(
                packed,
                width,
                height,
                0,
                0,
                width,
                height,
                false
            )
            BarcodeCoreCodec.decodeSource(source)
                ?: if (source.isRotateSupported) BarcodeCoreCodec.decodeSource(source.rotateCounterClockwise()) else null
        } catch (_: Exception) {
            null
        }
    }

    fun parseColorSafe(hex: String, fallback: Int = Color.parseColor("#10B981")): Int {
        return try {
            Color.parseColor(hex)
        } catch (_: Exception) {
            fallback
        }
    }

    fun isLightColor(colorInt: Int): Boolean {
        val r = Color.red(colorInt)
        val g = Color.green(colorInt)
        val b = Color.blue(colorInt)
        return (0.299 * r + 0.587 * g + 0.114 * b) > 155
    }
}
