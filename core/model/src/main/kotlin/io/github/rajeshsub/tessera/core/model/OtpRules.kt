package io.github.rajeshsub.tessera.core.model

/** What stops an account from making codes. */
enum class OtpProblem {
    NO_KEY,
    DIGITS,
    PERIOD,
    COUNTER,
}

/** The limits an account must keep to. Nothing outside them is saved, and nothing outside them is guessed. */
object OtpRules {
    val DIGITS = 6..8
    val PERIOD_SECONDS = 1..86_400

    /** Far above what anyone uses up, and far enough from the largest number to go on counting. */
    val COUNTER = 0..1_000_000_000_000_000L

    @Suppress("ReturnCount")
    fun problemWith(
        type: OtpType,
        keyBytes: Int,
        digits: Int,
        period: Int,
        counter: Long,
    ): OtpProblem? {
        if (keyBytes == 0) return OtpProblem.NO_KEY
        if (digits !in DIGITS) return OtpProblem.DIGITS
        return when (type) {
            OtpType.TOTP -> OtpProblem.PERIOD.takeIf { period !in PERIOD_SECONDS }
            OtpType.HOTP -> OtpProblem.COUNTER.takeIf { counter !in COUNTER }
        }
    }
}

/** Why this account can't make codes, or null when it can. */
fun Account.problem(): OtpProblem? = OtpRules.problemWith(type, secret.size, digits, period, counter)
