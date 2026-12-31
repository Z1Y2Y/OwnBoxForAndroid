package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.route.RouteNodeTrafficWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 补丁 57：关闭「启用流量图表」只停流量历史；
 * 路由/主节点健康（补丁 34/36/56）每轮仍要拿到各节点累计收发字节。
 */
class TrafficChartsToggleHealthTest {

    private fun source(relative: String): String =
        sequenceOf(File(relative), File("app", relative), File("../app", relative))
            .firstOrNull { it.exists() }?.readText()
            ?: error("Could not locate $relative from ${File(".").absolutePath}")

    @Test
    fun gateTransitions_clearOnceWhenDisabled_rebaselineOnceWhenReEnabled() {
        val gate = TrafficHistoryGate(initialEnabled = true)
        assertEquals(TrafficHistoryGate.Tick.ON, gate.beginTick())
        assertFalse(gate.setEnabled(true)) // unchanged
        assertTrue(gate.setEnabled(false))
        assertFalse(gate.enabled)
        assertEquals(TrafficHistoryGate.Tick.CLEAR, gate.beginTick())
        assertEquals(TrafficHistoryGate.Tick.OFF, gate.beginTick())
        assertEquals(TrafficHistoryGate.Tick.OFF, gate.beginTick())
        assertTrue(gate.setEnabled(true))
        assertEquals(TrafficHistoryGate.Tick.REBASELINE, gate.beginTick())
        assertEquals(TrafficHistoryGate.Tick.ON, gate.beginTick())

        // off → on → off before the loop ticks: the last choice wins
        gate.setEnabled(false)
        gate.setEnabled(true)
        gate.setEnabled(false)
        assertEquals(TrafficHistoryGate.Tick.CLEAR, gate.beginTick())

        val startsOff = TrafficHistoryGate(initialEnabled = false)
        assertEquals(TrafficHistoryGate.Tick.OFF, startsOff.beginTick())
    }

    @Test
    fun routeAndMainNodeHealthStillReceiveTrafficTotalsWithChartsDisabled() {
        val gate = TrafficHistoryGate(initialEnabled = false)
        val watch = RouteNodeTrafficWatch()
        val busy = TrafficUpdater.TrafficLooperData(tag = "proxy")
        val stalled = TrafficUpdater.TrafficLooperData(tag = "route-node")
        val bypass = TrafficUpdater.TrafficLooperData(tag = "bypass")
        val items = linkedMapOf(-1L to bypass, 11L to busy, 22L to stalled)

        var now = 0L
        repeat(8) { tick ->
            // the loop applies byte deltas every tick, whatever the chart switch says
            busy.tx += 2_000L
            busy.rx += 50_000L
            busy.hasTrafficDelta = true
            stalled.tx += 2_000L // sends, never receives
            stalled.hasTrafficDelta = true
            assertEquals(TrafficHistoryGate.Tick.OFF, gate.beginTick())
            val inputs = TrafficLoopHealthInputs.build(items)
            assertEquals(setOf(11L, 22L), inputs.routeTrafficTotals.keys)
            assertEquals(listOf(11L, 22L), inputs.transmittingIds)
            assertEquals(busy.tx, inputs.routeTrafficTotals.getValue(11L)[0])
            assertEquals(busy.rx, inputs.routeTrafficTotals.getValue(11L)[1])
            watch.update(now, inputs.routeTrafficTotals)
            if (tick < 7) now += 6_000L
        }
        // main node with replies is healthy; the route node with tx but no rx is detected
        assertTrue(watch.hadRxWithin(11L, now, 10_000L))
        assertFalse(watch.hadRxWithin(22L, now, 60_000L))
        assertTrue(watch.isStalled(22L, now, 15_000L))
    }

    @Test
    fun trafficLooperKeepsHealthCountersAndSpeedOutsideTheHistoryGate() {
        val looper = source("src/main/java/io/nekohasekai/sagernet/bg/proto/TrafficLooper.kt")
        val loop = looper.substringAfter("private suspend fun loop()")
        val updateAll = loop.indexOf("trafficUpdater!!.updateAll()")
        val gateTick = loop.indexOf("historyGate.beginTick()")
        val historyEnd = loop.indexOf("} // 补丁 57：historyActive")
        val healthBuild = loop.indexOf("TrafficLoopHealthInputs.build(idMap)")
        val tracker = loop.indexOf("ActiveOutboundTracker.checkAndUpdate(data)")
        val routeTick = loop.indexOf("RouteNodeHealth.onServiceLoopTick(")
        val notify = loop.indexOf("postNotificationSpeedUpdate(snapshot.speed)")
        assertTrue(updateAll in 0 until gateTick)
        assertTrue(gateTick in 0 until historyEnd)
        assertTrue(historyEnd in 0 until healthBuild)
        assertTrue(healthBuild < tracker)
        assertTrue(tracker < routeTick)
        assertTrue(routeTick < notify)
        // route totals and per-node persistence are not gated by the chart switch
        val afterHistory = loop.substring(historyEnd, notify)
        assertFalse(afterHistory.contains("if (historyActive) {"))
        assertTrue(afterHistory.contains("ProfileManager.updateTraffic(id, item.rx, item.tx)"))
        assertTrue(afterHistory.contains("trafficTotals = snapshot.routeTrafficTotals"))
        // history writers only run while the switch is on
        val historyBlock = loop.substring(gateTick, historyEnd)
        assertTrue(historyBlock.contains("if (historyActive) {"))
        assertTrue(historyBlock.contains("TrafficStatsRecorder.recordTrafficDelta("))
        assertTrue(historyBlock.contains("TrafficStatsRecorder.flushToDb(force = false"))
        assertTrue(historyBlock.contains("if (historyActive && (isInteractive || isForegroundUI || lastActiveTraffic))"))
        assertEquals(1, Regex("LiveStatsRecorder\\.record\\(").findAll(loop).count())

        val service = source("src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt")
        assertTrue(service.contains("addAction(Action.SWITCH_TRAFFIC_HISTORY)"))
        assertTrue(service.contains("looper.updateTrafficHistoryEnabled(enabled)"))
        val main = source("src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt")
        assertTrue(main.contains("navigation.menu.findItem(R.id.nav_live_graphs)?.isVisible = trafficCharts"))
        val xml = source("src/main/res/xml/settings_advanced.xml")
        assertTrue(xml.contains("app:key=\"trafficHistoryEnabled\""))
    }
}
