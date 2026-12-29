package io.github.rajeshsub.tessera.feature.vault

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import io.github.rajeshsub.tessera.feature.vault.navigation.AccountList
import io.github.rajeshsub.tessera.feature.vault.navigation.Unlock

/**
 * Puts the unlock screen over whatever is open as soon as the vault is locked, and covers that
 * screen until it is there. The screen below stays on the back stack, so a half-typed form or a
 * file picked in another app is still there after unlocking.
 */
@Composable
internal fun LockGate(
    navController: NavHostController,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val entry by navController.currentBackStackEntryAsState()
    val atUnlock = entry?.destination?.hasRoute<Unlock>() == true
    // A screen that is still on its way out counts as showing.
    val showing by navController.visibleEntries.collectAsState()
    val showsOther = showing.any { !it.destination.hasRoute<Unlock>() } || (entry != null && !atUnlock)

    LaunchedEffect(isUnlocked, atUnlock) {
        if (!isUnlocked && entry != null && !atUnlock) {
            navController.navigate(Unlock) { launchSingleTop = true }
        }
    }
    Box(modifier) {
        content()
        if (!isUnlocked && showsOther) {
            Surface(Modifier.fillMaxSize().testTag(LOCK_COVER)) {}
        }
    }
}

internal const val LOCK_COVER = "lock cover"

/** No animation to or from the unlock screen, or the screen under it would show while it fades. */
internal fun <T> AnimatedContentTransitionScope<NavBackStackEntry>.lockAware(transition: () -> T): T? {
    val touchesUnlock = listOf(initialState, targetState).any { it.destination.hasRoute<Unlock>() }
    return if (touchesUnlock) null else transition()
}

/** On the unlock screen Back leaves the app. It never reveals the screen that is covered. */
@Composable
internal fun LeaveAppOnBack(navController: NavHostController) {
    val context = LocalContext.current
    BackHandler(enabled = navController.previousBackStackEntry != null) {
        (context as? Activity)?.moveTaskToBack(true)
    }
}

/** Leaves the unlock screen: back to what it covered, or to the accounts when the app has just started. */
internal fun NavHostController.leaveUnlock() {
    if (previousBackStackEntry != null) {
        popBackStack<Unlock>(inclusive = true)
    } else {
        navigate(AccountList) { popUpTo<Unlock> { inclusive = true } }
    }
}
