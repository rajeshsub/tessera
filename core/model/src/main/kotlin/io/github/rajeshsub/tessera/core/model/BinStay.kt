package io.github.rajeshsub.tessera.core.model

/**
 * How long an account has been in the bin, counted in days on which the vault was opened. Counting
 * from a date would empty the bin at once when the phone's clock is wrong, or when an old backup is
 * restored to get an account back.
 */
data class BinStay(
    val days: Int,
    /** The last day that was counted, in days since 1970. */
    val countedOn: Long,
) {
    /** The stay on [day]: one day longer, unless that day is counted already. */
    fun on(day: Long): BinStay = if (day == countedOn) this else BinStay(days + 1, day)
}
