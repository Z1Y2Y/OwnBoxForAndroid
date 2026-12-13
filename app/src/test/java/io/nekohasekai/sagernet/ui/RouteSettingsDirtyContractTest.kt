package io.nekohasekai.sagernet.ui

import io.nekohasekai.sagernet.database.RuleEntity
import io.nekohasekai.sagernet.ui.route.RouteDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 26.12.12.1：点进路由编辑页不做任何修改直接返回时，不应再提示“是否保存修改”。
 */
class RouteSettingsDirtyContractTest {

    private fun rule() = RuleEntity(
        name = "Example rule",
        config = """{"domain_suffix":["example.com"],"action":"route","no_drop":true}""",
        domains = "a.example",
        ip = "10.0.0.0/8",
        port = "443",
        sourcePort = "1000:2000",
        network = "tcp",
        source = "192.168.0.0/16",
        protocol = "tls",
        ruleset = "local:geosite.json",
        outbound = 42L,
        packages = setOf("com.example.b", "com.example.a"),
    )

    @Test
    fun reloadingTheSameRuleDoesNotLookEdited() {
        val original = rule()
        // 打开编辑页 = 把同一份规则重新灌进 DataStore 再读回来：签名必须一样
        val reloaded = original.copy(packages = setOf("com.example.a", "com.example.b"))
        assertEquals(RouteDraft.signature(original), RouteDraft.signature(reloaded))
    }

    @Test
    fun everySavedFieldIsPartOfTheSignature() {
        val base = RouteDraft.signature(rule())
        val changed = listOf(
            rule().copy(name = "renamed"),
            rule().copy(config = """{"domain_suffix":["other.example"]}"""),
            rule().copy(domains = "b.example"),
            rule().copy(ip = "10.1.0.0/16"),
            rule().copy(port = "8443"),
            rule().copy(sourcePort = "2000:3000"),
            rule().copy(network = "udp"),
            rule().copy(source = "172.16.0.0/12"),
            rule().copy(protocol = "quic"),
            rule().copy(ruleset = "local:other.json"),
            rule().copy(outbound = -1L),
            rule().copy(packages = setOf("com.example.a")),
        )
        changed.forEach { edited ->
            assertNotEquals(RouteDraft.signature(edited), base)
        }
    }

    @Test
    fun ruleMirrorPreferencesNeverWriteToThePreferenceStore() {
        val xml = File("src/main/res/xml/route_preferences.xml")
        assertTrue("route_preferences.xml not found", xml.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml)
        val elements = doc.getElementsByTagName("*")
        var mirrors = 0
        for (index in 0 until elements.length) {
            val element = elements.item(index)
            // 分类条目不保存任何值
            if (element.nodeName.endsWith("PreferenceCategory")) continue
            val attributes = element.attributes
            var key: String? = null
            var persistent: String? = null
            for (attributeIndex in 0 until attributes.length) {
                val attribute = attributes.item(attributeIndex)
                val name = attribute.localName ?: attribute.nodeName.substringAfterLast(':')
                when (name) {
                    "key" -> key = attribute.nodeValue
                    "persistent" -> persistent = attribute.nodeValue
                }
            }
            val name = key ?: continue
            if (!name.startsWith("rr_")) continue
            mirrors++
            assertEquals(
                "$name 是规则 JSON 的界面映射，回填显示值时不能写缓存库",
                "false",
                persistent,
            )
        }
        assertTrue("route_preferences.xml 里没有找到 rr_* 控件", mirrors >= 20)
    }

    @Test
    fun unsavedPromptComparesSavedFieldsInsteadOfTheSharedDirtyFlag() {
        val source = source("main/java/io/nekohasekai/sagernet/ui/RouteSettingsActivity.kt")
        val needSave = source
            .substringAfter("fun needSave(): Boolean")
            .substringBefore("fun PreferenceFragmentCompat.createPreferences")
        assertTrue(needSave.contains("prefillPending"))
        assertTrue(needSave.contains("draftBaseline"))
        assertTrue(needSave.contains("currentDraftSignature()"))
        assertTrue(
            "快照要基于会被保存的字段",
            source.contains("RouteDraft.signature(RuleEntity().also { it.serialize() })"),
        )

        val createPreferences = source
            .substringAfter("fun PreferenceFragmentCompat.createPreferences")
            .substringBefore("override fun onResume()")
        assertTrue(
            "基线要在控件回填完成后才记录",
            createPreferences.indexOf("RouteRulePreferences(this).also { it.bind() }") <
                createPreferences.indexOf("draftBaseline = currentDraftSignature()"),
        )
        assertTrue(source.contains("onSaveInstanceState"))
        assertTrue(source.contains("STATE_DRAFT_BASELINE"))
        assertTrue(
            "rr_* 回填写库要被忽略（防御性兜底）",
            source.contains("key.startsWith(RouteRulePreferences.KEY_PREFIX)"),
        )
    }

    private fun source(relativePath: String): String = File("src/$relativePath").readText()
}
