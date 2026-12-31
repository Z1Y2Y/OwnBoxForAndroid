package io.nekohasekai.sagernet.bg.proto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 补丁 53 修订：亮屏 + 后台 + 通知栏测速（listenPostSpeed）轮询间隔改为
 * 有流量 2 s / 无流量 6 s，其余档位不变。
 */
class TrafficLoopDelayPolicyTest {

    private fun delay(
        baseDelayMs: Long = 1000L,
        isForegroundUI: Boolean = false,
        isInteractive: Boolean = true,
        listenPostSpeed: Boolean = true,
        performancePriorityMode: Boolean = false,
        wakeLockEnabled: Boolean = false,
        lastActiveTraffic: Boolean = false,
    ) = TrafficLoopDelayPolicy.nextDelayMs(
        baseDelayMs = baseDelayMs,
        isForegroundUI = isForegroundUI,
        isInteractive = isInteractive,
        listenPostSpeed = listenPostSpeed,
        performancePriorityMode = performancePriorityMode,
        wakeLockEnabled = wakeLockEnabled,
        lastActiveTraffic = lastActiveTraffic,
    )

    @Test
    fun liveNotificationWithTraffic_pollsEvery2s() {
        assertEquals(2_000L, delay(lastActiveTraffic = true))
        // Same with the wake lock on.
        assertEquals(2_000L, delay(lastActiveTraffic = true, wakeLockEnabled = true))
    }

    @Test
    fun liveNotificationIdle_pollsEvery6sWithoutTheOld15sBackoff() {
        assertEquals(6_000L, delay(lastActiveTraffic = false))
        // Wake lock on/off no longer changes the idle tier.
        assertEquals(6_000L, delay(lastActiveTraffic = false, wakeLockEnabled = true))
    }

    @Test
    fun liveNotificationPerformance_isNeverSlowerThanDefault() {
        val perfTraffic = delay(lastActiveTraffic = true, performancePriorityMode = true)
        val perfIdle = delay(lastActiveTraffic = false, performancePriorityMode = true)
        assertEquals(2_000L, perfTraffic)
        assertEquals(3_000L, perfIdle)
        assertTrue(perfTraffic <= delay(lastActiveTraffic = true))
        assertTrue(perfIdle <= delay(lastActiveTraffic = false))
    }

    @Test
    fun foreground_keepsBaseDelayForEveryOtherSetting() {
        for (performance in listOf(false, true)) {
            for (wakeLock in listOf(false, true)) {
                for (active in listOf(false, true)) {
                    assertEquals(
                        1000L,
                        delay(
                            baseDelayMs = 1000L,
                            isForegroundUI = true,
                            isInteractive = true,
                            listenPostSpeed = true,
                            performancePriorityMode = performance,
                            wakeLockEnabled = wakeLock,
                            lastActiveTraffic = active,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun screenOff_keepsDozeTiers() {
        for (listen in listOf(false, true)) {
            for (wakeLock in listOf(false, true)) {
                for (active in listOf(false, true)) {
                    assertEquals(
                        300_000L,
                        delay(
                            isInteractive = false,
                            listenPostSpeed = listen,
                            performancePriorityMode = false,
                            wakeLockEnabled = wakeLock,
                            lastActiveTraffic = active,
                        ),
                    )
                    assertEquals(
                        60_000L,
                        delay(
                            isInteractive = false,
                            listenPostSpeed = listen,
                            performancePriorityMode = true,
                            wakeLockEnabled = wakeLock,
                            lastActiveTraffic = active,
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun backgroundWithoutLiveNotification_keepsPatch53Tiers() {
        for (active in listOf(false, true)) {
            assertEquals(
                5_000L,
                delay(listenPostSpeed = false, performancePriorityMode = true, lastActiveTraffic = active),
            )
            assertEquals(
                15_000L,
                delay(listenPostSpeed = false, wakeLockEnabled = true, lastActiveTraffic = active),
            )
            assertEquals(
                30_000L,
                delay(listenPostSpeed = false, lastActiveTraffic = active),
            )
        }
    }

    @Test
    fun trafficLooperDelegatesToTheDelayPolicy() {
        val looper = source("src/main/java/io/nekohasekai/sagernet/bg/proto/TrafficLooper.kt")
        assertTrue(looper.contains("TrafficLoopDelayPolicy.nextDelayMs("))
        assertTrue(looper.contains("listenPostSpeed = data.notification?.listenPostSpeed == true"))
        assertTrue(looper.contains("performancePriorityMode = performanceModeCached"))
        assertTrue(looper.contains("lastActiveTraffic = lastActiveTraffic"))
        // The old inline table (including the 15 s no-wake-lock backoff) is gone.
        assertFalse(looper.contains("wakeLockEnabled || lastActiveTraffic"))
        assertFalse(looper.contains("else -> 15000L"))
    }

    private fun source(relative: String): String =
        sequenceOf(File(relative), File("app", relative), File("../app", relative))
            .firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relative from ${File(".").absolutePath}")
}
