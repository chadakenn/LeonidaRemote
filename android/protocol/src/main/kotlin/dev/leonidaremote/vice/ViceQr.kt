package dev.leonidaremote.vice

import com.google.zxing.*
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter

object ViceQr {
    fun encode(id: String): BitMatrix = QRCodeWriter().encode(ViceInvitation.link(id), BarcodeFormat.QR_CODE, 512, 512)
    fun decode(width: Int, height: Int, pixels: IntArray): String {
        require(width in 1..1600 && height in 1..1600 && pixels.size == width * height) { "QR image dimensions exceed limits" }
        val result = MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels))),
            mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true))
        return ViceInvitation.parse(result.text)
    }
}
