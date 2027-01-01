package io.github.rajeshsub.tessera.feature.vault.unlock

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.ui.Ask
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.Field
import io.github.rajeshsub.tessera.feature.vault.ui.Headline
import io.github.rajeshsub.tessera.feature.vault.ui.Mosaic
import io.github.rajeshsub.tessera.feature.vault.ui.Note
import io.github.rajeshsub.tessera.feature.vault.ui.NoteKind
import io.github.rajeshsub.tessera.feature.vault.ui.Remark
import io.github.rajeshsub.tessera.feature.vault.ui.TextAction
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton
import io.github.rajeshsub.tessera.feature.vault.unlock.UnlockViewModel.Way

@Composable
fun UnlockScreen(
    onUnlocked: () -> Unit,
    viewModel: UnlockViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val exists by viewModel.exists.collectAsState()
    val awaitsBackup by viewModel.awaitsBackupPassphrase.collectAsState()
    val way by viewModel.way.collectAsState()
    var choosesPassphrase by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state) { if (state is UnlockViewModel.State.Unlocked) onUnlocked() }

    when {
        !exists -> CreatePassphrase(state, viewModel)
        state is UnlockViewModel.State.Damaged -> Damaged(viewModel)
        // The fingerprint opens the vault that was here before, not the backup.
        awaitsBackup -> EnterPassphrase("Unlock the backup", RESTORED, state, viewModel)
        way == Way.FINGERPRINT && !choosesPassphrase -> UseFingerprint(state, viewModel) { choosesPassphrase = true }
        else -> EnterPassphrase("Unlock Tessera", reasonFor(way), state, viewModel)
    }
}

private const val RESTORED = "It is in place. Type the passphrase it was made with, even if you use another one now."

/** Why the fingerprint isn't asked for this time. */
private fun reasonFor(way: Way): String? =
    when (way) {
        Way.PASSPHRASE_IS_DUE ->
            "Tessera asks for your passphrase after a restart and every two weeks, " +
                "so that you don't forget it."
        Way.FINGERPRINT_IS_LOST ->
            "Your fingerprint can't open Tessera any more, because something changed on this phone. " +
                "You can turn it on again in Settings."
        Way.FINGERPRINT, Way.PASSPHRASE -> null
    }

@Composable
private fun UnlockLayout(
    title: String,
    rows: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            Mosaic(rows)
            Column(
                Modifier.padding(20.dp, 18.dp, 20.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Headline(title)
                content()
            }
        }
    }
}

@Composable
private fun UseFingerprint(
    state: UnlockViewModel.State,
    viewModel: UnlockViewModel,
    onUsePassphrase: () -> Unit,
) {
    val context = LocalContext.current
    val usePassphrase = {
        viewModel.clearError()
        onUsePassphrase()
    }
    // Asks at once, so that opening the app takes one touch.
    LaunchedEffect(Unit) { showBiometricPrompt(context, viewModel, usePassphrase) }
    UnlockLayout("Unlock Tessera", rows = 5) {
        (state as? UnlockViewModel.State.Error)?.let { Remark(it.message, isError = true) }
        WideButton("Use fingerprint", {
            showBiometricPrompt(context, viewModel, usePassphrase)
        }, icon = R.drawable.ic_fingerprint)
        WideButton("Use passphrase", usePassphrase, kind = ButtonKind.QUIET)
    }
}

@Composable
private fun EnterPassphrase(
    title: String,
    reason: String?,
    state: UnlockViewModel.State,
    viewModel: UnlockViewModel,
) {
    var passphrase by remember { mutableStateOf("") }
    val unlock = { if (passphrase.isNotEmpty()) viewModel.unlock(passphrase.toCharArray()) }
    UnlockLayout(title, rows = 5) {
        reason?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
        PassphraseField(
            "Passphrase",
            passphrase,
            {
                passphrase = it
                viewModel.clearError()
            },
            error = (state as? UnlockViewModel.State.Error)?.message,
            onDone = unlock,
        )
        SubmitButton("Unlock", state, unlock)
    }
}

@Composable
private fun Damaged(viewModel: UnlockViewModel) {
    UnlockLayout("Your accounts didn't open", rows = 2) {
        Note(NoteKind.ERROR) {
            Text(
                "Your passphrase isn't the problem. The file that holds your accounts can't be read.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text("Try again first. If it stays like this, restore a backup.", style = MaterialTheme.typography.bodyLarge)
        WideButton("Try again", viewModel::tryAgain)
        RestoreButton(viewModel, replacesVault = true)
    }
}

@Composable
private fun CreatePassphrase(
    state: UnlockViewModel.State,
    viewModel: UnlockViewModel,
) {
    var passphrase by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var wasPressed by remember { mutableStateOf(false) }
    val problem = problemWithPassphrase(passphrase)
    val create = {
        wasPressed = true
        if (problem == null && again == passphrase) viewModel.createVault(passphrase.toCharArray())
    }

    UnlockLayout("Create a passphrase", rows = 2) {
        Text(
            "It locks your accounts on this phone. Nobody else can open them, and nobody can reset it for you.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Column {
            PassphraseField(
                "Passphrase",
                passphrase,
                { passphrase = it },
                hint =
                    "At least $LEAST_LENGTH characters. " +
                        "Four words that don't belong together are easy to remember.",
                error = problem.takeIf { wasPressed },
                imeAction = ImeAction.Next,
            )
            if (problem == null) Remark("Long enough")
        }
        PassphraseField(
            "The same passphrase again",
            again,
            { again = it },
            error =
                "This is not the same as the one above.".takeIf {
                    wasPressed &&
                        problem == null &&
                        again != passphrase
                },
            onDone = create,
        )
        (state as? UnlockViewModel.State.Error)?.let { Remark(it.message, isError = true) }
        SubmitButton("Create passphrase", state, create)
        RestoreButton(viewModel)
    }
}

@Composable
private fun RestoreButton(
    viewModel: UnlockViewModel,
    replacesVault: Boolean = false,
) {
    var isAsking by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val chooseBackup =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            val resolver = context.contentResolver
            if (uri != null) viewModel.restore { resolver.openInputStream(uri) }
        }
    val choose = { chooseBackup.launch(arrayOf("*/*")) }
    WideButton(
        "I have a backup to restore",
        { if (replacesVault) isAsking = true else choose() },
        kind = ButtonKind.QUIET,
    )
    if (isAsking) {
        Ask("Replace the damaged file?", "Choose a backup", {
            isAsking = false
            choose()
        }, { isAsking = false }) {
            Text("The backup takes its place. Accounts that aren't in the backup are lost.")
        }
    }
}

@Composable
private fun SubmitButton(
    text: String,
    state: UnlockViewModel.State,
    onClick: () -> Unit,
) {
    val isBusy = state == UnlockViewModel.State.Busy
    WideButton(if (isBusy) "One moment" else text, onClick, Modifier.padding(top = 6.dp), enabled = !isBusy)
}

@Suppress("LongParameterList")
@Composable
internal fun PassphraseField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    hint: String? = null,
    error: String? = null,
    imeAction: ImeAction = ImeAction.Done,
    enabled: Boolean = true,
    onDone: () -> Unit = {},
) {
    var isShown by remember { mutableStateOf(false) }
    Field(
        label,
        value,
        onChange,
        hint = hint,
        error = error,
        enabled = enabled,
        visualTransformation = if (isShown) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions =
            KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailing = {
            TextAction(
                if (isShown) "Hide" else "Show",
                { isShown = !isShown },
                icon = if (isShown) R.drawable.ic_eye_off else R.drawable.ic_eye,
                description = if (isShown) "Hide passphrase" else "Show passphrase",
            )
        },
    )
}

private fun showBiometricPrompt(
    context: android.content.Context,
    viewModel: UnlockViewModel,
    onUsePassphrase: () -> Unit,
) {
    val cipher = viewModel.getBiometricDecryptCipher() ?: return
    val activity = context as? FragmentActivity ?: return
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
        BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    result.cryptoObject?.cipher?.let { viewModel.unlockWithBiometric(it) }
                }

                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence,
                ) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON) onUsePassphrase()
                }
            },
        )
    val info =
        BiometricPrompt.PromptInfo
            .Builder()
            .setTitle("Unlock Tessera")
            .setSubtitle("Your codes are locked")
            .setNegativeButtonText("Use passphrase")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
    prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
}
