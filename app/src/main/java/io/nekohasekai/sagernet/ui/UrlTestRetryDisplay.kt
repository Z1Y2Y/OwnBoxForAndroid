package io.nekohasekai.sagernet.ui

/**
 * Patch 40: bookkeeping for what the URL-test dialog shows during the retry pass.
 *
 * The main line keeps the last finished retry result; the progress line shows only the retry
 * count ("重试 3 / 6"). A worker that finishes one node posts its result and right away starts
 * the next node, so starting a node must never replace the finished result. With several retry
 * workers, each node is tracked by id: one worker finishing does not affect the node another
 * worker is still testing.
 *
 * Main-thread only (all calls come from runOnMainDispatcher); no Android dependencies so it can
 * be unit tested.
 */
internal class UrlTestRetryDisplay {
    private val inFlight = LinkedHashSet<Long>()

    /** Id of the last node whose retry finished, or null before the first retry result. */
    var lastFinishedId: Long? = null
        private set

    fun started(id: Long) {
        inFlight.add(id)
    }

    fun finished(id: Long) {
        inFlight.remove(id)
        lastFinishedId = id
    }

    fun inFlightCount(): Int = inFlight.size
}
