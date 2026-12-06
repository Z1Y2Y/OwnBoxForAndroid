package io.nekohasekai.sagernet.widget

import io.nekohasekai.sagernet.bg.BaseService
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Patch 27: one progress value drives the classic bottom bar and the FAB.
 *
 * The FAB rest positions follow the same idea as NekoBoxForAndroid
 * 1.4.2-rev-24: the button is anchored to the BottomAppBar, sits in the
 * notch while the bar is shown, and settles complete at the bottom while
 * the bar is hidden. Unlike that implementation, this object only defines
 * geometry/state math; StatsBar owns the single animator so both views use
 * exactly the same progress and curve.
 */
internal object BottomBarMotion {
    const val SHOW_DURATION_MS = 240L
    const val HIDE_DURATION_MS = 200L

    /**
     * Returns the target visibility progress, or null when the current
     * target must be held. Connecting/Stopping are transient states during
     * reload/switching, so they never start a hide/show cycle by themselves.
     */
    fun targetProgress(
        showControls: Boolean,
        state: BaseService.State,
        showWhenConnected: Boolean,
        scrollHidden: Boolean,
    ): Float? {
        if (!showControls) return 0f
        return when (state) {
            BaseService.State.Connected -> if (scrollHidden) 0f else 1f
            BaseService.State.Connecting,
            BaseService.State.Stopping -> null
            BaseService.State.Idle,
            BaseService.State.Stopped,
            BaseService.State.Suspended -> 0f
        }
    }

    fun durationMs(startProgress: Float, targetProgress: Float): Long {
        val distance = abs(targetProgress - startProgress).coerceIn(0f, 1f)
        if (distance <= 0f) return 0L
        val fullDuration = if (targetProgress > startProgress) {
            SHOW_DURATION_MS
        } else {
            HIDE_DURATION_MS
        }
        return (fullDuration * distance).roundToLong().coerceAtLeast(1L)
    }

    fun barTranslationY(progress: Float, hiddenOffsetPx: Float): Float {
        return (1f - progress.coerceIn(0f, 1f)) * hiddenOffsetPx.coerceAtLeast(0f)
    }

    /**
     * The FAB container is anchored to the bar, so its layout position moves
     * by [barTranslationY]. This translation cancels that anchor movement
     * except for [hiddenDeltaPx], leaving the FAB screen position at
     * notch + (1 - progress) * hiddenDeltaPx.
     */
    fun fabContainerTranslationY(
        progress: Float,
        barTranslationY: Float,
        hiddenDeltaPx: Float,
    ): Float {
        return -barTranslationY +
            (1f - progress.coerceIn(0f, 1f)) * hiddenDeltaPx.coerceAtLeast(0f)
    }

    /**
     * Distance from the FAB notch position to its complete bottom rest
     * position. The bottom rest position keeps [bottomGapPx] below the
     * effective (scaled) FAB container, so it is never clipped.
     */
    fun hiddenDeltaPx(
        parentHeightPx: Int,
        notchVisualTopPx: Float,
        effectiveFabHeightPx: Float,
        bottomGapPx: Float,
    ): Float {
        if (parentHeightPx <= 0 || effectiveFabHeightPx <= 0f) return 0f
        val hiddenVisualTop = parentHeightPx - bottomGapPx.coerceAtLeast(0f) -
            effectiveFabHeightPx
        return (hiddenVisualTop - notchVisualTopPx).coerceAtLeast(0f)
    }
}
