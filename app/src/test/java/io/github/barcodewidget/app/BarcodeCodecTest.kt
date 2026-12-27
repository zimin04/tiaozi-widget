package io.github.barcodewidget.app

import io.github.barcodewidget.app.barcode.BarcodeCoreCodec
import io.github.barcodewidget.app.model.BarcodeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeCodecTest {

    private fun renderPixels(format: BarcodeType, code: String, w: Int, h: Int): IntArray {
        val matrix = BarcodeCoreCodec.encode(format, code, w, h).getOrThrow()
        val pixels = IntArray(matrix.width * matrix.height)
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        return pixels
    }

    @Test
    fun normalizeEan13_autoAppendsAndCorrectsCheckDigit() {
        val appended = BarcodeCoreCodec.normalize(BarcodeType.EAN13, "471001234567").getOrThrow()
        assertEquals("4710012345674", appended.code)
        assertNotNull(appended.warning)

        val corrected = BarcodeCoreCodec.normalize(BarcodeType.EAN13, "4710088412345").getOrThrow()
        assertEquals("4710088412348", corrected.code)
        assertNotNull(corrected.warning)
    }

    @Test
    fun encodeAndDecode_allFormats() {
        val cases = listOf(
            BarcodeType.CODE39 to "/AB123+4",
            BarcodeType.CODE128 to "219800123456",
            BarcodeType.EAN13 to "4710088412348",
            BarcodeType.QR to "https://cup.example.tw/u/8821"
        )
        for ((fmt, value) in cases) {
            val w = if (fmt == BarcodeType.QR) 320 else 640
            val h = if (fmt == BarcodeType.QR) 320 else 180
            val matrix = BarcodeCoreCodec.encode(fmt, value, w, h).getOrThrow()
            val pixels = renderPixels(fmt, value, w, h)
            val decoded = BarcodeCoreCodec.decodeArgbPixels(pixels, matrix.width, matrix.height)
            assertNotNull("Expected decode success for $fmt ($value)", decoded)
            assertEquals(fmt, decoded!!.format)
            assertEquals(value, decoded.code)
        }
    }

    @Test
    fun decodeTallScreenshot_findsBarcodeInLowerMiddleBand() {
        val canvasW = 600
        val canvasH = 1400
        val canvas = IntArray(canvasW * canvasH) { 0xFF1F2937.toInt() } // dark screenshot background

        val value = "/AB123+4"
        val matrix = BarcodeCoreCodec.encode(BarcodeType.CODE39, value, 520, 140).getOrThrow()
        val startX = (canvasW - matrix.width) / 2
        val startY = 820 // lower-middle of tall screenshot
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                canvas[(startY + y) * canvasW + (startX + x)] =
                    if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }

        val decoded = BarcodeCoreCodec.decodeArgbPixels(canvas, canvasW, canvasH)
        assertNotNull("Should locate barcode inside tall screenshot", decoded)
        assertTrue(decoded!!.format == BarcodeType.CODE39)
        assertEquals(value, decoded.code)
    }
}
