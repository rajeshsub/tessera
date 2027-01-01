package io.github.rajeshsub.tessera.feature.vault.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.model.subtitle
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.CodeText
import io.github.rajeshsub.tessera.feature.vault.ui.CodeTimer
import io.github.rajeshsub.tessera.feature.vault.ui.Headline
import io.github.rajeshsub.tessera.feature.vault.ui.LineIcon
import io.github.rajeshsub.tessera.feature.vault.ui.MainBar
import io.github.rajeshsub.tessera.feature.vault.ui.MainTab
import io.github.rajeshsub.tessera.feature.vault.ui.Mosaic
import io.github.rajeshsub.tessera.feature.vault.ui.NextCode
import io.github.rajeshsub.tessera.feature.vault.ui.ServiceTile
import io.github.rajeshsub.tessera.feature.vault.ui.SmallButton
import io.github.rajeshsub.tessera.feature.vault.ui.StatusBarSpace
import io.github.rajeshsub.tessera.feature.vault.ui.TextAction
import io.github.rajeshsub.tessera.feature.vault.ui.Toast
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton

@Composable
fun AccountListScreen(
    exits: CodesExits,
    viewModel: AccountListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()

    Scaffold(
        topBar = { if (state.total > 0) CodesTop(state, viewModel) },
        floatingActionButton = { if (state.total > 0 && state.query == null) AddButton(exits.onScan) },
        bottomBar = { if (state.query == null) MainBar(MainTab.CODES, exits.onOpenTab) },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            when {
                !state.isReady -> Unit
                state.total == 0 -> NoAccounts(exits)
                state.rows.isEmpty() -> NothingFound(state, viewModel::stopSearch)
                else -> Codes(state, viewModel, exits.onOpenAccount)
            }
            message?.let {
                // Above the Add button, which it would otherwise cover.
                val above = if (state.total > 0 && state.query == null) 84.dp else 12.dp
                Toast(
                    it.text,
                    Modifier.align(Alignment.BottomCenter).padding(12.dp, 0.dp, 12.dp, above),
                    action = "Undo".takeIf { _ -> it.undoId != null },
                    onAction = viewModel::undo,
                )
            }
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    Button(
        onClick,
        Modifier.heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(22.dp, 8.dp),
    ) {
        LineIcon(R.drawable.ic_plus, Modifier.padding(end = 10.dp))
        Text("Add account", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CodesTop(
    state: CodesState,
    viewModel: AccountListViewModel,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth()) {
            // The app draws behind the phone's own bar, so this keeps clear of it.
            StatusBarSpace()
            Row(
                Modifier.padding(start = 12.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.query == null) {
                    SearchButton("Search ${accounts(state.total)}", { viewModel.search("") }, Modifier.weight(1f))
                    TextAction("Lock", viewModel::lock, icon = R.drawable.ic_lock)
                } else {
                    BackHandler(onBack = viewModel::stopSearch)
                    SearchField(state.query, viewModel::search, "Search accounts", Modifier.weight(1f), isOpened = true)
                    TextAction("Cancel", viewModel::stopSearch)
                }
            }
            if (state.query == null && state.groups.isNotEmpty()) Groups(state, viewModel::openGroup)
        }
    }
}

internal fun accounts(count: Int) = if (count == 1) "1 account" else "$count accounts"

@Composable
private fun SearchButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(onClick, modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
        SearchBox { Text(text, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun SearchBox(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LineIcon(R.drawable.ic_search)
        content()
    }
}

@Composable
internal fun SearchField(
    text: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    /** True where the field appears because someone pressed Search, so the keyboard comes with it. */
    isOpened: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    if (isOpened) LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
        SearchBox {
            Box(Modifier.weight(1f)) {
                val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp)
                BasicTextField(
                    text,
                    onChange,
                    Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                ) { typed ->
                    if (text.isEmpty()) {
                        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
                    }
                    typed()
                }
            }
        }
    }
}

@Composable
private fun Groups(
    state: CodesState,
    onOpen: (String?) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        state.groups.forEach { group ->
            val isOpen = group.name == state.group
            Box(
                Modifier
                    .selectable(isOpen, role = Role.Tab) { onOpen(group.name) }
                    .heightIn(min = 48.dp)
                    .drawBehind {
                        val line = 3.dp.toPx()
                        if (isOpen) drawRect(colors.primary, Offset(0f, size.height - line), Size(size.width, line))
                    }.padding(horizontal = 13.dp),
                Alignment.Center,
            ) {
                Text(
                    "${group.name ?: "All"} ${group.count}",
                    color = if (isOpen) colors.onSurface else colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun Codes(
    state: CodesState,
    viewModel: AccountListViewModel,
    onOpenAccount: (String) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        // Room for the last row to come out from under the Add button.
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(state.rows, key = { it.account.id }) { row ->
            CodeRowView(
                row,
                onCopy = { viewModel.copyCode(row) },
                onNewCode = { viewModel.newCode(row.account) },
                onOpen = { onOpenAccount(row.account.id) },
            )
        }
        if (state.query != null) {
            item {
                Text(
                    "${state.rows.size} of ${accounts(state.total)}",
                    Modifier.padding(20.dp, 14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CodeRowView(
    row: CodeRow,
    onCopy: () -> Unit,
    onNewCode: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val back = if (row.isCopied) colors.primaryContainer else Color.Transparent
    val front = if (row.isCopied) colors.onPrimaryContainer else colors.onSurface
    val name = row.account.title
    val tile: @Composable () -> Unit = {
        ServiceTile(
            name,
            row.account.icon,
            Modifier
                .semantics { contentDescription = "Open $name" }
                .clickable(role = Role.Button) { onOpen() },
        )
    }
    BesideTile(tile, Modifier.fillMaxWidth().background(back)) {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = !row.isBroken,
                    onClickLabel = if (row.code.isEmpty()) "Get code" else "Copy code",
                    onLongClickLabel = "Open $name",
                    onLongClick = onOpen,
                    onClick = onCopy,
                ).padding(start = 14.dp, top = 8.dp, end = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Names(row, if (row.isCopied) front else colors.onSurfaceVariant)
                RowBody(row, front)
            }
            when {
                row.isBroken -> Unit
                row.isCopied -> Copied(front)
                row.account.type == OtpType.TOTP -> CodeTimer(row.secondsLeft, row.account.period)
                else -> SmallButton(if (row.code.isEmpty()) "Get code" else "New code", onNewCode)
            }
        }
    }
}

/** The tile is as high as what stands beside it, which grows with the phone's text size. */
@Composable
private fun BesideTile(
    tile: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Layout(listOf(tile, content), modifier) { (tiles, contents), constraints ->
    val side = 76.dp.roundToPx()
    val room = Constraints(maxWidth = (constraints.maxWidth - side).coerceAtLeast(0), minHeight = side)
    val beside = contents.first().measure(room)
    val square = tiles.first().measure(Constraints.fixed(side, beside.height))
    layout(constraints.maxWidth, beside.height) {
        square.placeRelative(0, 0)
        beside.placeRelative(side, 0)
    }
}

@Composable
private fun Names(
    row: CodeRow,
    subtitleColor: Color,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        val style = MaterialTheme.typography.bodySmall
        val end = TextOverflow.Ellipsis
        Text(
            row.account.title,
            Modifier.weight(1f, fill = false),
            fontWeight = FontWeight.Bold,
            style = style,
            maxLines = 1,
            overflow = end,
        )
        if (row.account.subtitle.isNotEmpty()) {
            Text(
                row.account.subtitle,
                Modifier.weight(1f, fill = false),
                subtitleColor,
                style = style,
                maxLines = 1,
                overflow = end,
            )
        }
    }
}

@Composable
private fun RowBody(
    row: CodeRow,
    color: Color,
) {
    when {
        row.isBroken ->
            Text(
                "This account can't make codes. Its key or settings are not valid.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        row.code.isEmpty() ->
            Text(
                "Makes a new code each time you ask",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        else ->
            Row(verticalAlignment = Alignment.Bottom) {
                CodeText(row.code, color = color)
                // Never at the cost of the code itself, which would jump to another size.
                BoxWithConstraints(Modifier.weight(1f).padding(start = 14.dp, bottom = 3.dp)) {
                    val next = row.nextCode.takeIf { !row.isCopied && maxWidth >= NEXT_CODE_WIDTH }
                    if (next != null) NextCode(next)
                }
            }
    }
}

@Composable
private fun Copied(color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LineIcon(R.drawable.ic_check, size = 20.dp, tint = color)
        Text("Copied", color = color, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun NothingFound(
    state: CodesState,
    onShowAll: () -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(20.dp, 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("No account matches \u201c${state.query}\u201d", style = MaterialTheme.typography.titleLarge)
        Text("Check the spelling, or see all ${accounts(state.total)}.", style = MaterialTheme.typography.bodyLarge)
        WideButton("Show all accounts", onShowAll, Modifier.padding(top = 12.dp), ButtonKind.SECOND)
    }
}

@Composable
private fun NoAccounts(exits: CodesExits) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        StatusBarSpace()
        Mosaic(rows = 2, icon = R.drawable.ic_plus)
        Column(Modifier.padding(20.dp, 18.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Headline("Add your first account")
            Text(
                "Open the two-step sign-in page of a site, then scan the QR code it shows.",
                style = MaterialTheme.typography.bodyLarge,
            )
            WideButton("Scan a QR code", exits.onScan, icon = R.drawable.ic_codes)
            WideButton(
                "Move from Google Authenticator",
                exits.onScan,
                kind = ButtonKind.SECOND,
                icon = R.drawable.ic_move,
            )
            WideButton("Type a key", exits.onTypeKey, kind = ButtonKind.QUIET, icon = R.drawable.ic_key)
        }
    }
}

private val NEXT_CODE_WIDTH = 64.dp
