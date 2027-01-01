package io.github.rajeshsub.tessera.feature.vault.list

import io.github.rajeshsub.tessera.feature.vault.ui.MainTab

/** Where the list of codes leads. */
class CodesExits(
    val onScan: () -> Unit,
    val onTypeKey: () -> Unit,
    val onOpenAccount: (String) -> Unit,
    val onOpenTab: (MainTab) -> Unit,
)
