package com.example.tvbrave.browser

import android.view.View

/**
 * Abstraction over the browser engine. The default implementation is
 * [WebViewEngine] (Android WebView); a GeckoView backend can be swapped in
 * later by implementing this interface.
 */
interface BrowserEngine {

    interface Listener {
        fun onProgressChanged(progress: Int)
        fun onTitleChanged(title: String)
        fun onUrlChanged(url: String)
        fun onPageStarted(url: String)
        fun onPageFinished(url: String)
        fun onBlockedCountChanged(count: Int)
        fun onExternalUri(uri: String): Boolean
        fun onEnterFullscreen(view: View)
        fun onExitFullscreen()
        fun onDownloadStart(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String,
            contentLength: Long
        )

        fun onNewWindowRequested(url: String)
    }

    /** Root view managed by the engine, to be embedded in the UI. */
    val view: View

    fun loadUrl(url: String)
    fun goBack(): Boolean
    fun goForward(): Boolean
    fun canGoBack(): Boolean
    fun canGoForward(): Boolean
    fun reload()
    fun stopLoading()
    fun currentUrl(): String?
    fun currentTitle(): String?
    fun zoomIn(): Boolean
    fun zoomOut(): Boolean

    fun setDesktopUserAgent(enabled: Boolean)
    fun isDesktopUserAgent(): Boolean
    fun setAdBlockEnabled(enabled: Boolean)
    fun setThirdPartyCookiesBlocked(blocked: Boolean)

    /** Clears page cache and history; optionally also cookies and site storage. */
    fun clearData(clearCookies: Boolean)

    /** Hit-test data for the context menu, if the user long-pressed a link/image. */
    fun contextMenuData(): ContextMenuData

    fun destroy()
}

/** What the user long-pressed on inside the page. */
data class ContextMenuData(
    val kind: Kind,
    val extra: String?
) {
    enum class Kind { NONE, LINK, IMAGE, TEXT }
}
