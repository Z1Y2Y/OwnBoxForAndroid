package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlTestRetryDisplayTest {
    private val fmt: (String, String) -> String = { progress, name -> "$progress · 测试中 $name" }

    private fun line(display: UrlTestRetryDisplay, progress: String) =
        UrlTestRetryDisplay.progressLine(progress, display.testingName(), fmt)

    @Test
    fun progressLineNamesTheNodeBeingRetried() {
        val d = UrlTestRetryDisplay()
        assertEquals("重试 0 / 6", line(d, "重试 0 / 6"))
        d.started(1, "香港03")
        assertEquals("重试 0 / 6 · 测试中 香港03", line(d, "重试 0 / 6"))
    }

    @Test
    fun finishingThenStartingNextKeepsFinishedNodeAsLastResult() {
        // One worker: result of node 1 posted, then node 2 started in the same frame.
        val d = UrlTestRetryDisplay()
        d.started(1, "香港03")
        d.finished(1)
        d.started(2, "日本01")
        assertEquals(1L, d.lastFinishedId)
        assertEquals("重试 1 / 6 · 测试中 日本01", line(d, "重试 1 / 6"))
    }

    @Test
    fun twoWorkersDoNotClobberEachOther() {
        val d = UrlTestRetryDisplay()
        d.started(1, "A") // worker 0
        d.started(2, "B") // worker 1
        assertEquals("B", d.testingName())
        // Worker 0 finishes A: B is still being tested and stays on the progress line.
        d.finished(1)
        assertEquals(1L, d.lastFinishedId)
        assertEquals("B", d.testingName())
        d.started(3, "C")
        assertEquals("C", d.testingName())
        // Worker 0 finishes C before worker 1 finishes B: fall back to B, last result is C.
        d.finished(3)
        assertEquals(3L, d.lastFinishedId)
        assertEquals("B", d.testingName())
        d.finished(2)
        assertEquals(2L, d.lastFinishedId)
        assertNull(d.testingName())
        assertEquals(0, d.inFlightCount())
        assertEquals("重试 3 / 3", line(d, "重试 3 / 3"))
    }

    @Test
    fun noResultBeforeFirstRetryFinishes() {
        val d = UrlTestRetryDisplay()
        d.started(7, "X")
        assertNull(d.lastFinishedId)
    }
}
