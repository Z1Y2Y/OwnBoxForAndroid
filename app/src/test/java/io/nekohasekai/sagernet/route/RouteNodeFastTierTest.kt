package io.nekohasekai.sagernet.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 补丁 36（26.12.12.6）：路由节点亮屏快档。 */
class RouteNodeFastTierTest {

    @Test
    fun tier_fastOnlyWhenScreenOnAndRecentlyActive() {
        val fast = routeRuleNodeTier(interactive = true, hadTrafficWithinActiveWindow = true)
        assertTrue(fast.fast)
        assertEquals(15_000L, fast.stallMs)
        assertEquals(listOf(5_000L, 10_000L), fast.confirmDelaysMs)
        // 冷却、观望期不变
        assertEquals(10 * 60_000L, fast.okCooldownMs)
        assertEquals(ROUTE_NODE_NOTIFY_GRACE_MS, fast.notifyGraceMs)
        // 总时长约 30 秒：15 秒卡顿 + 5 + 10
        assertEquals(30_000L, fast.stallMs + fast.confirmDelaysMs.sum())

        for ((interactive, active) in listOf(true to false, false to true, false to false)) {
            val slow = routeRuleNodeTier(interactive, active)
            assertFalse(slow.fast)
            assertEquals(30_000L, slow.stallMs)
            assertEquals(listOf(15_000L, 45_000L), slow.confirmDelaysMs)
            assertEquals(10 * 60_000L, slow.okCooldownMs)
        }
    }

    @Test
    fun confirmDelays_fastFlag() {
        assertEquals(listOf(5_000L, 10_000L), routeNodeConfirmRetryDelays(background = true, previouslyFailed = false, fast = true))
        assertEquals(listOf(15_000L, 45_000L), routeNodeConfirmRetryDelays(background = true, previouslyFailed = false, fast = false))
        // 已确认失败的不再复测；前台手动测试不受快档影响
        assertEquals(emptyList<Long>(), routeNodeConfirmRetryDelays(background = true, previouslyFailed = true, fast = true))
        assertEquals(listOf(3_000L), routeNodeConfirmRetryDelays(background = false, previouslyFailed = false, fast = true))
    }

    @Test
    fun stall_customWindow() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(7L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(7L to longArrayOf(4_000L, 0L)))
        w.update(16_000L, mapOf(7L to longArrayOf(9_000L, 0L)))
        assertTrue(w.isStalled(7L, 16_000L, 15_000L))
        assertFalse(w.isStalled(7L, 16_000L)) // 默认 30 秒窗口还没到
        // 最近 20 秒内还在发才算（tick 间隔 6~15 秒时不漏判）
        assertTrue(w.isStalled(7L, 35_000L, 15_000L))
        assertFalse(w.isStalled(7L, 37_000L, 15_000L))
    }

    @Test
    fun stall_recentTxWindowAtLeastTwentySeconds() {
        assertEquals(20_000L, routeNodeStallRecentTxMs(10_000L))
        assertEquals(20_000L, routeNodeStallRecentTxMs(15_000L))
        assertEquals(30_000L, routeNodeStallRecentTxMs(30_000L))
    }
}
