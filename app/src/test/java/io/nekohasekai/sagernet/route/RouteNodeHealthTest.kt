package io.nekohasekai.sagernet.route

import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.RuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteNodeHealthTest {

    private fun node(id: Long, type: Int = ProxyEntity.TYPE_SS) = ProxyEntity().apply {
        this.id = id
        this.type = type
    }

    @Test
    fun targets_onlyEnabledRulesBoundToExistingNodes() {
        val rules = listOf(
            RuleEntity(id = 1L, enabled = true, outbound = 10L),
            RuleEntity(id = 2L, enabled = false, outbound = 11L),   // disabled -> skip
            RuleEntity(id = 3L, enabled = true, outbound = 0L),     // proxy default -> skip
            RuleEntity(id = 4L, enabled = true, outbound = -1L),    // direct -> skip
            RuleEntity(id = 5L, enabled = true, outbound = 99L),    // profile deleted -> skip
            RuleEntity(id = 6L, enabled = true, outbound = 10L),    // same node again -> deduped
        )
        val profiles = mapOf(10L to node(10L), 11L to node(11L))

        val targets = routeNodeTargets(rules) { profiles[it] }

        assertEquals(listOf(10L), targets.map { it.id })
    }

    @Test
    fun targets_skipBalancerGroups() {
        val rules = listOf(
            RuleEntity(id = 1L, enabled = true, outbound = 20L),
            RuleEntity(id = 2L, enabled = true, outbound = 21L),
        )
        val profiles = mapOf(
            20L to node(20L, ProxyEntity.TYPE_BALANCER),
            21L to node(21L),
        )

        val targets = routeNodeTargets(rules) { profiles[it] }

        assertEquals(listOf(21L), targets.map { it.id })
    }

    @Test
    fun failingRules_matchEnabledRouteRulesOfFailedNodes() {
        val rules = listOf(
            RuleEntity(id = 1L, name = "Telegram", enabled = true, outbound = 30L),
            RuleEntity(id = 2L, name = "Disabled", enabled = false, outbound = 30L),
            RuleEntity(id = 3L, name = "Healthy", enabled = true, outbound = 31L),
            RuleEntity(id = 4L, name = "Direct", enabled = true, outbound = -1L),
        )

        val failing = failingRules(rules, setOf(30L))

        assertEquals(1, failing.size)
        assertEquals(1L, failing[0].id)
        assertTrue(failingRules(rules, emptySet()).isEmpty())
    }

    @Test
    fun alertSignature_isStableAndIgnoresDuplicates() {
        val a = listOf(
            RuleEntity(id = 7L, enabled = true, outbound = 30L),
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
        )
        val b = listOf(
            RuleEntity(id = 3L, enabled = true, outbound = 30L),
            RuleEntity(id = 7L, enabled = true, outbound = 30L),
        )

        assertEquals(routeNodeAlertSignature(a), routeNodeAlertSignature(b))
        assertEquals("3,7", routeNodeAlertSignature(a))
        assertFalse(routeNodeAlertSignature(a) == routeNodeAlertSignature(listOf(RuleEntity(id = 1L))))
    }

    @Test
    fun freshness_passedNodesLastFiveMinutesFailedNodesThree() {
        val now = 1_000_000L
        val passed = RouteNodeResult(1L, RouteNodeState.AVAILABLE, 120, null, now - 60_000L)
        val failed = RouteNodeResult(2L, RouteNodeState.FAILED, 0, "timeout", now - 60_000L)

        assertTrue(isRouteNodeResultFresh(passed, now))
        assertTrue(isRouteNodeResultFresh(failed, now))
        // 通过的在 5 分钟内仍算新鲜，超过就不算
        assertTrue(isRouteNodeResultFresh(passed.copy(checkedAt = now - 4 * 60_000L), now))
        assertFalse(isRouteNodeResultFresh(passed.copy(checkedAt = now - 6 * 60_000L), now))
        // 失败的 3 分钟后就重测
        assertTrue(isRouteNodeResultFresh(failed.copy(checkedAt = now - 2 * 60_000L), now))
        assertFalse(isRouteNodeResultFresh(failed.copy(checkedAt = now - 4 * 60_000L), now))
        // 还没测完 / 状态未知的不算
        assertFalse(isRouteNodeResultFresh(RouteNodeResult(3L, RouteNodeState.CHECKING), now))
        assertFalse(isRouteNodeResultFresh(null, now))
    }

    @Test
    fun freshness_resultsBeforeCurrentConnectionEpochAreStale() {
        val now = 1_000_000L
        val result = RouteNodeResult(1L, RouteNodeState.AVAILABLE, 120, null, now - 30_000L)

        assertTrue(isRouteNodeResultFresh(result, now, epochStartMs = now - 60_000L))
        // 重新连上 VPN（epoch 前进）后，上一轮的结果必须作废
        assertFalse(isRouteNodeResultFresh(result, now, epochStartMs = now - 10_000L))
    }

    @Test
    fun rememberedResults_surviveLongIdleButDieWithTheConnection() {
        val now = 40_000_000L
        val epoch = 1_000_000L
        // 一小时前测出来的失败：回到前台也照样显示（不因时效被丢掉）
        val failed = RouteNodeResult(2L, RouteNodeState.FAILED, 0, "timeout", now - 60 * 60_000L)

        assertFalse(isRouteNodeResultFresh(failed, now, epoch))
        assertTrue(isRouteNodeResultCurrent(failed, epoch))

        // 换了网络/重新连上 VPN：旧结论不能冒充当前状态
        assertFalse(isRouteNodeResultCurrent(failed, now - 1000L))

        // 没有结论、或者在探测中：不算“记住的结果”，需要补测
        assertFalse(isRouteNodeResultCurrent(null, epoch))
        assertFalse(isRouteNodeResultCurrent(RouteNodeResult(3L, RouteNodeState.CHECKING), epoch))
    }

    @Test
    fun configTestResult_onlyFreshEnoughAndInsideCurrentEpoch() {
        val now = 1_000_000L
        val profile = node(10L).apply {
            status = 1
            ping = 88
        }
        val epoch = now - 10 * 60_000L

        // 2 分钟内、本轮连接内：可用
        val fresh = routeNodeResultFromConfigTest(
            profile, now - 60_000L, null, "timeout", now, epoch
        )
        assertNotNull(fresh)
        assertEquals(RouteNodeState.AVAILABLE, fresh!!.state)
        assertEquals(88, fresh.latencyMs)
        assertTrue(fresh.fromConfigTest)

        // 配置页的结果已经 3 分钟没更新：不采用，交给实时探测
        assertNull(routeNodeResultFromConfigTest(profile, now - 3 * 60_000L, null, "timeout", now, epoch))

        // 上一次连接/上个网络测的：不采用
        assertNull(
            routeNodeResultFromConfigTest(
                profile, now - 30_000L, null, "timeout", now, now - 10_000L
            )
        )

        // 本地已有更新的结果：不覆盖
        val newer = RouteNodeResult(10L, RouteNodeState.FAILED, 0, "x", now - 5_000L)
        assertNull(routeNodeResultFromConfigTest(profile, now - 60_000L, newer, "timeout", now, epoch))
    }

    @Test
    fun configTestResult_mapsFailureAndIgnoresUnknownStatus() {
        val now = 1_000_000L
        val epoch = 0L
        val unavailable = node(11L).apply {
            status = 3
            error = "handshake timeout"
        }
        val pluginMissing = node(12L).apply { status = 2 }
        val unknown = node(13L).apply { status = 0 }

        val failed = routeNodeResultFromConfigTest(
            unavailable, now - 10_000L, null, "timeout", now, epoch
        )
        assertEquals(RouteNodeState.FAILED, failed!!.state)
        assertEquals("handshake timeout", failed.error)

        val missing = routeNodeResultFromConfigTest(
            pluginMissing, now - 10_000L, null, "timeout", now, epoch
        )
        assertEquals(RouteNodeState.FAILED, missing!!.state)
        assertEquals("timeout", missing.error)

        assertNull(routeNodeResultFromConfigTest(unknown, now - 10_000L, null, "timeout", now, epoch))
    }

    @Test
    fun editedRule_retestsOnlyTheNodeThatChangedOrIsStillFailing() {
        // 换到新节点：只测新节点，旧节点不重测（结论保留，其他规则继续标红）
        assertEquals(setOf(12L), routeNodeEditRetestIds(10L, 12L, previouslyNotAvailable = true))
        assertEquals(setOf(12L), routeNodeEditRetestIds(10L, 12L, previouslyNotAvailable = false))
        // 出站没变、它本来就失败/没结论：重测它自己
        assertEquals(setOf(10L), routeNodeEditRetestIds(10L, 10L, previouslyNotAvailable = true))
        // 出站没变、已经测通：不重测
        assertTrue(routeNodeEditRetestIds(10L, 10L, previouslyNotAvailable = false).isEmpty())
        // 改成直连/默认/屏蔽：谁也不测
        assertTrue(routeNodeEditRetestIds(10L, -1L, previouslyNotAvailable = true).isEmpty())
        assertTrue(routeNodeEditRetestIds(10L, 0L, previouslyNotAvailable = true).isEmpty())
        assertTrue(routeNodeEditRetestIds(-1L, -2L, previouslyNotAvailable = true).isEmpty())
        // 从直连改成节点：只测新节点
        assertEquals(setOf(12L), routeNodeEditRetestIds(-1L, 12L, previouslyNotAvailable = true))
    }

    @Test
    fun decidedResults_stayVisibleWhileProbingAgain() {
        val now = 1_000_000L
        val epoch = now - 60_000L
        // 已确认失败/可用的节点：复测期间保留旧结论（界面不闪）
        assertTrue(
            keepDecidedResultDuringProbe(
                RouteNodeResult(10L, RouteNodeState.FAILED, 0, "timeout", now - 10_000L), epoch
            )
        )
        assertTrue(
            keepDecidedResultDuringProbe(
                RouteNodeResult(10L, RouteNodeState.AVAILABLE, 90, null, now - 10_000L), epoch
            )
        )
        // 没有结论 / 正在探测：照旧显示“检测中”
        assertFalse(keepDecidedResultDuringProbe(null, epoch))
        assertFalse(keepDecidedResultDuringProbe(RouteNodeResult(10L, RouteNodeState.CHECKING), epoch))
        // 上个网络/上一轮连接的结论不能用
        assertFalse(
            keepDecidedResultDuringProbe(
                RouteNodeResult(10L, RouteNodeState.FAILED, 0, "timeout", now - 10_000L), now - 5_000L
            )
        )
    }

    // 补丁 34：确认失败 + 排除本机网络问题 + 流量异常判断
    @Test
    fun confirmRetry_backgroundSpansAboutOneMinute() {
        assertEquals(listOf(15_000L, 45_000L), routeNodeConfirmRetryDelays(background = true, previouslyFailed = false))
        assertEquals(listOf(3_000L), routeNodeConfirmRetryDelays(background = false, previouslyFailed = false))
        assertEquals(emptyList<Long>(), routeNodeConfirmRetryDelays(background = true, previouslyFailed = true))
    }

    @Test
    fun backoff_10_20_40_minutes() {
        assertEquals(10 * 60_000L, routeNodeBackoffMs(1))
        assertEquals(20 * 60_000L, routeNodeBackoffMs(2))
        assertEquals(40 * 60_000L, routeNodeBackoffMs(3))
        assertEquals(40 * 60_000L, routeNodeBackoffMs(9))
    }

    @Test
    fun networkIssue_controlWinsOverValidated() {
        // 主节点通 → 不是网络问题，哪怕系统 VALIDATED 是 false（国内机型常见）
        assertEquals(false, isRouteNodeNetworkIssue(controlOk = true, underlyingValidated = false))
        assertEquals(true, isRouteNodeNetworkIssue(controlOk = false, underlyingValidated = true))
        // 没有对照时才看 VALIDATED
        assertEquals(true, isRouteNodeNetworkIssue(controlOk = null, underlyingValidated = false))
        assertEquals(false, isRouteNodeNetworkIssue(controlOk = null, underlyingValidated = true))
    }

    @Test
    fun trafficWatch_txWithoutRxBecomesStalled() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(7L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(7L to longArrayOf(1_000L, 0L)))
        w.update(10_000L, mapOf(7L to longArrayOf(2_000L, 0L)))
        assertEquals(false, w.isStalled(7L, 10_000L)) // 才 9 秒
        w.update(17_000L, mapOf(7L to longArrayOf(3_000L, 0L)))
        assertEquals(true, w.isStalled(7L, 17_000L))
        // 回包了 = 健康
        w.update(18_000L, mapOf(7L to longArrayOf(3_100L, 500L)))
        assertEquals(false, w.isStalled(7L, 18_000L))
        assertEquals(true, w.hadRxWithin(7L, 18_000L, 5_000L))
    }

    @Test
    fun trafficWatch_smallTxOrIdleIsNotStalled() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(7L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(7L to longArrayOf(100L, 0L)))
        w.update(20_000L, mapOf(7L to longArrayOf(200L, 0L)))
        assertEquals(false, w.isStalled(7L, 20_000L)) // 只发了 200 字节
        val w2 = RouteNodeTrafficWatch()
        w2.update(0L, mapOf(8L to longArrayOf(0L, 0L)))
        w2.update(1_000L, mapOf(8L to longArrayOf(5_000L, 0L)))
        w2.update(60_000L, mapOf(8L to longArrayOf(5_000L, 0L)))
        assertEquals(false, w2.isStalled(8L, 60_000L)) // 早就不发了，不算还在被用
    }

    @Test
    fun trafficWatch_counterResetOnlyRebaselines_andOtherRx() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(1L to longArrayOf(5_000L, 5_000L), 2L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(1L to longArrayOf(0L, 0L), 2L to longArrayOf(10L, 900L)))
        assertEquals(false, w.hadRxWithin(1L, 1_000L, 5_000L))
        assertEquals(true, w.anyOtherRxWithin(setOf(1L), 1_000L, 60_000L))
        assertEquals(false, w.anyOtherRxWithin(setOf(2L), 1_000L, 60_000L))
        assertEquals(true, w.recentlyUsed(2L, 1_000L, 30 * 60_000L))
        assertEquals(null, w.silentForMs(1L, 1_000L))
    }
}
