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
import io.nekohasekai.sagernet.fmt.internal.BalancerBean
import io.nekohasekai.sagernet.fmt.internal.BalancerMemberResolver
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
import java.util.concurrent.atomic.AtomicLong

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
 * 省电 / 防误报（补丁 34，“流量异常才测、只提醒在用的路由”）：
 *  - 没有任何定时巡检。:bg 进程复用已有的流量循环（[io.nekohasekai.sagernet.bg.proto.TrafficLooper]），
 *    每次 tick 只做纯内存的收发字节账（[RouteNodeTrafficWatch]）：
 *    · 节点有正常回包（rx 在涨）= 健康，零探测，失败过的也直接判恢复并撤通知；
 *    · “有 tx 没 rx”持续 30 秒且发出 ≥8KB = 真卡住了，只测这一个节点（补丁 36 从 15 秒/2KB 放宽）；
 *    · 节点被 IP 封死时连接根本建不起来、tx 也是 0，所以再补一条：30 分钟内用过的节点
 *      突然 10 分钟一点流量都没有、而别的节点照常回包（用户在上网）时，测它一次；
 *    · 切网络/重连 VPN 后 15 秒，只测 30 分钟内用过的节点；从没用过的路由永远不在后台测。
 *  - 确认：第一次失败只算疑似，后台 15 秒、45 秒后各复测（跨约 1 分钟），连续 3 次都失败才算失败；
 *  - 排除本机断网：别的节点刚有回包 → 网络正常；否则测当前主节点做对照（主节点是策略组时
 *    先解析组里当前选中的出站节点）；只有两者都拿不到时才看系统的 VALIDATED（国内很多机型
 *    这个标志常年 false，不能让它挡住真故障）；
 *  - 系统通知只发给“正在用”的节点（上面几种触发），没在用的备用路由挂了只在路由页标红；
 *  - 确认失败后退避：10 → 20 → 40 分钟才再测一次，期间有回包就立即判恢复。
 *
 * 不打断编辑（补丁 36）：
 *  - 路由规则变更触发的服务重载不作废已有结论、不触发全量重测，改完一条可以立刻接着改下一条；
 *  - 用户停在路由页/编辑路由期间只静默更新顶部告警条与列表红字，不弹模态框、不发系统通知；
 *  - 确认失败后先等 30 秒：这 30 秒内真实流量回来了（或在路由页改规则）就不发通知，仍然失败才响。
 *
 * 时效：
 *  - 自己探测通过的节点 5 分钟、失败 3 分钟内复用；配置页（节点列表）的结果只信 2 分钟；
 *  - 换了网络或重新连上 VPN 时 [DataStore.routeNodeEpochStartMs] 前进，之前的任何结果
 *    一律作废，重新测（避免拿旧连接/旧网络的结论冒充实时状态）；
 *  - 同一批失败只提醒一次（顶部闪现与系统通知共用同一个已提醒签名），失败消失后自动撤掉通知；
 *    手动测试、改过规则、换了网络或重连 VPN 后才会重新允许提醒（路由页只静态标红，不弹框）；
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
 * 补丁 36：路由规则变更触发的服务重载，在这个窗口内回到 Connected 都算“同一次连接”。
 *
 * 保存/切换/增删/排序规则都会 `reloadService()` 重启一次代理服务。它的 Connected 不是
 * “新连接”也不是“换网”：不作废旧探测结果、不清已提醒、不重测，用户改完一条返回就能
 * 接着点下一条失败规则。窗口给得比一次重启宽松，避免慢机型上被当成真重连。
 */
internal const val ROUTE_NODE_RULE_RELOAD_WINDOW_MS = 3 * 60_000L

/** 补丁 36：路由页/编辑页可见时，静默窗口每次续期的长度。 */
internal const val ROUTE_NODE_QUIET_WINDOW_MS = 10 * 60_000L

/** 补丁 36：离开路由页/编辑页后只留几秒余量，避免页面切换（选节点、返回）途中跳出通知。 */
internal const val ROUTE_NODE_QUIET_LINGER_MS = 15_000L

/** 补丁 36：确认失败后先等这么久（看真实流量是否恢复、用户是否在改规则）再发通知。 */
internal const val ROUTE_NODE_NOTIFY_GRACE_MS = 30_000L

/** 补丁 36：用户在改规则时，延迟通知最多再等这么久（到点就不再等，页面自己已标红）。 */
internal const val ROUTE_NODE_NOTIFY_QUIET_RECHECK_MAX_MS = 5 * 60_000L

internal const val ROUTE_NODE_NOTIFY_QUIET_RECHECK_STEP_MS = 15_000L

/** 补丁 36：后台（会发通知的）探测单次超时下限：8 秒。前台手动测试不受影响。 */
internal const val ROUTE_NODE_BACKGROUND_MIN_TIMEOUT_MS = 8_000

/** 规则变更重载后的静默窗口：这段时间内回到 Connected 不算新连接/换网。纯函数，便于单元测试。 */
internal fun isRouteNodeRuleReloadWindow(now: Long, markedAt: Long): Boolean =
    markedAt > 0L && now - markedAt in 0..ROUTE_NODE_RULE_RELOAD_WINDOW_MS

/** 用户是否正停在路由页/编辑页（静默窗口内）。纯函数，便于单元测试。 */
internal fun isRouteNodeQuietWindow(now: Long, quietUntil: Long): Boolean = quietUntil > now

/**
 * 后台探测该用多长的单次超时（补丁 36）。
 *
 * 后台/流量异常探测发生在用户看不见的时候，8 秒下限给慢节点、慢基站足够的握手时间，
 * 宁可晚一点也不要误报；前台手动测试保持 1 秒下限，不让用户干等。
 */
internal fun routeNodeProbeTimeoutMs(configuredMs: Int, background: Boolean): Int =
    configuredMs.coerceIn(if (background) ROUTE_NODE_BACKGROUND_MIN_TIMEOUT_MS else 1_000, 15_000)

/**
 * 流量异常的判定门槛（补丁 36 从 15 秒/2KB 放宽）：
 *  - 有 tx 没 rx 要持续 30 秒，且发出 ≥ 8KB，且最近 30 秒还在发（说明还在被用、还在等回包）。
 */
internal const val ROUTE_NODE_STALL_MS = 30_000L

internal const val ROUTE_NODE_STALL_TX_BYTES = 8_192L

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
internal fun routeNodeConfirmRetryDelays(
    background: Boolean,
    previouslyFailed: Boolean,
    fast: Boolean = false,
): List<Long> = when {
    previouslyFailed -> emptyList()
    // 补丁 36（26.12.12.6）：亮屏且该节点 60 秒内有流量（用户正在用）→ 快档 +5s、+10s（连同 15 秒卡顿窗口约 30 秒）
    background && fast -> ROUTE_NODE_FAST_CONFIRM_DELAYS_MS
    // 补丁 34：8s/20s 只跨 28 秒，切基站、服务端重连慢一点就误报；拉到 15s + 45s（约 1 分钟）
    background -> listOf(15_000L, 45_000L)
    else -> listOf(3_000L)
}

/** 补丁 34：确认失败后的退避：10 → 20 → 40 分钟（封顶）。纯函数，便于单元测试。 */
internal fun routeNodeBackoffMs(consecutiveFailures: Int): Long = when {
    consecutiveFailures <= 1 -> 10 * 60_000L
    consecutiveFailures == 2 -> 20 * 60_000L
    else -> 40 * 60_000L
}

/**
 * 补丁 34：按节点记收发字节的纯内存账（只在 :bg 的流量循环里喂数据）。
 * 输入是各节点的累计 tx/rx，内部自己算增量；累计值变小（重载配置后计数归零）时只重新对齐基线。
 */
internal class RouteNodeTrafficWatch(
    private val stallMs: Long = ROUTE_NODE_STALL_MS,
    private val stallTxBytes: Long = ROUTE_NODE_STALL_TX_BYTES,
) {
    private class Entry(
        var tx: Long,
        var rx: Long,
        var lastRxAt: Long = 0L,
        var lastTxAt: Long = 0L,
        var lastActiveAt: Long = 0L,
        var stallStartAt: Long = 0L,
        var txSinceRx: Long = 0L,
    )

    private val entries = HashMap<Long, Entry>()

    /** @param totals 节点 id → longArrayOf(累计 tx, 累计 rx) */
    @Synchronized
    fun update(now: Long, totals: Map<Long, LongArray>) {
        for ((id, v) in totals) {
            if (id <= 0L || v.size < 2) continue
            val tx = v[0]
            val rx = v[1]
            val e = entries[id]
            if (e == null) {
                entries[id] = Entry(tx, rx)
                continue
            }
            val dTx = tx - e.tx
            val dRx = rx - e.rx
            e.tx = tx
            e.rx = rx
            if (dTx < 0L || dRx < 0L) continue // 计数被重置：只对齐基线
            if (dRx > 0L) {
                e.lastRxAt = now
                e.lastActiveAt = now
                e.stallStartAt = 0L
                e.txSinceRx = 0L
            }
            if (dTx > 0L) {
                e.lastTxAt = now
                e.lastActiveAt = now
                if (dRx == 0L) {
                    if (e.stallStartAt == 0L) e.stallStartAt = now
                    e.txSinceRx += dTx
                }
            }
        }
    }

    /** 有 tx 没 rx：持续 ≥30 秒、发出 ≥8KB，且最近 30 秒还在发（说明还在被用、还在等回包）。 */
    @Synchronized
    fun isStalled(id: Long, now: Long): Boolean = isStalled(id, now, stallMs)

    /**
     * 按档位传入卡顿窗口（路由节点亮屏快档 15 秒）。
     * “最近还在发”的窗口取 [routeNodeStallRecentTxMs]，避免流量循环 6~15 秒一 tick 时漏判。
     */
    @Synchronized
    fun isStalled(id: Long, now: Long, windowMs: Long): Boolean {
        val e = entries[id] ?: return false
        return e.stallStartAt > 0L &&
            now - e.stallStartAt >= windowMs &&
            e.txSinceRx >= stallTxBytes &&
            now - e.lastTxAt <= routeNodeStallRecentTxMs(windowMs)
    }

    @Synchronized
    fun hadRxWithin(id: Long, now: Long, windowMs: Long): Boolean {
        val e = entries[id] ?: return false
        return e.lastRxAt > 0L && now - e.lastRxAt <= windowMs
    }

    /** 除 [exclude] 外是否有节点刚有回包（= 本机网络、代理通道是通的）。 */
    @Synchronized
    fun anyOtherRxWithin(exclude: Set<Long>, now: Long, windowMs: Long): Boolean =
        entries.any { (id, e) -> id !in exclude && e.lastRxAt > 0L && now - e.lastRxAt <= windowMs }

    @Synchronized
    fun recentlyUsed(id: Long, now: Long, windowMs: Long): Boolean {
        val e = entries[id] ?: return false
        return e.lastActiveAt > 0L && now - e.lastActiveAt <= windowMs
    }

    /** 距最后一次有流量多久；从没用过返回 null。 */
    @Synchronized
    fun silentForMs(id: Long, now: Long): Long? {
        val e = entries[id] ?: return null
        return if (e.lastActiveAt > 0L) now - e.lastActiveAt else null
    }

    /** 切网络/重连：卡住的账清零（旧连接的超时不算新网络的故障），“用过”的记录保留。 */
    @Synchronized
    fun resetStalls() {
        for (e in entries.values) {
            e.stallStartAt = 0L
            e.txSinceRx = 0L
        }
    }

    @Synchronized
    fun clear() = entries.clear()
}

/**
 * 确认失败后再判断“是节点挂了，还是本机网络本身不通”。
 *
 * 补丁 34：优先信对照（别的节点刚有回包，或当前主节点测得通）；只有拿不到对照时才看系统
 * VALIDATED。补丁 33 先看 VALIDATED，国内很多机型/Wi-Fi 下它常年 false，会把真故障全吞掉。
 *
 * @param controlOk 对照结果；null = 没有可用的对照
 * @param underlyingValidated 底层（非 VPN）网络是否被系统验证可上网；只在没有对照时使用
 * @return true = 是网络问题，不算节点失败、不提醒
 * 纯函数，便于单元测试。
 */
internal fun isRouteNodeNetworkIssue(controlOk: Boolean?, underlyingValidated: Boolean): Boolean =
    if (controlOk != null) !controlOk else !underlyingValidated

/**
 * 复测期间是否保留已有结论（不翻成“检测中”）。补丁 35。
 *
 * 已确认可用 / 失败的节点在本次探测跑完之前继续显示旧结论：多条规则共用同一个失效节点时，
 * 改完另一条返回、后台再次触发探测，这些规则的失败行不会整片闪掉。纯函数，便于单元测试。
 */
internal fun keepDecidedResultDuringProbe(previous: RouteNodeResult?, epochStartMs: Long): Boolean =
    previous != null && previous.checkedAt >= epochStartMs &&
        (previous.state == RouteNodeState.FAILED || previous.state == RouteNodeState.AVAILABLE)

/**
 * 编辑规则返回后需要重测的节点（补丁 35）。纯函数，便于单元测试。
 *
 * 以前把“改前 + 改后”两个节点都塞进去重测：多条规则共用同一个失效节点时（用户截图里 4 条
 * 都指向同一个节点），改完一条返回就把那个旧节点打回“检测中”，另外几条没改的规则的失败
 * 行随之从告警条消失，用户得等这一轮探测跑完才能接着改。现在：
 *  - 出站换成了别的节点：只测新节点；旧节点的结论原样保留，仍指向它的其他规则继续稳定标红；
 *  - 出站没变（只改了域名/匹配条件等）：只有它原本没有结论或是失败结论时才重测一次，
 *    已经测通的不再打回“检测中”。
 *
 * @param previouslyNotAvailable 该节点当前结论不是“可用”（没有结果 / 失败 / 检测中）
 */
internal fun routeNodeEditRetestIds(
    beforeOutbound: Long,
    newOutbound: Long,
    previouslyNotAvailable: Boolean,
): Set<Long> = when {
    newOutbound <= 0L -> emptySet()
    newOutbound != beforeOutbound -> setOf(newOutbound)
    previouslyNotAvailable -> setOf(newOutbound)
    else -> emptySet()
}

/**
 * 主代理做对照探测时该用哪个节点（补丁 36）。纯函数，便于单元测试。
 *
 * 以前主代理是策略组（自动选择/urltest/故障转移…）就直接放弃对照，只看系统的 VALIDATED。
 * 国内很多机型 VALIDATED 常年 false，于是“策略组主代理 + 路由指向的单节点挂了”时，
 * 真故障被当成网络问题吞掉。现在：
 *  - 普通节点：就用它（它自己也是被测节点时不做对照）；
 *  - 策略组：先用组里当前实际选中的出站节点（[DataStore.activeLeafProfileId]）；
 *    拿不到（刚重启、还没上报）时退一步用组内第一个可用的成员节点。
 *
 * @return 对照节点 id；null = 没有可用的对照
 */
internal fun routeNodeControlProfileId(
    selectedProfileId: Long,
    selectedIsGroup: Boolean,
    activeLeafProfileId: Long,
    groupMemberIds: List<Long>,
    targetIds: Set<Long>,
): Long? {
    if (selectedProfileId <= 0L) return null
    if (!selectedIsGroup) return selectedProfileId.takeIf { it !in targetIds }
    if (activeLeafProfileId > 0L && activeLeafProfileId != selectedProfileId &&
        activeLeafProfileId !in targetIds
    ) {
        return activeLeafProfileId
    }
    return groupMemberIds.firstOrNull {
        it > 0L && it != selectedProfileId && it !in targetIds
    }
}

// ---------------------------------------------------------------------------------------------
// 路由节点亮屏快档（26.12.12.6 并入补丁 36）：亮屏且该节点 60 秒内有过流量（rx 或 tx）→
// 15 秒卡顿窗口、失败后 +5 秒 / +10 秒复测（约 30 秒）；熄屏或节点闲置沿用 30 秒、15 秒 + 45 秒、
// 退避 10/20/40 分钟、测通后冷却 10 分钟。没有新的定时轮询：只在已有流量循环里判断。
// ---------------------------------------------------------------------------------------------

/** 切换节点 / 换网络 / 重连后这么久内不判故障（网络、握手还没稳）。 */
internal const val ROUTE_NODE_EPOCH_SETTLE_MS = 15_000L

/** 路由节点“正在用”的窗口：60 秒内有过 rx 或 tx。 */
internal const val ROUTE_NODE_FAST_ACTIVE_WINDOW_MS = 60_000L

/** 路由节点亮屏快档的卡顿窗口。 */
internal const val ROUTE_NODE_FAST_STALL_MS = 15_000L

/** 快档复测间隔：失败后 +5 秒、再 +10 秒。 */
internal val ROUTE_NODE_FAST_CONFIRM_DELAYS_MS: List<Long> = listOf(5_000L, 10_000L)

/** 熄屏/慢档复测间隔（沿用补丁 34）。 */
internal val ROUTE_NODE_SLOW_CONFIRM_DELAYS_MS: List<Long> = listOf(15_000L, 45_000L)

/** 测得正常后，同一节点至少隔这么久才会被流量异常再次触发（补丁 34）。 */
internal const val ROUTE_NODE_AFTER_OK_COOLDOWN_MS = 10 * 60_000L

/** 卡顿判定里“最近还在发”的窗口：至少 20 秒（流量循环亮屏时 6~15 秒一 tick）。 */
internal fun routeNodeStallRecentTxMs(stallMs: Long): Long = maxOf(stallMs, 20_000L)

/** 一档探测参数（冷却、观望期字段供以后的档位复用）。 */
internal data class RouteNodeProbeTier(
    val fast: Boolean,
    val stallMs: Long,
    val confirmDelaysMs: List<Long>,
    val okCooldownMs: Long,
    val notifyGraceMs: Long,
)

/**
 * 路由节点用哪一档。亮屏且该节点 60 秒内有流量 → 快档（15 秒、+5/+10 秒）；
 * 否则沿用旧值（30 秒、15 + 45 秒）。冷却、观望期不变。纯函数，便于单元测试。
 */
internal fun routeRuleNodeTier(interactive: Boolean, hadTrafficWithinActiveWindow: Boolean): RouteNodeProbeTier =
    if (interactive && hadTrafficWithinActiveWindow) RouteNodeProbeTier(
        fast = true,
        stallMs = ROUTE_NODE_FAST_STALL_MS,
        confirmDelaysMs = ROUTE_NODE_FAST_CONFIRM_DELAYS_MS,
        okCooldownMs = ROUTE_NODE_AFTER_OK_COOLDOWN_MS,
        notifyGraceMs = ROUTE_NODE_NOTIFY_GRACE_MS,
    ) else RouteNodeProbeTier(
        fast = false,
        stallMs = ROUTE_NODE_STALL_MS,
        confirmDelaysMs = ROUTE_NODE_SLOW_CONFIRM_DELAYS_MS,
        okCooldownMs = ROUTE_NODE_AFTER_OK_COOLDOWN_MS,
        notifyGraceMs = ROUTE_NODE_NOTIFY_GRACE_MS,
    )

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

    // 补丁 34：流量循环里的判断节流（纯内存）；目标节点列表亮屏 1 分钟、熄屏 5 分钟才读一次库
    private const val LOOP_DECISION_MIN_MS = 5_000L
    private const val TARGETS_REFRESH_SCREEN_ON_MS = 60_000L
    private const val TARGETS_REFRESH_SCREEN_OFF_MS = 5 * 60_000L

    /** 30 分钟内有过流量 = “在用”的节点。 */
    private const val IN_USE_WINDOW_MS = 30 * 60_000L

    /** 在用的节点突然这么久一点流量都没有（而别的节点照常回包）：怀疑被封死，测一次。 */
    private const val SILENT_SUSPECT_MS = 10 * 60_000L

    /** 别的节点在这个窗口内有回包 = 本机网络正常。 */
    private const val OTHER_RX_WINDOW_MS = 60_000L

    /** 切网络/重连后等网络稳定再测。 */
    private const val EPOCH_SETTLE_MS = ROUTE_NODE_EPOCH_SETTLE_MS

    /** 测得正常后，同一节点至少隔这么久才会被流量异常再次触发（避免大上传之类反复触发）。 */
    private const val AFTER_OK_COOLDOWN_MS = ROUTE_NODE_AFTER_OK_COOLDOWN_MS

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

    @Volatile
    private var lastTargetsRefreshAt = 0L

    /** 补丁 34：只在 :bg 里有数据的收发字节账。 */
    private val trafficWatch = RouteNodeTrafficWatch()

    /** 各节点下次允许后台再测的时间（退避 / 正常后的冷却）。 */
    private val nextProbeAllowedAt = ConcurrentHashMap<Long, Long>()

    /** 各节点连续确认失败的次数（决定退避长度）。 */
    private val consecutiveFailures = ConcurrentHashMap<Long, Int>()

    /** 补丁 36：延迟通知的序号，后一轮探测会作废前一轮的待发通知。 */
    private val notifyGraceToken = AtomicLong(0L)

    /** 切网络/重连后待测的“在用”节点，和这一轮的起点。 */
    private val epochPending = ConcurrentHashMap.newKeySet<Long>()

    @Volatile
    private var epochBeganAt = 0L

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
     * @param fastIds 走快档复测（+5 秒、+10 秒）的节点；其余沿用 15 秒 + 45 秒。
     */
    fun check(
        context: Context? = null,
        force: Boolean = false,
        notifyWhenFailing: Boolean = false,
        minIntervalMs: Long = 0L,
        onlyProfileIds: Set<Long>? = null,
        notifyOnlyIds: Set<Long>? = null,
        fastIds: Set<Long> = emptySet(),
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
                    // 补丁 35：本轮已有结论（可用 / 失败）的节点，探测期间保留原结论，不翻成
                    // “检测中”。多条规则共用同一个失效节点时，改完另一条回来重测这一个节点，
                    // 这些规则的失败行不会整片消失，用户能接着点下一条去改。
                    if (keepDecidedResultDuringProbe(previous[target.id], epochStart)) {
                        continue
                    }
                    results[target.id] = RouteNodeResult(
                        profileId = target.id,
                        state = RouteNodeState.CHECKING,
                        checkedAt = now,
                    )
                }
                notifyListeners()

                if (pending.isNotEmpty()) {
                    // 补丁 36：会发通知的后台/流量异常探测保底 8 秒，别把慢握手当成掉线；
                    // 前台手动测试保持 1 秒下限，不让用户干等。
                    val timeout = routeNodeProbeTimeoutMs(
                        DataStore.connectionTestTimeout,
                        background = notifyWhenFailing,
                    )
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
                                    // 亮屏且 60 秒内在用的路由节点走快档（+5s、+10s）
                                    fast = target.id in fastIds,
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
                        val failedIds = newlyFailed.map { it.first }.toSet()
                        val nowGate = System.currentTimeMillis()
                        // 对照优先：别的节点刚有回包 → 网络通；否则测当前主节点
                        val controlOk: Boolean? =
                            if (trafficWatch.anyOtherRxWithin(failedIds, nowGate, OTHER_RX_WINDOW_MS)) true
                            else controlProbe(targets.map { it.id }.toSet(), timeout)
                        // 只有拿不到对照时才看系统 VALIDATED
                        val validated = if (controlOk == null) underlyingNetworkValidated() else true
                        isRouteNodeNetworkIssue(controlOk, validated).also {
                            if (it) Logs.d(
                                "RouteNodeHealth: network issue (control=$controlOk validated=$validated), " +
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
                        // 补丁 34：后台探测的退避 / 冷却
                        if (notifyWhenFailing) {
                            val doneAt = System.currentTimeMillis()
                            if (outcome.state == RouteNodeState.FAILED) {
                                val n = (consecutiveFailures[id] ?: 0) + 1
                                consecutiveFailures[id] = n
                                nextProbeAllowedAt[id] = doneAt + routeNodeBackoffMs(n)
                            } else {
                                consecutiveFailures.remove(id)
                                nextProbeAllowedAt[id] = doneAt + AFTER_OK_COOLDOWN_MS
                            }
                        }
                    }
                    if (networkIssue && notifyWhenFailing) {
                        // 本机网络问题：这几个节点 1 分钟后才允许再测
                        val again = System.currentTimeMillis() + OTHER_RX_WINDOW_MS
                        for ((id, _) in outcomes) nextProbeAllowedAt[id] = again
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
                    // 补丁 34：只为“正在用”的节点发系统通知；没在用的只在路由页标红
                    val toNotify = if (notifyOnlyIds == null) failures
                    else failures.filter { it.outbound in notifyOnlyIds }
                    // 补丁 36：确认失败不立即响，先等 30 秒观察（见 scheduleFailureNotification）
                    if (toNotify.isNotEmpty()) scheduleFailureNotification(appContext, toNotify)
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
     * 补丁 34：后台服务进程里已有的流量循环每次 tick 调一次（不额外唤醒、没有定时巡检）。
     *
     * 每次 tick 只记账（纯内存）；每 5 秒做一次判断，只对“在用且异常”的节点发起探测。
     *
     * @param trafficTotals 节点 id → longArrayOf(累计 tx, 累计 rx)
     */
    fun onServiceLoopTick(
        interactive: Boolean,
        trafficTotals: Map<Long, LongArray>,
    ) {
        if (DataStore.serviceState != BaseService.State.Connected) return
        val now = System.currentTimeMillis()
        trafficWatch.update(now, trafficTotals)
        if (now - lastLoopDecisionAt < LOOP_DECISION_MIN_MS) return
        lastLoopDecisionAt = now
        if (!isEnabled()) return

        val refreshEvery = if (interactive) TARGETS_REFRESH_SCREEN_ON_MS else TARGETS_REFRESH_SCREEN_OFF_MS
        // 没有路由规则时 targetIds 恒为空，以前每 5 秒都读一次库；改成按刷新间隔读
        if (lastTargetsRefreshAt == 0L || now - lastTargetsRefreshAt >= refreshEvery) {
            lastTargetsRefreshAt = now
            refreshTargets()
            return
        }
        val monitored = targetIds.toSet()
        if (monitored.isEmpty()) return

        // 1) 有正常回包 = 健康：失败过的直接判恢复（零探测）
        val recovered = monitored.filter {
            results[it]?.state == RouteNodeState.FAILED &&
                trafficWatch.hadRxWithin(it, now, LOOP_DECISION_MIN_MS * 2)
        }
        if (recovered.isNotEmpty()) markRecoveredByTraffic(recovered, now)

        if (running.get()) return

        // 2) 选出要测的“在用且异常”的节点
        val epochReady = epochBeganAt > 0L && now - epochBeganAt >= EPOCH_SETTLE_MS
        val fast = HashSet<Long>()
        val toProbe = monitored.filter { id ->
            if (now < (nextProbeAllowedAt[id] ?: 0L)) return@filter false
            if (trafficWatch.hadRxWithin(id, now, OTHER_RX_WINDOW_MS)) return@filter false
            // 亮屏且 60 秒内有过流量 → 15 秒卡顿窗口 + 快档复测
            val tier = routeRuleNodeTier(
                interactive = interactive,
                hadTrafficWithinActiveWindow =
                    trafficWatch.recentlyUsed(id, now, ROUTE_NODE_FAST_ACTIVE_WINDOW_MS),
            )
            val pick = when {
                trafficWatch.isStalled(id, now, tier.stallMs) -> true
                epochReady && id in epochPending -> true
                interactive && trafficWatch.recentlyUsed(id, now, IN_USE_WINDOW_MS) -> {
                    val silent = trafficWatch.silentForMs(id, now) ?: return@filter false
                    silent >= SILENT_SUSPECT_MS &&
                        trafficWatch.anyOtherRxWithin(setOf(id), now, OTHER_RX_WINDOW_MS)
                }
                else -> false
            }
            if (pick && tier.fast) fast.add(id)
            pick
        }.toSet()
        if (epochReady) epochPending.clear()
        if (toProbe.isEmpty()) return
        Logs.d("RouteNodeHealth: in-use anomaly, probe $toProbe fast=$fast")
        check(
            context = runCatching { SagerNet.application }.getOrNull(),
            force = true,
            notifyWhenFailing = true,
            onlyProfileIds = toProbe,
            notifyOnlyIds = toProbe,
            fastIds = fast,
        )
    }

    /**
     * 补丁 34：换了网络 / 重新连上 VPN（epoch 前进后调用）。不全量扫：
     * 15 秒后只测 30 分钟内真用过的路由节点，卡住的账清零。
     */
    fun onNetworkEpoch() {
        if (!isEnabled()) return
        val now = System.currentTimeMillis()
        trafficWatch.resetStalls()
        nextProbeAllowedAt.clear()
        consecutiveFailures.clear()
        epochBeganAt = now
        epochPending.clear()
        epochPending.addAll(targetIds.filter { trafficWatch.recentlyUsed(it, now, IN_USE_WINDOW_MS) })
        lastTargetsRefreshAt = 0L
    }

    /** 读一次库更新目标节点列表（不探测）。 */
    private fun refreshTargets() {
        runOnDefaultDispatcher {
            runCatching {
                val rules = ProfileManager.getRules()
                val ids = routeNodeTargets(rules) { ProfileManager.getProfile(it) }
                    .take(MAX_PROBE_TARGETS).map { it.id }.toSet()
                targetIds.retainAll(ids)
                targetIds.addAll(ids)
                syncStored(ids.mapNotNull { ProfileManager.getProfile(it) })
            }.onFailure { Logs.w("RouteNodeHealth: refresh targets failed", it) }
        }
    }

    /** 失败过的节点又有正常回包：判恢复、写盘、撤通知（如果已经没有失败了）。 */
    private fun markRecoveredByTraffic(ids: List<Long>, now: Long) {
        for (id in ids) {
            val ok = RouteNodeResult(
                profileId = id,
                state = RouteNodeState.AVAILABLE,
                checkedAt = now,
            )
            results[id] = ok
            persist(ok)
            consecutiveFailures.remove(id)
            nextProbeAllowedAt[id] = now + AFTER_OK_COOLDOWN_MS
            Logs.d("RouteNodeHealth: profileId=$id recovered (traffic flowing again)")
        }
        notifyListeners()
        if (failedProfileIds().isEmpty()) {
            cancelNotification(null)
            if (alertedSignature() != null) clearAlerted()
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
     * 对照探测：用当前主代理实际在用的节点测一次。它也不通 = 大概率是本机网络问题。
     *
     * 补丁 36：主代理是策略组（自动选择/urltest/故障转移…）时，先解析组里当前实际选中的
     * 出站节点（[DataStore.activeLeafProfileId]），解析不到再用组内第一个可用成员；原先直接
     * 返回 null，主代理用策略组的用户就失去了这层“排除本机网络波动”的对照保护。
     */
    private suspend fun controlProbe(targetIds: Set<Long>, timeoutMs: Int): Boolean? {
        val id = runCatching { DataStore.selectedProxy }.getOrDefault(0L)
        if (id <= 0L) return null
        val profile = runCatching { ProfileManager.getProfile(id) }.getOrNull() ?: return null
        val isGroup = profile.type == ProxyEntity.TYPE_BALANCER
        val controlId = routeNodeControlProfileId(
            selectedProfileId = id,
            selectedIsGroup = isGroup,
            activeLeafProfileId = if (isGroup) {
                runCatching { DataStore.activeLeafProfileId }.getOrDefault(0L)
            } else 0L,
            groupMemberIds = if (isGroup) groupMemberProfileIds(profile) else emptyList(),
            targetIds = targetIds,
        ) ?: return null
        val control = runCatching { ProfileManager.getProfile(controlId) }.getOrNull() ?: return null
        if (control.type == ProxyEntity.TYPE_BALANCER) return null
        return probeOne(control, timeoutMs).state == RouteNodeState.AVAILABLE
    }

    /** 策略组成员节点（已按组的筛选规则过滤，顺序即组的默认优先顺序）。 */
    private fun groupMemberProfileIds(group: ProxyEntity): List<Long> = runCatching {
        val bean = group.requireBean() as? BalancerBean ?: return@runCatching emptyList<Long>()
        BalancerMemberResolver.resolve(bean, selfId = group.id).members.map { it.id }
    }.getOrDefault(emptyList())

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

    /**
     * 补丁 36：确认失败先不急着响。等 [ROUTE_NODE_NOTIFY_GRACE_MS] 看两件事：
     *  - 这期间有真实 rx 流量回来（用户已经能上网）= 刚才是假死，判恢复、不发通知；
     *  - 用户正停在路由页/编辑规则（[DataStore.isRouteNodeQuiet]）= 不打断，页面自己已标红。
     * 30 秒后仍然失败、而且用户没在改规则，才发系统通知。
     *
     * 失败结论已经先写进 [results] 了：这段时间路由页照样立即标红、告警条照样列行。
     */
    private fun scheduleFailureNotification(context: Context, failures: List<RuleEntity>) {
        val ids = failures.map { it.outbound }.filter { it > 0L }.toSet()
        if (ids.isEmpty()) return
        val token = notifyGraceToken.incrementAndGet()
        runOnDefaultDispatcher {
            delay(ROUTE_NODE_NOTIFY_GRACE_MS)
            if (token != notifyGraceToken.get()) return@runOnDefaultDispatcher
            // 用户在改规则：再等等（最多再等 5 分钟），期间一律不弹通知
            var waited = 0L
            while (DataStore.isRouteNodeQuiet() && waited < ROUTE_NODE_NOTIFY_QUIET_RECHECK_MAX_MS) {
                delay(ROUTE_NODE_NOTIFY_QUIET_RECHECK_STEP_MS)
                waited += ROUTE_NODE_NOTIFY_QUIET_RECHECK_STEP_MS
                if (token != notifyGraceToken.get()) return@runOnDefaultDispatcher
            }
            if (token != notifyGraceToken.get()) return@runOnDefaultDispatcher
            runCatching {
                if (DataStore.serviceState != BaseService.State.Connected) return@runCatching
                val now = System.currentTimeMillis()
                // 真实流量在观望期里回来了：假死，撤掉失败结论，不打扰
                val recovered = ids.filter {
                    trafficWatch.hadRxWithin(it, now, ROUTE_NODE_NOTIFY_GRACE_MS)
                }
                if (recovered.isNotEmpty()) markRecoveredByTraffic(recovered, now)
                if (DataStore.isRouteNodeQuiet()) return@runCatching
                val failing = currentFailures(ProfileManager.getRules())
                    .filter { it.outbound in ids }
                if (failing.isEmpty()) {
                    cancelNotification(context)
                } else {
                    maybeNotify(context, failing)
                }
            }.onFailure { Logs.w("RouteNodeHealth: delayed notify failed", it) }
        }
    }

    private fun maybeNotify(context: Context, failures: List<RuleEntity>, force: Boolean = false) {
        // 路由规则只在 VPN 连上时才生效，没连上就不打扰
        if (DataStore.serviceState != BaseService.State.Connected) return
        // 补丁 36：用户正停在路由页/编辑规则：页面自己会标红，不在旁边弹系统通知打断
        if (DataStore.isRouteNodeQuiet()) {
            Logs.d("RouteNodeHealth: route page is open, keep notification quiet")
            return
        }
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
