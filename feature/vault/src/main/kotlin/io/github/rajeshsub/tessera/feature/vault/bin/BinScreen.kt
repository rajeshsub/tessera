package io.github.rajeshsub.tessera.feature.vault.bin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.subtitle
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.data.vault.BIN_DAYS
import io.github.rajeshsub.tessera.feature.vault.ui.Ask
import io.github.rajeshsub.tessera.feature.vault.ui.Remark
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.SquareTile
import io.github.rajeshsub.tessera.feature.vault.ui.TextAction

@Composable
fun BinScreen(
    onBack: () -> Unit,
    viewModel: BinViewModel = hiltViewModel(),
) {
    val accounts by viewModel.accounts.collectAsState()
    val error by viewModel.error.collectAsState()
    var toDelete by remember { mutableStateOf<Account?>(null) }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenBar("Bin", "Settings", onBack)
            Text(
                if (accounts.isEmpty()) {
                    "The bin is empty. An account that you move here stays for $BIN_DAYS days of use."
                } else {
                    "These make no codes. Each is deleted for good after $BIN_DAYS days on which you open Tessera."
                },
                Modifier.padding(20.dp, 8.dp, 20.dp, 16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            error?.let { Remark(it, Modifier.padding(horizontal = 20.dp), isError = true) }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(accounts, key = Account::id) { account ->
                    BinRow(account, viewModel.daysLeft(account), { viewModel.restore(account) }, { toDelete = account })
                }
            }
        }
    }
    toDelete?.let { account ->
        Ask("Delete ${account.title} for good?", "Delete", {
            viewModel.delete(account)
            toDelete = null
        }, { toDelete = null }) {
            Text("Its key goes with it. If the site still asks for codes from it, you can't sign in there.")
        }
    }
}

@Composable
private fun BinRow(
    account: Account,
    daysLeft: Int,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        SquareTile(account.title, account.icon, 76.dp)
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(account.title, style = MaterialTheme.typography.titleSmall)
            if (account.subtitle.isNotEmpty()) {
                Text(
                    account.subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                if (daysLeft == 1) "1 day left" else "$daysLeft days left",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            TextAction("Restore", onRestore, description = "Restore ${account.title}")
            TextAction("Delete", onDelete, description = "Delete ${account.title} for good")
        }
    }
}
