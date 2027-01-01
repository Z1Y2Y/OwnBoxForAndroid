package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlTestRetryDisplayTest {

    @Test
    fun finishingThenStartingNextKeepsFinishedNodeAsLastResult() {
        // One worker: result of node 1 posted, then node 2 started in the same frame.
        val d = UrlTestRetryDisplay()
        d.started(1)
        d.finished(1)
        d.started(2)
        assertEquals(1L, d.lastFinishedId)
        assertEquals(1, d.inFlightCount())
    }

    @Test
    fun twoWorkersDoNotClobberEachOther() {
        val d = UrlTestRetryDisplay()
        d.started(1) // worker 0
        d.started(2) // worker 1
        assertEquals(2, d.inFlightCount())
        d.finished(1)
        assertEquals(1L, d.lastFinishedId)
        assertEquals(1, d.inFlightCount())
        d.started(3)
        // Worker 0 finishes C before worker 1 finishes B: last result is C, then B.
        d.finished(3)
        assertEquals(3L, d.lastFinishedId)
        d.finished(2)
        assertEquals(2L, d.lastFinishedId)
        assertEquals(0, d.inFlightCount())
    }

    @Test
    fun startingTheSameNodeTwiceCountsOnce() {
        val d = UrlTestRetryDisplay()
        d.started(5)
        d.started(5)
        assertEquals(1, d.inFlightCount())
        d.finished(5)
        assertEquals(0, d.inFlightCount())
    }

    @Test
    fun noResultBeforeFirstRetryFinishes() {
        val d = UrlTestRetryDisplay()
        d.started(7)
        assertNull(d.lastFinishedId)
    }
}
