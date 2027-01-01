package io.nekohasekai.sagernet.ui

/** A batch owns its results. Never use a previous run's ping to promote a pending node. */
internal class LiveLatencyOrder {
    private val results = HashMap<Long, Int>()

    fun record(id: Long, status: Int, ping: Int) {
        // Status 0 (testing) rejoins the pending block. Nodes queued for retry are not reset to 0
        // (patch 40): they keep their failed rank until the retry result lands.
        if (status == 0) {
            results.remove(id)
            return
        }
        results[id] = if (status == 1 && ping > 0) ping else FAILED
    }

    fun snapshot(): Map<Long, Int> = results.toMap()

    companion object {
        private const val FAILED = Int.MAX_VALUE
        private const val PENDING = FAILED - 1

        // Stable sort keeps pending nodes (including those outside a partial test) in order.
        fun sorted(ids: List<Long>, results: Map<Long, Int>): List<Long> =
            ids.sortedBy { results[it] ?: PENDING }
    }
}
