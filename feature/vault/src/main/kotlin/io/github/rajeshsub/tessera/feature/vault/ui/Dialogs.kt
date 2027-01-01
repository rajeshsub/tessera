package io.github.rajeshsub.tessera.feature.vault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.rajeshsub.tessera.feature.vault.R

@Suppress("LongParameterList")
@Composable
fun Ask(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancel: String = "Cancel",
    content: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = { Column(Modifier.verticalScroll(rememberScrollState())) { content() } },
    confirmButton = { TextAction(confirm, onConfirm) },
    dismissButton = { TextAction(cancel, onDismiss) },
    shape = MaterialTheme.shapes.small,
    containerColor = MaterialTheme.colorScheme.background,
)

/** Changes one name. [problem] says what is wrong with it, or null when it can be saved. */
@Composable
fun NameDialog(
    title: String,
    label: String,
    value: String,
    problem: (String) -> String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(value) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Ask(
        title,
        "Save",
        onConfirm = {
            error = problem(text.trim())
            if (error == null) onSave(text.trim())
        },
        onDismiss,
    ) {
        Field(
            label,
            text,
            {
                text = it
                error = null
            },
            error = error,
        )
    }
}

/** Chooses one of the groups there are, none, or a new one. */
@Composable
fun GroupDialog(
    group: String?,
    groups: List<String>,
    onChoose: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var isNew by rememberSaveable { mutableStateOf(false) }
    if (isNew) {
        NameDialog(
            "New group",
            "Name",
            "",
            problem = { if (it.isEmpty()) "Type a name for the group." else null },
            onSave = { name -> onChoose(groups.find { it.equals(name, ignoreCase = true) } ?: name) },
            onDismiss,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (listOf(null) + groups).forEach { name -> GroupLine(name, name == group) { onChoose(name) } }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { isNew = true }.heightIn(min = 52.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    LineIcon(R.drawable.ic_plus, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        "New group",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        },
        confirmButton = { TextAction("Cancel", onDismiss) },
        shape = MaterialTheme.shapes.small,
        containerColor = MaterialTheme.colorScheme.background,
    )
}

@Composable
private fun GroupLine(
    name: String?,
    isChosen: Boolean,
    onChoose: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectable(isChosen, role = Role.RadioButton, onClick = onChoose).heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name ?: "No group",
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isChosen) FontWeight.Bold else null,
        )
        if (isChosen) LineIcon(R.drawable.ic_check, tint = MaterialTheme.colorScheme.primary)
    }
}

/** The groups in use, in the order of the alphabet. */
fun groupsOf(names: List<String?>): List<String> =
    names.filterNotNull().distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)
