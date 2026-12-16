package com.example.tvbrave.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.tvbrave.browser.SearchEngine

/**
 * SharedPreferences-backed user settings for the 10-foot UI.
 */
class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var searchEngine: SearchEngine
        get() = SearchEngine.fromName(prefs.getString(KEY_SEARCH_ENGINE, SearchEngine.BRAVE.name))
        set(value) = prefs.edit { putString(KEY_SEARCH_ENGINE, value.name) }

    var desktopUserAgent: Boolean
        get() = prefs.getBoolean(KEY_DESKTOP_UA, true)
        set(value) = prefs.edit { putBoolean(KEY_DESKTOP_UA, value) }

    var adBlockEnabled: Boolean
        get() = prefs.getBoolean(KEY_ADBLOCK, true)
        set(value) = prefs.edit { putBoolean(KEY_ADBLOCK, value) }

    var blockThirdPartyCookies: Boolean
        get() = prefs.getBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, true)
        set(value) = prefs.edit { putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, value) }

    var clearDataOnExit: Boolean
        get() = prefs.getBoolean(KEY_CLEAR_ON_EXIT, false)
        set(value) = prefs.edit { putBoolean(KEY_CLEAR_ON_EXIT, value) }

    var restoreTabsOnLaunch: Boolean
        get() = prefs.getBoolean(KEY_RESTORE_TABS, true)
        set(value) = prefs.edit { putBoolean(KEY_RESTORE_TABS, value) }

    var topBarAutoHide: Boolean
        get() = prefs.getBoolean(KEY_TOPBAR_AUTO_HIDE, true)
        set(value) = prefs.edit { putBoolean(KEY_TOPBAR_AUTO_HIDE, value) }

    var showBlockedBadge: Boolean
        get() = prefs.getBoolean(KEY_BLOCKED_BADGE, true)
        set(value) = prefs.edit { putBoolean(KEY_BLOCKED_BADGE, value) }

    /** Cursor pointer size in dp (20..64). */
    var cursorSizeDp: Float
        get() = prefs.getFloat(KEY_CURSOR_SIZE, 36f)
        set(value) = prefs.edit { putFloat(KEY_CURSOR_SIZE, value.coerceIn(20f, 64f)) }

    /** Cursor speed multiplier (0.5..2.0). */
    var cursorSpeed: Float
        get() = prefs.getFloat(KEY_CURSOR_SPEED, 1f)
        set(value) = prefs.edit { putFloat(KEY_CURSOR_SPEED, value.coerceIn(0.5f, 2f)) }

    /** Cursor pointer color (ARGB). */
    var cursorColor: Int
        get() = prefs.getInt(KEY_CURSOR_COLOR, 0xFF3B82F6.toInt())
        set(value) = prefs.edit { putInt(KEY_CURSOR_COLOR, value) }

    fun homeUrl(): String = HOME_URL

    companion object {
        const val PREFS_NAME = "tvbrave_settings"

        const val KEY_SEARCH_ENGINE = "search_engine"
        const val KEY_DESKTOP_UA = "desktop_ua"
        const val KEY_ADBLOCK = "adblock_enabled"
        const val KEY_BLOCK_THIRD_PARTY_COOKIES = "block_third_party_cookies"
        const val KEY_CLEAR_ON_EXIT = "clear_data_on_exit"
        const val KEY_RESTORE_TABS = "restore_tabs_on_launch"
        const val KEY_TOPBAR_AUTO_HIDE = "topbar_auto_hide"
        const val KEY_BLOCKED_BADGE = "show_blocked_badge"
        const val KEY_CURSOR_SIZE = "cursor_size_dp"
        const val KEY_CURSOR_SPEED = "cursor_speed"
        const val KEY_CURSOR_COLOR = "cursor_color"

        const val HOME_URL = "https://search.brave.com/"

        val CURSOR_COLORS = listOf(
            0xFF3B82F6.toInt(), // blue
            0xFFEF4444.toInt(), // red
            0xFF22C55E.toInt(), // green
            0xFFF59E0B.toInt(), // amber
            0xFFF472B6.toInt(), // pink
            0xFFFFFFFF.toInt()  // white
        )
    }
}
