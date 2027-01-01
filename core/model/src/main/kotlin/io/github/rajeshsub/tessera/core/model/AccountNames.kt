package io.github.rajeshsub.tessera.core.model

/** The two names of an account. Either can be empty, but never both. */
data class AccountNames(
    val service: String,
    val account: String,
) {
    companion object {
        /**
         * Links and exports often write the service twice: as the issuer and in front of the label,
         * as in "Example:alice". Here it is written once. A colon that belongs to the account's own
         * name stays.
         */
        fun of(
            label: String,
            issuer: String?,
        ): AccountNames {
            val prefix = label.substringBefore(':', "").trim()
            val service = issuer?.trim().orEmpty().ifEmpty { prefix }
            val isRepeated = prefix.isNotEmpty() && prefix.equals(service, ignoreCase = true)
            return AccountNames(service, (if (isRepeated) label.substringAfter(':') else label).trim())
        }
    }
}

val Account.names: AccountNames get() = AccountNames.of(label, issuer)

/** What to call the account where there is room for one name only. */
val Account.title: String get() = names.run { service.ifEmpty { account } }

/** The account's own name, or empty when [title] already shows it. */
val Account.subtitle: String get() = names.run { if (service.isEmpty()) "" else account }
