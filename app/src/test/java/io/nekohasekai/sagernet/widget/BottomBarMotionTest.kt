package io.nekohasekai.sagernet.widget

import io.nekohasekai.sagernet.bg.BaseService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
            val fabContainerY = BottomBarMotion.fabContainerTranslationY(
                progress,
                barY,
                hiddenDelta,
            )
            // Anchor movement (barY) + container translation must leave the
            // FAB exactly (1 - progress) * hiddenDelta below the notch.
            assertEquals(
                (1f - progress) * hiddenDelta,
                barY + fabContainerY,
                0.001f,
            )
        }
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
}
