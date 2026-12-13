package com.newtv.app

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** 二维码生成:移植旧工程 QRCodeGen(zxing core 3.3.0,已验证),白底黑块。 */
object QRCodeGen {
    fun generateBitmap(content: String, width: Int, height: Int, margin: Int = 1): Bitmap? = try {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "utf-8",
            EncodeHintType.MARGIN to margin.toString()
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, width, height, hints)
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                pixels[y * width + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(pixels, 0, width, width, height, Bitmap.Config.ARGB_8888)
    } catch (t: Throwable) {
        null
    }
}
