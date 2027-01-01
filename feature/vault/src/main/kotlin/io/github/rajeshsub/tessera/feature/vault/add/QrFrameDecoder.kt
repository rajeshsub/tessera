package io.github.rajeshsub.tessera.feature.vault.add

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Finds a QR code in one camera frame. Knows nothing of the camera, so it can be tested without one. */
internal class QrFrameDecoder {
    private val reader = QRCodeReader()
    private val hints = mapOf(DecodeHintType.TRY_HARDER to true)

    /**
     * [luminance] is the Y plane. Some phones pad each row, so [rowStride] can be larger than
     * [width], and reading it as if it were [width] gives a skewed picture.
     */
    fun decode(
        luminance: ByteArray,
        rowStride: Int,
        width: Int,
        height: Int,
    ): String? {
        val source = PlanarYUVLuminanceSource(luminance, rowStride, height, 0, 0, width, height, false)
        return decode(source)
    }

    fun decode(source: LuminanceSource): String? = read(source) ?: read(source.invert())

    private fun read(source: LuminanceSource): String? =
        try {
            reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
        } catch (
            @Suppress("SwallowedException") e: ReaderException,
        ) {
            null
        } finally {
            reader.reset()
        }
}
