package io.github.rajeshsub.tessera.data.vault

import io.github.rajeshsub.tessera.core.model.Account

/** Gathers the QR codes of one Google export. Gives nothing out until every part is in. */
class MigrationCollector {
    sealed interface Progress {
        /** More parts are to come. [startedOver] when this part belongs to another export than the ones before it. */
        data class Waiting(
            val have: List<Int>,
            val total: Int,
            val startedOver: Boolean,
        ) : Progress

        data class Complete(
            val accounts: List<Account>,
            val refused: List<RefusedEntry>,
        ) : Progress
    }

    private val parts = sortedMapOf<Int, MigrationBatch>()

    fun add(batch: MigrationBatch): Progress {
        val first = parts.values.firstOrNull()
        val startedOver = first != null && (first.id != batch.id || first.size != batch.size)
        if (startedOver) parts.clear()
        parts[batch.index] = batch

        if (parts.size < batch.size) {
            return Progress.Waiting(parts.keys.map { it + 1 }, batch.size, startedOver)
        }
        val all = parts.values.toList()
        parts.clear()
        return Progress.Complete(all.flatMap { it.accounts }, all.flatMap { it.refused })
    }
}
