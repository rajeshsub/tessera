package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.runtime.Composable

/** What the scanner needs of a camera. */
internal class CameraUse(
    val isLightOn: Boolean,
    val onText: (String) -> Unit,
    val onUnavailable: () -> Unit,
)

internal typealias CameraSlot = @Composable (CameraUse) -> Unit
