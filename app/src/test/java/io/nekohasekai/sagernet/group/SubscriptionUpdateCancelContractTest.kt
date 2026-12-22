package io.nekohasekai.sagernet.group

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SubscriptionUpdateCancelContractTest {

    private fun sourceFile(relative: String): File {
        return sequenceOf(File(relative), File("app", relative), File("../app", relative))
            .firstOrNull { it.exists() } ?: File(relative)
    }

    @Test
    fun groupItemLayout_placesCancelButtonAtEditSlot() {
        val layout = sourceFile("src/main/res/layout/layout_group_item.xml").readText()
        val editIndex = layout.indexOf("android:id=\"@+id/edit\"")
        val cancelIndex = layout.indexOf("android:id=\"@+id/cancel_update\"")
        val optionsIndex = layout.indexOf("android:id=\"@+id/options\"")

        assertTrue("edit button must exist", editIndex >= 0)
        assertTrue("cancel_update button must exist", cancelIndex >= 0)
        assertTrue("options button must exist", optionsIndex >= 0)
        assertTrue(
            "cancel_update must be placed right in the edit slot before options",
            editIndex < cancelIndex && cancelIndex < optionsIndex
        )
        val cancelBlock = layout.substring(cancelIndex, optionsIndex)
        assertTrue("cancel_update must default to gone", cancelBlock.contains("android:visibility=\"gone\""))
        assertTrue(
            "cancel_update must use theme-tinted close icon",
            cancelBlock.contains("app:srcCompat=\"@drawable/ic_navigation_close\"")
        )
        assertTrue(
            "cancel_update must describe cancel action",
            cancelBlock.contains("android:contentDescription=\"@string/cancel_subscription_update\"")
        )
    }

    @Test
    fun groupFragment_swapsEditAndCancelButtonsDuringUpdate() {
        val source = sourceFile("src/main/java/io/nekohasekai/sagernet/ui/GroupFragment.kt").readText()
        assertTrue(source.contains("val cancelUpdateButton = binding.cancelUpdate"))
        assertTrue(source.contains("GroupUpdater.cancelUpdate(proxyGroup)"))
        assertTrue(source.contains("ConfigurationFragment.recentlyUpdatedGroupIds.remove(proxyGroup.id)"))
        assertTrue(source.contains("R.string.subscription_update_cancelled"))

        val updatingStart = source.indexOf("if (proxyGroup.id in GroupUpdater.updating)")
        val elseIndex = source.indexOf("\n            } else {\n", startIndex = updatingStart)
        val endBindBlock = source.indexOf("val subscription = proxyGroup.subscription", startIndex = elseIndex)

        assertTrue(updatingStart >= 0 && elseIndex > updatingStart && endBindBlock > elseIndex)
        val updatingBranch = source.substring(updatingStart, elseIndex)
        val idleBranch = source.substring(elseIndex, endBindBlock)

        assertTrue("updating branch must hide editButton", updatingBranch.contains("editButton.isGone = true"))
        assertTrue("updating branch must show cancelUpdateButton", updatingBranch.contains("cancelUpdateButton.isVisible = true"))
        assertTrue("idle branch must show editButton", idleBranch.contains("editButton.isVisible = true"))
        assertTrue("idle branch must hide cancelUpdateButton", idleBranch.contains("cancelUpdateButton.isGone = true"))
    }

    @Test
    fun groupUpdater_tracksJobsAndTokensForSafeCancellation() {
        val source = sourceFile("src/main/java/io/nekohasekai/sagernet/group/GroupUpdater.kt").readText()
        assertTrue(source.contains("fun cancelUpdate(proxyGroup: ProxyGroup): Boolean"))
        assertTrue(source.contains("fun cancelUpdate(groupId: Long): Boolean"))
        assertTrue(source.contains("private val activeJobs"))
        assertTrue(source.contains("private val activeTokens"))
        assertTrue(source.contains("CoroutineStart.LAZY"))
        assertTrue(source.contains("withContext(NonCancellable)"))
        assertTrue(source.contains("catch (_: CancellationException)"))
        assertTrue(source.contains("isCurrentToken(proxyGroup.id, token)"))
        assertTrue(source.contains("finally {\n            lookupPool.close()\n        }"))
    }

    @Test
    fun rawUpdater_propagatesCancellationWithoutFallbackOrLateWrites() {
        val source = sourceFile("src/main/java/io/nekohasekai/sagernet/group/RawUpdater.kt").readText()
        assertTrue(source.contains("suspendCancellableCoroutine<libcore.HTTPResponse>"))
        assertTrue(source.contains("Dispatchers.IO.dispatch("))
        assertTrue(source.contains("if (proxyError is CancellationException) throw proxyError"))
        assertTrue(source.contains("if (e is CancellationException) throw e"))
        assertTrue(source.contains("currentCoroutineContext().ensureActive()"))
        assertFalse(
            "executeRequest must not block caller thread directly with return consume(request.execute())",
            source.contains("return consume(request.execute())")
        )
    }

    @Test
    fun strings_defineCancelUpdateLabels() {
        for (path in listOf(
            "src/main/res/values/strings.xml",
            "src/main/res/values-zh-rCN/strings.xml",
            "src/main/res/values-zh-rTW/strings.xml",
        )) {
            val xml = sourceFile(path).readText()
            assertTrue("$path missing cancel_subscription_update", xml.contains("name=\"cancel_subscription_update\""))
            assertTrue("$path missing subscription_update_cancelled", xml.contains("name=\"subscription_update_cancelled\""))
        }
    }
}
