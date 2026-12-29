package io.github.rajeshsub.tessera.feature.vault.add

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.random.Random

/** Camera frames made here: gray, noisy, and padded the way some phones pad them. */
class QrFrameDecoderTest {
    private val decoder = QrFrameDecoder()
    private val link = "otpauth://totp/Example:alice@example.org?secret=JBSWY3DPEHPK3PXP&issuer=Example"

    private class Frame(
        val bytes: ByteArray,
        val stride: Int,
        val width: Int,
        val height: Int,
    )

    @Suppress("LongParameterList")
    private fun frame(
        text: String,
        width: Int = 640,
        height: Int = 480,
        padding: Int = 0,
        size: Int = 300,
        dark: Int = 40,
        light: Int = 200,
    ): Frame {
        val code =
            QRCodeWriter().encode(
                text,
                BarcodeFormat.QR_CODE,
                size,
                size,
                mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L),
            )
        val stride = width + padding
        val random = Random(1)
        val bytes = ByteArray(stride * height) { random.nextInt(256).toByte() }
        val left = (width - size) / 2
        val top = (height - size) / 2
        for (y in 0 until height) {
            for (x in 0 until width) {
                val inCode = x - left in 0 until size && y - top in 0 until size
                val shade = if (inCode && code[x - left, y - top]) dark else light
                bytes[y * stride + x] = (shade + random.nextInt(-12, 13)).toByte()
            }
        }
        return Frame(bytes, stride, width, height)
    }

    private fun decode(frame: Frame) = decoder.decode(frame.bytes, frame.stride, frame.width, frame.height)

    @Test fun readsAnOrdinaryCode() = assertEquals(link, decode(frame(link)))

    @Test fun readsFramesWithPaddedRows() = assertEquals(link, decode(frame(link, padding = 64)))

    @Test fun readsLightOnDark() = assertEquals(link, decode(frame(link, dark = 210, light = 30)))

    @Test fun readsTheDenseCodeOfAnExport() {
        val export = "otpauth-migration://offline?data=" + "QmFzZTY0".repeat(110)
        assertEquals(export, decode(frame(export, width = 1600, height = 1200, size = 900)))
    }

    @Test fun emptyFrameHasNoCode() = assertNull(decode(Frame(ByteArray(640 * 480), 640, 640, 480)))

    @Test fun keepsReadingAfterFramesWithoutACode() {
        repeat(3) { decode(Frame(Random(it).nextBytes(640 * 480), 640, 640, 480)) }
        assertEquals(link, decode(frame(link)))
    }
}
