package io.github.rajeshsub.tessera.feature.vault.navigation

import kotlinx.serialization.Serializable

@Serializable
object Unlock

@Serializable
object AccountList

/** Everything about one new account. Its screens share one view model, so that they show the same account. */
@Serializable
object AddAccount

@Serializable
object QrScan

@Serializable
object TypeKey

@Serializable
object CheckAccount

@Serializable
object ChooseNewIcon

@Serializable
object ImportReportRoute

@Serializable
data class AccountDetails(
    val accountId: String,
)

@Serializable
object ChooseAccountIcon

@Serializable
object Bin

@Serializable
object Settings

@Serializable
object ExportWarning

@Serializable
object BackupRestore
