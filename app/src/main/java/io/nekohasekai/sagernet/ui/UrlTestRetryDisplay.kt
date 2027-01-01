package io.nekohasekai.sagernet.ui

/**
 * Patch 40: what the URL-test dialog shows during the retry pass.
 *
 * The main line keeps the last finished retry result; the node(s) being retried go on the
 * progress line ("重试 3 / 6 · 测试中 香港03"). A worker that finishes one node posts its result
 * and right away starts the next node, so a "testing" state must never replace the finished
 * result on the main line. With several retry workers, each node is tracked by id: one worker
 * finishing does not clear the node another worker is still testing.
 *
 * Main-thread only (all calls come from runOnMainDispatcher); no Android dependencies so it can
 * be unit tested.
 */
internal class UrlTestRetryDisplay {
    // Insertion order = start order; the newest started node is the one shown.
    private val inFlight = LinkedHashMap<Long, String>()

    /** Id of the last node whose retry finished, or null before the first retry result. */
    var lastFinishedId: Long? = null
        private set

    fun started(id: Long, name: String) {
        inFlight.remove(id)
        inFlight[id] = name
    }

    fun finished(id: Long) {
        inFlight.remove(id)
        lastFinishedId = id
    }

    /** Name of the node to show as testing: the most recently started one still in flight. */
    fun testingName(): String? = inFlight.values.lastOrNull()

    fun inFlightCount(): Int = inFlight.size

    companion object {
        /**
         * Progress line: "[progress]" alone when nothing is in flight, otherwise
         * [withTesting] (progress, node name), e.g. "重试 3 / 6 · 测试中 香港03".
         */
        fun progressLine(
            progress: String,
            testingName: String?,
            withTesting: (String, String) -> String,
        ): String = if (testingName.isNullOrBlank()) progress else withTesting(progress, testingName)
    }
}
