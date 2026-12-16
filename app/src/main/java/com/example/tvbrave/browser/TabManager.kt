package com.example.tvbrave.browser

import android.content.Context
import android.view.View
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory registry of open tabs, shared between the browser screen and the
 * tab switcher. One source of truth for tab state.
 */
object TabManager {

    sealed class PageEvent {
        data class Progress(val tabId: String, val progress: Int) : PageEvent()
        data class PageStarted(val tabId: String, val url: String) : PageEvent()
        data class PageFinished(val tabId: String, val url: String) : PageEvent()
        data class ExternalUri(val tabId: String, val uri: String) : PageEvent()
        data class EnterFullscreen(val tabId: String, val view: View) : PageEvent()
        data class ExitFullscreen(val tabId: String) : PageEvent()
        data class Download(
            val tabId: String,
            val url: String,
            val userAgent: String,
            val contentDisposition: String,
            val mimeType: String,
            val contentLength: Long
        ) : PageEvent()

        data class NewWindow(val tabId: String, val url: String) : PageEvent()
    }

    private val _tabs = MutableStateFlow<List<Tab>>(emptyList())
    val tabs: StateFlow<List<Tab>> = _tabs

    private val _currentTabId = MutableStateFlow<String?>(null)
    val currentTabId: StateFlow<String?> = _currentTabId

    private val _pageEvents = MutableSharedFlow<PageEvent>(extraBufferCapacity = 32)
    val pageEvents: SharedFlow<PageEvent> = _pageEvents

    fun createTab(context: Context, initialUrl: String? = null): Tab {
        val tab = Tab(context, initialUrl)
        _tabs.value = _tabs.value + tab
        _currentTabId.value = tab.id
        return tab
    }

    fun closeTab(tabId: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
        tab.destroy()
        _tabs.value = _tabs.value.filterNot { it.id == tabId }
        if (_currentTabId.value == tabId) {
            _currentTabId.value = _tabs.value.lastOrNull()?.id
        }
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _currentTabId.value = tabId
        }
    }

    fun currentTab(): Tab? {
        val id = _currentTabId.value ?: return null
        return _tabs.value.firstOrNull { it.id == id }
    }

    fun destroyAll() {
        _tabs.value.forEach { it.destroy() }
        _tabs.value = emptyList()
        _currentTabId.value = null
    }

    // ---- Engine callbacks, forwarded as page events. ----

    internal fun onProgress(tab: Tab, progress: Int) {
        _pageEvents.tryEmit(PageEvent.Progress(tab.id, progress))
    }

    internal fun onPageStarted(tab: Tab, url: String) {
        _pageEvents.tryEmit(PageEvent.PageStarted(tab.id, url))
    }

    internal fun onPageFinished(tab: Tab, url: String) {
        _pageEvents.tryEmit(PageEvent.PageFinished(tab.id, url))
    }

    internal fun onExternalUri(tab: Tab, uri: String): Boolean {
        _pageEvents.tryEmit(PageEvent.ExternalUri(tab.id, uri))
        return true
    }

    internal fun onEnterFullscreen(tab: Tab, view: View) {
        _pageEvents.tryEmit(PageEvent.EnterFullscreen(tab.id, view))
    }

    internal fun onExitFullscreen(tab: Tab) {
        _pageEvents.tryEmit(PageEvent.ExitFullscreen(tab.id))
    }

    internal fun onDownload(
        tab: Tab,
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String,
        contentLength: Long
    ) {
        _pageEvents.tryEmit(
            PageEvent.Download(tab.id, url, userAgent, contentDisposition, mimeType, contentLength)
        )
    }

    internal fun onNewWindow(tab: Tab, url: String) {
        _pageEvents.tryEmit(PageEvent.NewWindow(tab.id, url))
    }
}
