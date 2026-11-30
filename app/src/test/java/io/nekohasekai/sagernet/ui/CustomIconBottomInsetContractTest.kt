package io.nekohasekai.sagernet.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class CustomIconBottomInsetContractTest {

    @Test
    fun customIconScrollViewKeepsApplyButtonClearOfNavigationBar() {
        val layout = File("src/main/res/layout/layout_custom_icon.xml")
        val document = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(layout)
        val root = document.documentElement
        val clipToPadding = root.getAttributeNS(ANDROID_NAMESPACE, "clipToPadding")

        assertEquals("ScrollView", root.localName)
        assertEquals("true", clipToPadding)

        val source = File(
            "src/main/java/io/nekohasekai/sagernet/ui/CustomIconFragment.kt"
        ).readText()
        assertTrue(source.contains("ViewCompat.setOnApplyWindowInsetsListener(binding.root, ListListener)"))
        assertTrue(source.contains("ViewCompat.requestApplyInsets(binding.root)"))
    }

    private companion object {
        const val ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android"
    }
}
