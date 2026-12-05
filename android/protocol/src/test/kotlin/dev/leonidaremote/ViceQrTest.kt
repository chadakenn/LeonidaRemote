package dev.leonidaremote

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import dev.leonidaremote.vice.ViceQr
import org.junit.Assert.*
import org.junit.Test

class ViceQrTest {
    private fun pixels(matrix: com.google.zxing.common.BitMatrix) = IntArray(matrix.width * matrix.height) { i -> if (matrix[i % matrix.width, i / matrix.width]) 0xff000000.toInt() else 0xffffffff.toInt() }
    @Test fun generatedInvitationsScanBackToTheSameId() {
        for (id in listOf("1", "123456", "4294967295")) {
            val matrix = ViceQr.encode(id)
            assertEquals(id, ViceQr.decode(matrix.width, matrix.height, pixels(matrix)))
        }
    }
    @Test fun qrCannotSmuggleCredentialsOrOpenArbitraryUrls() {
        for (text in listOf("https://example.test", "leonidaremote://vice/join?v=1&id=1&password=secret")) {
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 512, 512)
            assertTrue(runCatching { ViceQr.decode(512, 512, pixels(matrix)) }.isFailure)
        }
        assertTrue(runCatching { ViceQr.decode(1601, 1, IntArray(1601)) }.isFailure)
        assertTrue(runCatching { ViceQr.decode(100, 100, IntArray(10000) { -1 }) }.isFailure)
    }
}
