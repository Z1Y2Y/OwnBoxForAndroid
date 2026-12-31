package io.nekohasekai.sagernet.bg.proto

import io.nekohasekai.sagernet.fmt.ConfigBuildResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 补丁 60（上游 .89 da293490，只取选择器启动同步部分；隐藏卡片流量开关未移植）。 */
class SelectorStartupSyncTest {

    private fun repoFile(relative: String): File {
        val candidates = listOf(
            File(relative),
            File("../$relative"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relative from ${File(".").absolutePath}")
    }

    private fun buildConfigResult(
        selectorGroupId: Long,
        profileTagMap: Map<Long, String>,
    ): ConfigBuildResult = ConfigBuildResult(
        config = "{}",
        externalIndex = emptyList(),
        mainEntId = 1L,
        trafficMap = emptyMap(),
        profileTagMap = profileTagMap,
        selectorGroupId = selectorGroupId,
    )

    @Test
    fun resolveInitialSelectorTagReturnsTagOnlyForActiveSelectorGroups() {
        val selectorCfg = buildConfigResult(
            selectorGroupId = 5L,
            profileTagMap = mapOf(204L to "HK-ali157svip", 205L to "   "),
        )
        assertEquals("HK-ali157svip", resolveInitialSelectorTag(selectorCfg, 204L))
        assertNull(resolveInitialSelectorTag(selectorCfg, 999L))
        assertNull(resolveInitialSelectorTag(selectorCfg, 205L))

        val ungroupedSelectorCfg = buildConfigResult(
            selectorGroupId = 0L,
            profileTagMap = mapOf(12L to "SG-01"),
        )
        assertEquals("SG-01", resolveInitialSelectorTag(ungroupedSelectorCfg, 12L))

        val nonSelectorCfg = buildConfigResult(
            selectorGroupId = -1L,
            profileTagMap = mapOf(204L to "HK-ali157svip"),
        )
        assertNull(resolveInitialSelectorTag(nonSelectorCfg, 204L))
    }

    @Test
    fun launchSyncsSelectorBeforeAdaptersAndNativeCallbackGuardsActiveProfile() {
        val boxInstance = repoFile("app/src/main/java/io/nekohasekai/sagernet/bg/proto/BoxInstance.kt").readText()
        val launchBlock = boxInstance.substringAfter("\n    override fun launch() {")
            .substringBefore("\n    override fun close() {")
        val startIdx = launchBlock.indexOf("box.start()")
        val syncIdx = launchBlock.indexOf("syncInitialSelectorSelection()")
        val awgIdx = launchBlock.indexOf("amneziaWGAdapters.values.forEach")
        val pinIdx = launchBlock.indexOf("StrategySnapshotHelper.applyPersistedPin(this)")
        assertTrue(startIdx in 0 until syncIdx)
        assertTrue(syncIdx < awgIdx)
        assertTrue(syncIdx < pinIdx)

        val syncBlock = boxInstance.substringAfter("private fun syncInitialSelectorSelection()")
            .substringBefore("internal fun resolveInitialSelectorTag")
        assertTrue(syncBlock.contains("resolveInitialSelectorTag(config, profile.id)"))
        assertTrue(syncBlock.contains("box.selectOutbound(expectedTag)"))

        val nativeIface = repoFile("app/src/main/java/moe/matsuri/nb4a/NativeInterface.kt").readText()
        val callbackBlock = nativeIface.substringAfter("override fun selector_OnProxySelected(")
            .substringBefore("private fun Iterable<String>.toStringIterator")
        assertTrue(callbackBlock.contains("if (data.proxy?.profile?.id == id)"))
        assertFalse(callbackBlock.contains("if (data.proxy?.profile?.id == id && DataStore.currentProfile == id && DataStore.selectedProxy == id)"))
    }
}
