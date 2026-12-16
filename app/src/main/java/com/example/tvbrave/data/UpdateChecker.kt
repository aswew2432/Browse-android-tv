package com.example.tvbrave.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks the GitHub Releases API for a newer TVBrave version.
 * [isNewer] is pure and JVM-tested.
 */
object UpdateChecker {

    const val LATEST_RELEASE_API =
        "https://api.github.com/repos/aswew2432/Browse-android-tv/releases/latest"

    const val RELEASES_PAGE =
        "https://github.com/aswew2432/Browse-android-tv/releases"

    /** Fetches the latest release tag (e.g. "v1.0.5"), or null on failure. */
    suspend fun fetchLatestTag(): String? = withContext(Dispatchers.IO) {
        try {
            val connection = URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            if (connection.responseCode != 200) {
                connection.disconnect()
                return@withContext null
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()
            JSONObject(body).optString("tag_name").ifBlank { null }
        } catch (e: Exception) {
            null
        }
    }

    /** True when [latestTag] (e.g. "v1.0.5") is strictly newer than [currentVersion] ("1.0.4"). */
    fun isNewer(latestTag: String, currentVersion: String): Boolean {
        val latest = parse(latestTag) ?: return false
        val current = parse(currentVersion) ?: return true
        for (i in 0 until maxOf(latest.size, current.size)) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    private fun parse(version: String): List<Int>? {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(".")
        if (parts.isEmpty()) return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        return numbers
    }
}
