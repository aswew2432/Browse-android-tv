package com.example.tvbrave.adblock

import android.content.Context
import com.example.tvbrave.R
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Request blocker backed by the bundled filter list
 * (res/raw/adblock_hosts.txt, EasyList-style). Matching is by registrable
 * host: a filter for "doubleclick.net" also blocks "ad.doubleclick.net".
 */
class AdBlocker private constructor(filters: Set<String>) {

    private val filters = CopyOnWriteArraySet(filters)

    fun shouldBlock(url: String): Boolean {
        if (url.startsWith("data:", ignoreCase = true) ||
            url.startsWith("about:", ignoreCase = true) ||
            url.startsWith("blob:", ignoreCase = true)
        ) {
            return false
        }
        val host = FilterParser.hostOf(url)
        if (host.isEmpty()) return false
        for (domain in filters) {
            if (FilterParser.matches(host, domain)) return true
        }
        return false
    }

    fun filterCount(): Int = filters.size

    companion object {
        @Volatile
        private var instance: AdBlocker? = null

        fun get(context: Context): AdBlocker {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val lines = context.resources
                        .openRawResource(R.raw.adblock_hosts)
                        .bufferedReader()
                        .useLines { it.toList() }
                    AdBlocker(FilterParser.parse(lines)).also { instance = it }
                }
            }
        }
    }
}
