package io.github.rajeshsub.tessera.feature.vault.add

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.google.zxing.RGBLuminanceSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The text of the QR code in the picture at [uri], or null when it has none or can't be read. */
internal suspend fun ContentResolver.readQrCode(uri: Uri): String? =
    withContext(Dispatchers.Default) {
        val decoder = QrFrameDecoder()
        // A large photo is easier to read when it is small, and a dense code only when it is not.
        PICTURE_SIDES.firstNotNullOfOrNull { side ->
            loadPicture(uri, side)?.let { picture ->
                val pixels = IntArray(picture.width * picture.height)
                picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
                decoder.decode(RGBLuminanceSource(picture.width, picture.height, pixels))
            }
        }
    }

private val PICTURE_SIDES = listOf(1200, 2400)

/**
 * The picture, upright, made smaller while it is read until its longer side is below twice [side].
 * Null when unreadable.
 */
internal fun ContentResolver.loadPicture(
    uri: Uri,
    side: Int,
): Bitmap? =
    runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(this, uri)) { decoder, info, _ ->
            // In the phone's ordinary memory, because its points are read one by one.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetSampleSize((maxOf(info.size.width, info.size.height) / side).coerceAtLeast(1))
        }
    }.getOrNull()
