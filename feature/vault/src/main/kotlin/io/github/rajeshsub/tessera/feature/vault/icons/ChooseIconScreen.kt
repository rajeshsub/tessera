package io.github.rajeshsub.tessera.feature.vault.icons

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.feature.vault.R
import io.github.rajeshsub.tessera.feature.vault.add.loadPicture
import io.github.rajeshsub.tessera.feature.vault.list.SearchField
import io.github.rajeshsub.tessera.feature.vault.ui.BrandTile
import io.github.rajeshsub.tessera.feature.vault.ui.ButtonKind
import io.github.rajeshsub.tessera.feature.vault.ui.LineIcon
import io.github.rajeshsub.tessera.feature.vault.ui.Remark
import io.github.rajeshsub.tessera.feature.vault.ui.ScreenBar
import io.github.rajeshsub.tessera.feature.vault.ui.SquareTile
import io.github.rajeshsub.tessera.feature.vault.ui.WideButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private val OFTEN_USED =
    listOf(
        "Google",
        "Apple",
        "GitHub",
        "Facebook",
        "Instagram",
        "X",
        "Reddit",
        "Steam",
        "Discord",
        "PayPal",
        "Dropbox",
        "Cloudflare",
        "Bitwarden",
        "Proton",
        "GitLab",
        "Epic Games",
    )

/** Any brand of the set, letters, or a picture of one's own. */
@Composable
fun ChooseIconScreen(
    service: String,
    icon: AccountIcon,
    ownPicture: OwnPicture,
    onChoose: (AccountIcon) -> Unit,
    onClose: () -> Unit,
) {
    val icons = LocalBrandIcons.current
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val picture by ownPicture.state.collectAsState()
    val close = {
        ownPicture.handled()
        onClose()
    }
    BackHandler(onBack = close)
    LaunchedEffect(picture) { if (picture == OwnPicture.State.CHOSEN) close() }
    val choose = { chosen: AccountIcon ->
        onChoose(chosen)
        close()
    }
    val brands by produceState(emptyList<Brand>(), query, icons) {
        value = icons?.run { if (query.isBlank()) named(OFTEN_USED) else search(query) }.orEmpty()
    }
    val inUse by produceState<Brand?>(null, icon, service, icons) { value = icons?.brandFor(icon, service) }
    val pictures =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            val resolver = context.contentResolver
            if (uri != null) ownPicture.choose { resolver.readTilePicture(uri) }
        }

    Scaffold { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            ScreenBar(
                if (service.isBlank()) "Icon" else "Icon for $service",
                "Cancel",
                close,
                icon = R.drawable.ic_close,
            )
            SearchField(query, { query = it }, "Search all icons", Modifier.padding(12.dp, 8.dp).fillMaxWidth())
            LazyVerticalGrid(
                GridCells.Adaptive(88.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)),
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (query.isBlank()) {
                    wide {
                        LettersRow(
                            service,
                            inUse == null && icon !is AccountIcon.Picture,
                        ) { choose(AccountIcon.Letters) }
                    }
                    wide {
                        Column(Modifier.padding(20.dp, 18.dp, 20.dp, 8.dp)) {
                            WideButton("Use a picture from the phone", {
                                pictures.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            }, kind = ButtonKind.SECOND, icon = R.drawable.ic_picture)
                            if (picture ==
                                OwnPicture.State.UNREADABLE
                            ) {
                                Remark("That picture can't be read. Choose another one.", isError = true)
                            }
                        }
                    }
                }
                wide { Caption(captionFor(query, brands.size)) }
                items(brands, key = Brand::name) { brand ->
                    BrandChoice(brand, brand == inUse) {
                        choose(AccountIcon.Brand(brand.name))
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.wide(content: @Composable () -> Unit) =
    item(span = {
        GridItemSpan(maxLineSpan)
    }) { content() }

private fun captionFor(
    query: String,
    found: Int,
) = when {
    query.isBlank() -> "Often used"
    found == 0 -> "No icon has that name. Letters or a picture of your own always work."
    found == 1 -> "1 icon"
    else -> "$found icons"
}

@Composable
private fun Caption(text: String) =
    Text(text, Modifier.padding(20.dp, 12.dp, 20.dp, 6.dp), MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun LettersRow(
    service: String,
    isInUse: Boolean,
    onChoose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (isInUse) colors.primaryContainer else Color.Transparent)
            .selectable(isInUse, role = Role.RadioButton, onClick = onChoose)
            .padding(end = 14.dp),
        Arrangement.spacedBy(14.dp),
        Alignment.CenterVertically,
    ) {
        val color = if (isInUse) colors.onPrimaryContainer else colors.onSurface
        SquareTile(service, AccountIcon.Letters, 76.dp)
        Text("Letters", Modifier.weight(1f), color, style = MaterialTheme.typography.titleMedium)
        if (isInUse) {
            LineIcon(R.drawable.ic_check, size = 20.dp, tint = color)
            Text("In use", color = color, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun BrandChoice(
    brand: Brand,
    isInUse: Boolean,
    onChoose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .background(if (isInUse) colors.primaryContainer else Color.Transparent)
            .selectable(isInUse, role = Role.RadioButton, onClick = onChoose),
    ) {
        BrandTile(brand, Modifier.fillMaxWidth().aspectRatio(1f))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(4.dp, 7.dp, 4.dp, 8.dp),
            Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        ) {
            if (isInUse) LineIcon(R.drawable.ic_check, size = 17.dp, tint = colors.onPrimaryContainer)
            Text(
                brand.name,
                color = if (isInUse) colors.onPrimaryContainer else colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isInUse) FontWeight.Bold else null,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The middle of a picture, small enough to keep in the vault beside the key. */
internal suspend fun ContentResolver.readTilePicture(uri: Uri): AccountIcon.Picture? =
    withContext(Dispatchers.IO) {
        val picture = loadPicture(uri, TILE_PIXELS) ?: return@withContext null
        val side = minOf(picture.width, picture.height)
        val middle = Bitmap.createBitmap(picture, (picture.width - side) / 2, (picture.height - side) / 2, side, side)
        val tile = Bitmap.createScaledBitmap(middle, TILE_PIXELS, TILE_PIXELS, true)
        // PNG keeps what is see-through, which logos often are.
        val bytes = ByteArrayOutputStream().also { tile.compress(Bitmap.CompressFormat.PNG, 100, it) }
        AccountIcon.Picture(bytes.toByteArray())
    }

private const val TILE_PIXELS = 192
