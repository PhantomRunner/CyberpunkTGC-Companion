package com.example.cyberpunktcg.update

import org.json.JSONObject

private val versionPattern = Regex("""v?(\d{1,6}(?:\.\d{1,6}){0,3})""")
private const val MAX_APK_BYTES = 200L * 1024 * 1024

// sha256 is null when GitHub has no checksum for the file.
internal data class AppRelease(val version: String, val url: String, val size: Long, val sha256: String?) {
    // Changes when the file is replaced inside the same release.
    val fileKey get() = "$version:$size:$sha256"
}

// Return null when the release has no usable APK or its tag is not a plain version.
internal fun parseRelease(json: String, owner: String): AppRelease? {
    val release = JSONObject(json)
    if (release.optBoolean("draft") || release.optBoolean("prerelease")) return null
    val version = versionPattern.matchEntire(release.optString("tag_name"))?.groupValues?.get(1) ?: return null
    val assets = release.optJSONArray("assets") ?: return null
    return (0 until assets.length()).map(assets::getJSONObject).firstNotNullOfOrNull { asset ->
        val url = asset.optString("browser_download_url")
        val size = asset.optLong("size")
        // Check only the owner so installed apps keep updating if the repository is renamed.
        if (!url.startsWith("https://github.com/$owner/") || !asset.optString("name").endsWith(".apk") ||
            size !in 1..MAX_APK_BYTES
        ) {
            null
        } else {
            val digest = asset.optString("digest")
            AppRelease(version, url, size, if (digest.startsWith("sha256:")) digest.drop(7).lowercase() else null)
        }
    }
}

internal fun isNewerVersion(candidate: String, installed: String): Boolean {
    fun parts(value: String) = versionPattern.matchEntire(value)?.groupValues?.get(1)?.split('.')?.map(String::toInt)
    val new = parts(candidate) ?: return false
    val old = parts(installed.substringBefore('-')) ?: return false
    for (index in 0 until maxOf(new.size, old.size)) {
        val difference = new.getOrElse(index) { 0 } - old.getOrElse(index) { 0 }
        if (difference != 0) return difference > 0
    }
    // A candidate such as 1.2.0-rc.1 comes before the final 1.2.0.
    return '-' in installed
}
