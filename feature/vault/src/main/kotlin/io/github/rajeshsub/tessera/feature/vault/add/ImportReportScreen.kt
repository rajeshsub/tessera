package io.github.rajeshsub.tessera.feature.vault.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.theme.CodeFont
import io.github.rajeshsub.tessera.feature.vault.ui.Headline
import io.github.rajeshsub.tessera.feature.vault.ui.Note
import io.github.rajeshsub.tessera.feature.vault.ui.NoteKind
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

/** Accounts for every entry of an export, with the reason for each one that was left out. */
@Composable
internal fun ImportReportScreen(
    report: ImportReport,
    onClose: () -> Unit,
) {
    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            ScreenBar("Accounts moved in", "Close", onClose, icon = R.drawable.ic_close)
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 18.dp, 20.dp, 24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Headline("${report.added} of ${report.total} accounts are in")
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Tally(report.added, "added", Color(0xFF2F4FB8), 1.5f)
                    Tally(report.alreadyThere.size, "already here", Color(0xFF4F586B), 1.2f)
                    Tally(report.refused.size, "not added", Color(0xFFB23A48), 1.2f)
                }
                if (report.leftOut.isNotEmpty()) {
                    Column {
                        report.leftOut.forEach { (name, reason) ->
                            Column(Modifier.padding(vertical = 14.dp).semantics(mergeDescendants = true) {}) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(reason, style = MaterialTheme.typography.bodyMedium)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                Note(NoteKind.WARNING) {
                    Text(
                        "Keep the old app and everything in it. Next, compare the codes side by side.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                WideButton("Show the codes", onClose)
            }
        }
    }
}

@Composable
private fun RowScope.Tally(
    count: Int,
    what: String,
    color: Color,
    width: Float,
) {
    Column(
        Modifier
            .weight(width)
            .fillMaxHeight()
            .background(color)
            .padding(10.dp, 12.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text("$count", color = Color.White, fontFamily = CodeFont, fontSize = 34.sp, lineHeight = 38.sp)
        Text(what, color = Color.White, style = MaterialTheme.typography.titleSmall)
    }
}
