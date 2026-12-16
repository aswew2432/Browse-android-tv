package com.example.tvbrave.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.tvbrave.browser.SearchEngine

/**
 * ViewModel for the two-pane settings screen. Values are read/written
 * immediately; the browser screen re-applies them on resume.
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

    var restoreTabsOnLaunch: Boolean
        get() = repository.restoreTabsOnLaunch
        set(value) {
            repository.restoreTabsOnLaunch = value
        }

    var topBarAutoHide: Boolean
        get() = repository.topBarAutoHide
        set(value) {
            repository.topBarAutoHide = value
        }

    var showBlockedBadge: Boolean
        get() = repository.showBlockedBadge
        set(value) {
            repository.showBlockedBadge = value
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

    fun selectSearchEngine(engine: SearchEngine) {
        searchEngine = engine
    }
}
