package io.github.rajeshsub.tessera.feature.vault.add

import io.github.rajeshsub.tessera.core.model.OtpProblem
import io.github.rajeshsub.tessera.core.otp.OtpUriRefusal
import io.github.rajeshsub.tessera.data.vault.ImportCount
import io.github.rajeshsub.tessera.data.vault.MigrationCollector
import io.github.rajeshsub.tessera.data.vault.RefusedEntry
import io.github.rajeshsub.tessera.data.vault.RefusedReason

internal fun messageFor(problem: OtpProblem): String =
    when (problem) {
        OtpProblem.NO_KEY -> "Enter the secret key"
        OtpProblem.DIGITS -> "Digits must be 6, 7 or 8"
        OtpProblem.PERIOD -> "Period must be from 1 to 86400 seconds"
        OtpProblem.COUNTER -> "Counter can't be below 0"
    }

internal fun messageFor(refusal: OtpUriRefusal): String =
    when (refusal) {
        OtpUriRefusal.NOT_AN_ACCOUNT -> "This QR code isn't for an account. Still looking."
        OtpUriRefusal.NO_KEY -> "This QR code has no key in it. Still looking."
        OtpUriRefusal.BAD_KEY -> "The key in this QR code is damaged. Still looking."
        OtpUriRefusal.ALGORITHM -> "This account uses an algorithm that Tessera can't use. Still looking."
        OtpUriRefusal.DIGITS -> "This account's codes aren't 6, 7 or 8 digits long. Still looking."
        OtpUriRefusal.PERIOD -> "This account's time setting isn't valid. Still looking."
        OtpUriRefusal.COUNTER -> "This account's counter isn't valid. Still looking."
    }

internal fun messageFor(waiting: MigrationCollector.Progress.Waiting): String {
    val next = (1..waiting.total).first { it !in waiting.have }
    val start = if (waiting.startedOver) "This is from another export, so I started over with it. " else ""
    val have =
        if (waiting.have.size == 1) "Part ${waiting.have.single()}" else "Parts ${waiting.have.joinToString(", ")}"
    val verb = if (waiting.have.size == 1) "is" else "are"
    return "$start$have of ${waiting.total} $verb in. Now show part $next. Nothing is saved until all are in."
}

/** Accounts for every entry of the export: added, already there, or left out with the reason. */
internal fun importedState(
    count: ImportCount,
    refused: List<RefusedEntry>,
): AddAccountViewModel.ScanState.Imported {
    val total = count.added + count.alreadyThere + refused.size
    val lines =
        buildList {
            if (count.alreadyThere > 0) add("Already in Tessera: ${count.alreadyThere}")
            refused.forEach { add("Not added: ${it.name}, because ${reasonFor(it.reason)}") }
            add("Keep the old app until you have compared the codes.")
        }
    return AddAccountViewModel.ScanState.Imported(
        title = "${count.added} of $total accounts added",
        details = lines.joinToString("\n\n"),
    )
}

private fun reasonFor(reason: RefusedReason): String =
    when (reason) {
        RefusedReason.NO_KEY -> "its key is empty"
        RefusedReason.ALGORITHM -> "it uses an algorithm that Tessera can't use"
        RefusedReason.DIGITS -> "its codes have an unknown length"
        RefusedReason.TYPE -> "it is of an unknown type"
        RefusedReason.COUNTER -> "its counter isn't valid"
    }
