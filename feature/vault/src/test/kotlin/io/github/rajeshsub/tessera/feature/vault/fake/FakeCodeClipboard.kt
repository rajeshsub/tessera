package io.github.rajeshsub.tessera.feature.vault.fake

import io.github.rajeshsub.tessera.feature.vault.list.CodeClipboard

class FakeCodeClipboard : CodeClipboard {
    /** What was copied, and after how long it goes. */
    val copies = mutableListOf<Pair<String, Long>>()

    override fun copy(
        code: String,
        clearAfterMs: Long,
    ) {
        copies += code to clearAfterMs
    }

    val forgotten = mutableListOf<String>()

    override fun forget(text: String) {
        forgotten += text
    }
}
