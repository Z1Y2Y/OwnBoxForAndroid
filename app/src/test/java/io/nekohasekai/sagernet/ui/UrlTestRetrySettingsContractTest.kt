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
            "retry_max_count_hint",
            "retry_fail_percent_hint",
            "retry_scope_note",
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
        assertTrue(
            "only transient status-3 failures enter the retry queue",
            urlTest.contains("isTransientUrlTestError(profile.error)"),
        )
        assertTrue(urlTest.contains("orderUrlTestRetryCandidates("))
        assertTrue("retry only the first N", urlTest.contains(".take(retryPlan.retryCount)"))
        assertTrue(urlTest.contains("minOf(retryConcurrency, retryProfiles.size)"))
        assertTrue(urlTest.contains("test.updateRetry(profile)"))
        assertTrue(urlTest.contains("test.beginRetry(retryProfiles.map { it.id })"))
        assertFalse("PluginNotFound (status 2) must not enter the retry queue", urlTest.contains("else if (profile.status == 2)"))

        // Cancellable pause before the retry pass.
        val delayAt = urlTest.indexOf("delay(UrlTestRetryDefaults.RETRY_DELAY_MS)")
        assertTrue(delayAt >= 0)
        assertTrue(delayAt > urlTest.indexOf("test.beginRetry("))
        assertTrue(delayAt < urlTest.indexOf("repeat(retryWorkers)"))

        // Wait for round-one test instances to close before the delay.
        val drainAt = urlTest.indexOf("TestInstance.liveCount > 0")
        assertTrue(drainAt >= 0)
        assertTrue(urlTest.contains("UrlTestRetryDefaults.INSTANCE_DRAIN_MAX_WAIT_MS"))
        assertTrue(urlTest.contains("delay(UrlTestRetryDefaults.INSTANCE_DRAIN_POLL_MS)"))
        assertTrue(drainAt < delayAt)

        // Retry uses the longer timeout and a second attempt per node.
        assertTrue(urlTest.contains("urlTestRetryTimeoutMillis(DataStore.connectionTestTimeout)"))
        assertTrue(urlTest.contains("UrlTest(targetUrl, service, retryTimeout)"))
        assertTrue(urlTest.contains("maxAttempts = UrlTestRetryDefaults.MAX_ATTEMPTS_PER_NODE"))
    }

    @Test
    fun testInstancesAreCountedUntilClosedAndUrlTestHonoursTimeoutOverride() {
        val instance = sourceFile("src/main/java/io/nekohasekai/sagernet/bg/proto/TestInstance.kt").readText()
        val inc = instance.indexOf("liveInstances.incrementAndGet()")
        val close = instance.indexOf("runCatching { close() }")
        val dec = instance.indexOf("liveInstances.decrementAndGet()")
        assertTrue(inc in 0 until close)
        assertTrue("decrement only after close() finished", dec > close)
        assertTrue(instance.contains("val liveCount: Int"))
        // Upstream f3df457e: the caller is resumed only after the box is closed, so its
        // concurrency slot is not released while the old box is still tearing down.
        val resume = instance.indexOf("c.tryResume(latency)")
        val fail = instance.indexOf("c.tryResumeWithException(error)")
        assertTrue("resume only after close()", resume > dec)
        assertTrue("fail only after close()", fail > dec)

        val urlTest = sourceFile("src/main/java/io/nekohasekai/sagernet/bg/proto/UrlTest.kt").readText()
        assertTrue(urlTest.contains("timeoutOverride: Int? = null"))
        assertTrue(urlTest.contains("timeoutOverride?.takeIf { it > 0 } ?: DataStore.connectionTestTimeout"))
        val total = urlTest.substringAfter("fun totalTimeoutMillis(").substringBefore("\n}")
        assertFalse("totalTimeoutMillis must use the (possibly overridden) timeout", total.contains("DataStore.connectionTestTimeout"))
    }

    @Test
    fun roundOneAndRetryShareOneTestPath() {
        val fragment = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt").readText()
        val shared = fragment
            .substringAfter("private suspend fun runBatchUrlTest(")
            .substringBefore("fun urlTestSingle(")
        listOf(
            "profile.status = 0",
            "withTimeoutOrNull(urlTest.totalTimeoutMillis(profile))",
            "TimeoutException(\"URL test timeout\")",
            "catch (e: PluginManager.PluginNotFoundException)",
            "catch (e: CancellationException)",
            "SagerDatabase.proxyDao.updatePingResult(",
            "DataStore.recordProfileTestTimestamp(profile.id)",
            "OwnBoxWidgetProvider.updateWidgets(",
            "ProfileManager.postUpdate(profile, false)",
            "URLTestTrace \$stage=dispatch",
            "URLTestTrace \$stage=result",
        ).forEach { needle ->
            assertTrue("shared URL test path missing $needle", shared.contains(needle))
        }

        val urlTest = fragment
            .substringAfter("fun urlTest(targetProfileIds:")
            .substringBefore("fun tcpPingTest(")
        assertTrue(urlTest.contains("runBatchUrlTest(urlTest, profile, workerId, \"batch\")"))
        assertTrue(urlTest.contains("urlTest, profile, workerId, \"retry\","))
        assertEquals(
            "neither round should keep its own copy of the test body",
            0,
            Regex("urlTest\\.doTest\\(profile\\)").findAll(urlTest).count(),
        )
    }

    @Test
    fun retryProgressHasItsOwnCounterAndQueuedNodesKeepRoundOneResult() {
        val fragment = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt").readText()
        val dialog = fragment
            .substringAfter("fun beginRetry(")
            .substringBefore("private fun profileLine(")
        // Patch 40: queued nodes keep their failed rank (no status-0 reset in the live order).
        assertFalse(dialog.contains("order.record(it, 0, 0)"))
        // The retry phase announces itself at once, and each retry shows its node when it starts.
        assertTrue(dialog.contains("R.string.connection_test_retry_preparing"))
        assertTrue(dialog.contains("updateNotification(0, retryN, false, \"\$preparing\\n\$detail\")"))
        assertTrue(dialog.contains("fun retryStarted(profile: ProxyEntity)"))
        assertTrue(fragment.contains("test.retryStarted(profile)"))
        assertFalse("retry progress must not jump to proxyN + retryN", dialog.contains("proxyN + retryN"))
    }

    @Test
    fun retryStartOnlyTouchesProgressLineAndKeepsLastResult() {
        val fragment = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt").readText()
        val started = fragment
            .substringAfter("fun retryStarted(profile: ProxyEntity)")
            .substringBefore("fun updateRetry(profile: ProxyEntity)")
        assertFalse("retry start must not overwrite the last result line", started.contains("binding.nowTesting"))
        assertTrue(started.contains("retryDisplay.started("))
        // Progress line is the count only ("重试 x / y"): starting a node changes nothing on screen.
        assertFalse(started.contains("binding.progress"))
        assertFalse(started.contains("updateNotification"))
        assertFalse(started.contains("postRetryNotification"))
        val finished = fragment
            .substringAfter("fun updateRetry(profile: ProxyEntity)")
            .substringBefore("private fun profileLine(")
        assertTrue(finished.contains("retryDisplay.finished(profile.id)"))
        assertTrue(finished.contains("binding.nowTesting.text = retryLastLine"))
        assertTrue(finished.contains("binding.progress.text = retryProgressText()"))
        assertFalse(fragment.contains("connection_test_retry_progress_testing"))
        val progressText = fragment
            .substringAfter("private fun retryProgressText(): String")
            .substringBefore("private fun postRetryNotification(")
        assertTrue(progressText.contains("= retryProgressBase"))
        // The final retry result stays on screen briefly before the dialog closes.
        val urlTest = fragment
            .substringAfter("fun urlTest(targetProfileIds:")
            .substringBefore("fun tcpPingTest(")
        val holdAt = urlTest.indexOf("delay(UrlTestRetryDefaults.RESULT_HOLD_MS)")
        assertTrue(holdAt > urlTest.indexOf("URLTestTrace batch=retryFinished"))
        assertTrue(holdAt < urlTest.lastIndexOf("test.cancel()"))
    }

    @Test
    fun queuedRetryRowsAreNotResetToTesting() {
        val fragment = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt").readText()
        val urlTest = fragment
            .substringAfter("fun urlTest(targetProfileIds:")
            .substringBefore("fun tcpPingTest(")
        val retry = urlTest.substringAfter("if (retryPlan.shouldRetry && isActive)")
        // Retry mutates copies, never the round-one entities the list rows cache.
        assertTrue(retry.contains("original.copy().also { it.dirty = original.dirty }"))
        assertFalse(retry.contains("profile.status = 0"))
        val beforeBegin = retry.substringBefore("test.beginRetry(")
        assertFalse("queued rows must not be posted as testing", beforeBegin.contains("ProfileManager.postUpdate("))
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
            "connection_test_retry_preparing",
            "connection_test_retry_max_count_hint",
            "connection_test_retry_fail_percent_hint",
            "connection_test_retry_scope_note",
        )
        listOf(
            "src/main/res/values/strings.xml",
            "src/main/res/values-zh-rCN/strings.xml",
            "src/main/res/values-zh-rHK/strings.xml",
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
