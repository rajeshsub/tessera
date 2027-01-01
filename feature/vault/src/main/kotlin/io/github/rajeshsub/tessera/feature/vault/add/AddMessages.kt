package io.github.rajeshsub.tessera.feature.vault.add

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.OtpProblem
import io.github.rajeshsub.tessera.core.model.OtpRules
import io.github.rajeshsub.tessera.core.model.subtitle
import io.github.rajeshsub.tessera.core.model.title
import io.github.rajeshsub.tessera.core.otp.Base32
import io.github.rajeshsub.tessera.core.otp.OtpUriRefusal
import io.github.rajeshsub.tessera.data.vault.AlreadyThere
import io.github.rajeshsub.tessera.data.vault.MigrationCollector
import io.github.rajeshsub.tessera.data.vault.RefusedEntry
import io.github.rajeshsub.tessera.data.vault.RefusedReason

internal fun messageFor(problem: OtpProblem): String =
    when (problem) {
        OtpProblem.NO_KEY -> "Type the key."
        OtpProblem.DIGITS -> "A code has 6, 7 or 8 digits."
        OtpProblem.PERIOD -> "A code lasts from 1 to 86400 seconds."
        OtpProblem.COUNTER -> "The counter can't be below 0 or above ${OtpRules.COUNTER.last}."
    }

/** What is wrong with a key as typed, and where, or null when it can be used. */
internal fun keyError(key: String): String? {
    val typed = key.filterNot { it.isWhitespace() || it == '-' }.trimEnd('=')
    if (typed.isEmpty()) return messageFor(OtpProblem.NO_KEY)
    val at = typed.indexOfFirst { runCatching { Base32.decode(it.toString()) }.isFailure }
    if (at < 0) return null
    val block = at / BLOCK
    val where = if (block < ORDINALS.size) "the ${ORDINALS[block]} block of four" else "near character ${at + 1}"
    return "A key never has a ${typed[at]} in it. Check $where. Nothing is saved yet."
}

private const val BLOCK = 4
private val ORDINALS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth")

internal fun problemFor(refusal: OtpUriRefusal): ScanState.Looking {
    val title =
        when (refusal) {
            OtpUriRefusal.NOT_AN_ACCOUNT -> "This QR code isn't for an account"
            OtpUriRefusal.NO_KEY -> "This QR code has no key in it"
            OtpUriRefusal.BAD_KEY -> "The key in this QR code is damaged"
            OtpUriRefusal.ALGORITHM -> "Tessera doesn't know this account's algorithm"
            OtpUriRefusal.DIGITS -> "This account's codes aren't 6, 7 or 8 digits long"
            OtpUriRefusal.PERIOD -> "This account's time setting isn't valid"
            OtpUriRefusal.COUNTER -> "This account's counter isn't valid"
        }
    return ScanState.Looking(title, "Still looking. Try the one on the site's two-step sign-in page.", isProblem = true)
}

internal fun waitingFor(waiting: MigrationCollector.Progress.Waiting): ScanState.Looking {
    val next = (1..waiting.total).first { it !in waiting.have }
    val have = waiting.have
    val isIn =
        if (have.size ==
            1
        ) {
            "Part ${have.single()} of ${waiting.total} is in"
        } else {
            "${have.size} of ${waiting.total} parts are in"
        }
    val restart = if (waiting.startedOver) "This is from another export, so I started over with it. " else ""
    return ScanState.Looking(
        title = "$isIn. Now show part $next.",
        details = "${restart}Nothing is saved until every part is in.",
        partsIn = have,
        parts = waiting.total,
    )
}

/** What became of every entry of an export. */
data class ImportReport(
    val added: Int,
    val alreadyThere: List<AlreadyThere>,
    val refused: List<RefusedEntry>,
) {
    val total: Int get() = added + alreadyThere.size + refused.size

    /** The name of each one left out, with the reason. */
    val leftOut: List<Pair<String, String>>
        get() =
            alreadyThere.map { (account, sameAs) ->
                nameOf(account) to
                    if (nameOf(account) == nameOf(sameAs)) {
                        "It is here already, with the same key."
                    } else {
                        "It is here already as ${nameOf(sameAs)}, with the same key."
                    }
            } + refused.map { it.name to reasonFor(it.reason) }
}

/** Its names in one line, as "GitHub, alice". */
internal fun nameOf(account: Account): String =
    listOf(account.title, account.subtitle).filter(String::isNotEmpty).joinToString(", ")

private fun reasonFor(reason: RefusedReason): String =
    when (reason) {
        RefusedReason.NO_KEY -> "Its key is empty in the other app, so it can't make codes."
        RefusedReason.ALGORITHM -> "Tessera doesn't know its algorithm."
        RefusedReason.DIGITS -> "The length of its codes is unknown."
        RefusedReason.TYPE -> "It is of an unknown type."
        RefusedReason.COUNTER -> "Its counter isn't valid."
    }
