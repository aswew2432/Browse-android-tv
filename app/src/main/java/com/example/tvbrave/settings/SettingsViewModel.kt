package com.example.tvbrave.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.tvbrave.browser.SearchEngine

/**
 * ViewModel for the settings screen. Values are read/written immediately;
 * the browser screen re-applies them on resume.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val repository = SettingsRepository(application)

    var searchEngine: SearchEngine
        get() = repository.searchEngine
        set(value) {
            repository.searchEngine = value
        }

    var desktopUserAgent: Boolean
        get() = repository.desktopUserAgent
        set(value) {
            repository.desktopUserAgent = value
        }

    var adBlockEnabled: Boolean
        get() = repository.adBlockEnabled
        set(value) {
            repository.adBlockEnabled = value
        }

    var blockThirdPartyCookies: Boolean
        get() = repository.blockThirdPartyCookies
        set(value) {
            repository.blockThirdPartyCookies = value
        }

    var clearDataOnExit: Boolean
        get() = repository.clearDataOnExit
        set(value) {
            repository.clearDataOnExit = value
        }

    var cursorSizeDp: Float
        get() = repository.cursorSizeDp
        set(value) {
            repository.cursorSizeDp = value
        }

    var cursorSpeed: Float
        get() = repository.cursorSpeed
        set(value) {
            repository.cursorSpeed = value
        }

    var cursorColor: Int
        get() = repository.cursorColor
        set(value) {
            repository.cursorColor = value
        }

    fun nextSearchEngine(): SearchEngine {
        val all = SearchEngine.values()
        val next = all[(all.indexOf(searchEngine) + 1) % all.size]
        searchEngine = next
        return next
    }

    fun nextCursorColor(): Int {
        val colors = SettingsRepository.CURSOR_COLORS
        val idx = colors.indexOfFirst { it == cursorColor }
        val next = colors[(idx + 1) % colors.size]
        cursorColor = next
        return next
    }
}
