package com.example.midikaraokeplayer.util

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object QrCodeHelper {

    /**
     * Generates an Android Bitmap QR Code for the specified content string.
     * Uses Midnight Navy and Neon Cyan / White colors for high contrast and rapid camera scanning.
     */
    fun generateQrBitmap(
        content: String,
        width: Int = 512,
        height: Int = 512,
        darkColor: Int = android.graphics.Color.BLACK,
        lightColor: Int = android.graphics.Color.WHITE
    ): Bitmap? {
        if (content.isEmpty()) return null

        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, width, height, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)

            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }

            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Generates a lightweight standalone SVG string for the QR code.
     * Perfect for web browsers, responsive displays, and zero Android Bitmap dependency.
     */
    fun generateQrSvg(
        content: String,
        fgColor: String = "#000000",
        bgColor: String = "#FFFFFF",
        sizePx: Int = 320
    ): String? {
        if (content.isEmpty()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val width = matrix.width
            val height = matrix.height

            buildString {
                append("<svg xmlns=\"http://www.w3.org/2000/svg\" ")
                append("viewBox=\"0 0 $width $height\" ")
                append("width=\"$sizePx\" height=\"$sizePx\" ")
                append("shape-rendering=\"crispEdges\">")
                if (bgColor.isNotEmpty()) {
                    append("<rect width=\"100%\" height=\"100%\" fill=\"$bgColor\" rx=\"2\"/>")
                }
                append("<path fill=\"$fgColor\" d=\"")
                for (y in 0 until height) {
                    var x = 0
                    while (x < width) {
                        if (matrix.get(x, y)) {
                            val startX = x
                            while (x < width && matrix.get(x, y)) {
                                x++
                            }
                            val runLength = x - startX
                            append("M$startX,${y}h${runLength}v1h-${runLength}z ")
                        } else {
                            x++
                        }
                    }
                }
                append("\"/></svg>")
            }
        } catch (_: Exception) {
            null
        }
    }
}

