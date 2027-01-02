package io.nekohasekai.sagernet.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringReader
import java.util.Properties

class AboutUpdateCheckTest {

    @Test
    fun formalBuildSupersedesAllDecemberFirstPreviews() {
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.12", "26.12.1.71-preview") > 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.1.71-preview", "26.12.12") < 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.12.1-preview", "26.12.12") > 0)
    }

    @Test
    fun myBox2711IsNotOlderThanUpstream2711() {
        // MyBox 27.1.1 (label equals upstream v27.1.1, same code as 27.1.1.1): no "update" may be offered.
        assertEquals(0, AboutFragment.AboutContent.compareVersionNames("v27.1.1", "27.1.1"))
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v27.1.1-preview", "27.1.1") < 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.12.97-preview", "27.1.1") < 0)
        // MyBox 27.1.1.1 (patch 62): the formal channel (latest v27.1.1) must not offer an "update".
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v27.1.1", "27.1.1.1") < 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v27.1.1.1-preview", "27.1.1.1") < 0)
    }

    @Test
    fun formalMetadataIsNotAPreReleaseLabel() {
        val root = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "nb4a.properties").exists() }
            ?: error("Cannot locate repo root")
        val props = Properties().apply { File(root, "nb4a.properties").reader().use { load(it) } }
        val pre = props.getProperty("PRE_VERSION_NAME").orEmpty()
        // Startup "preview version" hint (MainActivity) triggers only on preview/beta/alpha labels.
        assertFalse(listOf("preview", "beta", "alpha").any { pre.contains(it, ignoreCase = true) })
        assertEquals(props.getProperty("VERSION_NAME"), pre)
        // LATEST_RELEASE_VERSION may lag a MyBox point release (27.1.1 vs 27.1.1.1) but never lead it.
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v" + props.getProperty("LATEST_RELEASE_VERSION"), pre) <= 0)
    }


    @Test
    fun compareVersionNames_ordersFormalAndPreviewReliably() {
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.1", "26.11.24") > 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.1", "26.11.24.29-preview") > 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.1.1-preview", "26.12.1") > 0)
        assertEquals(0, AboutFragment.AboutContent.compareVersionNames("v26.12.1", "26.12.1"))
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.11.24.29-preview", "26.12.1") < 0)
        assertTrue(AboutFragment.AboutContent.compareVersionNames("v26.12.1", "v26.12.1-preview") > 0)
    }

    @Test
    fun selectBestRelease_picksHighestByTagAndRespectsChannel() {
        val releases = JSONArray().apply {
            put(JSONObject().apply {
                put("tag_name", "v26.12.2-preview")
                put("name", "Draft Preview")
                put("draft", true)
                put("prerelease", true)
                put("html_url", "https://example.invalid/draft")
            })
            put(JSONObject().apply {
                put("tag_name", "v26.11.24.28-preview")
                put("name", "OwnBox v26.11.24.28-preview")
                put("draft", false)
                put("prerelease", true)
                put("html_url", "https://example.invalid/28")
            })
            put(JSONObject().apply {
                put("tag_name", "v26.11.24")
                put("name", "OwnBox v26.11.24 正式版")
                put("draft", false)
                put("prerelease", false)
                put("html_url", "https://example.invalid/26.11.24")
            })
            put(JSONObject().apply {
                put("tag_name", "v26.11.24.29-preview")
                put("name", "OwnBox v26.11.24.29-preview")
                put("draft", false)
                put("prerelease", true)
                put("html_url", "https://example.invalid/29")
            })
            put(JSONObject().apply {
                put("tag_name", "v26.12.1")
                put("name", "OwnBox v26.12.1 正式版 (Build 2)")
                put("draft", false)
                put("prerelease", false)
                put("html_url", "https://example.invalid/26.12.1")
            })
        }

        val bestPreview = AboutFragment.AboutContent.selectBestRelease(releases, targetIsPreview = true)
        assertNotNull(bestPreview)
        assertEquals("v26.11.24.29-preview", bestPreview!!.tag)
        assertEquals(
            "https://github.com/Own716/OwnBoxForAndroid/releases/tag/v26.11.24.29-preview",
            bestPreview.htmlUrl,
        )

        val bestFormal = AboutFragment.AboutContent.selectBestRelease(releases, targetIsPreview = false)
        assertNotNull(bestFormal)
        assertEquals("v26.12.1", bestFormal!!.tag)
        assertEquals("OwnBox v26.12.1 正式版 (Build 2)", bestFormal.displayName)
        assertEquals(
            "https://github.com/Own716/OwnBoxForAndroid/releases/tag/v26.12.1",
            bestFormal.htmlUrl,
        )
        assertTrue(AboutFragment.AboutContent.isTrustedReleaseUrl(bestFormal.htmlUrl))
        assertFalse(AboutFragment.AboutContent.isTrustedReleaseUrl("https://evil.example/Own716/OwnBoxForAndroid/releases/tag/v1"))
        assertFalse(AboutFragment.AboutContent.isTrustedReleaseUrl("http://github.com/Own716/OwnBoxForAndroid/releases/tag/v1"))
        // Comparing strictly by tag ensures display suffixes like "(Build 2)" never skew semver.
        assertEquals(0, AboutFragment.AboutContent.compareVersionNames(bestFormal.tag, "26.12.1"))
    }

    @Test
    fun selectBestRelease_returnsNullWhenChannelEmpty() {
        val onlyPreview = JSONArray().apply {
            put(JSONObject().apply {
                put("tag_name", "v26.11.24.29-preview")
                put("name", "OwnBox v26.11.24.29-preview")
                put("draft", false)
                put("prerelease", true)
            })
        }
        assertNull(AboutFragment.AboutContent.selectBestRelease(onlyPreview, targetIsPreview = false))
    }

    @Test
    fun fallbackUrlsAndMetadataResolution_prioritizeUncachedRawAndChannelKeys() {
        val urls = AboutFragment.AboutContent.buildFallbackMetadataUrls(123456L)
        assertEquals(3, urls.size)
        assertTrue(urls[0].startsWith("https://raw.githubusercontent.com/Own716/OwnBoxForAndroid/main/nb4a.properties?t=123456"))
        assertTrue(urls.all { it.contains("t=123456") })

        val props = Properties().apply {
            load(
                StringReader(
                    """
                    VERSION_NAME=26.12.1
                    PRE_VERSION_NAME=26.11.24.29-preview
                    LATEST_RELEASE_VERSION=26.12.1
                    """.trimIndent()
                )
            )
        }
        assertEquals("26.12.1", AboutFragment.AboutContent.resolveFallbackVersion(props, targetIsPreview = false))
        assertEquals("26.11.24.29-preview", AboutFragment.AboutContent.resolveFallbackVersion(props, targetIsPreview = true))
    }

    @Test
    fun releaseAndPreviewWorkflows_enforceFlavorAndSyncGate() {
        val root = generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .firstOrNull { File(it, "nb4a.properties").exists() }
            ?: error("Cannot locate repo root")

        val releaseWorkflow = File(root, ".github/workflows/release.yml").readText()
        assertTrue(releaseWorkflow.contains("assembleOssRelease"))
        assertTrue(releaseWorkflow.contains("testOssDebugUnitTest"))
        assertTrue(releaseWorkflow.contains("Verify Version Sync"))

        val previewWorkflow = File(root, ".github/workflows/preview.yml").readText()
        assertTrue(previewWorkflow.contains("LATEST_RELEASE_VERSION"))
        assertTrue(previewWorkflow.contains("should_publish"))
    }
}
