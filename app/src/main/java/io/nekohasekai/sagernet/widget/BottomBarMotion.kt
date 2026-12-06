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

    // Patch 28: scroll hysteresis. The old single 8dp threshold flipped
    // visibility on every small direction reversal, so scrolling up then
    // down made the bar pop in and out about once a second.
    const val SCROLL_HIDE_THRESHOLD_DP = 32f
    const val SCROLL_SHOW_THRESHOLD_DP = 20f
    const val SCROLL_FLING_SHOW_THRESHOLD_DP = 40f
    const val SCROLL_BREAK_LOCK_DP = 64f
    const val SCROLL_DIRECTION_LOCK_MS = 400L

    /** How long a reload/switch may hold the bar before it counts as a real disconnect. */
    const val SWITCH_LOCK_TIMEOUT_MS = 6_000L

    /**
     * Scroll-hysteresis state. [accumulatedPx] is signed (positive hides,
     * negative shows) and only ever accumulates in one direction at a
     * time; [lockUntilMs] is the direction-lock deadline after a toggle.
     */
    data class ScrollState(
        val hidden: Boolean = false,
        val accumulatedPx: Int = 0,
        val lockUntilMs: Long = 0L,
    )

    data class ScrollResult(
        val state: ScrollState,
        /** True when [ScrollState.hidden] flipped and the bar must animate. */
        val toggled: Boolean,
    )

    /**
     * One scroll sample through the hysteresis machine.
     *
     * - Not scrollable (few nodes / exactly one screen) or at the top:
     *   force shown and clear accumulation, so a short list can never
     *   strand the bar hidden. Distance thresholds only govern lists
     *   that actually scroll.
     * - Hide needs [hideThresholdPx] of accumulated downward scroll,
     *   show needs [showThresholdPx] upward ([flingShowThresholdPx] for
     *   non-touch fling samples, so inertia tails don't pop the bar back).
     * - After a toggle, reverse scroll is locked out for
     *   [SCROLL_DIRECTION_LOCK_MS]: it still accumulates (not cleared),
     *   the first sample after the lock expires evaluates the retained
     *   accumulation, and [breakLockPx] of reverse scroll breaks the
     *   lock immediately for a deliberate fast reversal.
     */
    fun onScroll(
        state: ScrollState,
        dyPx: Int,
        touch: Boolean,
        atTop: Boolean,
        scrollable: Boolean,
        nowMs: Long,
        hideThresholdPx: Int,
        showThresholdPx: Int,
        flingShowThresholdPx: Int,
        breakLockPx: Int,
    ): ScrollResult {
        if (!scrollable || atTop) {
            val forced = ScrollState(hidden = false)
            return ScrollResult(forced, toggled = state.hidden)
        }
        if (dyPx == 0) return ScrollResult(state, toggled = false)

        val wantHidden = dyPx > 0
        if (wantHidden == state.hidden) {
            // Scrolling further in the direction the bar already settled:
            // drop any reverse accumulation, nothing to toggle.
            return ScrollResult(state.copy(accumulatedPx = 0), toggled = false)
        }

        val locked = nowMs < state.lockUntilMs
        // Retained accumulation only counts while it points the same way
        // as this sample; a fresh reversal outside the lock restarts.
        val retained = if ((state.accumulatedPx > 0) == wantHidden) {
            state.accumulatedPx
        } else {
            0
        }
        val accumulated = (retained + dyPx).coerceIn(-breakLockPx, breakLockPx)
        val threshold = when {
            wantHidden -> hideThresholdPx
            touch -> showThresholdPx
            else -> flingShowThresholdPx
        }
        val reached = if (wantHidden) {
            accumulated >= threshold
        } else {
            accumulated <= -threshold
        }
        val breaksLock = if (wantHidden) {
            accumulated >= breakLockPx
        } else {
            accumulated <= -breakLockPx
        }
        if (reached && (!locked || breaksLock)) {
            return ScrollResult(
                ScrollState(
                    hidden = wantHidden,
                    accumulatedPx = 0,
                    lockUntilMs = nowMs + SCROLL_DIRECTION_LOCK_MS,
                ),
                toggled = true,
            )
        }
        return ScrollResult(state.copy(accumulatedPx = accumulated), toggled = false)
    }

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
        switchLocked: Boolean = false,
    ): Float? {
        if (!showControls) return 0f
        return when (state) {
            BaseService.State.Connected -> if (scrollHidden) 0f else 1f
            BaseService.State.Connecting,
            BaseService.State.Stopping -> null
            // Patch 28: a full reload broadcasts Stopped between Stopping
            // and Connecting. Inside the switch-lock window that Stopped
            // (or Idle) is an intermediate state, not a disconnect, so it
            // holds the current target instead of hiding then re-showing.
            BaseService.State.Idle,
            BaseService.State.Stopped -> if (switchLocked) null else 0f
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
     * Patch 29: the FAB container is no longer a CoordinatorLayout anchor
     * child of the bar. CoordinatorLayout re-offsets anchored children to
     * the anchor's *translated* rect on every pre-draw, one frame after the
     * animator wrote the bar's translation, and the at-rest hidden delta was
     * measured from that already-shifted top. Both made the FAB jump when a
     * scroll reversal started a new slide. The container now has a fixed
     * layout position (the notch) and this is its only movement:
     * (1 - progress) * [hiddenDeltaPx] below the notch, driven by the same
     * progress and curve as the bar.
     */
    fun fabTranslationY(progress: Float, hiddenDeltaPx: Float): Float {
        return (1f - progress.coerceIn(0f, 1f)) * hiddenDeltaPx.coerceAtLeast(0f)
    }

    /**
     * Bottom margin that puts the FAB container's centre on the bar's
     * resting top edge (the notch), for a bottom-gravity container.
     */
    fun notchBottomMarginPx(
        barBottomMarginPx: Int,
        barHeightPx: Int,
        fabContainerHeightPx: Int,
    ): Int {
        return (barBottomMarginPx + barHeightPx - fabContainerHeightPx / 2)
            .coerceAtLeast(0)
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
