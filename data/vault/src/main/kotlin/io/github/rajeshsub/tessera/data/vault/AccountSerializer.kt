package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.model.Account
import io.github.rajeshsub.tessera.core.model.AccountIcon
import io.github.rajeshsub.tessera.core.model.BinStay
import io.github.rajeshsub.tessera.core.model.OtpAlgorithm
import io.github.rajeshsub.tessera.core.model.OtpType
import io.github.rajeshsub.tessera.core.otp.Base32
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Base64

private val json = Json { ignoreUnknownKeys = true }

internal object AccountSerializer {
    fun encode(accounts: List<Account>): ByteArray {
        val entities =
            accounts.map { account ->
                AccountEntity(
                    id = account.id,
                    type = account.type.name,
                    label = account.label,
                    issuer = account.issuer,
                    secret = Base32.encode(account.secret),
                    algorithm = account.algorithm.name,
                    digits = account.digits,
                    period = account.period,
                    counter = account.counter,
                    icon = entityOf(account.icon),
                    group = account.group,
                    binDays = account.binStay?.days,
                    binCountedOn = account.binStay?.countedOn,
                )
            }
        return json.encodeToString(entities).toByteArray(Charsets.UTF_8)
    }

    fun decode(bytes: ByteArray): List<Account> {
        val entities: List<AccountEntity> = json.decodeFromString(String(bytes, Charsets.UTF_8))
        return entities.map { entity ->
            Account(
                id = entity.id,
                type = OtpType.valueOf(entity.type),
                label = entity.label,
                issuer = entity.issuer,
                secret = Base32.decode(entity.secret),
                algorithm = OtpAlgorithm.valueOf(entity.algorithm),
                digits = entity.digits,
                period = entity.period,
                counter = entity.counter,
                icon = iconOf(entity.icon),
                group = entity.group,
                binStay = entity.binDays?.let { BinStay(it, entity.binCountedOn ?: 0) },
            )
        }
    }

    private fun entityOf(icon: AccountIcon): IconEntity? =
        when (icon) {
            AccountIcon.Automatic -> null
            AccountIcon.Letters -> IconEntity()
            is AccountIcon.Brand -> IconEntity(brand = icon.name)
            is AccountIcon.Picture -> IconEntity(picture = Base64.getEncoder().encodeToString(icon.image))
        }

    // A picture that can't be read costs the picture, never the account.
    private fun iconOf(entity: IconEntity?): AccountIcon {
        if (entity == null) return AccountIcon.Automatic
        val picture = entity.picture?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
        return when {
            picture != null -> AccountIcon.Picture(picture)
            entity.brand != null -> AccountIcon.Brand(entity.brand)
            else -> AccountIcon.Letters
        }
    }
}
