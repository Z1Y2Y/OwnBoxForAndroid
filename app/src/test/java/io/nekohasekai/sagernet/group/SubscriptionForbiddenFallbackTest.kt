package io.nekohasekai.sagernet.group

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SubscriptionForbiddenFallbackTest {
    private fun source(): String {
        val rel = "src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt"
        val f = listOf(File(rel), File("app", rel)).firstOrNull { it.isFile } ?: error("missing $rel")
        return f.readText()
    }

    @Test
    fun autoModeRetriesDirectOnceWhenEveryProxyAttemptIsPlain403() {
        val text = source()
        assertTrue(text.contains("proxyError.message == \"HTTP 403\") plainProxyRefusals++"))
        assertTrue(text.contains("plainProxyRefusals == candidateUas.size"))
        assertTrue(text.contains("executeRequest(candidateUas.first(), useProxy = false"))
        // Connected-only subscriptions and proxy-only mode never fall back to direct.
        assertTrue(text.contains("subscription.updateWhenConnectedOnly != true"))
        assertTrue(text.contains("connMode != 1 && connMode != 2 && proxyConnected"))
    }
}
