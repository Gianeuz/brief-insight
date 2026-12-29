// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.updates

import org.junit.Assert.*
import org.junit.Test

class UpdatesTest {
    private fun sample(tag: String = "v1.10.0", name: String = "NowBrief.apk") = """
        {"tag_name":"$tag","draft":false,"prerelease":false,"body":"## What's new\n- Weather improvements\n* Fixes",
        "assets":[{"name":"$name","size":100,"state":"uploaded","browser_download_url":"$PROJECT/releases/download/$tag/$name"}]}
    """.trimIndent()

    @Test fun numericComparisonAndHighlights() {
        val update = evaluate(sample(), "1.9.9").update!!
        assertEquals("v1.10.0", update.version)
        assertEquals(listOf("Weather improvements", "Fixes"), update.highlights)
    }
    @Test fun version132CanDiscoverPatch() {
        val update = evaluate(sample("v1.3.3", "Now-Brief-v1.3.3.apk"), "1.3.2").update!!
        assertEquals("$PROJECT/releases/download/v1.3.3/Now-Brief-v1.3.3.apk", update.apkUrl)
    }
    @Test fun directDownloadRejectsMismatchedPaths() {
        for (url in listOf("../file.apk", "other.apk", "NowBrief.apk?redirect=1")) {
            assertNull(evaluate(sample().replace("/NowBrief.apk", "/$url"), "1.3.2").update)
        }
    }
    @Test fun offerAndNotificationCadence() {
        val version = "v1.3.4"
        assertTrue(shouldAlert(version, null, null, null, 1L, true))
        assertFalse(shouldAlert(version, null, version, null, 1L, true))
        assertTrue(shouldAlert(version, null, version, null, 1L, false))
        assertFalse(shouldAlert(version, null, version, 1L, DAY, false))
        assertTrue(shouldAlert(version, null, version, 1L, DAY+1, false))
        assertFalse(shouldAlert(version, null, version, 1L, DAY+1, true))
        for (background in listOf(true, false)) {
            assertFalse(shouldAlert(version, version, null, null, 1L, background))
            assertTrue(shouldAlert(version, "v1.3.3", "v1.3.3", 1L, 2L, background))
        }
    }
    @Test fun noDowngrades() {
        for (version in listOf("1.10.0", "1.10.1", "2.0.0")) assertEquals(CURRENT, evaluate(sample(),version).message)
    }
    @Test fun rejectNonReleases() {
        for (flag in listOf("draft", "prerelease"))
            assertNull(evaluate(sample().replace("\"$flag\":false", "\"$flag\":true"), "1.0.0").update)
    }
    @Test fun requiresOfficialUploadedApk() {
        for (s in listOf(sample(name="source.zip"), sample().replace(PROJECT,"https://example.org"),
            sample().replace("uploaded","new"),sample().replace(":100,",":0,")))
            assertNull(evaluate(s, "1.0.0").update)
    }
    @Test fun invalidTagsFailClosed() {
        for (tag in listOf("v1.2","v4.0.0-beta","v1.2.3/../../foo","v1234567890123.0.0"))
            assertTrue(runCatching { evaluate(sample(tag), "1.0.0") }.isFailure)
    }
    @Test fun foregroundCooldownAndClockReset() {
        assertTrue(due(true,null,100))
        assertFalse(due(true,100,OPEN_INTERVAL+99))
        assertTrue(due(true,100,OPEN_INTERVAL+100))
        assertTrue(due(true,100,80))
        assertFalse(due(false,null,100))
    }
    @Test fun skipIsPerVersionAndManualChecksOverrideIt() {
        assertFalse(shouldAlert("v2.0.0", "v2.0.0", null, null, 1L, false))
        assertTrue(shouldAlert("v2.0.1", "v2.0.0", null, null, 1L, false))
        assertTrue(shouldAlert("v2.0.0", "v2.0.0", null, null, 1L, false, manual = true))
    }

    @Test fun unavailableOrMissingReleasesAreQuiet() {
        assertEquals(EMPTY, checkResponse(404, "1.0.0") { error("unexpected body read") }.message)
        assertEquals(LIMITED, checkResponse(429, "1.0.0") { "" }.message)
        assertEquals(RETRY, checkResponse(503, "1.0.0") { "" }.message)
        assertEquals(RETRY, checkResponse(200, "1.0.0") { throw java.io.IOException() }.message)
        assertEquals(RETRY, checkResponse(200, "1.0.0") { "not json" }.message)
    }
}
