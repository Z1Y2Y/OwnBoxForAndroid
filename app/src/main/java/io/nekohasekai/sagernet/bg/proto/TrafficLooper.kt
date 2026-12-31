package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.SagerNet
import io.nekohasekai.sagernet.aidl.SpeedDisplayData
import io.nekohasekai.sagernet.aidl.TrafficData
import io.nekohasekai.sagernet.aidl.TrafficDataBatch
import io.nekohasekai.sagernet.bg.ActiveOutboundTracker
import io.nekohasekai.sagernet.bg.BaseService
import io.nekohasekai.sagernet.bg.LiveStatsRecorder
import io.nekohasekai.sagernet.bg.SagerConnection
import io.nekohasekai.sagernet.bg.TrafficStatsRecorder
import io.nekohasekai.sagernet.database.DataStore
import io.nekohasekai.sagernet.database.ProfileManager
import io.nekohasekai.sagernet.database.ProxyEntity
import io.nekohasekai.sagernet.database.SagerDatabase
import io.nekohasekai.sagernet.fmt.TAG_BYPASS
import io.nekohasekai.sagernet.fmt.TAG_PROXY
import io.nekohasekai.sagernet.ktx.Logs
import io.nekohasekai.sagernet.route.RouteNodeHealth
import io.nekohasekai.sagernet.utils.LandingIpManager
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import libcore.Libcore

class TrafficLooper
    (
    val data: BaseService.Data, private val sc: CoroutineScope
) {

    companion object {
        private const val TRAFFIC_BATCH_SIZE = 500
    }

    private var job: Job? = null
    private var lastSpeedSnapshot: SpeedDisplayData? = null
    private var wakeupSignal: CompletableDeferred<Unit>? = null
    // Patch 53: one wake-lock setting per session; performance mode is pushed
    // by SWITCH_PERFORMANCE_MODE instead of being read on every tick.
    private val wakeLockEnabled = DataStore.acquireWakeLock
    @Volatile
    private var performanceModeCached = DataStore.performancePriorityMode

    fun triggerWakeup() {
        wakeupSignal?.complete(Unit)
    }

    fun updatePerformanceMode(enabled: Boolean) {
        performanceModeCached = enabled
    }

    // 补丁 57：「启用流量图表」。关闭时只停流量历史（统计/实时图表），
    // 节点计数、路由/主节点健康输入、活动出站跟踪与通知网速照常。
    private val historyGate = TrafficHistoryGate(DataStore.trafficHistoryEnabled)
    val recordHistory: Boolean
        get() = historyGate.enabled

    fun updateTrafficHistoryEnabled(enabled: Boolean) {
        if (!historyGate.setEnabled(enabled)) return
        if (!enabled) LiveStatsRecorder.clear()
        triggerWakeup()
    }

    suspend fun postLastSnapshotSpeed() {
        val speed = lastSpeedSnapshot ?: return
        data.notification?.apply {
            if (listenPostSpeed) postNotificationSpeedUpdate(speed)
        }
    }
    private val idMap = mutableMapOf<Long, TrafficUpdater.TrafficLooperData>() // id to 1 data
    private val tagMap = mutableMapOf<String, TrafficUpdater.TrafficLooperData>() // tag to 1 data
    private val stateMutex = Mutex()
    private var trafficUpdater: TrafficUpdater? = null

    private data class LoopSnapshot(
        val speed: SpeedDisplayData,
        val trafficUpdates: ArrayList<TrafficData>,
        val transmittingIds: ArrayList<Long>,
        val routeTrafficTotals: Map<Long, LongArray> = emptyMap(),
    )

    private suspend fun <T> withStateLock(block: suspend () -> T): T {
        stateMutex.lock()
        return try {
            block()
        } finally {
            stateMutex.unlock()
        }
    }

    suspend fun stop() {
        val runningJob = job
        job = null
        if (runningJob != null) {
            runningJob.cancel()
            val joined = withTimeoutOrNull(2000L) {
                runningJob.join()
                true
            }
            if (joined == null) {
                Logs.w("TrafficLooper stop timed out waiting for loop job")
            }
        }
        if (recordHistory) runCatching {
            if (data.proxy?.isInitialized() == true) {
                data.proxy?.box?.drainAppTrafficDeltaJSON()?.let { json ->
                    TrafficStatsRecorder.recordAppDeltasJson(json)
                }
            }
            val flushDone = CompletableDeferred<Unit>()
            CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                runCatching { TrafficStatsRecorder.flushToDb(force = true) }
                flushDone.complete(Unit)
            }
            if (withTimeoutOrNull(2000L) { flushDone.await() } == null) {
                Logs.w("TrafficLooper stop timed out flushing traffic stats")
            }
        }
        if (recordHistory) {
            LiveStatsRecorder.stopped(restart = data.isRestarting)
        } else {
            LiveStatsRecorder.clear()
        }
        // finally traffic post
        if (!DataStore.profileTrafficStatistics) return
        val postCompleted = withTimeoutOrNull(2000L) {
            withStateLock {
                val traffic = mutableMapOf<Long, TrafficData>()
                idMap.forEach { (id, item) ->
                    if (id > 0L) {
                        if (item.rx != item.lastSavedRx || item.tx != item.lastSavedTx) {
                            ProfileManager.updateTraffic(id, item.rx, item.tx)
                            item.lastSavedRx = item.rx
                            item.lastSavedTx = item.tx
                        }
                        if (item.rx + item.tx > 0L) {
                            traffic[id] = TrafficData(
                                id = id,
                                rx = item.rx,
                                tx = item.tx,
                            )
                        }
                    }
                }
                data.proxy?.config?.trafficMap?.forEach { (_, ents) ->
                    for (ent in ents) {
                        val item = idMap[ent.id] ?: continue
                        ent.rx = item.rx
                        ent.tx = item.tx
                    }
                }
                if (traffic.isNotEmpty()) {
                    val batches = traffic.values.chunked(TRAFFIC_BATCH_SIZE).map {
                        TrafficDataBatch(ArrayList(it))
                    }
                    data.binder.broadcast { callback ->
                        batches.forEach { callback.cbTrafficUpdate(it) }
                    }
                }
            }
            true
        }
        if (postCompleted == null) {
            Logs.w("TrafficLooper stop timed out posting final traffic")
        }
        Logs.d("finally traffic post done")
    }

    fun start() {
        if (recordHistory) {
            val startName = data.proxy?.profile?.let { prof ->
                ActiveOutboundTracker.getActiveLeafNodeDisplay(prof) ?: prof.displayName()
            }.orEmpty()
            LiveStatsRecorder.started(startName)
            TrafficStatsRecorder.onSessionStart()
        } else {
            TrafficStatsRecorder.clearSession()
            LiveStatsRecorder.clear()
        }
        job = sc.launch { loop() }
    }

    var selectorNowId = -114514L
    var selectorNowFakeTag = ""

    fun getActiveTransmittingMember(memberIds: List<Long>): Long? {
        return memberIds.mapNotNull { id ->
            val item = idMap[id]
            if (item != null && (item.hasTrafficDelta || item.rxRate > 0 || item.txRate > 0)) {
                val rate = item.rxRate + item.txRate
                id to rate
            } else null
        }.maxByOrNull { it.second }?.first
    }

    suspend fun selectMain(id: Long) = withStateLock {
        selectMainLocked(id)
    }

    private suspend fun selectMainLocked(id: Long) {
        Logs.d("select traffic count $TAG_PROXY to $id, old id is $selectorNowId")
        val oldData = idMap[selectorNowId]
        val newData = idMap[id] ?: return
        oldData?.apply {
            tag = selectorNowFakeTag
            ignore = true
            // post traffic when switch
            if (DataStore.profileTrafficStatistics) {
                if (selectorNowId > 0L && (rx != lastSavedRx || tx != lastSavedTx)) {
                    ProfileManager.updateTraffic(selectorNowId, rx, tx)
                    lastSavedRx = rx
                    lastSavedTx = tx
                }
                data.proxy?.safeConfig?.trafficMap?.get(tag)?.firstOrNull()?.let {
                    it.rx = rx
                    it.tx = tx
                    if (it.id != selectorNowId) {
                        ProfileManager.updateTraffic(it.id, it.rx, it.tx)
                    }
                }
            }
        }
        val currentConfig = data.proxy?.safeConfig
        val balancerMembers = currentConfig?.balancerMemberMap
        // If old proxy was balancer, set old members to ignore = true
        balancerMembers?.get(selectorNowId)?.forEach { memberId ->
            idMap[memberId]?.ignore = true
        }

        val prevId = selectorNowId
        val wasSwitch = oldData != null && prevId > 0L && prevId != id
        selectorNowFakeTag = newData.tag
        selectorNowId = id
        newData.apply {
            tag = TAG_PROXY
            ignore = false
        }

        // If new proxy is balancer, set new members to ignore = false
        balancerMembers?.get(id)?.forEach { memberId ->
            idMap[memberId]?.ignore = false
        }

        if (wasSwitch && recordHistory) {
            fun resolveDisplay(targetId: Long): String =
                currentConfig?.trafficMap?.values?.asSequence()
                    ?.flatten()
                    ?.firstOrNull { it.id == targetId }
                    ?.displayName()
                    ?: runCatching { SagerDatabase.proxyDao.getById(targetId)?.displayName() }.getOrNull()
                    ?: ""
            LiveStatsRecorder.switched(
                toName = resolveDisplay(id),
                fromName = resolveDisplay(prevId),
            )
        }
    }

    suspend fun resetTraffic(profileIds: LongArray) {
        val targetIds = profileIds.asSequence().filter { it > 0L }.toHashSet()
        if (targetIds.isEmpty()) return

        withStateLock {
            trafficUpdater?.updateAll()
            val changed = linkedMapOf<Long, TrafficData>()
            idMap.forEach { (id, item) ->
                if (id > 0L && id !in targetIds && item.hasTrafficDelta) {
                    changed[id] = TrafficData(id = id, rx = item.rx, tx = item.tx)
                }
            }

            data.proxy?.safeConfig?.trafficMap?.values?.forEach { entities ->
                entities.forEach { entity ->
                    if (entity.id in targetIds) {
                        entity.tx = 0L
                        entity.rx = 0L
                    }
                }
            }
            targetIds.forEach { id ->
                idMap[id]?.apply {
                    tx = 0L
                    rx = 0L
                    txBase = 0L
                    rxBase = 0L
                    txRate = 0L
                    rxRate = 0L
                    hasTrafficDelta = false
                }
                changed[id] = TrafficData(id = id, rx = 0L, tx = 0L)
            }
            ProfileManager.resetTraffic(targetIds.toLongArray())
            val batches = changed.values.chunked(TRAFFIC_BATCH_SIZE).map {
                TrafficDataBatch(ArrayList(it))
            }
            data.binder.broadcast { callback ->
                if (data.binder.callbackIdOf(callback) ==
                    SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND
                ) {
                    batches.forEach { callback.cbTrafficUpdate(it) }
                }
            }
        }
    }

    // 补丁 57：节点本会话流量（策略组父项扣掉组员，避免重复计入），给统计与重新开启时对齐基线共用
    private fun historyTargetsOf(
        id: Long,
        item: TrafficUpdater.TrafficLooperData,
        balancerMemberMap: Map<Long, List<Long>>,
        balancerParentIds: Set<Long>,
    ): Pair<Long, Long> {
        val curRx = (item.rx - item.rxBase).coerceAtLeast(0L)
        val curTx = (item.tx - item.txBase).coerceAtLeast(0L)
        if (id !in balancerParentIds) return curRx to curTx
        var membersCurRx = 0L
        var membersCurTx = 0L
        for (mId in balancerMemberMap[id].orEmpty()) {
            if (mId != id && mId !in balancerParentIds) {
                val mItem = idMap[mId] ?: continue
                membersCurRx += (mItem.rx - mItem.rxBase).coerceAtLeast(0L)
                membersCurTx += (mItem.tx - mItem.txBase).coerceAtLeast(0L)
            }
        }
        return (curRx - membersCurRx).coerceAtLeast(0L) to (curTx - membersCurTx).coerceAtLeast(0L)
    }

    private suspend fun loop() {
        val baseDelayMs = DataStore.speedInterval.toLong()
        val showDirectSpeed = DataStore.showDirectSpeed
        val profileTrafficStatistics = DataStore.profileTrafficStatistics
        if (baseDelayMs == 0L) return

        // for display
        val itemBypass = TrafficUpdater.TrafficLooperData(tag = TAG_BYPASS)
        var idleSeconds = 0
        var lastDelayMs = 3000L
        var lastForegroundUI = false
        var lastFlushTime = System.currentTimeMillis()
        var prevMainRx = 0L
        var prevMainTx = 0L
        var prevBypassRx = 0L
        var prevBypassTx = 0L
        val prevProfileBytes = HashMap<Long, Pair<Long, Long>>()
        val profileMetaCache = HashMap<Long, Pair<String, String>>()
        var lastAppDrainMs = 0L
        // Patch 53: wake-lock tiered saving. Without "acquire wake lock" the
        // app-traffic drain, stats flush and profile persist run less often.
        val appDrainIntervalMs = if (wakeLockEnabled) 5_000L else 15_000L
        val statsFlushIntervalMs = if (wakeLockEnabled) 30_000L else 60_000L
        val profileFlushIntervalMs = if (wakeLockEnabled) 10_000L else 30_000L
        var lastSeenMainRx = 0L
        var lastSeenMainTx = 0L
        var lastSeenBypassRx = 0L
        var lastSeenBypassTx = 0L
        var lastActiveTraffic = true

        while (currentCoroutineContext().isActive) {
            val isForegroundUI = data.binder.hasForegroundCallback()
            val becameForeground = isForegroundUI && !lastForegroundUI
            lastForegroundUI = isForegroundUI
            val isInteractive = SagerNet.power.isInteractive

            val proxy = data.proxy
            if (proxy == null) {
                delay(if (isForegroundUI) baseDelayMs else 3000L)
                continue
            }
            if (!proxy.isInitialized()) {
                delay(if (isForegroundUI) minOf(baseDelayMs, 200L) else 500L)
                continue
            }

            val snapshot = withStateLock {
                val currentConfig = proxy.safeConfig ?: return@withStateLock null
                val balancerMemberMap = currentConfig.balancerMemberMap

                if (trafficUpdater == null) {
                    prevMainRx = 0L
                    prevMainTx = 0L
                    prevBypassRx = 0L
                    prevBypassTx = 0L
                    lastSeenMainRx = 0L
                    lastSeenMainTx = 0L
                    lastSeenBypassRx = 0L
                    lastSeenBypassTx = 0L
                    lastActiveTraffic = true
                    prevProfileBytes.clear()
                    idMap.clear()
                    tagMap.clear()
                    idMap[-1] = itemBypass
                    //
                    val tags = hashSetOf(TAG_PROXY, TAG_BYPASS)
                    currentConfig.trafficMap.forEach { (tag, ents) ->
                        tags.add(tag)
                        for (ent in ents) {
                            val item = TrafficUpdater.TrafficLooperData(
                                tag = tag,
                                rx = ent.rx,
                                tx = ent.tx,
                                rxBase = ent.rx,
                                txBase = ent.tx,
                                ignore = currentConfig.selectorGroupId >= 0L,
                                lastSavedRx = ent.rx,
                                lastSavedTx = ent.tx,
                            )
                            idMap[ent.id] = item
                            tagMap[tag] = item
                            Logs.d("traffic count $tag to ${ent.id}")
                        }
                    }
                    if (currentConfig.selectorGroupId >= 0L) {
                        selectMainLocked(currentConfig.mainEntId)
                    } else {
                        balancerMemberMap.values.forEach { memberIds ->
                            memberIds.forEach { idMap[it]?.ignore = false }
                        }
                    }
                    //
                    trafficUpdater = TrafficUpdater(
                        box = proxy.box, items = idMap.values.toList()
                    )
                    proxy.box.setV2rayStats(tags.joinToString("\n"))
                }

                trafficUpdater!!.updateAll()
                currentCoroutineContext().ensureActive()

                // Accumulate member traffic into Balancer entity
                balancerMemberMap.forEach { (balancerId, memberIds) ->
                    val balancerItem = idMap[balancerId] ?: return@forEach
                    val members = memberIds.filter { it != balancerId }.mapNotNull { idMap[it] }
                    if (members.isNotEmpty()) {
                        var sumTxRate = 0L
                        var sumRxRate = 0L
                        var sumTxDelta = 0L
                        var sumRxDelta = 0L
                        var hasDelta = false
                        for (m in members) {
                            if (m === balancerItem) continue
                            sumTxRate += m.txRate
                            sumRxRate += m.rxRate
                            sumTxDelta += (m.tx - m.txBase)
                            sumRxDelta += (m.rx - m.rxBase)
                            if (m.hasTrafficDelta) hasDelta = true
                        }
                        if (sumTxRate > 0L || sumRxRate > 0L || sumTxDelta > 0L || sumRxDelta > 0L) {
                            balancerItem.txRate = sumTxRate
                            balancerItem.rxRate = sumRxRate
                            balancerItem.tx = balancerItem.txBase + sumTxDelta
                            balancerItem.rx = balancerItem.rxBase + sumRxDelta
                            if (hasDelta) {
                                balancerItem.hasTrafficDelta = true
                            }
                        } else if (balancerItem.tag == TAG_PROXY || balancerId == selectorNowId) {
                            // Active Balancer proxy: keep real rates queried from TAG_PROXY
                        }
                    }
                }

                // add all non-bypass to "main"
                var mainTxRate = 0L
                var mainRxRate = 0L
                var mainTx = 0L
                var mainRx = 0L
                val balancerMemberIds = balancerMemberMap.entries.flatMap { (bId, mIds) ->
                    mIds.filter { it != bId }
                }.toSet()
                idMap.forEach { (id, it) ->
                    if (id > 0L && id !in balancerMemberIds) {
                        if (!it.ignore) {
                            mainTxRate += it.txRate
                            mainRxRate += it.rxRate
                        }
                        mainTx += it.tx - it.txBase
                        mainRx += it.rx - it.rxBase
                    }
                }

                // Periodic DB persistence (every 10s)
                val now = System.currentTimeMillis()
                val seenBypassRx = itemBypass.rx
                val seenBypassTx = itemBypass.tx
                val hasAnyByteDelta = mainRx > lastSeenMainRx || mainTx > lastSeenMainTx ||
                    seenBypassRx > lastSeenBypassRx || seenBypassTx > lastSeenBypassTx
                lastSeenMainRx = mainRx
                lastSeenMainTx = mainTx
                lastSeenBypassRx = seenBypassRx
                lastSeenBypassTx = seenBypassTx
                val hasActiveRate = mainRxRate > 0L || mainTxRate > 0L ||
                    itemBypass.rxRate > 0L || itemBypass.txRate > 0L
                lastActiveTraffic = hasActiveRate || hasAnyByteDelta

                // 补丁 57：流量历史开关。CLEAR = 刚关闭：先把开启期间的增量落库再清会话；
                // REBASELINE = 刚重新开启：基线对齐到当前值，关闭期间的流量不补记。
                val historyTick = historyGate.beginTick()
                if (historyTick == TrafficHistoryGate.Tick.CLEAR) {
                    runCatching { proxy.box.drainAppTrafficDeltaJSON() }.getOrNull()?.let { json ->
                        TrafficStatsRecorder.recordAppDeltasJson(json)
                    }
                    runCatching { proxy.box.consumeToolboxTrafficDeltasJSON() }.getOrNull()?.let { json ->
                        TrafficStatsRecorder.recordToolboxDeltasJson(json)
                    }
                    runCatching { TrafficStatsRecorder.flushToDb(force = true) }
                    TrafficStatsRecorder.clearSession()
                    LiveStatsRecorder.clear()
                    prevProfileBytes.clear()
                    profileMetaCache.clear()
                } else if (historyTick == TrafficHistoryGate.Tick.REBASELINE) {
                    prevMainRx = mainRx
                    prevMainTx = mainTx
                    prevBypassRx = itemBypass.rx
                    prevBypassTx = itemBypass.tx
                    prevProfileBytes.clear()
                    profileMetaCache.clear()
                    val rebaselineParentIds = balancerMemberMap.keys
                    idMap.forEach { (id, item) ->
                        if (id > 0L) {
                            prevProfileBytes[id] = historyTargetsOf(id, item, balancerMemberMap, rebaselineParentIds)
                        }
                    }
                    runCatching { proxy.box.drainAppTrafficDeltaJSON() }
                    runCatching { proxy.box.consumeToolboxTrafficDeltasJSON() }
                    lastAppDrainMs = now
                    TrafficStatsRecorder.onSessionStart()
                    LiveStatsRecorder.started(
                        ActiveOutboundTracker.getActiveLeafNodeDisplay(proxy.profile) ?: proxy.profile.displayName()
                    )
                }
                val historyActive = historyTick == TrafficHistoryGate.Tick.ON
                // Patch 53: skip the core memory/connection queries for the live
                // chart while the screen is off and nothing is flowing.
                if (historyActive && (isInteractive || isForegroundUI || lastActiveTraffic)) {
                    LiveStatsRecorder.record(
                        proxyDown = mainRxRate,
                        proxyUp = mainTxRate,
                        directDown = itemBypass.rxRate,
                        directUp = itemBypass.txRate,
                        box = proxy.box,
                    )
                }

                if (historyActive) {
                    val dProxyRx = if (mainRx >= prevMainRx) mainRx - prevMainRx else 0L
                    val dProxyTx = if (mainTx >= prevMainTx) mainTx - prevMainTx else 0L
                    prevMainRx = mainRx
                    prevMainTx = mainTx

                    val curBypassRx = itemBypass.rx
                    val curBypassTx = itemBypass.tx
                    val dDirectRx = if (curBypassRx >= prevBypassRx) curBypassRx - prevBypassRx else 0L
                    val dDirectTx = if (curBypassTx >= prevBypassTx) curBypassTx - prevBypassTx else 0L
                    prevBypassRx = curBypassRx
                    prevBypassTx = curBypassTx

                    TrafficStatsRecorder.recordTrafficDelta(dProxyRx, dProxyTx, dDirectRx, dDirectTx)

                    val balancerParentIds = balancerMemberMap.keys
                    val memberParentName = HashMap<Long, String>()
                    balancerMemberMap.forEach { (bId, mIds) ->
                        val parentName = currentConfig.trafficMap.values.asSequence()
                            .flatten()
                            .firstOrNull { it.id == bId }
                            ?.displayName()
                            .orEmpty()
                        if (parentName.isNotBlank()) {
                            for (mId in mIds) {
                                if (mId != bId && mId !in balancerParentIds) {
                                    memberParentName[mId] = parentName
                                }
                            }
                        }
                    }

                    idMap.forEach { (id, item) ->
                        if (id > 0L) {
                            val (targetRx, targetTx) = historyTargetsOf(id, item, balancerMemberMap, balancerParentIds)
                            val prev = prevProfileBytes[id]
                            val dRx = if (prev == null) targetRx else if (targetRx >= prev.first) targetRx - prev.first else 0L
                            val dTx = if (prev == null) targetTx else if (targetTx >= prev.second) targetTx - prev.second else 0L
                            prevProfileBytes[id] = targetRx to targetTx
                            if (dRx > 0L || dTx > 0L) {
                                val meta = profileMetaCache.getOrPut(id) {
                                    val cachedEnt = currentConfig.trafficMap.values.asSequence()
                                        .flatten()
                                        .firstOrNull { it.id == id }
                                        ?: SagerDatabase.proxyDao.getById(id)
                                    val baseType = cachedEnt?.displayType().orEmpty()
                                    val parentName = memberParentName[id]
                                    val displayTypeWithParent = when {
                                        !parentName.isNullOrBlank() && baseType.isNotBlank() -> "$baseType · $parentName"
                                        !parentName.isNullOrBlank() -> parentName
                                        else -> baseType
                                    }
                                    cachedEnt?.displayName().orEmpty() to displayTypeWithParent
                                }
                                TrafficStatsRecorder.recordProfileDelta(id, meta.first, meta.second, dRx, dTx)
                            }
                        }
                    }

                    if (now - lastAppDrainMs >= appDrainIntervalMs) {
                        lastAppDrainMs = now
                        runCatching {
                            proxy.box.drainAppTrafficDeltaJSON()
                        }.getOrNull()?.let { json ->
                            TrafficStatsRecorder.recordAppDeltasJson(json)
                        }
                    }
                    TrafficStatsRecorder.flushToDb(force = false, intervalMs = statsFlushIntervalMs)
                } // 补丁 57：historyActive

                if (profileTrafficStatistics && now - lastFlushTime >= profileFlushIntervalMs) {
                    lastFlushTime = now
                    idMap.forEach { (id, item) ->
                        if (id > 0L && (item.rx != item.lastSavedRx || item.tx != item.lastSavedTx)) {
                            ProfileManager.updateTraffic(id, item.rx, item.tx)
                            item.lastSavedRx = item.rx
                            item.lastSavedTx = item.tx
                        }
                    }
                }

                val trafficUpdates = arrayListOf<TrafficData>()
                if (profileTrafficStatistics) {
                    idMap.forEach { (id, item) ->
                        if (id > 0L && (item.hasTrafficDelta || (becameForeground && (item.rx + item.tx > 0L)))) {
                            trafficUpdates.add(TrafficData(id = id, rx = item.rx, tx = item.tx))
                        }
                    }
                }
                // 真正在跑流量的节点 + 补丁 34 路由节点健康的各节点累计收发字节；
                // 补丁 57：与流量图表开关无关，每轮都生成
                val healthInputs = TrafficLoopHealthInputs.build(idMap)
                val transmittingIds = healthInputs.transmittingIds
                val routeTrafficTotals = healthInputs.routeTrafficTotals
                val loopSnapshot = LoopSnapshot(
                    speed = SpeedDisplayData(
                        mainTxRate,
                        mainRxRate,
                        if (showDirectSpeed) itemBypass.txRate else 0L,
                        if (showDirectSpeed) itemBypass.rxRate else 0L,
                        mainTx,
                        mainRx
                    ),
                    trafficUpdates = trafficUpdates,
                    transmittingIds = transmittingIds,
                    routeTrafficTotals = routeTrafficTotals,
                )
                if (data.state == BaseService.State.Connected && data.binder.hasForegroundCallback()) {
                    data.binder.broadcast { callback ->
                        if (data.binder.callbackIdOf(callback) ==
                            SagerConnection.CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND
                        ) {
                            callback.cbSpeedUpdate(loopSnapshot.speed)
                            if (loopSnapshot.trafficUpdates.isNotEmpty()) {
                                loopSnapshot.trafficUpdates.chunked(TRAFFIC_BATCH_SIZE).forEach {
                                    callback.cbTrafficUpdate(TrafficDataBatch(ArrayList(it)))
                                }
                            }
                        }
                    }
                }
                val prevLeafId = ActiveOutboundTracker.activeLeafProfileId
                val prevLeafName = ActiveOutboundTracker.activeLeafProfileName
                if (ActiveOutboundTracker.checkAndUpdate(data)) {
                    LandingIpManager.clearCache()
                    val leafName = ActiveOutboundTracker.getActiveLeafNodeDisplay(proxy.profile)
                        ?: proxy.profile.displayName()
                    if (!historyActive) {
                        // 补丁 57：流量图表关闭，不记切换标记
                    } else if (prevLeafId <= 0L && proxy.profile.type == ProxyEntity.TYPE_BALANCER) {
                        LiveStatsRecorder.updateCurrentLeafOnInit(proxy.profile.displayName(), leafName)
                    } else {
                        LiveStatsRecorder.switched(toName = leafName, fromName = prevLeafName)
                    }
                    val newTitle = ActiveOutboundTracker.formatNotificationTitle(proxy.profile)
                    proxy.displayProfileName = newTitle
                    data.notification?.refresh(newTitle)
                    data.binder.broadcastSelectorUpdate(proxy.profile.id)
                }
                loopSnapshot
            }
            if (snapshot == null) {
                delay(if (isForegroundUI) baseDelayMs else 3000L)
                continue
            }
            currentCoroutineContext().ensureActive()

            lastSpeedSnapshot = snapshot.speed

            // 路由节点后台巡检：复用这个既有循环的节奏，不额外唤醒
            RouteNodeHealth.onServiceLoopTick(
                interactive = isInteractive,
                trafficTotals = snapshot.routeTrafficTotals,
            )

            // ServiceNotification: Only post if screen is interactive (saves CPU wakeups while screen is off)
            data.notification?.apply {
                if (listenPostSpeed && isInteractive) {
                    postNotificationSpeedUpdate(snapshot.speed)
                }
            }

            // Background low-power battery optimization:
            // Avoid periodic forced GC which causes CPU page faults and prevents deep sleep.
            // When screen is off, suspend polling up to 5 minutes to let SoC enter Doze/C-states;
            // when screen turns on, triggerWakeup() wakes this coroutine immediately.
            // Patch 53: without the wake lock, a live notification backs off to 15 s
            // while no traffic flows and the no-notification background tier is 30 s.
            val performance = performanceModeCached
            val nextDelay = when {
                isForegroundUI -> baseDelayMs
                !isInteractive -> if (performance) 60000L else 300000L
                data.notification?.listenPostSpeed == true -> when {
                    performance -> 3000L
                    wakeLockEnabled || lastActiveTraffic -> 6000L
                    else -> 15000L
                }
                else -> when {
                    performance -> 5000L
                    wakeLockEnabled -> 15000L
                    else -> 30000L
                }
            }
            lastDelayMs = nextDelay
            withTimeoutOrNull(nextDelay) {
                val deferred = CompletableDeferred<Unit>().also { wakeupSignal = it }
                try {
                    deferred.await()
                } finally {
                    wakeupSignal = null
                }
            }
        }
    }
}
