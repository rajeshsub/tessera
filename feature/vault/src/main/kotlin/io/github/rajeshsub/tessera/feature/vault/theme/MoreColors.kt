package io.github.rajeshsub.tessera.feature.vault.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The colors that Material has no place for. */
@Immutable
data class MoreColors(
    val isDark: Boolean,
    val warning: Color,
    val onWarning: Color,
    val good: Color,
)

internal val LightMore = MoreColors(false, Color(0xFFFFE9B8), Color(0xFF473300), Color(0xFF1D6B45))
internal val DarkMore = MoreColors(true, Color(0xFF4A3800), Color(0xFFFFE2A0), Color(0xFF8FD9AE))

val LocalMoreColors = staticCompositionLocalOf { LightMore }
