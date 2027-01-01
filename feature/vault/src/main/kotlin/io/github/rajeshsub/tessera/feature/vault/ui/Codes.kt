package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.feature.vault.theme.CodeFont

/** "482913" as "482 913", "18467025" as "1846 7025". */
fun grouped(code: String): AnnotatedString =
    buildAnnotatedString {
        if (code.length < 6) {
            append(code)
        } else {
            append(code.take(code.length / 2))
            // In this font a space is as wide as a digit, which would make two numbers of one.
            withStyle(SpanStyle(letterSpacing = (-0.28).em)) { append(' ') }
            append(code.drop(code.length / 2))
        }
    }

/** Digit by digit, because a screen reader would otherwise say a number in the hundred thousands. */
fun spoken(code: String): String = code.toList().joinToString(" ")

private val CodeStyle =
    TextStyle(fontFamily = CodeFont, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp)

/** As large as [largest], or as large as the width allows. A code is never cut off or wrapped. */
@Composable
fun CodeText(
    code: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    largest: TextUnit = 36.sp,
) {
    val measurer = rememberTextMeasurer()
    val text = grouped(code)
    BoxWithConstraints(modifier) {
        val style =
            remember(text.length, constraints.maxWidth, largest, measurer) {
                val wanted = CodeStyle.copy(fontSize = largest, lineHeight = largest * 1.15f)
                // Every digit is equally wide, so any digits do for measuring.
                val width = measurer.measure("0".repeat(text.length), wanted, maxLines = 1).size.width
                val share = minOf(1f, constraints.maxWidth / width.toFloat())
                wanted.copy(fontSize = largest * share, lineHeight = largest * share * 1.15f)
            }
        Text(
            text,
            Modifier.semantics { contentDescription = spoken(code) },
            color = color,
            style = style,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The code that follows, for the last seconds of the one beside it. */
@Composable
fun NextCode(
    code: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text("Next", color = muted, style = MaterialTheme.typography.labelSmall)
        CodeText(code, color = muted, largest = 18.sp)
    }
}

/** Six cells that empty as the code runs out, with the seconds under them. */
@Composable
fun CodeTimer(
    secondsLeft: Int,
    period: Int,
    modifier: Modifier = Modifier,
) {
    val isLow = secondsLeft <= LAST_SECONDS
    val color = if (isLow) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val filled = ((secondsLeft * CELLS + period / 2) / period).coerceIn(1, CELLS)
    Column(
        modifier.widthIn(min = 34.dp).clearAndSetSemantics { contentDescription = "$secondsLeft seconds left" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(CELLS / 3) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(3) { column ->
                        val isFilled = row * 3 + column < filled
                        Box(
                            Modifier
                                .size(8.dp)
                                .background(if (isFilled) color else MaterialTheme.colorScheme.outlineVariant),
                        )
                    }
                }
            }
        }
        Text(
            "$secondsLeft s",
            color = if (isLow) color else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isLow) FontWeight.Bold else null,
            maxLines = 1,
        )
    }
}

/** When the next code appears and the timer turns red. */
const val LAST_SECONDS = 5
private const val CELLS = 6
