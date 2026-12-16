package com.example.tvbrave.browser

import java.net.URI
import java.net.URLEncoder

/**
 * Pure (JVM-testable) URL parsing and search helpers.
 */
object UrlUtils {

    private val SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]+://")

    /** Heuristic: does the typed text look like a URL rather than a search query? */
    fun isProbablyUrl(input: String): Boolean {
        val s = input.trim()
        if (s.isEmpty()) return false
        if (s.any { it.isWhitespace() }) return false
        if (SCHEME_REGEX.containsMatchIn(s)) return true

        val host = s.substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
            .lowercase()

        if (host == "localhost") return true

        val labels = host.split('.')
        if (labels.size < 2) return false
        if (labels.any { it.isEmpty() }) return false

        val tld = labels.last()
        if (tld.length < 2 || !tld.all { it in 'a'..'z' }) return false

        return labels.all { label ->
            label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' } &&
                !label.startsWith('-') &&
                !label.endsWith('-')
        }
    }

    /**
     * Turns raw address-bar input into a URL: URLs are (https-)normalized,
     * anything else becomes a search on the given template ("...%s...").
     */
    fun normalize(input: String, searchTemplate: String): String {
        val s = input.trim()
        if (s.isEmpty()) return searchTemplate.replace("%s", "")
        return if (isProbablyUrl(s)) {
            if (SCHEME_REGEX.containsMatchIn(s)) s else "https://$s"
        } else {
            searchUrl(s, searchTemplate)
        }
    }

    fun searchUrl(query: String, searchTemplate: String): String =
        searchTemplate.replace("%s", urlEncode(query))

    fun urlEncode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    /** HTTPS upgrade: "try https:// first". */
    fun upgradeToHttps(url: String): String =
        if (url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring("http://".length)
        } else {
            url
        }

    fun downgradeToHttp(url: String): String =
        if (url.startsWith("https://", ignoreCase = true)) {
            "http://" + url.substring("https://".length)
        } else {
            url
        }

    fun hostOf(url: String): String? = try {
        URI(url).host?.lowercase()
    } catch (e: Exception) {
        null
    }

    /** e.g. "news.bbc.co.uk" -> "bbc.co.uk" (handles common two-part TLDs). */
    fun baseDomain(host: String): String {
        val labels = host.lowercase().split('.')
        if (labels.size <= 2) return host.lowercase()
        val tld = labels[labels.size - 1]
        val secondLevel = labels[labels.size - 2]
        val twoPartTld = tld.length == 2 &&
            secondLevel in setOf("co", "com", "net", "org", "gov", "ac", "edu")
        return if (twoPartTld && labels.size >= 3) {
            labels.takeLast(3).joinToString(".")
        } else {
            labels.takeLast(2).joinToString(".")
        }
    }
}
