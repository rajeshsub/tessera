package io.github.rajeshsub.tessera.feature.vault.unlock

internal const val LEAST_LENGTH = 12

/**
 * What is wrong with a new passphrase, or null when it can be used. Whoever has a backup can try
 * passphrases for as long as they like, and starts with these.
 */
internal fun problemWithPassphrase(passphrase: String): String? =
    when {
        passphrase.isEmpty() -> "Type a passphrase first."
        passphrase.length < LEAST_LENGTH ->
            "It has ${passphrase.length} characters and needs at least $LEAST_LENGTH."
        isEasyToGuess(passphrase) -> "This one is easy to guess. Try four words that don't belong together."
        else -> null
    }

/** True when little is left without common words, keyboard rows and repeats. */
private fun isEasyToGuess(passphrase: String): Boolean {
    var rest = passphrase.lowercase()
    COMMON.forEach { rest = rest.replace(it, "") }
    var kept = ""
    var i = 0
    while (i < rest.length) {
        val run = ROWS.maxOf { row -> longestRun(rest, i, row) }
        if (run < LEAST_RUN) kept += rest[i]
        i += if (run < LEAST_RUN) 1 else run
    }
    return kept.toSet().size < LEAST_DIFFERENT
}

private fun longestRun(
    text: String,
    from: Int,
    row: String,
): Int = (minOf(row.length, text.length - from) downTo 1).firstOrNull { text.substring(from, from + it) in row } ?: 0

private const val LEAST_RUN = 3
private const val LEAST_DIFFERENT = 5
private val COMMON =
    listOf(
        "password",
        "passphrase",
        "passw0rd",
        "tessera",
        "authenticator",
        "letmein",
        "welcome",
        "iloveyou",
        "admin",
        "monkey",
        "dragon",
        "football",
        "sunshine",
        "princess",
    )
private val ROWS =
    listOf("abcdefghijklmnopqrstuvwxyz", "01234567890123456789", "qwertyuiop", "asdfghjkl", "zxcvbnm")
        .flatMap { listOf(it, it.reversed()) }
