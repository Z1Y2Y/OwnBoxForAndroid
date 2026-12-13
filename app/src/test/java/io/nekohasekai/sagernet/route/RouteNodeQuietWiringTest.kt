package io.nekohasekai.sagernet.route

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for 26.12.12.1 (补丁 36) — “改规则时别打断我”。
 *
 * 用户的原话：点开失效规则改一条、返回后又重新测了一遍，没改好的那些失败行消失了，想改就得等
 * 它再测完。根因有三处纯装配问题，逻辑本身在 [RouteNodeHealthTest] 里单测：
 *  - 保存/删除规则都会 `reloadService()`，服务回到 `Connected` 时被当成“新连接”：作废全部
 *    结果、清掉提醒、重新测一遍；
 *  - 路由页/编辑页里还会弹模态详情框、后台还会发系统通知；
 *  - 后台探测单次超时仍取设置里的 1 秒下限，流量异常门槛仍是 15 秒/2KB。
 *
 * 这些都在 Android 生命周期与跨进程 KV 里，JVM 单测跑不到，所以用源码契约钉住。
 */
class RouteNodeQuietWiringTest {

    private fun resolveSourceFile(relativeFromApp: String): File {
        val direct = File(relativeFromApp)
        if (direct.isFile) return direct
        val fromRoot = File("app", relativeFromApp)
        if (fromRoot.isFile) return fromRoot
        error("Unable to locate source file: $relativeFromApp (cwd=${File(".").absolutePath})")
    }

    private fun source(relativeFromApp: String): String =
        resolveSourceFile(relativeFromApp).readText()

    @Test
    fun serviceConnectedKeepsResultsForRuleReloads() {
        val text = source("src/main/java/io/nekohasekai/sagernet/bg/BaseService.kt")

        val guard = text.indexOf("DataStore.isRouteNodeRuleReloadRecent()")
        assertTrue("BaseService must check the rule-reload marker on Connected", guard >= 0)
        val epoch = text.indexOf("DataStore.beginRouteNodeEpoch()", guard)
        assertTrue("Expected beginRouteNodeEpoch after the guard", epoch > guard)
        val between = text.substring(guard, epoch)
        assertTrue(
            "beginRouteNodeEpoch must sit in the else branch (rule reload keeps the epoch): $between",
            between.contains("else {")
        )
        // 失败状态还要原样保留：清提醒、换网络起点也只能在 else 里
        val clear = text.indexOf("RouteNodeHealth.clearAlerted()", guard)
        assertTrue(clear in (epoch + 1)..(epoch + 400))
        val epochAdvance = text.indexOf("RouteNodeHealth.onNetworkEpoch()", guard)
        assertTrue(epochAdvance in (clear + 1)..(clear + 400))
        // 用户真的断开时标记作废，别让标记跨到下一次手动连接
        assertTrue(
            "BaseService must drop the marker when the user really disconnects",
            text.contains("DataStore.clearRouteNodeRuleReload()")
        )
    }

    @Test
    fun routePageStaysSilentWhileEditing() {
        val fragment = source("src/main/java/io/nekohasekai/sagernet/ui/RouteFragment.kt")

        assertFalse(
            "RouteFragment must not show the modal health dialog any more",
            fragment.contains("showHealthDialog(") || fragment.contains("suppressHealthDialogOnce")
        )
        assertTrue(fragment.contains("DataStore.beginRouteNodeQuiet()"))
        assertTrue(fragment.contains("DataStore.endRouteNodeQuiet()"))
        // 规则变更引起的重载要打标记
        assertTrue(fragment.contains("DataStore.markRouteNodeRuleReload()"))

        val editor = source("src/main/java/io/nekohasekai/sagernet/ui/RouteSettingsActivity.kt")
        assertTrue(editor.contains("DataStore.beginRouteNodeQuiet()"))
        assertTrue(editor.contains("DataStore.endRouteNodeQuiet()"))
        assertTrue(editor.contains("DataStore.markRouteNodeRuleReload()"))
    }

    @Test
    fun mainActivityDoesNotRetestOnRuleReload() {
        val text = source("src/main/java/io/nekohasekai/sagernet/ui/MainActivity.kt")

        val call = text.indexOf("scheduleRouteNodeCheckAfterConnect()")
        assertTrue(call >= 0)
        val guard = text.lastIndexOf("DataStore.isRouteNodeRuleReloadRecent()", call)
        assertTrue("scheduleRouteNodeCheckAfterConnect must be gated by the rule-reload marker", guard >= 0)
        assertTrue(text.substring(guard, call).contains("if (!DataStore.isRouteNodeRuleReloadRecent())"))
    }

    @Test
    fun healthProbeUsesQuietGateGraceAndEightSecondFloor() {
        val text = source("src/main/java/io/nekohasekai/sagernet/route/RouteNodeHealth.kt")

        // 通知前先看“用户是不是正停在路由页/编辑页”
        val notify = text.indexOf("private fun maybeNotify(")
        assertTrue(notify >= 0)
        val quiet = text.indexOf("DataStore.isRouteNodeQuiet()", notify)
        assertTrue("maybeNotify must honour the quiet marker", quiet in (notify + 1)..(notify + 600))

        // 确认失败后先等 30 秒，并给真实流量恢复一次机会
        val grace = text.indexOf("private fun scheduleFailureNotification(")
        assertTrue(grace >= 0)
        val body = text.substring(grace, minOf(text.length, grace + 2_000))
        assertTrue(body.contains("ROUTE_NODE_NOTIFY_GRACE_MS"))
        assertTrue(body.contains("trafficWatch.hadRxWithin"))
        assertTrue(body.contains("DataStore.isRouteNodeQuiet()"))
        assertTrue(
            "check() must schedule the delayed notification instead of notifying at once",
            text.contains("scheduleFailureNotification(appContext, toNotify)")
        )

        // 后台探测超时下限 8 秒
        assertTrue(text.contains("routeNodeProbeTimeoutMs("))
        assertTrue(text.contains("background = notifyWhenFailing"))

        // 主代理是策略组时也要有对照
        assertTrue(text.contains("routeNodeControlProfileId("))
        assertTrue(text.contains("DataStore.activeLeafProfileId"))
    }
}
