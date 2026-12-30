package io.nekohasekai.sagernet.route

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 补丁 56：当前主节点失效提醒、时好时坏节点、反复中断提示。 */
class RouteNodeMainHealthTest {

    // ---------------------------------------------------------------- 档位与时序

    @Test
    fun mainTier_screenOnIsFast() {
        val t = mainNodeTier(interactive = true)
        assertTrue(t.fast)
        assertEquals(10_000L, t.stallMs)
        assertEquals(listOf(5_000L, 10_000L), t.confirmDelaysMs)
        assertEquals(2 * 60_000L, t.okCooldownMs)
        assertEquals(5_000L, t.notifyGraceMs)
        // 约 25 秒：10 秒卡顿 + 5 + 10（不含单次探测耗时）
        assertEquals(25_000L, t.stallMs + t.confirmDelaysMs.sum())
    }

    @Test
    fun mainTier_screenOffKeepsSlowCadence() {
        val t = mainNodeTier(interactive = false)
        assertFalse(t.fast)
        assertEquals(30_000L, t.stallMs)
        assertEquals(listOf(15_000L, 45_000L), t.confirmDelaysMs)
        assertEquals(10 * 60_000L, t.okCooldownMs)
        assertEquals(ROUTE_NODE_NOTIFY_GRACE_MS, t.notifyGraceMs)
    }

    @Test
    fun routeTier_okCooldownUnchanged() {
        // 路由节点测通后的冷却仍是 10 分钟（只有主节点亮屏是 2 分钟）
        assertEquals(10 * 60_000L, routeRuleNodeTier(true, true).okCooldownMs)
        assertEquals(10 * 60_000L, routeRuleNodeTier(false, false).okCooldownMs)
    }

    // ---------------------------------------------------------------- 主节点解析

    @Test
    fun leaf_plainNodeIsSelected() {
        assertEquals(5L, mainNodeLeafProfileId(5L, selectedIsGroup = false, activeLeafProfileId = 0L))
        assertEquals(5L, mainNodeLeafProfileId(5L, selectedIsGroup = false, activeLeafProfileId = 5L))
    }

    @Test
    fun leaf_groupUsesActiveLeafOnly() {
        assertEquals(42L, mainNodeLeafProfileId(9L, selectedIsGroup = true, activeLeafProfileId = 42L))
        assertNull(mainNodeLeafProfileId(9L, selectedIsGroup = true, activeLeafProfileId = 0L))
        assertNull(mainNodeLeafProfileId(9L, selectedIsGroup = true, activeLeafProfileId = 9L))
        assertNull(mainNodeLeafProfileId(0L, selectedIsGroup = false, activeLeafProfileId = 3L))
    }

    // ---------------------------------------------------------------- 网络闸门 / 稳定期 / 是否探测

    @Test
    fun gate_directCheckAloneDecides_noValidatedRequired() {
        // 直连通 → 网络正常，可以提醒（哪怕系统 VALIDATED 从不置位，国内 ROM 常见）
        assertFalse(isMainNodeNetworkIssue(directOk = true))
        // 直连不通 → 本机网络问题，不提醒
        assertTrue(isMainNodeNetworkIssue(directOk = false))
    }

    @Test
    fun gate_networkIssueRetriesAfterOneMinute() {
        val tier = mainNodeTier(interactive = true)
        val (next, n) = routeNodeNextProbeAfter(
            doneAt = 1_000L, ok = false, networkIssue = isMainNodeNetworkIssue(directOk = false),
            previousConsecutiveFailures = 2, tier = tier,
        )
        assertEquals(61_000L, next)
        assertEquals(2, n)
    }

    @Test
    fun settling_fifteenSecondsAfterSwitchOrEpoch() {
        assertTrue(isMainNodeSettling(now = 10_000L, epochBeganAt = 0L, leafChangedAt = 1_000L))
        assertFalse(isMainNodeSettling(now = 16_000L, epochBeganAt = 0L, leafChangedAt = 1_000L))
        assertTrue(isMainNodeSettling(now = 20_000L, epochBeganAt = 10_000L, leafChangedAt = 1_000L))
        assertFalse(isMainNodeSettling(now = 100_000L, epochBeganAt = 10_000L, leafChangedAt = 1_000L))
        assertFalse(isMainNodeSettling(now = 100_000L, epochBeganAt = 0L, leafChangedAt = 0L))
    }

    @Test
    fun shouldProbe_onlyStalledSettledAllowedIdle() {
        assertTrue(shouldProbeMainNode(stalled = true, settling = false, now = 10L, nextAllowedAt = 10L, probeRunning = false))
        assertFalse(shouldProbeMainNode(stalled = false, settling = false, now = 10L, nextAllowedAt = 0L, probeRunning = false))
        assertFalse(shouldProbeMainNode(stalled = true, settling = true, now = 10L, nextAllowedAt = 0L, probeRunning = false))
        assertFalse(shouldProbeMainNode(stalled = true, settling = false, now = 10L, nextAllowedAt = 11L, probeRunning = false))
        assertFalse(shouldProbeMainNode(stalled = true, settling = false, now = 10L, nextAllowedAt = 0L, probeRunning = true))
    }

    // ---------------------------------------------------------------- 时好时坏的节点

    @Test
    fun confirm_anySuccessResetsConfirmation() {
        assertTrue(isRouteNodeConfirmedFailure(listOf(false, false, false)))
        assertFalse(isRouteNodeConfirmedFailure(listOf(false, true)))
        assertFalse(isRouteNodeConfirmedFailure(listOf(false, false, true)))
        assertFalse(isRouteNodeConfirmedFailure(listOf(true)))
        assertFalse(isRouteNodeConfirmedFailure(emptyList()))
    }

    @Test
    fun nextProbe_okCooldownMainScreenOnTwoMinutes() {
        val (next, n) = routeNodeNextProbeAfter(1_000L, ok = true, networkIssue = false,
            previousConsecutiveFailures = 2, tier = mainNodeTier(true))
        assertEquals(1_000L + 2 * 60_000L, next)
        assertEquals(0, n) // 测通清零
        val (nextOff, _) = routeNodeNextProbeAfter(1_000L, ok = true, networkIssue = false,
            previousConsecutiveFailures = 0, tier = mainNodeTier(false))
        assertEquals(1_000L + 10 * 60_000L, nextOff)
    }

    @Test
    fun nextProbe_failureBackoffTenTwentyForty() {
        val t = mainNodeTier(true)
        var failures = 0
        val expected = listOf(10, 20, 40, 40).map { it * 60_000L }
        for (want in expected) {
            val (next, n) = routeNodeNextProbeAfter(0L, ok = false, networkIssue = false,
                previousConsecutiveFailures = failures, tier = t)
            assertEquals(want, next)
            failures = n
        }
        assertEquals(4, failures)
    }

    @Test
    fun nextProbe_networkIssueOneMinuteKeepsCount() {
        val (next, n) = routeNodeNextProbeAfter(0L, ok = false, networkIssue = true,
            previousConsecutiveFailures = 1, tier = mainNodeTier(true))
        assertEquals(60_000L, next)
        assertEquals(1, n)
    }

    @Test
    fun notify_notWhileAlertStillShown() {
        assertTrue(shouldNotifyMainNode(alertStillShown = false, sameNodeStillFailing = true))
        assertFalse(shouldNotifyMainNode(alertStillShown = true, sameNodeStillFailing = true))
        assertFalse(shouldNotifyMainNode(alertStillShown = false, sameNodeStillFailing = false))
    }

    // ---------------------------------------------------------------- 反复中断提示

    private fun RouteNodeFlapTracker.flap(id: Long, failAt: Long, recoverAt: Long) {
        onConfirmedFailure(id, failAt)
        onRecovered(id, recoverAt)
    }

    @Test
    fun flap_threeRecoveriesInThirtyMinutesPostOneNotice() {
        val t = RouteNodeFlapTracker()
        val m = 60_000L
        assertEquals(RouteNodeAlertDecision.Normal, t.decide(7L, 0L))
        t.flap(7L, 0L, 1 * m)
        t.flap(7L, 5 * m, 6 * m)
        assertEquals(RouteNodeAlertDecision.Normal, t.decide(7L, 9 * m))
        t.flap(7L, 10 * m, 11 * m)
        t.onConfirmedFailure(7L, 15 * m)
        assertEquals(RouteNodeAlertDecision.FlapNotice(3), t.decide(7L, 15 * m))
        // 2 小时窗口内：普通提醒压下
        t.onRecovered(7L, 16 * m)
        t.onConfirmedFailure(7L, 20 * m)
        assertEquals(RouteNodeAlertDecision.Suppress, t.decide(7L, 21 * m))
    }

    @Test
    fun flap_recoveriesOutsideWindowDoNotCount() {
        val t = RouteNodeFlapTracker()
        val m = 60_000L
        t.flap(3L, 0L, 1 * m)
        t.flap(3L, 10 * m, 11 * m)
        t.flap(3L, 40 * m, 41 * m) // 第一次已经超过 30 分钟
        assertEquals(2, t.recoveriesWithin(3L, 41 * m))
        t.onConfirmedFailure(3L, 42 * m)
        assertEquals(RouteNodeAlertDecision.Normal, t.decide(3L, 42 * m))
    }

    @Test
    fun flap_recoveryWithoutConfirmedFailureIgnored() {
        val t = RouteNodeFlapTracker()
        repeat(5) { t.onRecovered(4L, it * 1_000L) }
        assertEquals(0, t.recoveriesWithin(4L, 5_000L))
        // 换节点 / 停服务只作废计时，不算恢复
        t.onConfirmedFailure(4L, 0L)
        t.forgetFailure(4L)
        t.onRecovered(4L, 1_000L)
        assertEquals(0, t.recoveriesWithin(4L, 1_000L))
    }

    @Test
    fun flap_continuousFailureTenMinutesAlertsOnceInWindow() {
        val t = RouteNodeFlapTracker()
        val m = 60_000L
        t.flap(8L, 0L, 1 * m)
        t.flap(8L, 2 * m, 3 * m)
        t.flap(8L, 4 * m, 5 * m)
        t.onConfirmedFailure(8L, 6 * m)
        assertEquals(RouteNodeAlertDecision.FlapNotice(3), t.decide(8L, 6 * m))
        // 一直失败：不到 10 分钟仍压下
        assertEquals(RouteNodeAlertDecision.Suppress, t.decide(8L, 15 * m))
        // 持续失败满 10 分钟：提醒一次
        assertEquals(RouteNodeAlertDecision.Normal, t.decide(8L, 16 * m))
        // 窗口内不再提醒第二次
        assertEquals(RouteNodeAlertDecision.Suppress, t.decide(8L, 40 * m))
    }

    @Test
    fun flap_noticeAtMostOncePerTwoHours() {
        val t = RouteNodeFlapTracker()
        val m = 60_000L
        for (i in 0 until 3) t.flap(9L, i * 2 * m, i * 2 * m + m)
        t.onConfirmedFailure(9L, 6 * m)
        assertTrue(t.decide(9L, 6 * m) is RouteNodeAlertDecision.FlapNotice)
        t.onRecovered(9L, 7 * m)
        // 窗口内继续反复中断：不再发第二条提示
        for (i in 0 until 3) t.flap(9L, (10 + i * 2) * m, (11 + i * 2) * m)
        t.onConfirmedFailure(9L, 20 * m)
        assertEquals(RouteNodeAlertDecision.Suppress, t.decide(9L, 20 * m))
        // 2 小时后：窗口内又有 ≥3 次中断才再提示
        t.onRecovered(9L, 21 * m)
        for (i in 0 until 3) t.flap(9L, (120 + i * 2) * m, (121 + i * 2) * m)
        t.onConfirmedFailure(9L, 130 * m)
        assertEquals(RouteNodeAlertDecision.FlapNotice(3), t.decide(9L, 130 * m))
    }

    @Test
    fun flap_twoHoursLaterWithoutFlapsIsNormalAgain() {
        val t = RouteNodeFlapTracker()
        val m = 60_000L
        for (i in 0 until 3) t.flap(1L, i * 2 * m, i * 2 * m + m)
        t.onConfirmedFailure(1L, 6 * m)
        assertTrue(t.decide(1L, 6 * m) is RouteNodeAlertDecision.FlapNotice)
        t.onRecovered(1L, 7 * m)
        t.onConfirmedFailure(1L, 200 * m)
        assertEquals(RouteNodeAlertDecision.Normal, t.decide(1L, 200 * m))
    }

    @Test
    fun trafficWatch_rxSinceAndSingleStallReset() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(1L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(1L to longArrayOf(9_000L, 0L)))
        w.update(12_000L, mapOf(1L to longArrayOf(10_000L, 0L)))
        assertTrue(w.isStalled(1L, 12_000L, MAIN_NODE_FAST_STALL_MS))
        w.resetStall(1L)
        assertFalse(w.isStalled(1L, 12_000L, MAIN_NODE_FAST_STALL_MS))
        assertFalse(w.hadRxSince(1L, 5_000L))
        w.update(13_000L, mapOf(1L to longArrayOf(10_000L, 100L)))
        assertTrue(w.hadRxSince(1L, 5_000L))
        assertFalse(w.hadRxSince(1L, 14_000L))
    }
}
