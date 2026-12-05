package dev.leonidaremote.vice

import com.google.zxing.*
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter

object ViceQr {
    private val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
    fun encode(id: String): BitMatrix = QRCodeWriter().encode(ViceInvitation.link(id), BarcodeFormat.QR_CODE, 512, 512)
    fun decode(width: Int, height: Int, pixels: IntArray): String {
        require(width in 1..1600 && height in 1..1600 && pixels.size == width * height) { "QR image dimensions exceed limits" }
        val result = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))), hints)
        return ViceInvitation.parse(result.text)
    }
    /** Live camera frames supply the Y plane. Decoding never joins a session. */
    fun decodeLuminance(width: Int, height: Int, rowStride: Int, pixels: ByteArray): String {
        val needed = (height - 1).toLong() * rowStride.toLong() + width
        require(width in 1..1600 && height in 1..1600 && rowStride >= width && pixels.size.toLong() >= needed &&
            pixels.size <= 1600 * 1600 * 2) { "QR image dimensions exceed limits" }
        val source = PlanarYUVLuminanceSource(pixels, rowStride, height, 0, 0, width, height, false)
        val result = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints)
        return ViceInvitation.parse(result.text)
    }
}
