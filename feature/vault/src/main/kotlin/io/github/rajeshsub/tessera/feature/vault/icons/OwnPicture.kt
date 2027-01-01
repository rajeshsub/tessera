package io.github.rajeshsub.tessera.feature.vault.icons

import io.github.rajeshsub.tessera.core.model.AccountIcon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Reads a picture that was chosen for an icon. It works in a view model's [scope], because choosing
 * the picture leaves the app, and the screen that asked for it is gone until the vault is open again.
 */
class OwnPicture(
    private val scope: CoroutineScope,
    private val use: (AccountIcon.Picture) -> Unit,
) {
    enum class State { NONE, UNREADABLE, CHOSEN }

    private val _state = MutableStateFlow(State.NONE)
    val state: StateFlow<State> = _state

    fun choose(read: suspend () -> AccountIcon.Picture?) {
        scope.launch {
            val picture = read()
            if (picture != null) use(picture)
            _state.value = if (picture == null) State.UNREADABLE else State.CHOSEN
        }
    }

    fun handled() {
        _state.value = State.NONE
    }
}
