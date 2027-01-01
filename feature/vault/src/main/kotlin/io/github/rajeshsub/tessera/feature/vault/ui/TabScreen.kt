package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** One of the three places of the app, with its name on top and the way to the others below. */
@Composable
fun TabScreen(
    tab: MainTab,
    onOpenTab: (MainTab) -> Unit,
    messages: SnackbarHostState,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        snackbarHost = { SnackbarHost(messages) },
        bottomBar = { MainBar(tab, onOpenTab) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp, 18.dp, 20.dp, 24.dp),
        ) {
            Headline(tab.label, Modifier.padding(bottom = 12.dp))
            content()
        }
    }
}
