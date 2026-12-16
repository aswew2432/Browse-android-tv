package com.example.tvbrave.browser

/** Supported search engines for the address bar. */
enum class SearchEngine(val displayName: String, val template: String) {
    BRAVE("Brave Search", "https://search.brave.com/search?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s");

    companion object {
        fun fromName(name: String?): SearchEngine =
            values().firstOrNull { it.name == name } ?: BRAVE
    }
}
