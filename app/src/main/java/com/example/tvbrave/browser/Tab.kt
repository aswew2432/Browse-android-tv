package com.example.tvbrave.browser

import android.content.Context
import android.view.View
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

/**
 * One browser tab. Each tab owns its own engine instance so the full
 * back/forward history survives tab switches.
 */
class Tab(
    context: Context,
    initialUrl: String?,
    private val tabId: String = UUID.randomUUID().toString()
) {
    val id: String get() = tabId

    private val _title = MutableStateFlow(initialUrl ?: NEW_TAB_TITLE)
    val title: StateFlow<String> = _title

    private val _url = MutableStateFlow(initialUrl ?: "")
    val url: StateFlow<String> = _url

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    val engine: WebViewEngine = WebViewEngine(context, engineListener)

    init {
        val url = initialUrl
        if (url != null) {
            engine.loadUrl(url)
        }
    }

    fun destroy() {
        engine.destroy()
    }

    private val engineListener = object : BrowserEngine.Listener {
        override fun onProgressChanged(progress: Int) {
            TabManager.onProgress(this@Tab, progress)
        }

        override fun onTitleChanged(title: String) {
            _title.value = title
        }

        override fun onUrlChanged(url: String) {
            _url.value = url
        }

        override fun onPageStarted(url: String) {
            _url.value = url
            _loading.value = true
            _blockedCount.value = 0
            TabManager.onPageStarted(this@Tab, url)
        }

        override fun onPageFinished(url: String) {
            _url.value = url
            _loading.value = false
            engine.currentTitle()?.let { _title.value = it }
            TabManager.onPageFinished(this@Tab, url)
        }

        override fun onBlockedCountChanged(count: Int) {
            _blockedCount.value = count
        }

        override fun onExternalUri(uri: String): Boolean = TabManager.onExternalUri(this@Tab, uri)

        override fun onEnterFullscreen(view: View) {
            TabManager.onEnterFullscreen(this@Tab, view)
        }

        override fun onExitFullscreen() {
            TabManager.onExitFullscreen(this@Tab)
        }

        override fun onDownloadStart(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String,
            contentLength: Long
        ) {
            TabManager.onDownload(this@Tab, url, userAgent, contentDisposition, mimeType, contentLength)
        }

        override fun onNewWindowRequested(url: String) {
            TabManager.onNewWindow(this@Tab, url)
        }
    }

    companion object {
        const val NEW_TAB_TITLE = "New tab"
    }
}
