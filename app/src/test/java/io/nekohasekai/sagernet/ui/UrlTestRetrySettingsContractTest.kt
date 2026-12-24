package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class UrlTestRetrySettingsContractTest {

    @Test
    fun retryDefaultsMatchTheSettledSpecification() {
        val defaults = stringResources("src/main/res/values/test_settings_defaults.xml")
        assertEquals("true", defaults["default_connection_test_retry_enabled"])
        assertEquals("2", defaults["default_connection_test_retry_concurrent"])
        assertEquals("10", defaults["default_connection_test_retry_max_count"])
        assertEquals("30", defaults["default_connection_test_retry_fail_percent"])
    }

    @Test
    fun urlTestDialogContainsRetrySectionHiddenByDefault() {
        val layout = sourceFile("src/main/res/layout/layout_urltest_preference_dialog.xml").readText()
        val requiredIds = listOf(
            "retry_layout",
            "switch_retry_enabled",
            "retry_fields_layout",
            "edit_retry_concurrent",
            "edit_retry_max_count",
            "edit_retry_fail_percent",
        )
        requiredIds.forEach { id ->
            assertTrue("missing $id in URL test dialog layout", layout.contains("@+id/$id"))
        }
        val retryStart = layout.indexOf("@+id/retry_layout")
        val retryTagEnd = layout.indexOf(">", retryStart)
        assertTrue(retryStart >= 0 && retryTagEnd > retryStart)
        assertTrue(
            "retry section must stay gone for other preferences sharing the layout",
            layout.substring(retryStart, retryTagEnd).contains("android:visibility=\"gone\""),
        )
    }

    @Test
    fun retrySettingsAreWiredIntoPreferenceDataStoreAndUrlTest() {
        val preference = sourceFile("src/main/java/moe/matsuri/nb4a/ui/UrlTestPreference.kt").readText()
        val fragment = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt").readText()
        val dataStore = sourceFile("src/main/java/io/nekohasekai/sagernet/database/DataStore.kt").readText()
        val constants = sourceFile("src/main/java/io/nekohasekai/sagernet/Constants.kt").readText()

        assertTrue(preference.contains("DataStore.connectionTestRetryEnabled"))
        assertTrue(preference.contains("normalizeUrlTestRetryConcurrent("))
        assertTrue(preference.contains("normalizeUrlTestRetryMaxCount("))
        assertTrue(preference.contains("normalizeUrlTestRetryFailPercent("))
        assertTrue(preference.contains("setRetryFieldsEnabled(checked)"))

        listOf(
            "connectionTestRetryEnabled",
            "connectionTestRetryConcurrent",
            "connectionTestRetryMaxCount",
            "connectionTestRetryFailPercent",
        ).forEach { key ->
            assertTrue("Constants.kt missing $key", constants.contains(key))
            assertTrue("DataStore.kt missing $key", dataStore.contains(key))
        }
        listOf(
            "default_connection_test_retry_enabled",
            "default_connection_test_retry_concurrent",
            "default_connection_test_retry_max_count",
            "default_connection_test_retry_fail_percent",
        ).forEach { resource ->
            assertTrue("DataStore.kt must read $resource", dataStore.contains("R.string.$resource"))
        }

        val urlTest = fragment
            .substringAfter("fun urlTest(targetProfileIds:")
            .substringBefore("fun tcpPingTest(")
        // Round one stays at the original full concurrency.
        assertTrue(urlTest.contains("repeat(DataStore.connectionTestConcurrent)"))
        assertTrue(urlTest.contains("planUrlTestRetry("))
        assertTrue(urlTest.contains("else if (profile.status == 3)"))
        assertTrue(urlTest.contains("minOf(retryConcurrency, retryCandidates.size)"))
        assertTrue(urlTest.contains("test.updateRetry(profile)"))
        assertTrue(urlTest.contains("test.beginRetry(retryCandidates.size)"))
        assertFalse("PluginNotFound (status 2) must not enter the retry queue", urlTest.contains("else if (profile.status == 2)"))
    }

    @Test
    fun retryLabelsExistInAllSpecificallyUpdatedLocales() {
        val requiredKeys = listOf(
            "connection_test_retry_section",
            "connection_test_retry_enabled",
            "connection_test_retry_concurrent",
            "connection_test_retry_max_count",
            "connection_test_retry_fail_percent",
            "connection_test_retry_progress",
        )
        listOf(
            "src/main/res/values/strings.xml",
            "src/main/res/values-zh-rCN/strings.xml",
            "src/main/res/values-zh-rTW/strings.xml",
        ).forEach { path ->
            val xml = sourceFile(path).readText()
            requiredKeys.forEach { key ->
                assertTrue("$path missing $key", xml.contains("name=\"$key\""))
            }
        }
    }

    private fun stringResources(relative: String): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(sourceFile(relative))
        val strings = document.getElementsByTagName("string")
        return buildMap {
            for (index in 0 until strings.length) {
                val node = strings.item(index)
                put(node.attributes.getNamedItem("name").nodeValue, node.textContent.trim())
            }
        }
    }

    private fun sourceFile(relative: String): File {
        return sequenceOf(File(relative), File("app", relative), File("../app", relative))
            .firstOrNull(File::isFile)
            ?: error("Cannot locate project file: $relative")
    }
}
