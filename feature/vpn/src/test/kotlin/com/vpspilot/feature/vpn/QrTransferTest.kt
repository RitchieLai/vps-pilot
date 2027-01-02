package com.vpspilot.feature.vpn

import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Test
import org.junit.Assert.assertEquals

class QrTransferTest {
    @Test fun encodeAndDecode() {
        val text = "hysteria2://a%2Bb@example.org:443?sni=example.org#%E6%B5%8B"
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 900, 900)
        val pixels = IntArray(900*900) { i -> if (matrix[i%900,i/900]) -16777216 else -1 }
        assertEquals(text, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(900,900,pixels)))).text)
    }
}
