package com.example.pulse

import com.example.pulse.update.GitHubReleases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun parsesLatestReleaseApkAsset() {
        val json = """
            {"tag_name":"v1.2.0","body":"Исправления","assets":[
              {"name":"checksums.txt","browser_download_url":"https://example.com/sums.txt","size":10},
              {"name":"app-release.apk","browser_download_url":"https://example.com/app-release.apk","size":2138000}
            ]}
        """.trimIndent()
        val info = GitHubReleases.parseLatestRelease(json)!!
        assertEquals("v1.2.0", info.tagName)
        assertEquals("1.2.0", info.versionName)
        assertEquals("Исправления", info.notes)
        assertEquals("https://example.com/app-release.apk", info.apkUrl)
        assertEquals(2138000L, info.sizeBytes)
    }

    @Test
    fun noApkAssetMeansNoUpdate() {
        assertNull(GitHubReleases.parseLatestRelease("""{"tag_name":"v2","assets":[]}"""))
        assertNull(GitHubReleases.parseLatestRelease("""{"assets":[]}"""))
        assertNull(GitHubReleases.parseLatestRelease("not json"))
    }

    @Test
    fun versionComparisonIsNumericBySegments() {
        assertTrue(GitHubReleases.isNewerVersion("1.1", "v1.2"))
        assertTrue(GitHubReleases.isNewerVersion("1.9", "v1.10"))
        assertTrue(GitHubReleases.isNewerVersion("1.1", "v2"))
        assertFalse(GitHubReleases.isNewerVersion("1.1", "v1.1"))
        assertFalse(GitHubReleases.isNewerVersion("1.1", "v1.1.0"))
        assertFalse(GitHubReleases.isNewerVersion("1.10", "v1.9"))
        assertTrue(GitHubReleases.isNewerVersion("1.1.0", "v1.1.1"))
    }
}
