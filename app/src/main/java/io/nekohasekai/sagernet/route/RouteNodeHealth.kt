package io.nekohasekai.sagernet.route

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import io.nekohasekai.sagernet.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 路由单节点失效探测。
 *
 * 背景：路由规则把某些流量固定指到某个节点（rule.outbound > 0L）。该节点掉线/被墙时，
 * sing-box 只会静默超时，用户看不到任何提示，只觉得“网突然没了”。
 *
 * 这里对“被启用路由规则引用的单节点”做连通性探测（与节点列表里的单节点测速同一套
 * UrlTest 机制：为该节点起一个独立测试实例，经它访问 connectionTestURL），结果：
 *  - 保存在本进程内存里，同时按节点写进 DataStore（Room KV），两个进程（UI / :bg 后台服务）
 *    互相可见，后台服务探测到的结果打开路由页时能直接显示，反之亦然；
 *  - 供 RouteFragment 标红节点 / 顶部告警条 / 失败详情（可点规则直接改）；
 *  - 供 MainActivity 在 App 内重连后顶部闪现提示；
 *  - 供 :bg 进程在后台按事件触发检查并发系统通知。
 *
 * 省电（不额外唤醒）：
 *  - 没有任何常驻定时器。后台检查只在已有事件的落点上触发：VPN 连上、切换网络、亮屏
 *    （[BaseService] 的广播接收器本来就会收到）以及服务进程里已有的流量循环
 *    （[io.nekohasekai.sagernet.bg.proto.TrafficLooper] 的每次 tick）；
 *  - 补丁 33：只在亮屏时巡检（10 分钟一轮，纯内存判断，最多每分钟读一次配置）；
 *    熄屏完全不探测，亮屏那一刻按需补测一次（10 分钟内测过就不重复）。
 *
 * 防误报（补丁 33）：
 *  - 单次失败只算疑似，后台 8 秒、20 秒后各复测一次（前台/手动 3 秒复测一次），全失败才算失败；
 *  - 确认失败后再看底层网络是否被系统验证可上网、当前主节点是否能通，
 *    本机网络本身不通时不标红、不提醒；
 *  - 打开 App 时，3 分钟前的“失败”结论不直接标红，先复测。
 *
 * 时效：
 *  - 自己探测通过的节点 5 分钟、失败 3 分钟内复用；配置页（节点列表）的结果只信 2 分钟；
 *  - 换了网络或重新连上 VPN 时 [DataStore.routeNodeEpochStartMs] 前进，之前的任何结果
 *    一律作废，重新测（避免拿旧连接/旧网络的结论冒充实时状态）；
 *  - 同一批失败只提醒一次（弹窗/顶部闪现/通知共用同一个已提醒签名），失败消失后自动撤掉通知；
 *    手动测试、改过规则、换了网络或重连 VPN 后才会重新允许提醒；
 *  - 回到前台/重新打开路由页时从 DataStore 把上次结论放回界面（[restore]），不重测、不重复提醒。
 *
 * 策略组（TYPE_BALANCER）不在此探测：组内成员健康由组的自动测速/切换负责。
 */
enum class RouteNodeState { UNKNOWN, CHECKING, AVAILABLE, FAILED }

data class RouteNodeResult(
    val profileId: Long,
    val state: RouteNodeState,
    val latencyMs: Int = 0,
    val error: String? = null,
    val checkedAt: Long = 0L,
    val fromConfigTest: Boolean = false,
)

/** 自己探测通过的节点：5 分钟内复用，不重复测。 */
internal const val ROUTE_NODE_AVAILABLE_FRESH_MS = 5 * 60_000L

/** 自己探测失败的节点：3 分钟内复用（失败要更快重测，好及时看到恢复）。 */
internal const val ROUTE_NODE_FAILED_FRESH_MS = 3 * 60_000L

/** 配置页测速结果最多只能信 2 分钟：再久就不算实时了。 */
internal const val ROUTE_NODE_CONFIG_FRESH_MS = 2 * 60_000L

/**
 * 只取“启用的、指向具体节点”的路由目标节点，按节点去重。
 * 纯函数，便于单元测试。
 */
internal fun routeNodeTargets(rules: List<RuleEntity>, lookup: (Long) -> ProxyEntity?): List<ProxyEntity> =
    rules.asSequence()
        .filter { it.enabled && it.outbound > 0L }
        .mapNotNull { lookup(it.outbound) }
        .filter { it.type != ProxyEntity.TYPE_BALANCER }
        .distinctBy { it.id }
        .toList()

/** 命中了失败节点的启用路由规则。纯函数，便于单元测试。 */
internal fun failingRules(rules: List<RuleEntity>, failedProfileIds: Set<Long>): List<RuleEntity> =
    if (failedProfileIds.isEmpty()) emptyList()
    else rules.filter { it.enabled && it.outbound > 0L && it.outbound in failedProfileIds }

/** 失败集合的稳定签名，用于“同一批失败不要反复弹窗/发通知”。纯函数，便于单元测试。 */
internal fun routeNodeAlertSignature(rules: List<RuleEntity>): String =
    rules.map { it.id }.distinct().sorted().joinToString(",")

/**
 * 结果是否还有效：
 *  - 早于本次连接/网络起点的结果一律作废（换了网络/重连后必须重测）；
 *  - 配置页来源 2 分钟、自己探测通过 5 分钟、失败 3 分钟。
 */
internal fun isRouteNodeResultFresh(
    result: RouteNodeResult?,
    now: Long,
    epochStartMs: Long = 0L,
): Boolean {
    if (result == null) return false
    if (result.state != RouteNodeState.AVAILABLE && result.state != RouteNodeState.FAILED) return false
    if (result.checkedAt < epochStartMs) return false
    val window = when {
        result.fromConfigTest -> ROUTE_NODE_CONFIG_FRESH_MS
        result.state == RouteNodeState.AVAILABLE -> ROUTE_NODE_AVAILABLE_FRESH_MS
        else -> ROUTE_NODE_FAILED_FRESH_MS
    }
    val age = now - result.checkedAt
    return age in 0 until window
}

/**
 * 上次记住的结果是否仍然适用于“本次连接/网络”：结论已定（可用/失败）且不早于本轮起点。
 *
 * 只用于“回到前台时把结果放回界面”，不判断时效，所以隔了很久的结论也会照样显示；
 * 换了网络或重新连上 VPN（epoch 前进）后旧结论才作废。纯函数，便于单元测试。
 */
internal fun isRouteNodeResultCurrent(result: RouteNodeResult?, epochStartMs: Long): Boolean {
    if (result == null) return false
    if (result.state != RouteNodeState.AVAILABLE && result.state != RouteNodeState.FAILED) return false
    return result.checkedAt >= epochStartMs
}

/**
 * 把配置页（节点列表）的一次测速结果转成路由节点结果。
 *
 * 只有同时满足“比现有结果新”“2 分钟内”“不早于本次连接/网络起点”才采用，
 * 否则返回 null，交给实时探测。纯函数，便于单元测试。
 *
 * @param profile 该节点的当前数据库状态（status：1 可用 / 2 插件缺失 / 3 不可用）
 * @param testTimestamp 配置页记录下来的测试时间
 * @param epochStartMs 本次连接/网络的起点（[DataStore.routeNodeEpochStartMs]）
 */
internal fun routeNodeResultFromConfigTest(
    profile: ProxyEntity,
    testTimestamp: Long,
    previous: RouteNodeResult?,
    timeoutText: String,
    now: Long,
    epochStartMs: Long,
): RouteNodeResult? {
    if (testTimestamp <= 0L) return null
    if (previous != null && previous.checkedAt >= testTimestamp) return null
    val age = now - testTimestamp
    if (age < 0L || age > ROUTE_NODE_CONFIG_FRESH_MS) return null
    if (testTimestamp < epochStartMs) return null
    return when {
        profile.status == 1 && profile.ping > 0 -> RouteNodeResult(
            profileId = profile.id,
            state = RouteNodeState.AVAILABLE,
            latencyMs = profile.ping,
            error = null,
            checkedAt = testTimestamp,
            fromConfigTest = true,
        )
        profile.status == 2 || profile.status == 3 -> RouteNodeResult(
            profileId = profile.id,
            state = RouteNodeState.FAILED,
            latencyMs = 0,
            error = profile.error?.takeIf { it.isNotBlank() } ?: timeoutText,
            checkedAt = testTimestamp,
            fromConfigTest = true,
        )
        else -> null
    }
}

/**
 * 补丁 33：确认失败前的复测间隔。
 *
 * 一次探测失败多半是瞬时的（刚换网络、刚亮屏射频还没起来、节点握手偶发超时），
 * 以前单次失败就标红发通知，所以经常“通知说异常、打开 App 再测又好了”。
 * 现在第一次失败只算“疑似”，按这里的间隔复测，全部失败才算真失败：
 *  - 后台巡检（会发通知）：8 秒、20 秒后各复测一次，宁可晚半分钟也不误报；
 *  - 前台/手动：3 秒后复测一次，用户在看着，不能等太久；
 *  - 本轮已确认失败的节点再次失败：不再复测（已经是失败，省电）。
 * 纯函数，便于单元测试。
 */
internal fun routeNodeConfirmRetryDelays(background: Boolean, previouslyFailed: Boolean): List<Long> = when {
    previouslyFailed -> emptyList()
    background -> listOf(8_000L, 20_000L)
    else -> listOf(3_000L)
}

/**
 * 补丁 33：确认失败后再判断“是节点挂了，还是本机网络本身不通”。
 *
 * @param underlyingValidated 底层（非 VPN）网络是否被系统验证可上网
 * @param controlOk 对照节点（当前选中的主节点）的探测结果；null = 没做对照
 * @return true = 是网络问题，不算节点失败、不提醒
 * 纯函数，便于单元测试。
 */
internal fun isRouteNodeNetworkIssue(underlyingValidated: Boolean, controlOk: Boolean?): Boolean =
    !underlyingValidated || controlOk == false

/** 编辑规则后需要重测的出站集合（改前、改后都算，只留具体节点）。纯函数，便于单元测试。 */
internal fun routeNodeOutboundIds(vararg outbounds: Long): Set<Long> =
    outbounds.filter { it > 0L }.toSet()

object RouteNodeHealth {

    /**
     * 通知渠道：节点掉线是时效提醒，必须能响、能弹横幅。
     *
     * 旧渠道 `route-warning` 当初按 IMPORTANCE_DEFAULT 建，系统里的重要性建好就改不了，
     * 已改用新 id 重建为高重要性（旧渠道在 [SagerNet.updateNotificationChannels] 里删掉）。
     */
    const val CHANNEL_ID = "route-warning-v2"

    /** 旧渠道 id（已废弃，仅用于清理）。 */
    const val LEGACY_CHANNEL_ID = "route-warning"

    /** 通知点进去直接打开路由页。 */
    const val EXTRA_OPEN_ROUTE = "io.nekohasekai.sagernet.extra.OPEN_ROUTE"

    /** 亮屏触发的检查最多 10 分钟一次（亮屏本来就会唤醒进程，不额外耗电）。 */
    const val SCREEN_ON_MIN_INTERVAL_MS = 10 * 60_000L

    private const val NOTIFICATION_ID = 0x524F5554 // "ROUT"
    private const val PROBE_CONCURRENCY = 2
    private const val MAX_PROBE_TARGETS = 10
    private const val RESULT_KEY_PREFIX = "route_node_health_"
    private const val LAST_CHECK_KEY = "route_node_health_last_check"
    private const val LAST_NOTIFY_KEY = "route_node_health_last_notify"

    /** 已经提醒过用户的失败集合签名：同一批失败不再重复弹窗/闪现/发通知。 */
    private const val LAST_ALERTED_KEY = "route_node_health_last_alerted"

    // 后台（流量循环）判断节流：纯内存，避免每次 tick 都读配置
    private const val LOOP_DECISION_MIN_MS = 60_000L

    // 补丁 33：只在亮屏时巡检，10 分钟一轮；熄屏完全不探测（每次探测都要起一个
    // 测试实例、建连接，熄屏时既费电又容易因为射频休眠误报）。熄屏期间挂掉的节点，
    // 亮屏那一刻由 BaseService 的亮屏广播补测（10 分钟内测过就不重复）。
    private const val SCREEN_ON_PROBE_MS = 10 * 60_000L

    interface Listener {
        /** 任意线程回调；监听方自行切到主线程。 */
        fun onRouteNodeHealthChanged()
    }

    private val results = ConcurrentHashMap<Long, RouteNodeResult>()
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val running = AtomicBoolean(false)

    /** 当前被启用路由规则引用的单节点 id，供后台流量循环做纯内存判断。 */
    private val targetIds = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var lastLoopDecisionAt = 0L

    /** 本进程（:bg）上一次主动巡检的时间：不复用界面进程写的 lastCheck，避免被拖住。防跳频 */
    @Volatile
    private var lastLoopProbeAt = 0L

    @Volatile
    var checking: Boolean = false
        private set

    fun addListener(listener: Listener) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }

    fun resultOf(profileId: Long): RouteNodeResult? = results[profileId]

    fun isFailed(profileId: Long): Boolean = results[profileId]?.state == RouteNodeState.FAILED

    fun failedProfileIds(): Set<Long> =
        results.values.filter { it.state == RouteNodeState.FAILED }.map { it.profileId }.toSet()

    fun currentFailures(rules: List<RuleEntity>): List<RuleEntity> = failingRules(rules, failedProfileIds())

    /** 总开关（存在 DataStore，跨进程可读）。 */
    fun isEnabled(): Boolean = runCatching { DataStore.routeNodeHealthEnabled }.getOrDefault(true)

    /** 上一次真正跑完探测的时间（跨进程共享）。 */
    fun lastCheckAtMs(): Long =
        runCatching { DataStore.configurationStore.getLong(LAST_CHECK_KEY) }.getOrNull() ?: 0L

    /** 已经提醒过用户的失败集合签名（跨进程、跨 App 重启保留）。 */
    fun alertedSignature(): String? =
        runCatching { DataStore.configurationStore.getString(LAST_ALERTED_KEY) }
            .getOrNull()?.takeIf { it.isNotBlank() }

    /** 记录“这批失败已经通过弹窗/顶部闪现提醒过”，之后同样的失败不再重复弹窗/闪现。 */
    fun markAlerted(signature: String) {
        runCatching { DataStore.configurationStore.putString(LAST_ALERTED_KEY, signature) }
    }

    /** 记录“这批失败已经发过系统通知”，同样的失败不再重复响。 */
    private fun markNotified(signature: String) {
        runCatching {
            DataStore.configurationStore.putString(
                LAST_NOTIFY_KEY, signature + "|" + System.currentTimeMillis()
            )
        }
    }

    /**
     * 忘掉“已经提醒过”（手动测试、修改规则、换了网络/重新连上 VPN 时调用），
     * 让新一轮探测的结果可以重新提醒一次。
     *
     * @param includeNotify false = 保留“已发过通知”的记录（手动测试只需要能再弹一次窗，
     *   不必同一批失败在几十分钟后再响一声）
     */
    fun clearAlerted(includeNotify: Boolean = true) {
        runCatching { DataStore.configurationStore.remove(LAST_ALERTED_KEY) }
        if (includeNotify) {
            runCatching { DataStore.configurationStore.remove(LAST_NOTIFY_KEY) }
        }
    }

    /**
     * 回到路由页 / App 重新打开：把上次记住的测试结果放回内存，界面照旧显示红字和告警条。
     *
     * 关键点：**不因为回到前台就重测，也不重复弹窗/发通知**。只有完全没有记住结果的节点
     * （换了网络、新增或改过规则）才补测，已经记住的节点沿用上次结论。
     */
    fun restore(context: Context? = null) {
        if (!isEnabled()) return
        val appContext = context?.applicationContext
        runOnDefaultDispatcher {
            runCatching {
                val epochStart = runCatching { DataStore.routeNodeEpochStartMs }.getOrDefault(0L)
                val rules = ProfileManager.getRules()
                val targets = routeNodeTargets(rules) { ProfileManager.getProfile(it) }
                val ids = targets.map { it.id }.toHashSet()
                results.keys.retainAll(ids)
                targetIds.clear()
                targetIds.addAll(ids)
                val nowMs = System.currentTimeMillis()
                for (target in targets) {
                    val stored = loadPersisted(target.id) ?: continue
                    if (!isRouteNodeResultCurrent(stored, epochStart)) continue
                    // 补丁 33：过期的“失败”不直接标红，先复测（节点多半早恢复了）
                    if (stored.state == RouteNodeState.FAILED &&
                        nowMs - stored.checkedAt >= ROUTE_NODE_FAILED_FRESH_MS
                    ) continue
                    val remembered = results[target.id]
                    if (remembered == null || stored.checkedAt > remembered.checkedAt) {
                        results[target.id] = stored
                    }
                }
                // 换过网络/旧结论被作废、或者新加规则的节点：没有记住结果才补测
                val unknown = targets
                    .filter {
                        val r = results[it.id]
                        !isRouteNodeResultCurrent(r, epochStart) ||
                            (r?.state == RouteNodeState.FAILED &&
                                nowMs - r.checkedAt >= ROUTE_NODE_FAILED_FRESH_MS)
                    }
                    .map { it.id }
                    .toSet()
                notifyListeners()
                if (unknown.isNotEmpty() && !checking && !isOffline()) {
                    check(
                        context = appContext,
                        force = false,
                        onlyProfileIds = unknown,
                    )
                }
            }.onFailure { Logs.w("RouteNodeHealth: restore failed", it) }
        }
    }

    /**
     * 探测所有被启用路由规则引用的单节点。
     *
     * @param context 传入时才有能力发/撤系统通知（应用在后台的场景）。
     * @param force true = 忽略所有缓存，把选中的目标全部重测（手点“检测路由节点”）。
     * @param notifyWhenFailing 失败时是否发系统通知（后台服务触发的巡检传 true：无论 App 在前台还是后台，
     *   新出现的失败都要能提醒；同一批失败由已提醒签名去重，不会重复响）。
     * @param minIntervalMs > 0 时，距上次探测不足这个间隔就只同步已有结果、不重测。
     * @param onlyProfileIds 只关心这些节点（改完某条规则回来只重测它涉及的那一个）。
     */
    fun check(
        context: Context? = null,
        force: Boolean = false,
        notifyWhenFailing: Boolean = false,
        minIntervalMs: Long = 0L,
        onlyProfileIds: Set<Long>? = null,
    ) {
        if (!running.compareAndSet(false, true)) return
        val appContext = context?.applicationContext
        checking = true
        notifyListeners()
        runOnDefaultDispatcher {
            try {
                if (!isEnabled()) {
                    results.clear()
                    targetIds.clear()
                    notifyListeners()
                    return@runOnDefaultDispatcher
                }
                val now = System.currentTimeMillis()
                val lastCheck = lastCheckAtMs()
                val throttled = !force && minIntervalMs > 0L &&
                        lastCheck > 0L && now - lastCheck < minIntervalMs

                val rules = ProfileManager.getRules()
                var targets = routeNodeTargets(rules) { ProfileManager.getProfile(it) }
                if (onlyProfileIds != null) {
                    targets = targets.filter { it.id in onlyProfileIds }
                }
                targets = targets.take(MAX_PROBE_TARGETS)
                if (targets.isEmpty()) {
                    // 只测一部分时（改完规则回来）不要清掉其它节点的结果
                    if (onlyProfileIds == null) {
                        results.clear()
                        targetIds.clear()
                    }
                    notifyListeners()
                    return@runOnDefaultDispatcher
                }

                // 1) 先并进后台服务进程写入的结果
                syncStored(targets)
                // 2) 再吸收配置页刚测过（本轮连接/网络内、2 分钟内）的结果
                val epochStart = runCatching { DataStore.routeNodeEpochStartMs }.getOrDefault(0L)
                adoptConfigTests(targets, now, epochStart)

                val currentIds = targets.map { it.id }.toSet()
                if (onlyProfileIds == null) {
                    results.keys.retainAll(currentIds)
                    targetIds.clear()
                    targetIds.addAll(currentIds)
                } else {
                    targetIds.addAll(currentIds)
                }

                if (throttled) {
                    notifyListeners()
                    return@runOnDefaultDispatcher
                }
                if (isOffline()) {
                    // 没有可用网络时不做探测：否则会把所有节点都误判成失败
                    Logs.d("RouteNodeHealth: device has no active network, skip probe")
                    notifyListeners()
                    return@runOnDefaultDispatcher
                }

                val pending = targets.filter {
                    force || !isRouteNodeResultFresh(results[it.id], now, epochStart)
                }
                // 复测前记下“本轮之前是否已确认失败”，以及之前的结论（网络问题时还原）
                val previous = pending.associate { it.id to results[it.id] }
                for (target in pending) {
                    results[target.id] = RouteNodeResult(
                        profileId = target.id,
                        state = RouteNodeState.CHECKING,
                        checkedAt = now,
                    )
                }
                notifyListeners()

                if (pending.isNotEmpty()) {
                    val timeout = DataStore.connectionTestTimeout.coerceIn(1000, 15000)
                    val semaphore = Semaphore(PROBE_CONCURRENCY)
                    val outcomes = coroutineScope {
                        pending.map { target ->
                            async {
                                val prev = previous[target.id]
                                val previouslyFailed = prev?.state == RouteNodeState.FAILED &&
                                    prev.checkedAt >= epochStart
                                val retryDelays = routeNodeConfirmRetryDelays(
                                    background = notifyWhenFailing,
                                    previouslyFailed = previouslyFailed,
                                )
                                var outcome = semaphore.withPermit { probeOne(target, timeout) }
                                // 补丁 33：第一次失败只算疑似，界面保持“检测中”，按间隔复测
                                for (wait in retryDelays) {
                                    if (outcome.state != RouteNodeState.FAILED) break
                                    if (DataStore.serviceState != BaseService.State.Connected) break
                                    delay(wait)
                                    if (isOffline()) break
                                    outcome = semaphore.withPermit { probeOne(target, timeout) }
                                }
                                Logs.d(
                                    "RouteNodeHealth: profileId=${target.id} " +
                                            "profile=${target.displayName()} state=${outcome.state} " +
                                            "latency=${outcome.latencyMs} retries=${retryDelays.size} " +
                                            "error=${outcome.error}"
                                )
                                target.id to outcome
                            }
                        }.awaitAll()
                    }

                    // 补丁 33：确认失败后，先排除“本机网络本身不通”
                    fun wasConfirmedFailed(id: Long): Boolean {
                        val prev = previous[id] ?: return false
                        return prev.state == RouteNodeState.FAILED && prev.checkedAt >= epochStart
                    }
                    val newlyFailed = outcomes.filter { (id, r) ->
                        r.state == RouteNodeState.FAILED && !wasConfirmedFailed(id)
                    }
                    val networkIssue = if (newlyFailed.isNotEmpty()) {
                        val validated = underlyingNetworkValidated()
                        val controlOk = if (validated) {
                            controlProbe(targets.map { it.id }.toSet(), timeout)
                        } else null
                        isRouteNodeNetworkIssue(validated, controlOk).also {
                            if (it) Logs.d(
                                "RouteNodeHealth: network issue (validated=$validated control=$controlOk), " +
                                        "not marking ${newlyFailed.size} node(s) failed"
                            )
                        }
                    } else false

                    for ((id, outcome) in outcomes) {
                        val isNewFailure = outcome.state == RouteNodeState.FAILED &&
                            !wasConfirmedFailed(id)
                        if (networkIssue && isNewFailure) {
                            // 不是节点的问题：还原之前的结论（没有就清空），不写盘、不提醒
                            val prev = previous[id]
                            if (prev != null && prev.state != RouteNodeState.CHECKING) {
                                results[id] = prev
                            } else {
                                results.remove(id)
                            }
                            continue
                        }
                        results[id] = outcome
                        persist(outcome)
                    }
                    notifyListeners()
                }
                recordLastCheck()

                val failures = currentFailures(rules)
                if (failures.isEmpty()) {
                    // 只有确定“确实没目标”或“已有确定结论”时才撤通知；
                    // 否则本进程还没拿到结果，别把 :bg 刚发的通知掐掉
                    if (targets.isEmpty() || results.isNotEmpty()) {
                        cancelNotification(appContext)
                        // 失败都恢复了：下次再出问题要能重新提醒
                        if (alertedSignature() != null) clearAlerted()
                    }
                } else if (notifyWhenFailing && appContext != null) {
                    maybeNotify(appContext, failures)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logs.w("RouteNodeHealth: probe failed", e)
            } finally {
                checking = false
                running.set(false)
                notifyListeners()
            }
        }
    }

    /**
     * 后台事件触发一次检查：一次性协程（不常驻），延迟后如果 VPN 仍连着才跑。
     * 用于 VPN 连上、切换网络、亮屏这些“本来就会发生”的时机。
     */
    fun scheduleCheck(
        delayMs: Long,
        minIntervalMs: Long = 0L,
        onlyProfileIds: Set<Long>? = null,
    ) {
        if (!isEnabled()) return
        runOnDefaultDispatcher {
            if (delayMs > 0L) delay(delayMs)
            if (DataStore.serviceState != BaseService.State.Connected) return@runOnDefaultDispatcher
            check(
                context = runCatching { SagerNet.application }.getOrNull(),
                force = false,
                // 新出现的失败就要能提醒（App 在前台也一样）：
                // 同一条失败集签名只会提醒一次，真重复的会在 maybeNotify 里被拦掉
                notifyWhenFailing = true,
                minIntervalMs = minIntervalMs,
                onlyProfileIds = onlyProfileIds,
            )
        }
    }

    /**
     * 后台服务进程里已有的流量循环每次 tick 调一次（不额外唤醒）。
     *
     * 只做纯内存判断（不用界面进程写的时间戳，避免界面删了一刷新就把 :bg 的巡检拖住）。
     * 节点已经死掉时它自己身上**不会有流量增量**（连接全超时），所以不能只看“正在跑
     * 流量的节点”：到点就把所有被路由引用的单节点主动探测一遍，死掉的才能被发现并通知。
     * App 在前台时也照样做：用户正在用且节点刚挂时，正是最需要提醒的时候。
     *
     * @param transmittingProfileIds 当前有流量增量的节点 id（来自 TrafficLooper）
     */
    fun onServiceLoopTick(
        interactive: Boolean,
        transmittingProfileIds: Collection<Long>,
    ) {
        val now = System.currentTimeMillis()
        if (now - lastLoopDecisionAt < LOOP_DECISION_MIN_MS) return
        lastLoopDecisionAt = now
        if (DataStore.serviceState != BaseService.State.Connected) return
        if (!isEnabled()) return

        // 补丁 33：熄屏不巡检（省电 + 避免射频休眠造成的误报）
        if (!interactive) return
        val interval = SCREEN_ON_PROBE_MS
        val sinceLoop =
            if (lastLoopProbeAt <= 0L) Long.MAX_VALUE else now - lastLoopProbeAt
        if (sinceLoop < interval) return
        lastLoopProbeAt = now

        val monitored = targetIds
        // 还没在本进程里装过目标（比如 VPN 是在 App 前台时连上的，:bg 当时没跑过探测）：
        // 先把目标节点装进来，否则下面的账永远对不上，节点挂了也没人报
        if (monitored.isEmpty()) {
            scheduleCheck(delayMs = 0L)
            return
        }

        // 有流量走这条路由：只补测它在用的那个；否则整批测一次（死节点身上没有流量）
        val inUse = transmittingProfileIds.filter { it in monitored }
        if (inUse.isNotEmpty()) {
            scheduleCheck(delayMs = 0L, minIntervalMs = 0L, onlyProfileIds = inUse.toSet())
        } else {
            scheduleCheck(delayMs = 0L, minIntervalMs = 0L)
        }
    }

    /**
     * 已经知道有失败时，把通知补发出去（App 切到后台时调一次）。
     *
     * @param delayMs 稍等一下再判断：刚跳到另一个界面（比如路由编辑页）时 App 仍在前台。
     */
    fun notifyCurrentFailures(context: Context, delayMs: Long = 0L, force: Boolean = false) {
        if (!isEnabled()) return
        val appContext = context.applicationContext
        runOnDefaultDispatcher {
            if (delayMs > 0L) delay(delayMs)
            runCatching {
                val rules = ProfileManager.getRules()
                val failing = currentFailures(rules)
                if (failing.isEmpty()) {
                    cancelNotification(appContext)
                } else {
                    maybeNotify(appContext, failing, force)
                }
            }.onFailure { Logs.w("RouteNodeHealth: notify from background failed", it) }
        }
    }

    /** 关闭总开关时清空内存与持久化结果、撤掉通知。 */
    fun reset() {
        val ids = results.keys.toList()
        results.clear()
        targetIds.clear()
        runCatching {
            for (id in ids) {
                DataStore.configurationStore.remove(RESULT_KEY_PREFIX + id)
            }
            DataStore.configurationStore.remove(LAST_CHECK_KEY)
            DataStore.configurationStore.remove(LAST_NOTIFY_KEY)
            DataStore.configurationStore.remove(LAST_ALERTED_KEY)
        }
        notifyListeners()
    }

    /** 撤掉失败通知（问题解决/功能关闭时调用）。 */
    fun cancelNotification(context: Context?) {
        val ctx = context?.applicationContext
            ?: runCatching { SagerNet.application }.getOrNull()
            ?: return
        runCatching { NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID) }
        runCatching { DataStore.configurationStore.remove(LAST_NOTIFY_KEY) }
    }

    private fun syncStored(targets: List<ProxyEntity>) {
        for (target in targets) {
            val stored = loadPersisted(target.id) ?: continue
            val local = results[target.id]
            if (local == null || stored.checkedAt > local.checkedAt) {
                results[target.id] = stored
            }
        }
    }

    private fun adoptConfigTests(targets: List<ProxyEntity>, now: Long, epochStart: Long) {
        val timeoutText = appErrorText(R.string.route_node_error_timeout)
        for (target in targets) {
            val testTimestamp = runCatching { DataStore.getProfileTestTimestampMs(target.id) }
                .getOrDefault(0L)
            val adopted = routeNodeResultFromConfigTest(
                profile = target,
                testTimestamp = testTimestamp,
                previous = results[target.id],
                timeoutText = timeoutText,
                now = now,
                epochStartMs = epochStart,
            ) ?: continue
            results[target.id] = adopted
            persist(adopted)
        }
    }

    private suspend fun probeOne(profile: ProxyEntity, timeoutMs: Int): RouteNodeResult {
        val checkedAt = System.currentTimeMillis()
        return try {
            val latency = withTimeoutOrNull(timeoutMs * 2L + 4000L) {
                UrlTest().doTest(profile)
            }
            if (latency != null && latency > 0) {
                RouteNodeResult(
                    profileId = profile.id,
                    state = RouteNodeState.AVAILABLE,
                    latencyMs = latency,
                    error = null,
                    checkedAt = checkedAt,
                )
            } else {
                RouteNodeResult(
                    profileId = profile.id,
                    state = RouteNodeState.FAILED,
                    latencyMs = 0,
                    error = appErrorText(R.string.route_node_error_timeout),
                    checkedAt = checkedAt,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            RouteNodeResult(
                profileId = profile.id,
                state = RouteNodeState.FAILED,
                latencyMs = 0,
                error = e.readableMessage,
                checkedAt = checkedAt,
            )
        }
    }

    /** 底层（非 VPN）网络是否有被系统验证过可上网的。拿不到信息时按可用处理（不拦提醒）。 */
    @Suppress("DEPRECATION")
    private fun underlyingNetworkValidated(): Boolean = runCatching {
        val cm = SagerNet.connectivity
        var sawAny = false
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) continue
            if (!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
            sawAny = true
            if (caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)) return@runCatching true
        }
        !sawAny
    }.getOrDefault(true)

    /**
     * 对照探测：用当前选中的主节点测一次。主节点也不通 = 大概率是本机网络问题。
     * 主节点是策略组/就是被测节点之一/取不到时返回 null（不做对照，只看系统网络验证）。
     */
    private suspend fun controlProbe(targetIds: Set<Long>, timeoutMs: Int): Boolean? {
        val id = runCatching { DataStore.selectedProxy }.getOrDefault(0L)
        if (id <= 0L || id in targetIds) return null
        val profile = runCatching { ProfileManager.getProfile(id) }.getOrNull() ?: return null
        if (profile.type == ProxyEntity.TYPE_BALANCER) return null
        return probeOne(profile, timeoutMs).state == RouteNodeState.AVAILABLE
    }

    private fun appErrorText(resId: Int): String =
        runCatching { SagerNet.application.getString(resId) }.getOrDefault("timeout")

    private fun isOffline(): Boolean =
        runCatching { SagerNet.connectivity.activeNetwork == null }.getOrDefault(false)

    private fun notifyListeners() {
        for (listener in listeners) {
            runCatching { listener.onRouteNodeHealthChanged() }
                .onFailure { Logs.w("RouteNodeHealth: listener failed", it) }
        }
    }

    private fun encodeResult(result: RouteNodeResult): String = listOf(
        result.state.name,
        result.latencyMs.toString(),
        result.checkedAt.toString(),
        if (result.fromConfigTest) "1" else "0",
        (result.error ?: "").replace('\n', ' '),
    ).joinToString("|")

    private fun decodeResult(profileId: Long, raw: String): RouteNodeResult? {
        val parts = raw.split('|', limit = 5)
        if (parts.size < 5) return null
        val state = runCatching { RouteNodeState.valueOf(parts[0]) }.getOrNull() ?: return null
        if (state != RouteNodeState.AVAILABLE && state != RouteNodeState.FAILED) return null
        return RouteNodeResult(
            profileId = profileId,
            state = state,
            latencyMs = parts[1].toIntOrNull() ?: 0,
            error = parts[4].takeIf { it.isNotBlank() },
            checkedAt = parts[2].toLongOrNull() ?: 0L,
            fromConfigTest = parts[3] == "1",
        )
    }

    private fun loadPersisted(profileId: Long): RouteNodeResult? {
        val raw = runCatching {
            DataStore.configurationStore.getString(RESULT_KEY_PREFIX + profileId)
        }.getOrNull() ?: return null
        return decodeResult(profileId, raw)
    }

    private fun persist(result: RouteNodeResult) {
        if (result.state != RouteNodeState.AVAILABLE && result.state != RouteNodeState.FAILED) return
        runCatching {
            DataStore.configurationStore.putString(
                RESULT_KEY_PREFIX + result.profileId, encodeResult(result)
            )
        }
    }

    private fun recordLastCheck(now: Long = System.currentTimeMillis()) {
        runCatching { DataStore.configurationStore.putLong(LAST_CHECK_KEY, now) }
    }

    private fun loadLastNotify(): Pair<String, Long>? {
        val raw = runCatching { DataStore.configurationStore.getString(LAST_NOTIFY_KEY) }
            .getOrNull() ?: return null
        val index = raw.lastIndexOf('|')
        if (index <= 0) return null
        val at = raw.substring(index + 1).toLongOrNull() ?: return null
        return raw.substring(0, index) to at
    }

    private fun maybeNotify(context: Context, failures: List<RuleEntity>, force: Boolean = false) {
        // 路由规则只在 VPN 连上时才生效，没连上就不打扰
        if (DataStore.serviceState != BaseService.State.Connected) return
        // 没有通知权限时不要占掉“已提醒”：回到 App 里还要能弹窗/标红
        if (!canPostNotifications(context)) {
            Logs.w("RouteNodeHealth: POST_NOTIFICATIONS not granted, keep silent and leave alert state open")
            return
        }
        val signature = routeNodeAlertSignature(failures)
        if (!force) {
            // 同一批失败只提醒一次：后台反复检查、回到前台都不会再发
            val last = loadLastNotify()
            if (last != null && last.first == signature) return
        }
        // 通知也算“提醒过”：之后回到路由页不再弹窗
        markAlerted(signature)
        markNotified(signature)
        runCatching { notifyFailure(context, failures) }
            .onFailure { Logs.w("RouteNodeHealth: notification failed", it) }
    }

    private fun notifyFailure(context: Context, failures: List<RuleEntity>) {
        ensureChannel(context)
        val lines = failures.joinToString("\n") {
            "• " + it.displayName() + " → " + it.displayOutbound()
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_baseline_warning_24)
            .setContentTitle(context.getString(R.string.route_node_failed_notification_title))
            .setContentText(
                context.getString(R.string.route_node_failed_notification_text, failures.size)
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            // 这是“忽然连不上网”的时效提醒：要能响、能挂横幅，静默了就等于没提醒
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(routePendingIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun routePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_OPEN_ROUTE, true)
        }
        val immutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE
        } else {
            0
        }
        return PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or immutable
        )
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = ContextCompat.getSystemService(context, NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.route_node_notification_channel),
                // 高重要性：会响一声并弹出横幅。旧渠道重要性能在系统里被调低，这里只负责建对
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.route_node_notification_channel_desc)
                enableVibration(true)
                setShowBadge(true)
            }
        )
    }
}
