package io.github.rajeshsub.tessera.core.otp

import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpProblem
import io.github.rajeshsub.tessera.core.model.OtpRules
import io.github.rajeshsub.tessera.core.model.OtpType
import java.net.URLDecoder

/** Why a link can't become an account. */
enum class OtpUriRefusal {
    NOT_AN_ACCOUNT,
    NO_KEY,
    BAD_KEY,
    ALGORITHM,
    DIGITS,
    PERIOD,
    COUNTER,
}

sealed interface OtpUriResult {
    data class Read(
        val params: OtpUriParams,
    ) : OtpUriResult

    data class Refused(
        val reason: OtpUriRefusal,
    ) : OtpUriResult
}

/**
 * Parses `otpauth://` URIs per the Google Authenticator Key URI Format.
 * Never throws, and never guesses: a value it doesn't know is refused with the reason.
 */
object OtpAuthUri {
    private const val SCHEME = "otpauth://"

    /** The account in [uri], or null when there is none that can be used. */
    fun parse(uri: String): OtpUriParams? = (read(uri) as? OtpUriResult.Read)?.params

    fun read(uri: String): OtpUriResult =
        try {
            OtpUriResult.Read(doParse(uri))
        } catch (refusal: Refusal) {
            OtpUriResult.Refused(refusal.reason)
        }

    private fun doParse(uri: String): OtpUriParams {
        if (!uri.startsWith(SCHEME, ignoreCase = true)) refuse(OtpUriRefusal.NOT_AN_ACCOUNT)
        val withoutScheme = uri.substring(SCHEME.length)
        val typeEnd = withoutScheme.indexOf('/')
        if (typeEnd < 0) refuse(OtpUriRefusal.NOT_AN_ACCOUNT)
        val type =
            when (withoutScheme.substring(0, typeEnd).lowercase()) {
                "totp" -> OtpType.TOTP
                "hotp" -> OtpType.HOTP
                else -> refuse(OtpUriRefusal.NOT_AN_ACCOUNT)
            }

        val rest = withoutScheme.substring(typeEnd + 1)
        // In the path a plus sign is a plus sign. Only in the query does it stand for a space.
        val label = decode(rest.substringBefore('?').replace("+", "%2B"))
        val params = queryOf(rest.substringAfter('?', ""))

        val secretText = params["secret"] ?: refuse(OtpUriRefusal.NO_KEY)
        val secret = runCatching { Base32.decode(secretText) }.getOrElse { refuse(OtpUriRefusal.BAD_KEY) }

        // issuer: prefer the query parameter, then the part of the label before a colon
        val issuerFromLabel = label.substringBefore(':', "").takeIf { it.isNotEmpty() }

        val parsed =
            OtpUriParams(
                type = type,
                label = label,
                secret = secret,
                issuer = params["issuer"] ?: issuerFromLabel,
                algorithm = algorithmOf(params["algorithm"]),
                digits = number(params["digits"], 6, OtpUriRefusal.DIGITS) { it.toIntOrNull() },
                period = number(params["period"], 30, OtpUriRefusal.PERIOD) { it.toIntOrNull() },
                counter = number(params["counter"], 0L, OtpUriRefusal.COUNTER) { it.toLongOrNull() },
            )
        parsed.problem()?.let { refuse(it) }
        return parsed
    }

    private fun queryOf(query: String): Map<String, String> =
        query
            .split('&')
            .mapNotNull {
                val eq = it.indexOf('=')
                if (eq < 0) null else it.substring(0, eq).lowercase() to decode(it.substring(eq + 1))
            }.toMap()

    private fun algorithmOf(name: String?): OtpAlgorithm =
        when (name?.uppercase()?.removePrefix("HMAC")?.replace("-", "")) {
            null, "", "SHA1" -> OtpAlgorithm.SHA1
            "SHA256" -> OtpAlgorithm.SHA256
            "SHA512" -> OtpAlgorithm.SHA512
            else -> refuse(OtpUriRefusal.ALGORITHM)
        }

    private fun <T> number(
        text: String?,
        whenAbsent: T,
        refusal: OtpUriRefusal,
        parse: (String) -> T?,
    ): T = if (text.isNullOrBlank()) whenAbsent else parse(text.trim()) ?: refuse(refusal)

    private fun decode(text: String): String =
        try {
            URLDecoder.decode(text, "UTF-8")
        } catch (
            @Suppress("SwallowedException") e: IllegalArgumentException,
        ) {
            refuse(OtpUriRefusal.NOT_AN_ACCOUNT)
        }

    private fun OtpUriParams.problem(): OtpUriRefusal? =
        when (OtpRules.problemWith(type, secret.size, digits, period, counter)) {
            null -> null
            OtpProblem.NO_KEY -> OtpUriRefusal.NO_KEY
            OtpProblem.DIGITS -> OtpUriRefusal.DIGITS
            OtpProblem.PERIOD -> OtpUriRefusal.PERIOD
            OtpProblem.COUNTER -> OtpUriRefusal.COUNTER
        }

    private class Refusal(
        val reason: OtpUriRefusal,
    ) : Exception()

    private fun refuse(reason: OtpUriRefusal): Nothing = throw Refusal(reason)
}
