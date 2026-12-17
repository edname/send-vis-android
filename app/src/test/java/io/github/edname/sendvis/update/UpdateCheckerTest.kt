package io.github.edname.sendvis.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun versionOrder() {
        assertTrue(UpdateChecker.isNewer("0.2.0", "0.1.0"))
        assertTrue(UpdateChecker.isNewer("v0.10.0", "0.9.1"))
        assertTrue(UpdateChecker.isNewer("1.0", "0.9.9"))
        assertFalse(UpdateChecker.isNewer("0.1.0", "0.1.0"))
        assertFalse(UpdateChecker.isNewer("0.1", "0.1.0"))
        assertFalse(UpdateChecker.isNewer("0.1.0", "0.2.0"))
    }

    @Test
    fun parsesLatestRelease() {
        val json = """{"tag_name":"v0.2.0","html_url":"https://github.com/o/r/releases/tag/v0.2.0","draft":false,
            "prerelease":false,"assets":[{"name":"sendvis-0.2.0.apk.sha256","browser_download_url":"https://x/s"},
            {"name":"sendvis-0.2.0.apk","browser_download_url":"https://x/sendvis-0.2.0.apk"}]}"""
        val r = UpdateChecker.parse(json)!!
        assertEquals("0.2.0", r.version)
        assertEquals("https://x/sendvis-0.2.0.apk", r.apkUrl)
        assertEquals("https://github.com/o/r/releases/tag/v0.2.0", r.pageUrl)
    }

    @Test
    fun ignoresPrerelease() {
        assertNull(UpdateChecker.parse("""{"tag_name":"v9","html_url":"h","prerelease":true}"""))
    }
}
