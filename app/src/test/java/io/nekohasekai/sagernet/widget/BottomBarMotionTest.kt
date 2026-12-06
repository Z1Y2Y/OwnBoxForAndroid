package io.nekohasekai.sagernet.widget

import io.nekohasekai.sagernet.bg.BaseService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarMotionTest {

    @Test
    fun transientStatesHoldCurrentTarget() {
        assertNull(
            BottomBarMotion.targetProgress(
                showControls = true,
                state = BaseService.State.Connecting,
                showWhenConnected = false,
                scrollHidden = false,
            )
        )
        assertNull(
            BottomBarMotion.targetProgress(
                showControls = true,
                state = BaseService.State.Stopping,
                showWhenConnected = false,
                scrollHidden = false,
            )
        )
    }

    @Test
    fun connectedAndDisconnectedTargetsAreStable() {
        assertEquals(
            1f,
            BottomBarMotion.targetProgress(true, BaseService.State.Connected, true, false),
        )
        assertEquals(
            0f,
            BottomBarMotion.targetProgress(true, BaseService.State.Connected, true, true),
        )
        for (state in listOf(
            BaseService.State.Idle,
            BaseService.State.Stopped,
            BaseService.State.Suspended,
        )) {
            assertEquals(
                0f,
                BottomBarMotion.targetProgress(true, state, false, false),
            )
        }
        assertEquals(
            0f,
            BottomBarMotion.targetProgress(false, BaseService.State.Connected, true, false),
        )
    }

    @Test
    fun durationScalesWithRemainingDistance() {
        assertEquals(240L, BottomBarMotion.durationMs(0f, 1f))
        assertEquals(200L, BottomBarMotion.durationMs(1f, 0f))
        assertEquals(120L, BottomBarMotion.durationMs(0.5f, 1f))
        assertEquals(100L, BottomBarMotion.durationMs(0.5f, 0f))
        assertEquals(0L, BottomBarMotion.durationMs(0.5f, 0.5f))
    }

    @Test
    fun barAndFabUseSameProgress() {
        val hiddenOffset = 180f
        val hiddenDelta = 56f
        for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val barY = BottomBarMotion.barTranslationY(progress, hiddenOffset)
            val fabY = BottomBarMotion.fabTranslationY(progress, hiddenDelta)
            // Same progress drives both: shown = both at rest, hidden = both
            // at their full offset, linear in between (same curve).
            assertEquals((1f - progress) * hiddenOffset, barY, 0.001f)
            assertEquals((1f - progress) * hiddenDelta, fabY, 0.001f)
        }
    }

    @Test
    fun fabTranslationIsIndependentOfBarTranslation() {
        // Patch 29: FAB position depends only on progress + delta, never on
        // the bar's current translation, so a mid-slide reversal is smooth.
        assertEquals(28f, BottomBarMotion.fabTranslationY(0.5f, 56f), 0.001f)
        assertEquals(0f, BottomBarMotion.fabTranslationY(1.2f, 56f), 0.001f)
        assertEquals(56f, BottomBarMotion.fabTranslationY(-0.1f, 56f), 0.001f)
    }

    @Test
    fun notchMarginCentresFabOnBarTopEdge() {
        // bar 0 margin, 80 tall, fab container 72 tall -> centre 80 from bottom
        assertEquals(44, BottomBarMotion.notchBottomMarginPx(0, 80, 72))
        assertEquals(0, BottomBarMotion.notchBottomMarginPx(0, 10, 72))
    }

    @Test
    fun hiddenDeltaKeepsFabCompleteAboveBottomGap() {
        val parentHeight = 1000
        val notchTop = 850f
        val fabHeight = 64f
        val bottomGap = 36f
        val delta = BottomBarMotion.hiddenDeltaPx(
            parentHeight,
            notchTop,
            fabHeight,
            bottomGap,
        )
        assertEquals(50f, delta, 0.001f)
        assertEquals(
            parentHeight - bottomGap,
            notchTop + delta + fabHeight,
            0.001f,
        )
    }
    // Patch 28 scroll hysteresis. Thresholds in px at density 1 for tests:
    // hide 32, show 20, fling-show 40, break-lock 64.
    private fun scroll(
        state: BottomBarMotion.ScrollState,
        dy: Int,
        touch: Boolean = true,
        atTop: Boolean = false,
        scrollable: Boolean = true,
        nowMs: Long = 10_000L,
    ) = BottomBarMotion.onScroll(
        state = state,
        dyPx = dy,
        touch = touch,
        atTop = atTop,
        scrollable = scrollable,
        nowMs = nowMs,
        hideThresholdPx = 32,
        showThresholdPx = 20,
        flingShowThresholdPx = 40,
        breakLockPx = 64,
    )

    @Test
    fun microReversalsDoNotToggle() {
        // The reported jitter: up/down wiggles around the old 8dp
        // threshold flipped visibility about once a second.
        var state = BottomBarMotion.ScrollState(hidden = false)
        for (dy in listOf(10, -12, 14, -9, 11, -15, 13, -10)) {
            val result = scroll(state, dy)
            assertFalse(result.toggled)
            state = result.state
        }
        assertFalse(state.hidden)

        state = BottomBarMotion.ScrollState(hidden = true)
        for (dy in listOf(-10, 12, -14, 9, -11, 15, -13, 10)) {
            val result = scroll(state, dy)
            assertFalse(result.toggled)
            state = result.state
        }
        assertTrue(state.hidden)
    }

    @Test
    fun asymmetricThresholdsAccumulate() {
        var state = BottomBarMotion.ScrollState(hidden = false)
        var result = scroll(state, 20)
        assertFalse(result.toggled)
        result = scroll(result.state, 11)
        assertFalse(result.toggled)
        result = scroll(result.state, 1)
        assertTrue(result.toggled)
        assertTrue(result.state.hidden)

        // Show threshold is lower: 20px up after the lock expires.
        state = result.state
        result = scroll(state, -19, nowMs = 10_000L + 401L)
        assertFalse(result.toggled)
        result = scroll(result.state, -1, nowMs = 10_000L + 402L)
        assertTrue(result.toggled)
        assertFalse(result.state.hidden)
    }

    @Test
    fun directionLockHoldsThenRetainedAccumulationEvaluates() {
        val hidden = scroll(BottomBarMotion.ScrollState(hidden = false), 32).state
        assertTrue(hidden.hidden)
        // Reverse 25px inside the 400ms lock: past the 20px show
        // threshold but locked, and the accumulation is retained.
        var result = scroll(hidden, -25, nowMs = 10_100L)
        assertFalse(result.toggled)
        assertEquals(-25, result.state.accumulatedPx)
        // First sample after expiry evaluates the retained accumulation.
        result = scroll(result.state, -1, nowMs = 10_401L)
        assertTrue(result.toggled)
        assertFalse(result.state.hidden)
    }

    @Test
    fun breakLockOnDeliberateFastReversal() {
        val hidden = scroll(BottomBarMotion.ScrollState(hidden = false), 32).state
        val result = scroll(hidden, -64, nowMs = 10_050L)
        assertTrue(result.toggled)
        assertFalse(result.state.hidden)
    }

    @Test
    fun flingShowThresholdIsHigher() {
        val hidden = BottomBarMotion.ScrollState(hidden = true)
        var result = scroll(hidden, -39, touch = false)
        assertFalse(result.toggled)
        result = scroll(result.state, -1, touch = false)
        assertTrue(result.toggled)
        // Hide threshold is the same for fling.
        result = scroll(BottomBarMotion.ScrollState(hidden = false), 32, touch = false)
        assertTrue(result.toggled)
        assertTrue(result.state.hidden)
    }

    @Test
    fun shortListAndTopForceShow() {
        val hidden = BottomBarMotion.ScrollState(hidden = true, accumulatedPx = -5)
        // Few nodes / exactly one screen: cannot scroll, bar stays shown.
        var result = scroll(hidden, dy = 0, scrollable = false)
        assertTrue(result.toggled)
        assertFalse(result.state.hidden)
        assertEquals(0, result.state.accumulatedPx)
        // At the top of a long list: force show as well.
        result = scroll(hidden, dy = -3, atTop = true)
        assertTrue(result.toggled)
        assertFalse(result.state.hidden)
        // Already shown short list: no toggle, no accumulation banking.
        result = scroll(BottomBarMotion.ScrollState(hidden = false), dy = 50, scrollable = false)
        assertFalse(result.toggled)
        assertFalse(result.state.hidden)
        assertEquals(0, result.state.accumulatedPx)
    }

    @Test
    fun switchLockHoldsIntermediateStoppedAndIdle() {
        for (state in listOf(BaseService.State.Stopped, BaseService.State.Idle)) {
            assertNull(
                BottomBarMotion.targetProgress(
                    showControls = true,
                    state = state,
                    showWhenConnected = false,
                    scrollHidden = false,
                    switchLocked = true,
                )
            )
            assertEquals(
                0f,
                BottomBarMotion.targetProgress(
                    showControls = true,
                    state = state,
                    showWhenConnected = false,
                    scrollHidden = false,
                    switchLocked = false,
                ),
            )
        }
        // Suspended is a real state change, never held by the lock.
        assertEquals(
            0f,
            BottomBarMotion.targetProgress(
                showControls = true,
                state = BaseService.State.Suspended,
                showWhenConnected = false,
                scrollHidden = false,
                switchLocked = true,
            ),
        )
        // Hiding controls still wins inside the lock.
        assertEquals(
            0f,
            BottomBarMotion.targetProgress(
                showControls = false,
                state = BaseService.State.Stopped,
                showWhenConnected = false,
                scrollHidden = false,
                switchLocked = true,
            ),
        )
    }
}
