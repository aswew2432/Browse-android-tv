package com.example.tvbrave.adblock

/**
 * Pure (JVM-testable) parser and matcher for an EasyList-style host list.
 *
 * Supported line syntax:
 *  - hosts-file entries:  "0.0.0.0 ads.example.com", "127.0.0.1 tracker.example.com"
 *  - EasyList domain rules: "||ads.example.com^"
 *  - bare domains: "ads.example.com"
 *  - comments: lines starting with "!" or "#", plus empty lines.
 */
object FilterParser {

    fun parse(lines: List<String>): Set<String> {
        val filters = HashSet<String>(lines.size)
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("!") || line.startsWith("#")) continue

            val domain = when {
                line.startsWith("||") ->
                    line.removePrefix("||").substringBefore('^').substringBefore('/')

                line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") ->
                    line.substringAfter(' ').substringBefore('/')

                else -> line.substringBefore('/')
            }.trim().lowercase().removePrefix(".").removeSuffix(".")

            if (domain.isEmpty()) continue
            if (domain.any { it == ' ' }) continue
            if (!domain.contains('.')) continue
            if (domain.any { it != '.' && it != '-' && !it.isLetterOrDigit() }) continue
            filters.add(domain)
        }
        return filters
    }

    /** True when [host] is [domain] or a subdomain of it. */
    fun matches(host: String, domain: String): Boolean {
        val h = host.lowercase()
        val d = domain.lowercase()
        return h == d || h.endsWith(".$d")
    }

    /** Extracts the hostname from a URL without requiring android.net.Uri. */
    fun hostOf(url: String): String {
        var rest = url
        val schemeSep = rest.indexOf("://")
        if (schemeSep >= 0) rest = rest.substring(schemeSep + 3)
        val pathSep = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        if (pathSep >= 0) rest = rest.substring(0, pathSep)
        val portSep = rest.indexOf(':')
        if (portSep >= 0) rest = rest.substring(0, portSep)
        return rest.lowercase()
    }
}
