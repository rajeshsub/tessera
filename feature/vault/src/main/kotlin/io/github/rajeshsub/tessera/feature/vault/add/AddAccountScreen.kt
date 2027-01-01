package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.otp.Base32
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.icons.LocalBrandIcons
import io.github.rajeshsub.tessera.feature.vault.theme.CodeFont
import io.github.rajeshsub.tessera.feature.vault.ui.Field
import io.github.rajeshsub.tessera.feature.vault.ui.GroupDialog
import io.github.rajeshsub.tessera.feature.vault.ui.LiveCode
import io.github.rajeshsub.tessera.feature.vault.ui.MoreOptions
import io.github.rajeshsub.tessera.feature.vault.ui.Note
import io.github.rajeshsub.tessera.feature.vault.ui.NoteKind
import io.github.rajeshsub.tessera.feature.vault.ui.Remark
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.SmallButton
import io.github.rajeshsub.tessera.feature.vault.ui.SquareTile
import io.github.rajeshsub.tessera.feature.vault.ui.TextAction
import io.github.rajeshsub.tessera.feature.vault.ui.ValueRow
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton
import io.github.rajeshsub.tessera.feature.vault.ui.groupsOf

/** After a scan: the account with its code, to check, name and save. */
@Composable
internal fun CheckAccountScreen(
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onChooseIcon: () -> Unit,
    viewModel: AddAccountViewModel,
) = AddForm("Check and save", onCancel, onSaved, viewModel) { form, errors ->
    val key = remember(form.key) { runCatching { Base32.decode(form.key) }.getOrDefault(ByteArray(0)) }
    val name = form.service.ifBlank { form.account }
    Row(verticalAlignment = Alignment.CenterVertically) {
        SquareTile(name, form.icon, 104.dp)
        LiveCode(key, form.settings, Modifier.padding(start = 18.dp, end = 14.dp))
    }
    FormColumn {
        Text("If the site asks for a code now, type this one.", style = MaterialTheme.typography.bodyLarge)
        IconHelp(name, form.icon, onChooseIcon)
        NameFields(form, errors, viewModel)
        GroupRow(form.group, viewModel)
        MoreOptions(form.settings, viewModel::changeSettings, errors.settings)
    }
}

@Composable
internal fun TypeKeyScreen(
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onChooseIcon: () -> Unit,
    viewModel: AddAccountViewModel,
) = AddForm("Type a key", onCancel, onSaved, viewModel) { form, errors ->
    val clipboard = LocalClipboardManager.current
    FormColumn {
        NameFields(form, errors, viewModel)
        Field(
            "Key",
            form.key,
            viewModel::changeKey,
            hint = "The site shows it under its QR code. Spaces and capitals don't matter.",
            error = errors.key,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = CodeFont, fontSize = 18.sp),
            // Keeps the keyboard from learning the key and from correcting it.
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                ),
            singleLine = false,
            trailing = {
                TextAction("Paste", { clipboard.getText()?.let { viewModel.pasteKey(it.text) } })
            },
        )
        IconHelp(form.service, form.icon, onChooseIcon)
        GroupRow(form.group, viewModel)
        MoreOptions(form.settings, viewModel::changeSettings, errors.settings)
    }
}

@Composable
private fun AddForm(
    title: String,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    viewModel: AddAccountViewModel,
    content: @Composable ColumnScope.(AddForm, AddErrors) -> Unit,
) {
    val form by viewModel.form.collectAsState()
    val errors by viewModel.errors.collectAsState()
    val isSaved by viewModel.isSaved.collectAsState()
    LaunchedEffect(isSaved) { if (isSaved) onSaved() }

    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            ScreenBar(title, "Cancel", onCancel, icon = R.drawable.ic_close)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { content(form, errors) }
            Column(Modifier.padding(20.dp, 8.dp, 20.dp, 20.dp)) {
                errors.save?.let { Remark(it, Modifier.padding(bottom = 10.dp), isError = true) }
                WideButton("Save account", viewModel::save)
            }
        }
    }
}

@Composable
private fun FormColumn(content: @Composable ColumnScope.() -> Unit) =
    Column(
        Modifier.fillMaxWidth().padding(20.dp, 18.dp, 20.dp, 0.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )

@Composable
private fun NameFields(
    form: AddForm,
    errors: AddErrors,
    viewModel: AddAccountViewModel,
) {
    Field("Service", form.service, viewModel::changeService, error = errors.service)
    Field("Account (optional)", form.account, viewModel::changeAccount)
}

/** Says when no icon fits the name, and offers to choose one. */
@Composable
private fun IconHelp(
    service: String,
    icon: AccountIcon,
    onChoose: () -> Unit,
) {
    val icons = LocalBrandIcons.current
    // Only once it is known, so that the note doesn't flash by.
    val hasNone by produceState(false, service, icon, icons) {
        value = service.isNotBlank() && icon == AccountIcon.Automatic && icons?.brandFor(icon, service) == null
    }
    if (!hasNone) return
    Note(NoteKind.PLAIN) {
        Text("No icon found for \u201c${service.trim()}\u201d", style = MaterialTheme.typography.titleMedium)
        Text("It shows letters. You can choose an icon now or later.", style = MaterialTheme.typography.bodyMedium)
        SmallButton("Choose an icon", onChoose, Modifier.padding(top = 12.dp))
    }
}

@Composable
private fun GroupRow(
    group: String?,
    viewModel: AddAccountViewModel,
) {
    var isChoosing by rememberSaveable { mutableStateOf(false) }
    val accounts by viewModel.accounts.collectAsState()
    ValueRow("Group", group ?: "None", "Change", { isChoosing = true })
    if (isChoosing) {
        GroupDialog(
            group,
            groupsOf(accounts.map { it.group } + group),
            onChoose = {
                viewModel.changeGroup(it)
                isChoosing = false
            },
            onDismiss = { isChoosing = false },
        )
    }
}
