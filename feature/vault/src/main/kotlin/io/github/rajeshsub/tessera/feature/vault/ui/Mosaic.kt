package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.rajeshsub.tessera.feature.vault.R

/** A floor of tiles with one missing, where [icon] stands: a tessera is one tile of a mosaic. */
@Composable
fun Mosaic(
    rows: Int,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_lock,
) {
    // On its side a phone has no room for it, and what a person came for would be below the screen.
    if (LocalConfiguration.current.screenHeightDp < LEAST_HEIGHT_DP) return
    val gapRow = minOf(2, rows - 1)
    Column(modifier.fillMaxWidth().clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(rows) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(COLUMNS) { column ->
                    val cell = Modifier.weight(1f).aspectRatio(1f)
                    if (row == gapRow && column == GAP_COLUMN) {
                        Box(cell, Alignment.Center) { LineIcon(icon, size = 26.dp) }
                    } else {
                        val color = PATTERN[(row * 7 + column * 5 + (row * column) % 4) % PATTERN.size]
                        Box(cell.glazed(Glazes[color], row + column * 3, shine = 0.12f))
                    }
                }
            }
        }
    }
}

private const val LEAST_HEIGHT_DP = 480
private const val COLUMNS = 8
private const val GAP_COLUMN = 4
private val PATTERN = listOf(0, 1, 2, 0, 6, 1, 3, 0, 4, 2, 8, 7, 1, 0, 5)
