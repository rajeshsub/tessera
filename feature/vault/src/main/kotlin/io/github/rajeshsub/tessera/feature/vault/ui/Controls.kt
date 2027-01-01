package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.theme.LocalMoreColors

enum class ButtonKind { MAIN, SECOND, QUIET, DANGER }

/** A line icon. It says nothing to a screen reader, because words are always beside it. */
@Composable
fun LineIcon(
    @DrawableRes drawable: Int,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
) = Icon(painterResource(drawable), contentDescription = null, modifier.size(size), tint)

/** As wide as the screen, for the steps a screen is about. */
@Composable
fun WideButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.MAIN,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) = KindButton(text, onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), kind, icon, enabled)

@Composable
fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.SECOND,
) = KindButton(text, onClick, modifier.heightIn(min = 48.dp), kind, null, true, PaddingValues(14.dp, 6.dp))

@Suppress("LongParameterList")
@Composable
private fun KindButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    kind: ButtonKind,
    @DrawableRes icon: Int?,
    enabled: Boolean,
    padding: PaddingValues = PaddingValues(18.dp, 8.dp),
) {
    val shape = MaterialTheme.shapes.small
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        icon?.let { LineIcon(it, Modifier.padding(end = 10.dp)) }
        Text(text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
    when (kind) {
        ButtonKind.MAIN -> Button(onClick, modifier, enabled, shape, contentPadding = padding) { content() }
        ButtonKind.SECOND ->
            Button(
                onClick,
                modifier,
                enabled,
                shape,
                ButtonDefaults.buttonColors(colors.primaryContainer, colors.onPrimaryContainer),
                contentPadding = padding,
            ) { content() }
        ButtonKind.QUIET -> TextButton(onClick, modifier, enabled, shape, contentPadding = padding) { content() }
        ButtonKind.DANGER ->
            OutlinedButton(
                onClick,
                modifier,
                enabled,
                shape,
                ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                border = BorderStroke(2.dp, colors.error),
                contentPadding = padding,
            ) { content() }
    }
}

/** An action written in a line of its own, such as "Lock" or "Change". */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    /** What a screen reader says, where [text] alone doesn't say what it is about. */
    description: String? = null,
) = TextButton(
    onClick,
    modifier.heightIn(min = 48.dp).then(
        if (description == null) Modifier else Modifier.semantics { contentDescription = description },
    ),
    shape = MaterialTheme.shapes.small,
    contentPadding = PaddingValues(horizontal = 12.dp),
) {
    icon?.let { LineIcon(it, Modifier.padding(end = 7.dp)) }
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}

/** The top of a screen that is opened from another. */
@Composable
fun ScreenBar(
    title: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int = R.drawable.ic_back,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 4.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextAction(action, onAction, icon = icon)
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun Headline(
    text: String,
    modifier: Modifier = Modifier,
) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)

/** A label, a box to type in, and under it what is wrong, if anything is. */
@Suppress("LongParameterList")
@Composable
fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: String? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val isFocused by interaction.collectIsFocusedAsState()
    val edge =
        when {
            error != null -> BorderStroke(2.5.dp, colors.error)
            isFocused -> BorderStroke(2.5.dp, colors.primary)
            else -> BorderStroke(1.5.dp, colors.outline)
        }
    Column(modifier.fillMaxWidth()) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().semantics { error?.let { error(it) } },
            enabled = enabled,
            textStyle = textStyle.copy(color = colors.onSurface),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            visualTransformation = visualTransformation,
            interactionSource = interaction,
            cursorBrush = SolidColor(colors.primary),
        ) { typed ->
            // The label is inside the field, so a screen reader says it together with what was typed. A
            // content description would be read in the place of what was typed.
            Column {
                Text(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp))
                hint?.let { Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                Row(
                    Modifier
                        .padding(top = 5.dp)
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .border(edge, MaterialTheme.shapes.small)
                        .padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 14.dp)) { typed() }
                    trailing?.invoke()
                }
            }
        }
        error?.let { Remark(it, isError = true) }
    }
}

/** What is wrong, or right, with what was typed. Read out as soon as it appears. */
@Composable
fun Remark(
    text: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
) {
    val color = if (isError) MaterialTheme.colorScheme.error else LocalMoreColors.current.good
    Row(
        modifier.padding(top = 7.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(if (isError) R.drawable.ic_warn else R.drawable.ic_check, Modifier.padding(top = 1.dp), 20.dp, color)
        Text(text, color = color, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

enum class NoteKind { PLAIN, WARNING, ERROR }

@Composable
fun Note(
    kind: NoteKind,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val more = LocalMoreColors.current
    val colors = MaterialTheme.colorScheme
    val (back, front) =
        when (kind) {
            NoteKind.PLAIN -> colors.surfaceVariant to colors.onSurface
            NoteKind.WARNING -> more.warning to more.onWarning
            NoteKind.ERROR -> colors.errorContainer to colors.onErrorContainer
        }
    Surface(modifier.fillMaxWidth(), MaterialTheme.shapes.small, back, front) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (kind != NoteKind.PLAIN) LineIcon(R.drawable.ic_warn, size = 24.dp)
            Column(content = content)
        }
    }
}

/** A setting with its value, and the way to change it. */
@Suppress("LongParameterList")
@Composable
fun ValueRow(
    label: String,
    value: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    valueStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
) {
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp).semantics(mergeDescendants = true) {}) {
                Text(
                    label,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(value, style = valueStyle)
            }
            TextAction(action, onAction, description = "$action ${label.lowercase()}")
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** A message at the foot of the screen, over whatever is there. */
@Composable
fun Toast(
    text: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        MaterialTheme.shapes.small,
        colors.inverseSurface,
        colors.inverseOnSurface,
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
            action?.let {
                TextButton(onAction, Modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.small) {
                    Text(it, color = colors.inversePrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

enum class MainTab(
    val label: String,
    @DrawableRes val icon: Int,
) {
    CODES("Codes", R.drawable.ic_codes),
    BACKUP("Backup", R.drawable.ic_backup),
    SETTINGS("Settings", R.drawable.ic_settings),
}

/** The square mark behind the icon of the open tab. */
@Composable
internal fun TabMark(
    tab: MainTab,
    isOpen: Boolean,
) {
    val back = if (isOpen) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Box(
        Modifier.background(back, MaterialTheme.shapes.small).size(width = 64.dp, height = 32.dp),
        contentAlignment = Alignment.Center,
    ) { LineIcon(tab.icon) }
}
