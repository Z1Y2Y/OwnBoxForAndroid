package io.nekohasekai.sagernet

import io.nekohasekai.sagernet.bg.ServiceNotification
import io.nekohasekai.sagernet.fmt.resolveOutboundTcpKeepAlive
import io.nekohasekai.sagernet.widget.OwnBoxWidgetHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PowerOptimizationHelpersTest {

    private fun repoFile(relative: String): File {
        return sequenceOf(File(relative), File("..", relative))
            .firstOrNull { it.exists() } ?: File(relative)
    }

    @Test
    fun resolveOutboundTcpKeepAlive_tiersByWakeLock() {
        assertEquals("45s" to "30s", resolveOutboundTcpKeepAlive(acquireWakeLock = true))
        assertEquals("180s" to "60s", resolveOutboundTcpKeepAlive(acquireWakeLock = false))
    }

    @Test
    fun shouldNotifyStandard_deduplicatesUnchangedWithinRefreshWindow() {
        val base = ServiceNotification.StandardNotificationRender(
            title = "Node A",
            contentText = "↑ 1.0 KB/s ↓ 2.0 KB/s",
            subText = "↑ 10 MB ↓ 20 MB",
            showDirect = false,
        )
        assertTrue(ServiceNotification.shouldNotifyStandard(null, base, elapsedMs = 0L))
        assertFalse(ServiceNotification.shouldNotifyStandard(base, base.copy(), elapsedMs = 29_999L))
        assertTrue(ServiceNotification.shouldNotifyStandard(base, base.copy(), elapsedMs = 30_000L))
        assertTrue(ServiceNotification.shouldNotifyStandard(base, base.copy(title = "Node B"), elapsedMs = 1_000L))
        assertTrue(ServiceNotification.shouldNotifyStandard(base, base.copy(contentText = "↑ 3.0 KB/s ↓ 2.0 KB/s"), elapsedMs = 1_000L))
        assertTrue(ServiceNotification.shouldNotifyStandard(base, base.copy(subText = "↑ 11 MB ↓ 20 MB"), elapsedMs = 1_000L))
        assertTrue(ServiceNotification.shouldNotifyStandard(base, base.copy(showDirect = true), elapsedMs = 1_000L))
    }

    @Test
    fun shouldNotifyLive_deduplicatesIdenticalRenderedCard() {
        val base = ServiceNotification.LiveNotificationRender(
            title = "Node A",
            collapsed = "2.0 KB/s",
            expandedTitle = "Node A",
            content = "↑ 1.0 KB/s ↓ 2.0 KB/s",
            subText = "JP",
            showCapsule = true,
        )
        assertTrue(ServiceNotification.shouldNotifyLive(null, base))
        assertFalse(ServiceNotification.shouldNotifyLive(base, base.copy()))
        assertTrue(ServiceNotification.shouldNotifyLive(base, base.copy(showCapsule = false)))
        assertTrue(ServiceNotification.shouldNotifyLive(base, base.copy(collapsed = "3.0 KB/s")))
    }

    @Test
    fun shouldUpdateWidgetText_onlyUpdatesWhenRenderedTextChanges() {
        assertTrue(OwnBoxWidgetHelper.shouldUpdateWidgetText(null, null, "↑ 0 B/s ↓ 0 B/s", "0 B"))
        assertFalse(OwnBoxWidgetHelper.shouldUpdateWidgetText("↑ 0 B/s ↓ 0 B/s", "0 B", "↑ 0 B/s ↓ 0 B/s", "0 B"))
        assertTrue(OwnBoxWidgetHelper.shouldUpdateWidgetText("↑ 0 B/s ↓ 0 B/s", "0 B", "↑ 1 KB/s ↓ 0 B/s", "0 B"))
        assertTrue(OwnBoxWidgetHelper.shouldUpdateWidgetText("↑ 0 B/s ↓ 0 B/s", "0 B", "↑ 0 B/s ↓ 0 B/s", "1 KB"))
    }

    @Test
    fun powerOptimizationContracts_preserveStabilityAndFixBinderLeak() {
        val baseService = repoFile("app/src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt").readText()
        val baseServiceCode = baseService.lineSequence()
            .filterNot { it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(baseServiceCode.contains("ConcurrentHashMap<IBinder, Int>()"))
        assertTrue(baseServiceCode.contains("callbackIdMap.put(token, id) == null"))
        assertTrue(baseServiceCode.contains("callbackIdMap.remove(callback.asBinder())"))
        val selectorBlock = baseServiceCode.substringAfter("suspend fun broadcastSelectorUpdate").substringBefore("override fun unregisterCallback")
        assertFalse(selectorBlock.contains("CONNECTION_ID_MAIN_ACTIVITY_BACKGROUND"))
        assertTrue(selectorBlock.contains("CONNECTION_ID_MAIN_ACTIVITY_FOREGROUND"))
        assertTrue(selectorBlock.contains("CONNECTION_ID_TILE"))
        assertTrue(selectorBlock.contains("CONNECTION_ID_STRATEGY_FOREGROUND"))

        // Never close idle connections or pause core on screen-off / Doze.
        assertFalse(baseServiceCode.contains("CloseIdleConnections"))
        assertFalse(baseServiceCode.contains("closeIdleConnections"))
        assertFalse(baseServiceCode.contains("DevicePause()"))
        assertFalse(baseServiceCode.contains("proxy?.box?.sleep()"))

        // Multi-instance invalidation removed from both Room databases.
        val sagerDb = repoFile("app/src/main/java/io/nekohasekai/sagernet/database/SagerDatabase.kt").readText()
        val publicDb = repoFile("app/src/main/java/io/nekohasekai/sagernet/database/preference/PublicDatabase.kt").readText()
        assertFalse(sagerDb.contains("enableMultiInstanceInvalidation"))
        assertFalse(publicDb.contains("enableMultiInstanceInvalidation"))

        // Strategy group probers must not pause on wakeLock or screen-off.
        val autoSelectProbe = repoFile("libcore/protocol/autoselect/probe.go").readText()
        assertFalse(autoSelectProbe.contains("acquireWakeLock"))
        assertFalse(autoSelectProbe.contains("wakeLock"))
        assertFalse(autoSelectProbe.contains("screenOff"))
    }
}
