package io.github.rajeshsub.tessera.feature.vault.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.feature.vault.icons.Brand
import io.github.rajeshsub.tessera.feature.vault.icons.BrandIcons
import io.github.rajeshsub.tessera.feature.vault.icons.LocalBrandIcons
import io.github.rajeshsub.tessera.feature.vault.theme.LocalMoreColors

private sealed interface Face {
    data object NotReadYet : Face

    data object Letters : Face

    data class Mark(
        val brand: Brand,
        val path: Path,
    ) : Face

    data class Photo(
        val image: ImageBitmap,
    ) : Face
}

/**
 * The square in front of an account: the service's own mark, a chosen picture, or letters. It says
 * nothing to a screen reader, because the service's name is always beside it.
 */
@Composable
fun ServiceTile(
    service: String,
    icon: AccountIcon,
    modifier: Modifier = Modifier,
) {
    val face = faceOf(service, icon)
    Box(modifier.clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        when (face) {
            Face.NotReadYet -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant))
            Face.Letters -> LetterTile(service)
            is Face.Mark -> BrandMark(face.brand, face.path)
            is Face.Photo ->
                Image(face.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun faceOf(
    service: String,
    icon: AccountIcon,
): Face {
    val photo =
        remember(icon) {
            (icon as? AccountIcon.Picture)
                ?.let { BitmapFactory.decodeByteArray(it.image, 0, it.image.size) }
                ?.asImageBitmap()
        }
    if (photo != null) return Face.Photo(photo)
    val icons = LocalBrandIcons.current ?: return Face.Letters
    val face by produceState<Face>(Face.NotReadYet, service, icon, icons) {
        val brand = icons.brandFor(icon, service)
        value = if (brand == null) Face.Letters else Face.Mark(brand, icons.mark(brand))
    }
    return face
}

/** One brand of the icon set, for choosing it. */
@Composable
fun BrandTile(
    brand: Brand,
    modifier: Modifier = Modifier,
) {
    val icons = LocalBrandIcons.current
    val path by produceState(icons?.markIfRead(brand), brand, icons) { value = icons?.mark(brand) }
    Box(modifier.clearAndSetSemantics {}) { BrandMark(brand, path) }
}

@Composable
private fun BrandMark(
    brand: Brand,
    path: Path?,
) {
    val colors = if (LocalMoreColors.current.isDark) brand.dark else brand.light
    Canvas(Modifier.fillMaxSize().background(colors.tile)) {
        val side = size.minDimension * MARK_SHARE
        val scale = side / BrandIcons.MARK_SIZE
        path ?: return@Canvas
        drawContext.canvas.save()
        drawContext.transform.translate((size.width - side) / 2, (size.height - side) / 2)
        scale(scale, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, colors.mark) }
        drawContext.canvas.restore()
    }
}

@Composable
private fun LetterTile(service: String) {
    val glaze = glazeFor(service)
    BoxWithConstraints(Modifier.fillMaxSize().glazed(glaze, service.hashCode()), Alignment.Center) {
        // Sized by the tile and not by the phone's text setting, as the marks beside it are.
        val size = with(LocalDensity.current) { (minOf(maxWidth, maxHeight) * LETTER_SHARE).toSp() }
        Text(
            lettersFor(service),
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = size, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

/** A fired tile: one flat color with a lighter half, turned by [turn]. */
fun Modifier.glazed(
    color: Color,
    turn: Int,
    shine: Float = 0.07f,
) = background(color).drawBehind {
    val half =
        Path().apply {
            when (turn.mod(4)) {
                0 -> listOf(0f to 0f, size.width to 0f, 0f to size.height)
                1 -> listOf(0f to size.height, 0f to 0f, size.width to size.height)
                2 -> listOf(size.width to 0f, size.width to size.height, 0f to 0f)
                else -> return@drawBehind
            }.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y) else lineTo(x, y) }
            close()
        }
    drawPath(half, Color.White.copy(alpha = shine))
}

/** White letters have a contrast of at least 4.5 on each. */
val Glazes =
    listOf(0xFF2F4FB8, 0xFF1C6A96, 0xFF0F7075, 0xFFB23A48, 0xFF8A5A00, 0xFF5B6B1F, 0xFF7B3F86, 0xFFA8482A, 0xFF4F586B)
        .map(::Color)

internal fun glazeFor(service: String): Color = Glazes[service.lowercase().hashCode().mod(Glazes.size)]

internal fun lettersFor(service: String): String {
    val letters = service.filter(Char::isLetterOrDigit)
    // Whole characters, because half of one from outside the common set shows as a box.
    val end = letters.offsetByCodePoints(0, minOf(2, letters.codePointCount(0, letters.length)))
    return letters.substring(0, end).replaceFirstChar(Char::titlecase).ifEmpty { "?" }
}

private const val MARK_SHARE = 0.53f
private const val LETTER_SHARE = 0.34f

/** Square, at the size a list row or a heading needs. */
@Composable
fun SquareTile(
    service: String,
    icon: AccountIcon,
    side: Dp,
) = ServiceTile(service, icon, Modifier.size(side))
