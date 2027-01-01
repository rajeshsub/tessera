package io.github.rajeshsub.tessera.feature.vault.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.feature.vault.R

private val Ink = Color(0xFF1E1C2B)
private val Paper = Color(0xFFFCFBF9)
private val Night = Color(0xFF191822)
private val Moon = Color(0xFFF0EEF6)

private val Light =
    Color(0xFFF0EDE7).let { surface ->
        lightColorScheme(
            primary = Color(0xFF2F4FB8),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFDDE4FB),
            onPrimaryContainer = Color(0xFF1B2F78),
            secondaryContainer = Color(0xFFDDE4FB),
            onSecondaryContainer = Color(0xFF1B2F78),
            background = Paper,
            onBackground = Ink,
            surface = Paper,
            onSurface = Ink,
            surfaceVariant = surface,
            onSurfaceVariant = Color(0xFF5D5A6B),
            surfaceContainer = surface,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = surface,
            outline = Color(0xFF7D7989),
            outlineVariant = Color(0xFFDAD6CD),
            error = Color(0xFFA3262F),
            errorContainer = Color(0xFFFBE3E1),
            onErrorContainer = Color(0xFF6B141C),
            inverseSurface = Ink,
            inverseOnSurface = Paper,
            inversePrimary = Color(0xFFAFC0FF),
        )
    }

private val Dark =
    Color(0xFF262532).let { surface ->
        darkColorScheme(
            primary = Color(0xFFAFC0FF),
            onPrimary = Color(0xFF14245F),
            primaryContainer = Color(0xFF2D3B75),
            onPrimaryContainer = Color(0xFFE1E7FD),
            secondaryContainer = Color(0xFF2D3B75),
            onSecondaryContainer = Color(0xFFE1E7FD),
            background = Night,
            onBackground = Moon,
            surface = Night,
            onSurface = Moon,
            surfaceVariant = surface,
            onSurfaceVariant = Color(0xFFB6B2C3),
            surfaceContainer = surface,
            surfaceContainerLow = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = surface,
            outline = Color(0xFF918DA0),
            outlineVariant = Color(0xFF3E3C4B),
            error = Color(0xFFFFB3AF),
            onError = Color(0xFF5A1D22),
            errorContainer = Color(0xFF5A1D22),
            onErrorContainer = Color(0xFFFFDAD7),
            inverseSurface = Moon,
            inverseOnSurface = Night,
            inversePrimary = Color(0xFF2F4FB8),
        )
    }

/** Atkinson Hyperlegible, drawn so that 0 and O, 1 and l can't be mixed up. */
private val Next =
    FontFamily(
        Font(R.font.atkinson_next_regular, FontWeight.Normal),
        Font(R.font.atkinson_next_semibold, FontWeight.SemiBold),
        Font(R.font.atkinson_next_bold, FontWeight.Bold),
    )

/** For codes and keys. */
val CodeFont = FontFamily(Font(R.font.atkinson_mono_semibold, FontWeight.SemiBold))

private fun text(
    size: Int,
    line: Int,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(fontFamily = Next, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

private val Type =
    Typography(
        displaySmall = text(36, 40, FontWeight.Bold),
        headlineLarge = text(28, 32, FontWeight.Bold),
        headlineMedium = text(28, 32, FontWeight.Bold),
        headlineSmall = text(22, 27, FontWeight.Bold),
        titleLarge = text(20, 24, FontWeight.Bold),
        titleMedium = text(17, 22, FontWeight.Bold),
        titleSmall = text(15, 20, FontWeight.Bold),
        bodyLarge = text(17, 24),
        bodyMedium = text(16, 22),
        bodySmall = text(15, 20),
        labelLarge = text(16, 20, FontWeight.SemiBold),
        labelMedium = text(14, 17, FontWeight.SemiBold),
        labelSmall = text(14, 17),
    )

private val Corners = RoundedCornerShape(6.dp)

/** Its own colors on every phone, because the tiles are drawn against them. */
@Composable
fun TesseraTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMoreColors provides if (darkTheme) DarkMore else LightMore) {
        MaterialTheme(
            colorScheme = if (darkTheme) Dark else Light,
            shapes = Shapes(Corners, Corners, Corners, Corners, Corners),
            typography = Type,
            content = content,
        )
    }
}
