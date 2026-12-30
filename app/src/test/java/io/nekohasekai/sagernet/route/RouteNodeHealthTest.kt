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

    // 补丁 36：规则变更重载不作废结果、路由页/编辑页静默、30 秒观望、8 秒超时保底
    @Test
    fun ruleReloadWindow_keepsResultsForAFewMinutesAndExpires() {
        val now = 10_000_000L
        assertTrue(isRouteNodeRuleReloadWindow(now, now - 5_000L))
        assertTrue(isRouteNodeRuleReloadWindow(now, now - 60_000L))
        assertFalse(isRouteNodeRuleReloadWindow(now, 0L)) // 没标记过
        assertFalse(isRouteNodeRuleReloadWindow(now, now - 5 * 60_000L)) // 早就过了窗口，算新连接
        // 时钟异常（标记在未来）也不能永久生效
        assertFalse(isRouteNodeRuleReloadWindow(now, now + 5_000L))
    }

    @Test
    fun quietWindow_coversRoutePageAndExpires() {
        val now = 10_000_000L
        assertTrue(isRouteNodeQuietWindow(now, now + 1L))
        assertTrue(isRouteNodeQuietWindow(now, now + ROUTE_NODE_QUIET_WINDOW_MS))
        assertFalse(isRouteNodeQuietWindow(now, now))
        assertFalse(isRouteNodeQuietWindow(now, 0L))
    }

    @Test
    fun probeTimeout_backgroundHasEightSecondFloor() {
        // 后台/流量异常探测：哪怕设置里是 1 秒，也保底 8 秒
        assertEquals(8_000, routeNodeProbeTimeoutMs(1_000, background = true))
        assertEquals(8_000, routeNodeProbeTimeoutMs(3_000, background = true))
        assertEquals(10_000, routeNodeProbeTimeoutMs(10_000, background = true))
        assertEquals(15_000, routeNodeProbeTimeoutMs(60_000, background = true))
        // 前台手动测试保持原来的 1 秒下限
        assertEquals(1_000, routeNodeProbeTimeoutMs(1_000, background = false))
        assertEquals(15_000, routeNodeProbeTimeoutMs(60_000, background = false))
    }

    @Test
    fun controlProbe_usesGroupCurrentLeafOrFallbackMember() {
        val targets = setOf(40L, 41L)
        // 主代理是普通节点：直接用它
        assertEquals(
            30L,
            routeNodeControlProfileId(30L, false, 0L, emptyList(), targets)
        )
        // 策略组：优先用组里当前实际选中的出站节点
        assertEquals(
            31L,
            routeNodeControlProfileId(20L, true, 31L, listOf(31L, 32L), targets)
        )
        // 当前选中的出站节点本身就是被测节点：退到组内下一个成员
        assertEquals(
            32L,
            routeNodeControlProfileId(20L, true, 40L, listOf(40L, 32L), targets)
        )
        // 还没上报当前节点（刚重启）：用组内第一个可用成员
        assertEquals(
            32L,
            routeNodeControlProfileId(20L, true, 0L, listOf(32L, 33L), targets)
        )
        // 普通主节点自己就是被测节点：没有对照
        assertNull(routeNodeControlProfileId(40L, false, 0L, emptyList(), targets))
        // 组里全是被测节点 / 没成员 / 没选主代理：没有对照
        assertNull(routeNodeControlProfileId(20L, true, 0L, listOf(40L, 41L), targets))
        assertNull(routeNodeControlProfileId(20L, true, 0L, emptyList(), targets))
        assertNull(routeNodeControlProfileId(0L, false, 0L, emptyList(), targets))
        // 组的 id 自己不能当对照节点
        assertNull(routeNodeControlProfileId(20L, true, 20L, listOf(20L), targets))
    }

    @Test
    fun stallThresholds_areThirtySecondsAndEightKilobytes() {
        assertEquals(30_000L, ROUTE_NODE_STALL_MS)
        assertEquals(8_192L, ROUTE_NODE_STALL_TX_BYTES)
        assertEquals(30_000L, ROUTE_NODE_NOTIFY_GRACE_MS)
        assertEquals(8_000, ROUTE_NODE_BACKGROUND_MIN_TIMEOUT_MS)
    }

    // 补丁 36：确认失败 + 排除本机网络问题 + 流量异常判断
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
    fun networkIssue_controlOk_directCheckSkipped() {
        // 对照通 → 网络正常，直接判节点失败，直连检测不跑（补丁 56 / 2705）
        var directRuns = 0
        assertEquals(false, isRouteNodeNetworkIssue(controlOk = true) { directRuns++; false })
        assertEquals(0, directRuns)
    }

    @Test
    fun networkIssue_controlFailed_directCheckDecides() {
        // 对照（主节点）测不通不能直接吞掉路由提醒：再跑直连检测（补丁 56 / 2705）
        var directRuns = 0
        // 直连通 → 只是主节点自己也挂了，不是网络问题 → 路由节点照常提醒
        assertEquals(false, isRouteNodeNetworkIssue(controlOk = false) { directRuns++; true })
        // 直连也不通（或强制门户）→ 本机网络问题 → 不提醒
        assertEquals(true, isRouteNodeNetworkIssue(controlOk = false) { directRuns++; false })
        assertEquals(2, directRuns)
    }

    @Test
    fun networkIssue_noControl_directCheckDecides_noValidated() {
        // 没有对照 → 直连检测单独决定，不看系统 VALIDATED（国内很多 ROM 从不置位）
        var directRuns = 0
        // 直连通 → 不是网络问题，可以提醒
        assertEquals(false, isRouteNodeNetworkIssue(controlOk = null) { directRuns++; true })
        // 直连不通 → 本机网络问题，不提醒，按原有节奏再试
        assertEquals(true, isRouteNodeNetworkIssue(controlOk = null) { directRuns++; false })
        // 每次判断最多跑一次直连检测
        assertEquals(2, directRuns)
    }

    @Test
    fun trafficWatch_txWithoutRxBecomesStalled() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(7L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(7L to longArrayOf(1_000L, 0L)))
        w.update(10_000L, mapOf(7L to longArrayOf(6_000L, 0L)))
        assertEquals(false, w.isStalled(7L, 10_000L)) // 才 9 秒
        // 补丁 36：15 秒、6KB 都不再算卡住（原来 15 秒/2KB 就报）
        w.update(16_000L, mapOf(7L to longArrayOf(6_500L, 0L)))
        assertEquals(false, w.isStalled(7L, 16_000L))
        // 发够 8KB 且持续 30 秒以上、最近还在发：才判流量异常
        w.update(31_000L, mapOf(7L to longArrayOf(9_500L, 0L)))
        assertEquals(true, w.isStalled(7L, 31_000L))
        // 回包了 = 健康
        w.update(32_000L, mapOf(7L to longArrayOf(9_600L, 500L)))
        assertEquals(false, w.isStalled(7L, 32_000L))
        assertEquals(true, w.hadRxWithin(7L, 32_000L, 5_000L))
    }

    @Test
    fun trafficWatch_largeTxUnderThirtySecondsIsNotStalled() {
        // 大文件上传：8KB 早超过了，但还不到 30 秒，不能当掉线
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(9L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(9L to longArrayOf(50_000L, 0L)))
        w.update(20_000L, mapOf(9L to longArrayOf(90_000L, 0L)))
        assertEquals(false, w.isStalled(9L, 20_000L))
        w.update(31_000L, mapOf(9L to longArrayOf(96_000L, 0L)))
        assertEquals(true, w.isStalled(9L, 31_000L))
    }

    @Test
    fun trafficWatch_smallTxOrIdleIsNotStalled() {
        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(7L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(7L to longArrayOf(100L, 0L)))
        w.update(60_000L, mapOf(7L to longArrayOf(200L, 0L)))
        assertEquals(false, w.isStalled(7L, 60_000L)) // 一分钟才 200 字节
        val w2 = RouteNodeTrafficWatch()
        w2.update(0L, mapOf(8L to longArrayOf(0L, 0L)))
        w2.update(1_000L, mapOf(8L to longArrayOf(5_000L, 0L)))
        w2.update(60_000L, mapOf(8L to longArrayOf(5_000L, 0L)))
        assertEquals(false, w2.isStalled(8L, 60_000L)) // 早就不发了，不算还在被用
    }

    @Test
    fun trafficWatch_counterResetOnlyRebaselines_andOtherRx() {        val w = RouteNodeTrafficWatch()
        w.update(0L, mapOf(1L to longArrayOf(5_000L, 5_000L), 2L to longArrayOf(0L, 0L)))
        w.update(1_000L, mapOf(1L to longArrayOf(0L, 0L), 2L to longArrayOf(10L, 900L)))
        assertEquals(false, w.hadRxWithin(1L, 1_000L, 5_000L))
        assertEquals(true, w.anyOtherRxWithin(setOf(1L), 1_000L, 60_000L))
        assertEquals(false, w.anyOtherRxWithin(setOf(2L), 1_000L, 60_000L))
        assertEquals(true, w.recentlyUsed(2L, 1_000L, 30 * 60_000L))
        assertEquals(null, w.silentForMs(1L, 1_000L))
    }
}
