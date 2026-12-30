package io.nekohasekai.sagernet.group

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Patch 55 (upstream 4e2c061d): loopback subscriptions are fetched locally and directly. */
class SubscriptionLoopbackTest {
    private fun source(rel: String): String {
        val f = listOf(File(rel), File("app", rel)).firstOrNull { it.isFile } ?: error("missing $rel")
        return f.readText()
    }

    @Test
    fun loopbackUrlsAreRecognised() {
        for (url in listOf(
            "http://127.0.0.1:8166/url=https%3A%2F%2Fsub.example.com&hwid=1&ua=Happ%2F4.13.0",
            "http://127.2.3.4:8080/sub",
            "http://localhost:8166/bridge",
            "http://LOCALHOST.:8166/bridge",
            "http://[::1]:8166/bridge",
            "http://[0:0:0:0:0:0:0:1]:8166/bridge",
        )) {
            assertTrue("expected loopback: $url", isLoopbackSubscriptionUrl(url))
        }
        for (url in listOf(
            "",
            null,
            "https://127.example.com/sub",
            "https://example.com/127.0.0.1",
            "http://126.0.0.1:8080/sub",
            "http://192.168.1.1:8080/sub",
        )) {
            assertFalse("expected non-loopback: $url", isLoopbackSubscriptionUrl(url))
        }
    }

    @Test
    fun onlyLoopbackBypassesProxyModeAndOthersKeepNoDirectFallbackRules() {
        val raw = source("src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt")
        assertTrue(raw.contains("val connMode = if (loopback) 2 else DataStore.subscriptionUpdateConnectionMode"))
        // Patch 51 rules are unchanged for non-loopback links.
        assertTrue(raw.contains("connMode != 1 && connMode != 2 && proxyConnected"))
        assertTrue(raw.contains("subscription.updateWhenConnectedOnly != true"))

        val group = source("src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt")
        assertTrue(group.contains("if (!loopback && connMode == 1 && !connected)"))
        // "Update only when connected" still asks before updating while disconnected.
        assertTrue(group.contains("|| subscription.updateWhenConnectedOnly) && !connected"))

        val scheduler = source("src/main/java/io/nekohasekai/sagernet/bg/SubscriptionUpdater.kt")
        assertTrue(scheduler.contains("subscriptions.filter { it.subscription?.updateWhenConnectedOnly != true }"))
    }
}
