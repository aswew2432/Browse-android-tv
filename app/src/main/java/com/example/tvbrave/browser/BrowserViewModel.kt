package com.example.tvbrave.browser

import android.app.Application
import android.view.View
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.tvbrave.R
import com.example.tvbrave.data.db.AppDatabase
import com.example.tvbrave.data.db.Bookmark
import com.example.tvbrave.data.db.HistoryEntry
import com.example.tvbrave.data.repository.BookmarkRepository
import com.example.tvbrave.data.repository.HistoryRepository
import com.example.tvbrave.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * MVVM hub for the browser screen: tabs, navigation, privacy actions and
 * persistence of bookmarks/history.
 */
class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val settings = SettingsRepository(application)
    private val database = AppDatabase.get(application)
    private val historyRepository = HistoryRepository(database.historyDao())
    private val bookmarkRepository = BookmarkRepository(database.bookmarkDao())

    val tabs: StateFlow<List<Tab>> = TabManager.tabs

    val currentTabId: StateFlow<String?> = TabManager.currentTabId

    /** Recent history rows for the new-tab page. */
    val recentHistory: StateFlow<List<HistoryEntry>> =
        historyRepository.observeRecent()
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentTab: StateFlow<Tab?> =
        combine(TabManager.tabs, TabManager.currentTabId) { list, id ->
            list.firstOrNull { it.id == id }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _uiEvents = MutableSharedFlow<UiEvent>(extraBufferCapacity = 32)
    val uiEvents: SharedFlow<UiEvent> = _uiEvents

    init {
        // Mediate engine page events into UI events + history rows.
        viewModelScope.launch {
            TabManager.pageEvents.collect { event ->
                when (event) {
                    is TabManager.PageEvent.PageStarted -> {
                        val tab = findTab(event.tabId)
                        val url = event.url
                        if (url.isNotBlank() && !url.startsWith("about:")) {
                            historyRepository.add(
                                HistoryEntry(
                                    url = url,
                                    title = tab?.title?.value ?: url
                                )
                            )
                        }
                        _uiEvents.tryEmit(UiEvent.PageStarted(event.url))
                    }

                    is TabManager.PageEvent.PageFinished ->
                        _uiEvents.tryEmit(UiEvent.PageFinished(event.url))

                    is TabManager.PageEvent.Progress ->
                        _uiEvents.tryEmit(UiEvent.Progress(event.progress))

                    is TabManager.PageEvent.ExternalUri ->
                        _uiEvents.tryEmit(UiEvent.ExternalUri(event.uri))

                    is TabManager.PageEvent.EnterFullscreen ->
                        _uiEvents.tryEmit(UiEvent.EnterFullscreen(event.view))

                    is TabManager.PageEvent.ExitFullscreen ->
                        _uiEvents.tryEmit(UiEvent.ExitFullscreen)

                    is TabManager.PageEvent.Download ->
                        _uiEvents.tryEmit(
                            UiEvent.Download(
                                event.url,
                                event.userAgent,
                                event.contentDisposition,
                                event.mimeType,
                                event.contentLength
                            )
                        )

                    is TabManager.PageEvent.NewWindow ->
                        openUrlInNewTab(event.url)
                }
            }
        }
    }

    sealed class UiEvent {
        data class Progress(val progress: Int) : UiEvent()
        data class PageStarted(val url: String) : UiEvent()
        data class PageFinished(val url: String) : UiEvent()
        data class ExternalUri(val uri: String) : UiEvent()
        data class EnterFullscreen(val view: View) : UiEvent()
        object ExitFullscreen : UiEvent()
        data class Download(
            val url: String,
            val userAgent: String,
            val contentDisposition: String,
            val mimeType: String,
            val contentLength: Long
        ) : UiEvent()

        data class Toast(val message: String) : UiEvent()
    }

    private fun findTab(id: String): Tab? = TabManager.tabs.value.firstOrNull { it.id == id }

    // ---- Tabs ----

    fun newTab(url: String? = null): Tab =
        TabManager.createTab(getApplication<Application>(), url)

    fun closeTab(id: String) {
        TabManager.closeTab(id)
        if (TabManager.tabs.value.isEmpty()) {
            newTab(null)
        }
    }

    fun closeOtherTabs(keepId: String) {
        TabManager.tabs.value.filter { it.id != keepId }.forEach { TabManager.closeTab(it.id) }
    }

    fun selectTab(id: String) = TabManager.selectTab(id)

    // ---- Navigation ----

    fun loadInCurrentTab(text: String) {
        val tab = currentTab.value ?: newTab(null)
        val url = UrlUtils.normalize(text, settings.searchEngine.template)
        tab.engine.loadUrl(url)
    }

    fun openUrlInNewTab(url: String) {
        newTab(url)
        _uiEvents.tryEmit(
            UiEvent.Toast(getApplication<Application>().getString(R.string.opened_in_new_tab))
        )
    }

    fun openOrReuse(url: String) {
        val tab = currentTab.value ?: newTab(url)
        tab.engine.loadUrl(url)
    }

    fun goBack(): Boolean = currentTab.value?.engine?.goBack() ?: false
    fun goForward(): Boolean = currentTab.value?.engine?.goForward() ?: false
    fun reload() {
        currentTab.value?.engine?.reload()
    }

    fun stopLoading() {
        currentTab.value?.engine?.stopLoading()
    }

    fun homeUrl(): String = settings.homeUrl()

    fun zoomIn() {
        currentTab.value?.engine?.zoomIn()
    }

    fun zoomOut() {
        currentTab.value?.engine?.zoomOut()
    }

    // ---- Bookmarks / history ----

    fun addBookmarkForCurrentTab() {
        val tab = currentTab.value ?: return
        val url = tab.url.value
        if (url.isBlank()) return
        viewModelScope.launch {
            bookmarkRepository.add(Bookmark(url = url, title = tab.title.value))
            _uiEvents.tryEmit(
                UiEvent.Toast(getApplication<Application>().getString(R.string.bookmark_added))
            )
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch { bookmarkRepository.delete(bookmark) }
    }

    fun deleteHistoryEntry(entry: HistoryEntry) {
        viewModelScope.launch { historyRepository.delete(entry) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyRepository.clear() }
    }

    // ---- Privacy ----

    fun applyPrivacySettings() {
        val tab = currentTab.value ?: return
        tab.engine.setAdBlockEnabled(settings.adBlockEnabled)
        tab.engine.setThirdPartyCookiesBlocked(settings.blockThirdPartyCookies)
        tab.engine.setDesktopUserAgent(settings.desktopUserAgent)
    }

    fun clearBrowsingData() {
        val tab = currentTab.value
        tab?.engine?.clearData(clearCookies = true)
        viewModelScope.launch { historyRepository.clear() }
    }

    /** Called on app exit: honours the "clear data on exit" setting. */
    fun onExit() {
        if (settings.clearDataOnExit) {
            clearBrowsingData()
        }
        TabManager.destroyAll()
    }
}
