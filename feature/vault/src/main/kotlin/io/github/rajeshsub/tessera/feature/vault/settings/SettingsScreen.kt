package io.github.rajeshsub.tessera.feature.vault.settings

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.rajeshsub.tessera.feature.vault.ui.MainTab
import io.github.rajeshsub.tessera.feature.vault.ui.TabScreen
import io.github.rajeshsub.tessera.feature.vault.ui.ValueRow
import io.github.rajeshsub.tessera.feature.vault.unlock.PassphraseField
import javax.crypto.Cipher

@Suppress("LongMethod")
@Composable
fun SettingsScreen(
    onOpenTab: (MainTab) -> Unit,
    onOpenBin: () -> Unit,
    onExport: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val clipboardTimeout by viewModel.clipboardTimeout.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()
    val enrollBusy by viewModel.enrollBusy.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    var showEnrollDialog by remember { mutableStateOf(false) }
    var enrollPassword by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsViewModel.UiEffect.PromptBiometric -> {
                    showEnrollDialog = false
                    showBiometricEnrollPrompt(context, effect.cipher) { authenticatedCipher ->
                        viewModel.finishBiometricEnrollment(authenticatedCipher, enrollPassword.toCharArray())
                        enrollPassword = ""
                    }
                }
                is SettingsViewModel.UiEffect.BiometricEnrolled ->
                    snackbar.showSnackbar("Your fingerprint unlocks Tessera now")
                is SettingsViewModel.UiEffect.BiometricDisabled ->
                    snackbar.showSnackbar("Only your passphrase unlocks Tessera now")
                is SettingsViewModel.UiEffect.Error -> snackbar.showSnackbar(effect.message)
            }
        }
    }

    if (showEnrollDialog) {
        EnrollBiometricDialog(
            password = enrollPassword,
            onPasswordChange = { enrollPassword = it },
            isBusy = enrollBusy,
            onConfirm = {
                viewModel.enrollBiometric(enrollPassword.toCharArray())
            },
            onDismiss = {
                showEnrollDialog = false
                enrollPassword = ""
            },
        )
    }

    TabScreen(MainTab.SETTINGS, onOpenTab, snackbar) {
        SwitchRow("Unlock with a fingerprint", "Your passphrase always works too.", biometricEnabled) { isOn ->
            if (isOn) showEnrollDialog = true else viewModel.disableBiometric()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ClipboardRow(clipboardTimeout, viewModel::setClipboardTimeout)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ValueRow("Bin", "Accounts you removed", "Open", onOpenBin)
        ValueRow("Move to another app", "Export the keys without a lock", "Open", onExport)
    }
}

@Composable
private fun ClipboardRow(
    seconds: Int,
    onChange: (Int) -> Unit,
) {
    Column(Modifier.padding(vertical = 14.dp)) {
        Text("A copied code clears after $seconds seconds", style = MaterialTheme.typography.bodyLarge)
        Slider(
            seconds.toFloat(),
            { onChange(it.toInt()) },
            Modifier.fillMaxWidth().semantics { contentDescription = "Seconds until a copied code clears" },
            valueRange = 10f..120f,
            steps = 10,
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    details: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(isOn, role = Role.Switch, onValueChange = onChange).heightIn(min = 72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                details,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(isOn, onCheckedChange = null)
    }
}

@Composable
private fun EnrollBiometricDialog(
    password: String,
    onPasswordChange: (String) -> Unit,
    isBusy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = { Text("Unlock with a fingerprint") },
        text = {
            Column {
                Text("Type your passphrase once more to turn this on.")
                Spacer(Modifier.height(8.dp))
                PassphraseField("Passphrase", password, onPasswordChange, enabled = !isBusy)
                if (isBusy) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = password.isNotEmpty() && !isBusy,
            ) { Text("Turn on") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isBusy) { Text("Cancel") }
        },
    )
}

private fun showBiometricEnrollPrompt(
    context: android.content.Context,
    cipher: Cipher,
    onSuccess: (Cipher) -> Unit,
) {
    val activity = context as? FragmentActivity ?: return
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
        BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    result.cryptoObject?.cipher?.let(onSuccess)
                }
            },
        )
    val info =
        BiometricPrompt.PromptInfo
            .Builder()
            .setTitle("Use your fingerprint")
            .setSubtitle("It will unlock Tessera from now on")
            .setNegativeButtonText("Cancel")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
    prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
}
