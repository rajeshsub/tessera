package io.github.rajeshsub.tessera.feature.vault

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.core.view.children
import androidx.lifecycle.SavedStateHandle
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.data.vault.AlreadyThere
import io.github.rajeshsub.tessera.data.vault.RefusedEntry
import io.github.rajeshsub.tessera.data.vault.RefusedReason
import io.github.rajeshsub.tessera.data.vault.SafBackupManager
import io.github.rajeshsub.tessera.data.vault.UnlockResult
import io.github.rajeshsub.tessera.feature.vault.account.AccountScreen
import io.github.rajeshsub.tessera.feature.vault.account.AccountViewModel
import io.github.rajeshsub.tessera.feature.vault.add.AddAccountViewModel
import io.github.rajeshsub.tessera.feature.vault.add.AddAccountViewModelTest
import io.github.rajeshsub.tessera.feature.vault.add.CheckAccountScreen
import io.github.rajeshsub.tessera.feature.vault.add.ImportReport
import io.github.rajeshsub.tessera.feature.vault.add.ImportReportScreen
import io.github.rajeshsub.tessera.feature.vault.add.QrScanScreen
import io.github.rajeshsub.tessera.feature.vault.add.TypeKeyScreen
import io.github.rajeshsub.tessera.feature.vault.backup.BackupRestoreScreen
import io.github.rajeshsub.tessera.feature.vault.backup.BackupRestoreViewModel
import io.github.rajeshsub.tessera.feature.vault.bin.BinScreen
import io.github.rajeshsub.tessera.feature.vault.bin.BinViewModel
import io.github.rajeshsub.tessera.feature.vault.export.ExportViewModel
import io.github.rajeshsub.tessera.feature.vault.export.ExportWarningScreen
import io.github.rajeshsub.tessera.feature.vault.fake.FakeBiometricKeystore
import io.github.rajeshsub.tessera.feature.vault.fake.FakeCodeClipboard
import io.github.rajeshsub.tessera.feature.vault.fake.FakePrefsRepository
import io.github.rajeshsub.tessera.feature.vault.fake.FakeVaultRepository
import io.github.rajeshsub.tessera.feature.vault.fake.passphraseDue
import io.github.rajeshsub.tessera.feature.vault.icons.BrandIcons
import io.github.rajeshsub.tessera.feature.vault.icons.ChooseIconScreen
import io.github.rajeshsub.tessera.feature.vault.icons.LocalBrandIcons
import io.github.rajeshsub.tessera.feature.vault.list.AccountListScreen
import io.github.rajeshsub.tessera.feature.vault.list.AccountListViewModel
import io.github.rajeshsub.tessera.feature.vault.list.CodesExits
import io.github.rajeshsub.tessera.feature.vault.settings.SettingsScreen
import io.github.rajeshsub.tessera.feature.vault.settings.SettingsViewModel
import io.github.rajeshsub.tessera.feature.vault.theme.TesseraTheme
import io.github.rajeshsub.tessera.feature.vault.unlock.PassphraseField
import io.github.rajeshsub.tessera.feature.vault.unlock.UnlockScreen
import io.github.rajeshsub.tessera.feature.vault.unlock.UnlockViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Draws every screen on a Pixel 8, on the narrowest phone, and with the largest text. One that can't
 * be drawn fails here. The pictures are in build/screens, for looking at.
 */
@Suppress("TooManyFunctions")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@RunWith(ParameterizedRobolectricTestRunner::class)
class ScreensTest(
    private val look: Look,
) {
    enum class Look(
        val isDark: Boolean = false,
        val textSize: Float = 1f,
        val widthDp: Int = 412,
    ) {
        LIGHT,
        DARK(isDark = true),
        NARROW(widthDp = 320),
        LARGE_TEXT(textSize = 2f),
        NARROW_LARGE_TEXT(textSize = 2f, widthDp = 320),
        SIDEWAYS,
    }

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    init {
        if (look == Look.SIDEWAYS) RuntimeEnvironment.setQualifiers("w915dp-h412dp-land-420dpi")
    }

    private val repo = FakeVaultRepository()
    private val prefs = FakePrefsRepository()

    private fun account(
        service: String?,
        name: String,
        group: String? = null,
    ) = Account("$service$name", OtpType.TOTP, name, service, "1234567890$service".toByteArray(), group = group)

    private val accounts =
        listOf(
            account("GitHub", "work@example.org", "Work"),
            account("Google", "me@example.org", "Personal"),
            account("Cloudflare", "ops@example.org", "Work"),
            account("Discord", "a.very.long.name.indeed@example.org", "Personal"),
            account("A service with a very long name", "me@example.org", "Work"),
            account("Office VPN", "work@example.org", "Work").copy(type = OtpType.HOTP),
            account("Tax office", "me@example.org").copy(digits = 8),
            account("Old forum", "me").copy(digits = 9),
            account(null, "admin", "Home"),
        )

    private fun open(accounts: List<Account> = this.accounts) {
        runBlocking { repo.unlock(charArrayOf('p')) }
        repo.seed(accounts)
    }

    private fun show(content: @Composable () -> Unit) {
        val icons = BrandIcons(compose.activity.assets, Dispatchers.Unconfined)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalBrandIcons provides icons,
                LocalDensity provides Density(density.density * WIDTH_DP / look.widthDp, look.textSize),
            ) { TesseraTheme(look.isDark, content) }
        }
    }

    private fun picture(name: String) {
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(Canvas(picture)) }
        val folder = File("build/screens/${look.name.lowercase()}").apply { mkdirs() }
        File(folder, "$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun showCodes(): AccountListViewModel {
        val viewModel = AccountListViewModel(repo, prefs, FakeCodeClipboard())
        show { AccountListScreen(CodesExits({}, {}, {}, {}), viewModel) }
        return viewModel
    }

    @Test fun codes() {
        open()
        showCodes()
        picture("codes")
        compose.onNodeWithContentDescription("Open GitHub").assertHasClickAction()
        compose.onNodeWithText("Google").performClick()
        picture("codes-copied")
    }

    @Test fun codesSearch() {
        open()
        val viewModel = showCodes()
        viewModel.search("goo")
        picture("codes-search")
        viewModel.search("gogle")
        picture("codes-search-nothing")
    }

    @Test fun noAccounts() {
        open(emptyList())
        showCodes()
        picture("codes-none")
    }

    private fun showUnlock(
        isEnrolled: Boolean,
        isDue: Boolean = false,
        hasKey: Boolean = true,
    ) {
        val keystore = FakeBiometricKeystore(isEnrolled, hasKey)
        val viewModel = UnlockViewModel(repo, keystore, passphraseDue(isDue), Dispatchers.Unconfined)
        show { UnlockScreen({}, viewModel) }
        if (repo.unlockFailure != UnlockResult.WRONG_PASSPHRASE || !repo.unlockShouldSucceed) {
            viewModel.unlock(charArrayOf('p'))
        }
    }

    @Test fun createPassphrase() {
        showUnlock(isEnrolled = false)
        picture("unlock-create")
        compose.onNodeWithText("Create passphrase").performClick()
        picture("unlock-create-short")
    }

    @Test fun fingerprint() {
        repo.setExists(true)
        showUnlock(isEnrolled = true)
        picture("unlock-fingerprint")
    }

    @Test fun passphraseIsDue() {
        repo.setExists(true)
        showUnlock(isEnrolled = true, isDue = true)
        picture("unlock-due")
    }

    @Test fun fingerprintIsLost() {
        repo.setExists(true)
        showUnlock(isEnrolled = true, hasKey = false)
        picture("unlock-fingerprint-lost")
        compose.onNodeWithText("You can turn it on again", substring = true).assertExists()
    }

    /** The fingerprint opens nothing here either, and said so nowhere. */
    @Test fun damagedVaultWithAFingerprint() {
        repo.setExists(true)
        repo.unlockShouldSucceed = false
        repo.unlockFailure = UnlockResult.UNREADABLE
        showUnlock(isEnrolled = true)
        compose.onNodeWithText("Your accounts didn't open").assertExists()
    }

    @Test fun wrongPassphrase() {
        repo.setExists(true)
        repo.unlockShouldSucceed = false
        showUnlock(isEnrolled = false)
        picture("unlock-wrong")
    }

    @Test fun damagedVault() {
        repo.setExists(true)
        repo.unlockShouldSucceed = false
        repo.unlockFailure = UnlockResult.UNREADABLE
        showUnlock(isEnrolled = false)
        picture("unlock-damaged")
    }

    private fun showScanner(text: String?) {
        open()
        val viewModel = AddAccountViewModel(repo, FakeCodeClipboard())
        show { QrScanScreen({}, {}, {}, {}, viewModel, camera = {}) }
        text?.let(viewModel::onScanned)
    }

    @Test fun scan() {
        showScanner(null)
        picture("scan")
    }

    @Test fun scanOfSomethingElse() {
        showScanner("https://example.org")
        picture("scan-problem")
    }

    @Test fun scanOfAnExport() {
        showScanner(AddAccountViewModelTest.PART_1_OF_2)
        picture("scan-part")
    }

    @Test fun noCamera() {
        open()
        show { QrScanScreen({}, {}, {}, {}, AddAccountViewModel(repo, FakeCodeClipboard())) }
        picture("scan-not-allowed")
    }

    @Test fun check() {
        open()
        val viewModel = AddAccountViewModel(repo, FakeCodeClipboard())
        viewModel.onScanned("otpauth://totp/GitHub:me?secret=JBSWY3DPEHPK3PXP")
        show { CheckAccountScreen({}, {}, {}, viewModel) }
        picture("check")
        viewModel.changeService("Stake")
        picture("check-no-icon")
    }

    @Test fun typeKey() {
        open()
        val viewModel = AddAccountViewModel(repo, FakeCodeClipboard())
        show { TypeKeyScreen({}, {}, {}, viewModel) }
        picture("type")
        viewModel.changeService("Cloudflare")
        viewModel.changeKey("JBSW Y3DP 1HPK 3PXP")
        viewModel.save()
        picture("type-mistake")
        compose.onNodeWithText("More options").performClick()
        picture("type-options")
    }

    @Test fun report() {
        val refused = listOf(RefusedEntry("Old forum", RefusedReason.NO_KEY))
        show { ImportReportScreen(ImportReport(22, listOf(AlreadyThere(accounts[0], accounts[0])), refused), {}) }
        picture("report")
    }

    @Test fun accountPage() {
        open()
        val viewModel = AccountViewModel(SavedStateHandle(mapOf("accountId" to accounts[0].id)), repo)
        show { AccountScreen({}, {}, viewModel) }
        picture("account")
    }

    @Test fun chooseIcon() {
        open()
        val own = AccountViewModel(SavedStateHandle(mapOf("accountId" to accounts[0].id)), repo).ownPicture
        show { ChooseIconScreen("Stake", AccountIcon.Automatic, own, {}, {}) }
        picture("icon")
    }

    @Test fun bin() {
        open()
        runBlocking {
            repo.moveToBin(accounts[0].id)
            repo.moveToBin(accounts[4].id)
        }
        show { BinScreen({}, BinViewModel(repo)) }
        picture("bin")
    }

    @Test fun settings() {
        open()
        show { SettingsScreen({}, {}, {}, SettingsViewModel(prefs, FakeBiometricKeystore(), repo, passphraseDue())) }
        picture("settings")
    }

    /** A keyboard that takes it for ordinary text learns the passphrase and suggests it. */
    @Test fun keyboardIsToldThatItIsAPassphrase() {
        show { PassphraseField("Passphrase", "typed", {}) }
        compose.onNode(hasSetTextAction()).performSemanticsAction(SemanticsActions.RequestFocus)
        val field = EditorInfo()
        compose.runOnUiThread { textEditors(compose.activity.window.decorView).first().onCreateInputConnection(field) }
        assertEquals(InputType.TYPE_TEXT_VARIATION_PASSWORD, field.inputType and InputType.TYPE_MASK_VARIATION)
        assertEquals(0, field.inputType and InputType.TYPE_TEXT_FLAG_AUTO_CORRECT)
    }

    private fun textEditors(view: View): List<View> =
        listOf(view).filter(View::onCheckIsTextEditor) +
            (view as? ViewGroup)?.children.orEmpty().flatMap(::textEditors)

    @Test fun backup() {
        open()
        val viewModel = BackupRestoreViewModel(SafBackupManager(File("unused")), repo, prefs, Dispatchers.Unconfined)
        show { BackupRestoreScreen({}, viewModel) }
        picture("backup")
    }

    @Test fun export() {
        show { ExportWarningScreen({}, ExportViewModel(repo, Dispatchers.Unconfined)) }
        picture("export")
    }

    companion object {
        private const val WIDTH_DP = 412f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = Look.entries.map { arrayOf(it) }
    }
}
