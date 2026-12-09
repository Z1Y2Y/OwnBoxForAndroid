package io.nekohasekai.sagernet.fmt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard for the top lightning URL test failing on IPv6 nodes (26.12.1.13).
 *
 * `buildConfig(profile, forTest = true)` runs in the `:main` process (ConfigurationFragment URL
 * test and RouteNodeHealth). Go's `policyIPv6Mode` / `directNetworkHasPublicIPv6` are per-process
 * globals: skipping `Libcore.setDirectIPv6Policy` for test instances left `policyIPv6Mode` at its
 * zero value (IPv6ModeDisable), so `direct_ipv6_guard` dropped every AAAA answer on `dns-direct`
 * and an IPv6-only node domain never resolved — while the same node handshakes and browses fine
 * from `:bg` with the real config.
 */
class DirectIpv6PolicyWiringTest {

    private fun resolveSourceFile(relativeFromApp: String): File {
        val direct = File(relativeFromApp)
        if (direct.isFile) return direct
        val fromRoot = File("app", relativeFromApp)
        if (fromRoot.isFile) return fromRoot
        error("Unable to locate source file: $relativeFromApp (cwd=${File(".").absolutePath})")
    }

    @Test
    fun directIpv6PolicyIsSyncedForTestInstancesToo() {
        val text = resolveSourceFile(
            "src/main/java/io/nekohasekai/sagernet/fmt/ConfigBuilder.kt"
        ).readText()

        val syncIdx = text.indexOf("Libcore.setDirectIPv6Policy")
        assertTrue("Expected Libcore.setDirectIPv6Policy call in ConfigBuilder.kt", syncIdx >= 0)
        val strategyIdx = text.lastIndexOf("val rawDirectDomainStrategy", syncIdx)
        assertTrue("Expected the policy sync right after rawDirectDomainStrategy", strategyIdx >= 0)
        val before = text.substring(strategyIdx, syncIdx)
        assertTrue(
            "The direct-IPv6 policy sync must not be skipped for forTest instances",
            !before.contains("!forTest && !forExport"),
        )
        assertTrue(
            "The direct-IPv6 policy sync must still be skipped for forExport",
            before.contains("if (!forExport) {"),
        )
        assertTrue(
            "The detector state must be synced next to the policy so AAAA suppression is accurate",
            text.substring(syncIdx, minOf(text.length, syncIdx + 400))
                .contains("NetworkIPv6Detector.syncToCore()"),
        )
    }

    @Test
    fun physicalNetworkDetectionFallsBackToScanningAllNetworks() {
        val text = resolveSourceFile(
            "src/main/java/io/nekohasekai/sagernet/utils/NetworkIPv6Detector.kt"
        ).readText()

        assertTrue(
            "inspectDefaultPhysicalNetwork must fall back to cm.allNetworks when the underlying " +
                    "network is missing or is the VPN itself",
            text.contains("cm.allNetworks"),
        )
        assertTrue(
            "The scan must prefer validated physical networks",
            text.contains("NET_CAPABILITY_VALIDATED"),
        )
        assertFalse(
            "The VPN network itself must never be inspected as the physical network",
            text.contains("cm.activeNetwork"),
        )
    }
}
