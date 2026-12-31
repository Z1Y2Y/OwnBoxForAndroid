package io.nekohasekai.sagernet.bg.proto

/**
 * Polling interval table for [TrafficLooper] (patch 53).
 *
 * Screen on + background + live notification (通知栏网速) is the tier that keeps the
 * notification speed readable: 2 s while traffic is flowing, 6 s when idle. The old
 * 15 s backoff without a wake lock is gone; the other tiers are unchanged from patch 53.
 */
internal object TrafficLoopDelayPolicy {
    const val SCREEN_OFF_MS = 300_000L
    const val SCREEN_OFF_PERFORMANCE_MS = 60_000L

    // Live notification tier (screen on, app in background, listenPostSpeed == true).
    const val LIVE_TRAFFIC_MS = 2_000L
    const val LIVE_IDLE_MS = 6_000L

    // Performance priority stays at least as fast as the default tier: with traffic the
    // default already polls at 2 s (the floor, so it is not lowered further); when idle the
    // performance tier is 3 s instead of the default 6 s (unchanged from patch 53).
    const val LIVE_PERFORMANCE_IDLE_MS = 3_000L

    // Background tier without live notification.
    const val BACKGROUND_PERFORMANCE_MS = 5_000L
    const val BACKGROUND_WAKELOCK_MS = 15_000L
    const val BACKGROUND_IDLE_MS = 30_000L

    fun nextDelayMs(
        baseDelayMs: Long,
        isForegroundUI: Boolean,
        isInteractive: Boolean,
        listenPostSpeed: Boolean,
        performancePriorityMode: Boolean,
        wakeLockEnabled: Boolean,
        lastActiveTraffic: Boolean,
    ): Long = when {
        isForegroundUI -> baseDelayMs
        !isInteractive -> if (performancePriorityMode) SCREEN_OFF_PERFORMANCE_MS else SCREEN_OFF_MS
        listenPostSpeed -> when {
            performancePriorityMode -> if (lastActiveTraffic) LIVE_TRAFFIC_MS else LIVE_PERFORMANCE_IDLE_MS
            lastActiveTraffic -> LIVE_TRAFFIC_MS
            else -> LIVE_IDLE_MS
        }
        else -> when {
            performancePriorityMode -> BACKGROUND_PERFORMANCE_MS
            wakeLockEnabled -> BACKGROUND_WAKELOCK_MS
            else -> BACKGROUND_IDLE_MS
        }
    }
}
