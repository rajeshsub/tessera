package io.github.rajeshsub.tessera.feature.vault.account

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.names
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.core.otp.Base32
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.add.messageFor
import io.github.rajeshsub.tessera.feature.vault.icons.LocalBrandIcons
import io.github.rajeshsub.tessera.feature.vault.theme.CodeFont
import io.github.rajeshsub.tessera.feature.vault.ui.Ask
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.CodeSettings
import io.github.rajeshsub.tessera.feature.vault.ui.GroupDialog
import io.github.rajeshsub.tessera.feature.vault.ui.LiveCode
import io.github.rajeshsub.tessera.feature.vault.ui.NameDialog
import io.github.rajeshsub.tessera.feature.vault.ui.Remark
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.SettingsFields
import io.github.rajeshsub.tessera.feature.vault.ui.SquareTile
import io.github.rajeshsub.tessera.feature.vault.ui.ValueRow
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

private enum class Changing { SERVICE, NAME, GROUP, SETTINGS }

@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onChooseIcon: () -> Unit,
    viewModel: AccountViewModel,
) {
    val account by viewModel.account.collectAsState()
    val error by viewModel.error.collectAsState()
    val isInBin by viewModel.isInBin.collectAsState()
    var changing by rememberSaveable { mutableStateOf<Changing?>(null) }
    LaunchedEffect(isInBin) { if (isInBin) onBack() }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenBar(account?.title.orEmpty(), "Codes", onBack)
            account?.let { shown ->
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SquareTile(shown.title, shown.icon, 104.dp)
                        LiveCode(shown.secret, shown.settings, Modifier.padding(start = 18.dp, end = 14.dp))
                    }
                    Column(Modifier.padding(20.dp, 18.dp, 20.dp, 24.dp)) {
                        error?.let { Remark(it, isError = true) }
                        Rows(shown, onChooseIcon) { changing = it }
                        WideButton(
                            "Move to bin",
                            viewModel::moveToBin,
                            Modifier.padding(top = 22.dp),
                            ButtonKind.DANGER,
                            R.drawable.ic_bin,
                        )
                    }
                }
                changing?.let { ChangeDialog(it, shown, viewModel) { changing = null } }
            }
        }
    }
}

@Composable
private fun Rows(
    account: Account,
    onChooseIcon: () -> Unit,
    onChange: (Changing) -> Unit,
) {
    // Hidden again as soon as the page is left or the vault is locked.
    var showsKey by remember { mutableStateOf(false) }
    val names = account.names
    ValueRow("Icon", iconName(account), "Change", onChooseIcon)
    ValueRow("Service", names.service.ifEmpty { "None" }, "Change", { onChange(Changing.SERVICE) })
    ValueRow("Account", names.account.ifEmpty { "None" }, "Change", { onChange(Changing.NAME) })
    ValueRow("Group", account.group ?: "None", "Change", { onChange(Changing.GROUP) })
    ValueRow("Codes", account.settings.summary, "Change", { onChange(Changing.SETTINGS) })
    ValueRow(
        "Key",
        if (showsKey) {
            Base32
                .encode(account.secret)
                .trimEnd('=')
                .chunked(4)
                .joinToString(" ")
        } else {
            "Hidden"
        },
        if (showsKey) "Hide" else "Show",
        { showsKey = !showsKey },
        valueStyle =
            MaterialTheme.typography.bodyLarge.copy(
                fontSize = 18.sp,
                fontFamily = if (showsKey) CodeFont else MaterialTheme.typography.bodyLarge.fontFamily,
            ),
    )
}

@Composable
private fun iconName(account: Account): String {
    val icons = LocalBrandIcons.current
    val brand by produceState<String?>(null, account.icon, account.title, icons) {
        value = icons?.brandFor(account.icon, account.title)?.name
    }
    return if (account.icon is AccountIcon.Picture) "Your own picture" else brand ?: "Letters"
}

@Composable
private fun ChangeDialog(
    changing: Changing,
    account: Account,
    viewModel: AccountViewModel,
    onDone: () -> Unit,
) {
    val names = account.names
    when (changing) {
        Changing.SERVICE ->
            NameDialog("Change service", "Service", names.service, viewModel::problemWithService, {
                viewModel.changeService(it)
                onDone()
            }, onDone)
        Changing.NAME ->
            NameDialog("Change account", "Account", names.account, viewModel::problemWithAccountName, {
                viewModel.changeAccountName(it)
                onDone()
            }, onDone)
        Changing.GROUP -> {
            val groups by viewModel.groups.collectAsState()
            GroupDialog(account.group, groups, {
                viewModel.changeGroup(it)
                onDone()
            }, onDone)
        }
        Changing.SETTINGS -> SettingsDialog(account.settings, viewModel, onDone)
    }
}

@Composable
private fun SettingsDialog(
    settings: CodeSettings,
    viewModel: AccountViewModel,
    onDone: () -> Unit,
) {
    var changed by remember { mutableStateOf(settings) }
    var error by remember { mutableStateOf<String?>(null) }
    Ask(
        "Change how codes are made",
        "Save",
        onConfirm = {
            error = viewModel.problemWith(changed)?.let(::messageFor)
            if (error == null) {
                viewModel.changeSettings(changed)
                onDone()
            }
        },
        onDone,
    ) {
        Text(
            "Only the site knows the right settings. With wrong ones, its codes are refused.",
            Modifier.padding(bottom = 16.dp),
        )
        SettingsFields(changed, {
            changed = it
            error = null
        }, error)
    }
}
