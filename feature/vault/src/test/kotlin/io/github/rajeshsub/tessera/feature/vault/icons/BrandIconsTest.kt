package io.github.rajeshsub.tessera.feature.vault.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.luminance
import io.github.rajeshsub.tessera.core.model.AccountIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class BrandIconsTest {
    private val icons = BrandIcons(RuntimeEnvironment.getApplication().assets, Dispatchers.Unconfined)

    private suspend fun match(service: String) = icons.brandFor(AccountIcon.Automatic, service)?.name

    @Test fun findsABrandByTheNamesItGoesBy() =
        runTest {
            for (name in listOf("GitHub", "github", " Git Hub ", "github.com", "www.github.com")) {
                assertEquals(name, "GitHub", match(name))
            }
            assertEquals("X", match("Twitter"))
            assertEquals("discord.js", match("discord.js"))
        }

    /** A wrong icon is worse than none. */
    @Test fun neverGuesses() =
        runTest {
            for (name in listOf("Stake", "GitHub Enterprise", "Gith", "", "...", "my github.com login")) {
                assertNull(name, match(name))
            }
        }

    @Test fun whatWasChosenGoesFirst() =
        runTest {
            assertNull(icons.brandFor(AccountIcon.Letters, "GitHub"))
            assertEquals("GitLab", icons.brandFor(AccountIcon.Brand("GitLab"), "GitHub")?.name)
            assertNull(icons.brandFor(AccountIcon.Brand("No longer in the set"), "GitHub"))
        }

    @Test fun searchPutsNamesThatStartWithItFirst() =
        runTest {
            val found = icons.search("disc").map { it.name }
            assertTrue("$found", found.take(3).all { it.startsWith("Disc", ignoreCase = true) })
            assertTrue("Discord" in found)
            assertTrue(icons.search(" ").isEmpty())
        }

    /** Android reads some drawings differently from a browser, and one that it can't read would crash a list. */
    @Test fun everyIconCanBeDrawnInsideItsSquare() =
        runTest {
            val all = ('a'..'z').flatMap { icons.search("$it") } + ('0'..'9').flatMap { icons.search("$it") }
            val brands = all.distinct()
            assertTrue("${brands.size} icons", brands.size > 3_000)
            // An account keeps its icon by name.
            assertEquals(brands.size, brands.distinctBy { it.name }.size)
            for (brand in brands) {
                val points =
                    icons
                        .mark(brand)
                        .asAndroidPath()
                        .approximate(0.05f)
                        .toList()
                assertTrue(brand.name, points.size > 6)
                // Three numbers a point: how far along it is, then where it is.
                val places = points.filterIndexed { i, _ -> i % 3 != 0 }
                assertTrue("${brand.name}: ${places.min()} to ${places.max()}", places.all { it in -SLACK..24 + SLACK })
            }
        }

    @Test fun everyMarkStandsOutFromItsTile() =
        runTest {
            val brands = ('a'..'z').flatMap { icons.search("$it") }.distinct()
            for (brand in brands) {
                for (colors in listOf(brand.light, brand.dark)) {
                    assertTrue(brand.name, contrast(colors.tile, colors.mark) >= 2.99)
                }
            }
        }

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val (low, high) = listOf(a, b).map { it.luminance() }.sorted()
        return (high + 0.05) / (low + 0.05)
    }

    private companion object {
        const val SLACK = 0.3f
    }
}
