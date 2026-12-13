package com.example.pulse.update

import org.json.JSONObject

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val apkName: String,
    val sizeBytes: Long
)

object GitHubReleases {

    const val LATEST_RELEASES_URL = "https://api.github.com/repos/Gavabkv/rythm/releases/latest"

    /** Разбирает ответ /releases/latest: берём APK-ассет (предпочтительно с release в имени). */
    fun parseLatestRelease(json: String): ReleaseInfo? = runCatching {
        val root = JSONObject(json)
        val tag = root.optString("tag_name").ifBlank { return null }
        val assets = root.optJSONArray("assets") ?: return null
        var fallback: ReleaseInfo? = null
        var found: ReleaseInfo? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            val url = asset.optString("browser_download_url")
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            val info = ReleaseInfo(
                tagName = tag,
                versionName = tag.removePrefix("v").removePrefix("V"),
                notes = root.optString("body"),
                apkUrl = url,
                apkName = name,
                sizeBytes = asset.optLong("size", 0)
            )
            if (name.contains("release", ignoreCase = true)) {
                found = info
                break
            }
            if (fallback == null) fallback = info
        }
        found ?: fallback
    }.getOrNull()

    /** Сравнение версий по числовым сегментам: v1.10 > 1.9, суффиксы отбрасываются. */
    fun isNewerVersion(current: String, latestTag: String): Boolean {
        val a = segments(current)
        val b = segments(latestTag)
        val n = maxOf(a.size, b.size)
        for (i in 0 until n) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (bv != av) return bv > av
        }
        return false
    }

    private fun segments(version: String): List<Int> =
        version.trim().removePrefix("v").removePrefix("V")
            .split(".")
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
}
