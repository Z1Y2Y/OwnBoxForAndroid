package io.nekohasekai.sagernet.route

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.nekohasekai.sagernet.R
import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.bg.proto.UrlTest
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.ktx.readableMessage
import io.nekohasekai.sagernet.ktx.runOnDefaultDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
 * sing-box 只会静默超时，用户看不到任何提示，只觉得"网突然没了"。
 *
 * 这里对"被启用路由规则引用的单节点"做一次连通性探测（与节点列表里的单节点测速同一套
 * UrlTest 机制：为该节点起一个独立测试实例，经它访问 connectionTestURL），把结果留在内存里
 * 供 UI 渲染：
 *  - RouteFragment：节点名标红 + 顶部告警条 + 失败详情对话框；
 *  - VPN 连上时（MainActivity 收到 Connected）：应用在后台就发一条通知。
 *
 * 探测结果只存在当前进程内存里（不做持久化），进程重启后重新探测即可，避免显示过期结论。
 * 策略组（TYPE_BALANCER）不在此探测：组内成员健康由组的自动测速/切换负责。
 */
enum class RouteNodeState { UNKNOWN, CHECKING, AVAILABLE, FAILED }

data class RouteNodeResult(
    val profileId: Long,
    val state: RouteNodeState,
    val latencyMs: Int = 0,
    val error: String? = null,
    val checkedAt: Long = 0L,
)

/**
 * 只取"启用的、指向具体节点"的路由目标节点，按节点去重。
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

/** 失败集合的稳定签名，用于"同一批失败不要反复弹窗/发通知"。纯函数，便于单元测试。 */
internal fun routeNodeAlertSignature(rules: List<RuleEntity>): String =
    rules.map { it.id }.distinct().sorted().joinToString(",")

object RouteNodeHealth {

    const val CHANNEL_ID = "route-warning"
    private const val NOTIFICATION_ID = 0x524F5554 // "ROUT"
    private const val DEFAULT_MIN_INTERVAL_MS = 60_000L
    private const val NOTIFY_REPEAT_INTERVAL_MS = 20 * 60_000L
    private const val PROBE_CONCURRENCY = 2
    private const val MAX_PROBE_TARGETS = 10

    interface Listener {
        /** 任意线程回调；监听方自行切到主线程。 */
        fun onRouteNodeHealthChanged()
    }

    private val results = ConcurrentHashMap<Long, RouteNodeResult>()
    private val listeners = CopyOnWriteArrayList<Listener>()
    private val running = AtomicBoolean(false)

    @Volatile
    var checking: Boolean = false
        private set

    @Volatile
    var lastCheckAt: Long = 0L
        private set

    private var lastNotifiedSignature = ""
    private var lastNotifiedAt = 0L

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

    /**
     * 探测所有被启用路由规则引用的单节点。
     *
     * @param context 传入时才有能力在失败时发通知（应用在后台的场景）。
     * @param force   忽略 [minIntervalMs] 的节流（用户手动点"检测"、VPN 刚连上时用）。
     * @param notifyWhenFailing 失败时是否发系统通知（前台有 UI 提示时传 false）。
     */
    fun check(
        context: Context? = null,
        force: Boolean = false,
        notifyWhenFailing: Boolean = false,
        minIntervalMs: Long = DEFAULT_MIN_INTERVAL_MS,
    ) {
        if (!running.compareAndSet(false, true)) return
        val now = System.currentTimeMillis()
        if (!force && lastCheckAt > 0L && now - lastCheckAt < minIntervalMs) {
            running.set(false)
            notifyListeners()
            return
        }
        if (isOffline()) {
            Logs.d("RouteNodeHealth: device has no active network, skip probe")
            running.set(false)
            return
        }

        checking = true
        notifyListeners()
        runOnDefaultDispatcher {
            try {
                val rules = ProfileManager.getRules()
                val targets = routeNodeTargets(rules) { ProfileManager.getProfile(it) }
                    .take(MAX_PROBE_TARGETS)
                if (targets.isEmpty()) {
                    results.clear()
                    return@runOnDefaultDispatcher
                }
                val startedAt = System.currentTimeMillis()
                val targetIds = targets.map { it.id }.toSet()
                results.keys.retainAll(targetIds)
                for (target in targets) {
                    results[target.id] = RouteNodeResult(
                        profileId = target.id,
                        state = RouteNodeState.CHECKING,
                        checkedAt = startedAt,
                    )
                }
                notifyListeners()

                val timeout = DataStore.connectionTestTimeout.coerceIn(1000, 15000)
                val semaphore = Semaphore(PROBE_CONCURRENCY)
                coroutineScope {
                    targets.map { target ->
                        async {
                            semaphore.withPermit {
                                val outcome = probeOne(target, timeout)
                                results[target.id] = outcome
                                Logs.d(
                                    "RouteNodeHealth: profileId=${target.id} profile=${target.displayName()} " +
                                            "state=${outcome.state} latency=${outcome.latencyMs} error=${outcome.error}"
                                )
                                notifyListeners()
                            }
                        }
                    }.awaitAll()
                }

                val failures = currentFailures(rules)
                if (failures.isNotEmpty() && notifyWhenFailing && context != null) {
                    maybeNotify(context.applicationContext, failures)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logs.w("RouteNodeHealth: probe failed", e)
            } finally {
                lastCheckAt = System.currentTimeMillis()
                checking = false
                running.set(false)
                notifyListeners()
            }
        }
    }

    private suspend fun probeOne(profile: ProxyEntity, timeoutMs: Int): RouteNodeResult {
        val checkedAt = System.currentTimeMillis()
        return try {
            val latency = withTimeoutOrNull(timeoutMs * 2L + 4000L) {
                UrlTest().doTest(profile)
            }
            if (latency != null && latency > 0) {
                RouteNodeResult(profile.id, RouteNodeState.AVAILABLE, latency, null, checkedAt)
            } else {
                RouteNodeResult(
                    profile.id,
                    RouteNodeState.FAILED,
                    0,
                    appErrorText(R.string.route_node_error_timeout),
                    checkedAt,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            RouteNodeResult(profile.id, RouteNodeState.FAILED, 0, e.readableMessage, checkedAt)
        }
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

    private fun maybeNotify(context: Context, failures: List<RuleEntity>) {
        val signature = routeNodeAlertSignature(failures)
        val now = System.currentTimeMillis()
        if (signature == lastNotifiedSignature && now - lastNotifiedAt < NOTIFY_REPEAT_INTERVAL_MS) return
        lastNotifiedSignature = signature
        lastNotifiedAt = now
        runCatching { notifyFailure(context, failures) }
            .onFailure { Logs.w("RouteNodeHealth: notification failed", it) }
    }

    private fun notifyFailure(context: Context, failures: List<RuleEntity>) {
        if (!canPostNotifications(context)) return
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
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(SagerNet.configureIntent(context))
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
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
                NotificationManager.IMPORTANCE_DEFAULT,
            )
        )
    }
}
