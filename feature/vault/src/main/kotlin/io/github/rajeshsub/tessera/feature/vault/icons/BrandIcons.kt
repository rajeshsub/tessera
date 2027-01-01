package io.github.rajeshsub.tessera.feature.vault.icons

import android.content.Context
import android.content.res.AssetManager
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.rajeshsub.tessera.core.model.AccountIcon
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** A brand's name and colors. [BrandIcons.mark] has its drawing. */
data class Brand(
    val name: String,
    val light: BrandColors,
    val dark: BrandColors,
    internal val position: Int,
)

data class BrandColors(
    val tile: Color,
    val mark: Color,
)

/**
 * The brand icons inside the app, written by tools/icons. Nothing is looked up online, so nobody
 * learns which accounts are here.
 */
@Singleton
class BrandIcons(
    private val assets: AssetManager,
    private val ioDispatcher: CoroutineDispatcher,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(context.assets, Dispatchers.IO)

    private class Index(
        val brands: List<Brand>,
        /** By every name a brand has, as [plain] writes it. */
        val byName: Map<String, Brand>,
    )

    private val index: Index by lazy(::readIndex)
    private val marks = ConcurrentHashMap<Int, Path>()

    /** Reads the names ahead, so that the first list of accounts doesn't wait for them. */
    suspend fun prepare() {
        withContext(ioDispatcher) { index }
    }

    suspend fun search(text: String): List<Brand> =
        withContext(ioDispatcher) {
            val wanted = plain(text)
            if (wanted.isEmpty()) return@withContext emptyList()
            index.byName
                .filterKeys { wanted in it }
                .entries
                .sortedWith(compareBy({ !it.key.startsWith(wanted) }, { it.value.name.lowercase() }))
                .map { it.value }
                .distinct()
        }

    suspend fun named(names: List<String>): List<Brand> =
        withContext(ioDispatcher) { names.mapNotNull { index.byName[plain(it)] } }

    /** The brand that [icon] shows for [service], or null when it shows something else. */
    suspend fun brandFor(
        icon: AccountIcon,
        service: String,
    ): Brand? =
        withContext(ioDispatcher) {
            when (icon) {
                is AccountIcon.Brand -> index.byName[plain(icon.name)]
                AccountIcon.Automatic -> match(service)
                AccountIcon.Letters, is AccountIcon.Picture -> null
            }
        }

    /** Whole names only. A name that merely looks like a brand's gets letters, never a wrong icon. */
    private fun match(service: String): Brand? {
        index.byName[plain(service)]?.let { return it }
        // "github.com" and "www.github.com" are GitHub.
        val host = service.trim().lowercase()
        if (' ' in host || '.' !in host) return null
        return index.byName[plain(host.substringBeforeLast('.').substringAfterLast('.'))]
    }

    /** Drawn on a square of [MARK_SIZE]. */
    suspend fun mark(brand: Brand): Path =
        marks[brand.position] ?: withContext(ioDispatcher) {
            val file = "$FOLDER/paths-${brand.position / PER_FILE}.txt"
            val data = assets.open(file).bufferedReader().useLines { it.drop(brand.position % PER_FILE).first() }
            PathParser().parsePathString(data).toPath().also { marks[brand.position] = it }
        }

    /** What [mark] would give, when it has been read before. */
    fun markIfRead(brand: Brand): Path? = marks[brand.position]

    private fun readIndex(): Index {
        val brands = mutableListOf<Brand>()
        val names = mutableMapOf<String, Brand>()
        val otherNames = mutableMapOf<String, Brand>()
        assets.open("$FOLDER/index.tsv").bufferedReader().forEachLine { line ->
            val fields = line.split('\t')
            val (light, dark) = fields.subList(1, 5).map(::colorOf).chunked(2) { BrandColors(it[0], it[1]) }
            val brand = Brand(fields[0], light, dark, brands.size)
            brands += brand
            names.putIfAbsent(plain(brand.name), brand)
            fields[5].split('|').forEach { otherNames.putIfAbsent(plain(it), brand) }
        }
        // A brand's own name goes before another's second name.
        return Index(brands, (otherNames + names) - "")
    }

    private fun colorOf(hex: String) = Color(0xFF000000 or hex.toLong(16))

    companion object {
        const val MARK_SIZE = 24f
        private const val FOLDER = "icons"
        private const val PER_FILE = 64

        private val ACCENTS = Regex("\\p{M}+")

        /** Small letters and digits only, so that "Pay-Pal " and "PayPal" are the same. */
        internal fun plain(name: String): String =
            Normalizer
                .normalize(name, Normalizer.Form.NFD)
                .replace(ACCENTS, "")
                .lowercase()
                .replace("+", "plus")
                .filter(Char::isLetterOrDigit)
    }
}

/** None in previews and in tests of other things: every account then shows letters. */
val LocalBrandIcons = staticCompositionLocalOf<BrandIcons?> { null }
