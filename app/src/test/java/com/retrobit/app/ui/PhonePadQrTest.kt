package com.retrobit.app.ui

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.retrobit.app.ui.screens.PhonePadQr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhonePadQrTest {
    private val key = "0123456789abcdef0123456789abcdef"

    @Test fun encodedTvQrDecodesToTheManualPairingKey() {
        val ticket = decodeTvQr(PhonePadQr.matrix(key.chunked(4).joinToString("-")))
        assertEquals(PhonePadQr.Ticket(key), ticket)
    }

    @Test fun directQrRoundTripsTheLocalAddressAndSessionCode() {
        val ticket = decodeTvQr(PhonePadQr.matrix(key.uppercase(), "192.168.1.128"))
        assertEquals(PhonePadQr.Ticket(key, "192.168.1.128"), ticket)
        assertEquals(PhonePadQr.Ticket(key), decodeTvQr(PhonePadQr.matrix(key, "8.8.8.8")))
    }

    @Test fun directQrRejectsPublicOrMalformedDestinations() {
        val prefix = "retrobit:phonepad:v2:$key:"
        listOf("8.8.8.8", "127.0.0.1", "192.168.1.256", "192.168.001.128",
            "192.168.1.128:9999", "example.org", "http://192.168.1.128").forEach {
            assertNull(PhonePadQr.parse(prefix + it))
        }
    }

    private fun decodeTvQr(matrix: com.google.zxing.common.BitMatrix): PhonePadQr.Ticket? {
        val width = matrix.width * 4
        val pixels = IntArray(width * width) { index ->
            if (matrix[index % width / 4, index / width / 4]) 0xff000000.toInt() else -1
        }
        val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, width, pixels)))
        return PhonePadQr.parse(QRCodeReader().decode(bitmap).text)
    }

    @Test fun shortCodesAreCaseInsensitiveAndKeepFullQrKeysCompatible() {
        val code = "ABCD-EFGH-JKLM"
        val key = requireNotNull(PhonePadQr.key(code))
        assertEquals(32, key.length)
        assertEquals(key, PhonePadQr.key(code.lowercase()))
        assertEquals(key, decodeTvQr(PhonePadQr.matrix(code))?.code)
        assertNull(PhonePadQr.key("ABCD-EFGH-JKL0"))
        assertNull(PhonePadQr.key("ABCD"))
    }

    @Test fun unrelatedUrlsAndMalformedKeysCannotStartPairing() {
        assertNull(PhonePadQr.parse("https://example.org/retrobit:phonepad:v1:0123456789abcdef0123456789abcdef"))
        assertNull(PhonePadQr.parse("retrobit:phonepad:v1:0123456789abcdef0123456789abcdeg"))
    }
}
