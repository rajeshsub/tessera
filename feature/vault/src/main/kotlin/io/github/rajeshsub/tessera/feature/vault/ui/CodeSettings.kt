package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpRules
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.otp.TotpGenerator
import io.github.rajeshsub.tessera.feature.vault.R
import kotlinx.coroutines.delay

/** How an account makes its codes, beside its key. */
data class CodeSettings(
    val type: OtpType = OtpType.TOTP,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val period: Int = 30,
    val counter: Long = 0L,
) {
    val summary: String
        get() {
            val kind = if (type == OtpType.TOTP) "Time-based" else "Counter-based"
            val pace = if (type == OtpType.TOTP) "every $period seconds" else "next is number ${counter + 1}"
            val algorithm = if (algorithm == OtpAlgorithm.SHA1) "" else ", ${algorithm.name}"
            return "$kind, $digits digits, $pace$algorithm"
        }
}

/** The settings that hardly anyone needs, closed until they are asked for. */
@Composable
fun MoreOptions(
    settings: CodeSettings,
    onChange: (CodeSettings) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    // An error in there must not hide.
    if (error != null) isOpen = true
    Column(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { isOpen = !isOpen }
                .semantics { stateDescription = if (isOpen) "Open" else "Closed" }
                .heightIn(min = 72.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("More options", style = MaterialTheme.typography.titleMedium)
                Text(
                    settings.summary,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            LineIcon(R.drawable.ic_down, Modifier.rotate(if (isOpen) 180f else 0f))
        }
        if (isOpen) SettingsFields(settings, onChange, error)
    }
}

@Composable
fun SettingsFields(
    settings: CodeSettings,
    onChange: (CodeSettings) -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Choice("Codes change", OtpType.entries, settings.type, { onChange(settings.copy(type = it)) }) {
            if (it == OtpType.TOTP) "With time" else "When asked"
        }
        Choice("Digits", OtpRules.DIGITS.toList(), settings.digits, { onChange(settings.copy(digits = it)) })
        Choice("Algorithm", OtpAlgorithm.entries, settings.algorithm, { onChange(settings.copy(algorithm = it)) })
        if (settings.type == OtpType.TOTP) {
            NumberField("Seconds a code lasts", settings.period.toLong()) {
                onChange(settings.copy(period = it.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()))
            }
        } else {
            NumberField("Counter", settings.counter) { onChange(settings.copy(counter = it)) }
        }
        error?.let { Remark(it, isError = true) }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: Long,
    onChange: (Long) -> Unit,
) {
    // Kept as text, so that it can be empty while someone is typing. Empty counts as 0.
    var text by rememberSaveable { mutableStateOf(value.toString()) }
    Field(
        label,
        text,
        { typed ->
            text = typed.filter(Char::isDigit).take(18)
            onChange(text.toLongOrNull() ?: 0)
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun <T> Choice(
    label: String,
    options: List<T>,
    chosen: T,
    onChoose: (T) -> Unit,
    name: (T) -> String = { it.toString() },
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            options.forEach { option ->
                val isChosen = option == chosen
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .background(if (isChosen) colors.primaryContainer else Color.Transparent)
                        .border(1.5.dp, if (isChosen) colors.primary else colors.outline)
                        .selectable(isChosen, role = Role.RadioButton) { onChoose(option) }
                        .padding(4.dp),
                    Alignment.Center,
                ) {
                    Text(
                        name(option),
                        color = if (isChosen) colors.onPrimaryContainer else colors.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** The code that a key makes right now, with its timer, so that it can be typed into the site at once. */
@Composable
fun LiveCode(
    key: ByteArray,
    settings: CodeSettings,
    modifier: Modifier = Modifier,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1_000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000 - System.currentTimeMillis() % 1_000)
            now = System.currentTimeMillis() / 1_000
        }
    }
    // A counter-based code may be used once only, so it is made in the list, where the count is saved.
    val canShow =
        OtpRules.problemWith(settings.type, key.size, settings.digits, settings.period, settings.counter) == null
    if (!canShow || settings.type == OtpType.HOTP) return
    Row(modifier, Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        with(settings) {
            CodeText(
                TotpGenerator.generate(key, now, digits, period, algorithm),
                Modifier.weight(1f, fill = false),
                largest = 38.sp,
            )
            CodeTimer(TotpGenerator.secondsRemaining(now, period), period)
        }
    }
}
