package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** The three places of the app, on the screens that are one of them. */
@Composable
fun MainBar(
    open: MainTab,
    onOpen: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), color = colors.surfaceVariant) {
        Row(Modifier.navigationBarsPadding().padding(vertical = 8.dp).selectableGroup()) {
            MainTab.entries.forEach { tab ->
                val isOpen = tab == open
                CompositionLocalProvider(
                    LocalContentColor provides if (isOpen) colors.onSurface else colors.onSurfaceVariant,
                ) {
                    Column(
                        Modifier
                            .weight(1f)
                            .selectable(isOpen, role = Role.Tab) { if (!isOpen) onOpen(tab) }
                            .heightIn(min = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
                    ) {
                        TabMark(tab, isOpen)
                        Text(tab.label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/** As high as the phone's own bar at the top, which the app draws behind. */
@Composable
fun StatusBarSpace() = Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
