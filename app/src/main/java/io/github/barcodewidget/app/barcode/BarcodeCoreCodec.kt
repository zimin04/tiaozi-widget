package io.github.barcodewidget.app.barcode

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.barcodewidget.app.model.BarcodeType
import java.util.EnumMap

data class NormalizedBarcode(
    val code: String,
    val warning: String? = null
)

data class DecodedBarcodeResult(
    val format: BarcodeType,
    val code: String,
    val rawFormatName: String
)

/**
 * Pure Kotlin + ZXing barcode encoder and multi-pass screenshot decoder.
 * Kept free of Android framework dependencies so it runs directly in JVM unit tests.
 */
object BarcodeCoreCodec {

    private val CODE39_ALLOWED = setOf(
        '0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
        'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J',
        'K', 'L', 'M', 'N', 'O', 'P', 'Q', 'R', 'S', 'T',
        'U', 'V', 'W', 'X', 'Y', 'Z', '-', '.', ' ', '$',
        '/', '+', '%'
    )

    private val SUPPORTED_READ_FORMATS = listOf(
        BarcodeFormat.CODE_39,
        BarcodeFormat.CODE_128,
        BarcodeFormat.EAN_13,
        BarcodeFormat.EAN_8,
        BarcodeFormat.UPC_A,
        BarcodeFormat.ITF,
        BarcodeFormat.QR_CODE
    )

    fun calcEan13CheckDigit(d12: String): Char {
        var sum = 0
        for (i in 0 until 12) {
            val digit = d12[i] - '0'
            sum += digit * if (i % 2 == 0) 1 else 3
        }
        val check = (10 - (sum % 10)) % 10
        return ('0' + check)
    }

    fun normalize(format: BarcodeType, rawCode: String): Result<NormalizedBarcode> {
        val trimmed = rawCode.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("請輸入條碼內容"))
        }
        return when (format) {
            BarcodeType.CODE39 -> {
                val upper = trimmed.uppercase()
                val cleaned = buildString {
                    for (ch in upper) {
                        if (ch in CODE39_ALLOWED) append(ch)
                    }
                }
                if (cleaned.isEmpty()) {
                    Result.failure(IllegalArgumentException("Code 39 僅支援大寫英數與 - . / + $ % 空白"))
                } else {
                    val warn = if (cleaned != upper) "已自動移除不支援的字元" else null
                    Result.success(NormalizedBarcode(cleaned, warn))
                }
            }

            BarcodeType.CODE128 -> {
                val cleaned = buildString {
                    for (ch in trimmed) {
                        if (ch.code in 32..126) append(ch)
                    }
                }
                if (cleaned.isEmpty()) {
                    Result.failure(IllegalArgumentException("Code 128 僅支援 ASCII 可列印字元"))
                } else {
                    val warn = if (cleaned != trimmed) "已自動移除非 ASCII 字元" else null
                    Result.success(NormalizedBarcode(cleaned, warn))
                }
            }

            BarcodeType.EAN13 -> {
                val digits = trimmed.filter { it.isDigit() }
                if (digits.length < 12) {
                    Result.failure(IllegalArgumentException("EAN-13 需輸入 12 或 13 碼數字"))
                } else {
                    val d12 = digits.substring(0, 12)
                    val expected = calcEan13CheckDigit(d12)
                    val finalCode = d12 + expected
                    val warn = when {
                        digits.length == 12 -> "已自動補上第 13 碼校驗碼 $expected"
                        digits[12] != expected -> "原校驗碼有誤，已自動校正為 $expected"
                        else -> null
                    }
                    Result.success(NormalizedBarcode(finalCode, warn))
                }
            }

            BarcodeType.QR -> {
                Result.success(NormalizedBarcode(trimmed, null))
            }
        }
    }

    fun encode(format: BarcodeType, rawCode: String, width: Int, height: Int): Result<BitMatrix> {
        val norm = normalize(format, rawCode).getOrElse { return Result.failure(it) }
        val zxingFormat = when (format) {
            BarcodeType.CODE39 -> BarcodeFormat.CODE_39
            BarcodeType.CODE128 -> BarcodeFormat.CODE_128
            BarcodeType.EAN13 -> BarcodeFormat.EAN_13
            BarcodeType.QR -> BarcodeFormat.QR_CODE
        }
        val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java).apply {
            if (format == BarcodeType.QR) {
                put(EncodeHintType.CHARACTER_SET, "UTF-8")
                put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M)
                put(EncodeHintType.MARGIN, 1)
            } else {
                put(EncodeHintType.MARGIN, 8)
            }
        }
        return runCatching {
            val outW = if (format == BarcodeType.QR) minOf(width, height).coerceAtLeast(180) else width.coerceAtLeast(200)
            val outH = if (format == BarcodeType.QR) outW else height.coerceAtLeast(80)
            MultiFormatWriter().encode(norm.code, zxingFormat, outW, outH, hints)
        }
    }

    fun mapFormat(zxingFormat: BarcodeFormat): BarcodeType = when (zxingFormat) {
        BarcodeFormat.CODE_39 -> BarcodeType.CODE39
        BarcodeFormat.EAN_13 -> BarcodeType.EAN13
        BarcodeFormat.QR_CODE -> BarcodeType.QR
        else -> BarcodeType.CODE128
    }

    fun createReader(): MultiFormatReader {
        val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
            put(DecodeHintType.TRY_HARDER, true)
            put(DecodeHintType.ALSO_INVERTED, true)
            put(DecodeHintType.POSSIBLE_FORMATS, SUPPORTED_READ_FORMATS)
            put(DecodeHintType.CHARACTER_SET, "UTF-8")
        }
        return MultiFormatReader().apply { setHints(hints) }
    }

    fun decodeSource(source: LuminanceSource, reader: MultiFormatReader = createReader()): DecodedBarcodeResult? {
        val candidates = listOf(
            BinaryBitmap(HybridBinarizer(source)),
            BinaryBitmap(GlobalHistogramBinarizer(source))
        )
        for (bmp in candidates) {
            try {
                reader.reset()
                val res = reader.decodeWithState(bmp)
                return DecodedBarcodeResult(
                    format = mapFormat(res.barcodeFormat),
                    code = res.text,
                    rawFormatName = res.barcodeFormat.name
                )
            } catch (_: NotFoundException) {
                // try next binarizer
            }
        }
        return null
    }

    /**
     * Multi-pass offline decode tailored for mobile screenshots and photos:
     * 1. Full image
     * 2. Five overlapping horizontal bands (great for tall phone screenshots)
     * 3. Center square crop (great for QR codes)
     * 4. 90-degree rotated full image
     */
    fun decodeArgbPixels(pixels: IntArray, width: Int, height: Int): DecodedBarcodeResult? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val reader = createReader()
        val full = RGBLuminanceSource(width, height, pixels)

        // Pass 1: full frame
        decodeSource(full, reader)?.let { return it }

        // Pass 2: 5 overlapping horizontal bands
        val bands = listOf(
            0.00f to 0.45f,
            0.20f to 0.65f,
            0.30f to 0.75f,
            0.45f to 0.90f,
            0.55f to 1.00f
        )
        for ((topFrac, botFrac) in bands) {
            val top = (height * topFrac).toInt().coerceIn(0, height - 1)
            val cropH = ((height * botFrac).toInt() - top).coerceIn(1, height - top)
            if (cropH >= 24) {
                decodeSource(full.crop(0, top, width, cropH), reader)?.let { return it }
            }
        }

        // Pass 3: center square crop
        val sq = minOf(width, height)
        val cx = ((width - sq) / 2).coerceAtLeast(0)
        val cy = ((height - sq) / 2).coerceAtLeast(0)
        if (sq >= 24) {
            decodeSource(full.crop(cx, cy, sq, sq), reader)?.let { return it }
        }

        // Pass 4: rotated 90 degrees
        if (full.isRotateSupported) {
            decodeSource(full.rotateCounterClockwise(), reader)?.let { return it }
        }

        return null
    }
}
