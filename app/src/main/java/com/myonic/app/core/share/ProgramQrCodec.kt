package com.myonic.app.core.share

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Pure offline codec for encoding/decoding Myonic programs and workouts inside a single QR code.
 * Uses zlib best compression + URL-safe Base64 without padding, keeping payloads compact and safe.
 */
object ProgramQrCodec {
    const val PREFIX = "MYONIC1:"
    const val MAX_QR_PAYLOAD_CHARS = 2900
    private const val MAX_INPUT_CHARS = 8192
    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024 // 256 KB zip-bomb safeguard

    fun encodeToQrPayload(compactJson: String): String {
        val raw = compactJson.toByteArray(Charsets.UTF_8)
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        val compressed = try {
            deflater.setInput(raw)
            deflater.finish()
            val out = ByteArrayOutputStream(raw.size.coerceAtLeast(64))
            val buf = ByteArray(4096)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count > 0) out.write(buf, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        return PREFIX + b64
    }

    fun decodeFromQrPayload(rawPayload: String): String {
        val trimmed = rawPayload.trim()
        require(trimmed.startsWith(PREFIX)) { "Not a Myonic QR code" }
        require(trimmed.length <= MAX_INPUT_CHARS) { "QR payload is too large" }
        val encoded = trimmed.removePrefix(PREFIX)
        require(encoded.isNotEmpty()) { "Empty QR payload" }
        val compressed = try {
            Base64.getUrlDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Corrupted QR code data")
        }

        val inflater = Inflater()
        val decompressed = try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buf)
                if (count > 0) {
                    total += count
                    require(total <= MAX_DECOMPRESSED_BYTES) { "QR data exceeds size limit" }
                    out.write(buf, 0, count)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    throw IllegalArgumentException("Incomplete QR code data")
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
        return String(decompressed, Charsets.UTF_8)
    }

    fun fitsInQr(payload: String): Boolean = payload.length <= MAX_QR_PAYLOAD_CHARS

    fun renderQrBitmap(payload: String, sizePx: Int = 720): Bitmap {
        val ecLevel = if (payload.length <= 1500) ErrorCorrectionLevel.M else ErrorCorrectionLevel.L
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ecLevel,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    fun createQrReader(): MultiFormatReader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                DecodeHintType.TRY_HARDER to true,
            )
        )
    }

    fun decodeQrFromYPlane(
        yPlaneBytes: ByteArray,
        rowStride: Int,
        width: Int,
        height: Int,
        reader: MultiFormatReader,
    ): String? {
        val packed = if (rowStride == width && yPlaneBytes.size >= width * height) {
            yPlaneBytes
        } else {
            ByteArray(width * height).also { dst ->
                for (row in 0 until height) {
                    val srcPos = row * rowStride
                    if (srcPos + width <= yPlaneBytes.size) {
                        System.arraycopy(yPlaneBytes, srcPos, dst, row * width, width)
                    }
                }
            }
        }
        val source = PlanarYUVLuminanceSource(packed, width, height, 0, 0, width, height, false)
        return runCatching {
            val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
            result.text
        }.getOrNull().also {
            reader.reset()
        }
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val reader = createQrReader()
        return runCatching {
            reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }.getOrNull().also {
            reader.reset()
        }
    }
}
