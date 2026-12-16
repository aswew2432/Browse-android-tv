package com.example.tvbrave.browser

import android.graphics.Color
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebView.HitTestResult
import com.example.tvbrave.adblock.AdBlocker

/**
 * [BrowserEngine] backed by the platform [WebView].
 */
class WebViewEngine(
    context: android.content.Context,
    private val listener: BrowserEngine.Listener
) : BrowserEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val adBlocker = AdBlocker.get(context)

    private var adBlockEnabled = true
    private var desktopUa = true
    private var blockedCount = 0

    /** Maps https:// URLs that failed back to their plain-http original. */
    private val httpFallbacks = mutableMapOf<String, String>()
    private val attemptedHttpFallbacks = mutableSetOf<String>()

    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    val webView: WebView = WebView(context)

    override val view: View get() = webView

    init {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = DESKTOP_UA
        }
        webView.setBackgroundColor(Color.BLACK)
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, false)

        webView.webViewClient = EngineWebViewClient()
        webView.webChromeClient = EngineWebChromeClient()
        webView.setDownloadListener(EngineDownloadListener())
    }

    override fun loadUrl(url: String) {
        if (url.startsWith("http://", ignoreCase = true)) {
            val upgraded = UrlUtils.upgradeToHttps(url)
            httpFallbacks[upgraded] = url
            webView.loadUrl(upgraded)
        } else {
            webView.loadUrl(url)
        }
    }

    override fun goBack(): Boolean {
        if (webView.canGoBack()) {
            webView.goBack()
            return true
        }
        return false
    }

    override fun goForward(): Boolean {
        if (webView.canGoForward()) {
            webView.goForward()
            return true
        }
        return false
    }

    override fun canGoBack(): Boolean = webView.canGoBack()
    override fun canGoForward(): Boolean = webView.canGoForward()
    override fun reload() = webView.reload()
    override fun stopLoading() = webView.stopLoading()
    override fun currentUrl(): String? = webView.url
    override fun currentTitle(): String? = webView.title
    override fun zoomIn(): Boolean = webView.zoomIn()
    override fun zoomOut(): Boolean = webView.zoomOut()

    override fun setDesktopUserAgent(enabled: Boolean) {
        desktopUa = enabled
        webView.settings.userAgentString = if (enabled) DESKTOP_UA else MOBILE_UA
    }

    override fun isDesktopUserAgent(): Boolean = desktopUa

    override fun setAdBlockEnabled(enabled: Boolean) {
        adBlockEnabled = enabled
    }

    override fun setThirdPartyCookiesBlocked(blocked: Boolean) {
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, !blocked)
    }

    override fun clearData(clearCookies: Boolean) {
        webView.clearCache(true)
        webView.clearHistory()
        WebStorage.getInstance().deleteAllData()
        if (clearCookies) {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies(null)
            cookieManager.flush()
        }
    }

    override fun contextMenuData(): ContextMenuData {
        val hit = webView.hitTestResult ?: return ContextMenuData(ContextMenuData.Kind.NONE, null)
        return when (hit.type) {
            HitTestResult.SRC_ANCHOR_TYPE,
            HitTestResult.SRC_IMAGE_ANCHOR_TYPE ->
                ContextMenuData(ContextMenuData.Kind.LINK, hit.extra)

            HitTestResult.IMAGE_TYPE ->
                ContextMenuData(ContextMenuData.Kind.IMAGE, hit.extra)

            HitTestResult.PHONE_TYPE,
            HitTestResult.EMAIL_TYPE,
            HitTestResult.GEO_TYPE ->
                ContextMenuData(ContextMenuData.Kind.TEXT, hit.extra)

            else -> ContextMenuData(ContextMenuData.Kind.NONE, null)
        }
    }

    fun exitFullscreen() {
        val cb = customViewCallback
        customViewCallback = null
        cb?.onCustomViewHidden()
    }

    override fun destroy() {
        webView.stopLoading()
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        webView.setDownloadListener(null)
        webView.destroy()
    }

    private fun shouldIntercept(uri: Uri?): WebResourceResponse? {
        if (uri == null) return null
        if (adBlockEnabled && adBlocker.shouldBlock(uri.toString())) {
            blockedCount++
            mainHandler.post { listener.onBlockedCountChanged(blockedCount) }
            return WebResourceResponse("text/plain", "utf-8", null)
        }
        return null
    }

    private fun handleNavigation(url: String): Boolean {
        val scheme = Uri.parse(url).scheme?.lowercase()
        return when (scheme) {
            "http", "https" -> {
                if (url.startsWith("http://", ignoreCase = true)) {
                    val upgraded = UrlUtils.upgradeToHttps(url)
                    httpFallbacks[upgraded] = url
                    webView.loadUrl(upgraded)
                } else {
                    webView.loadUrl(url)
                }
                true
            }

            "about" -> false
            else -> listener.onExternalUri(url)
        }
    }

    private inner class EngineWebViewClient : WebViewClient() {
        override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? = shouldIntercept(request?.url)

        override fun shouldOverrideUrlLoading(view: WebView?, url: String): Boolean =
            handleNavigation(url)

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val url = request?.url?.toString() ?: return false
            return handleNavigation(url)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
            blockedCount = 0
            mainHandler.post { listener.onBlockedCountChanged(0) }
            mainHandler.post { listener.onPageStarted(url ?: "") }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            mainHandler.post {
                listener.onUrlChanged(url ?: "")
                listener.onPageFinished(url ?: "")
            }
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrEmpty()) {
                mainHandler.post { listener.onTitleChanged(title) }
            }
        }

        override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            mainHandler.post { listener.onUrlChanged(url ?: "") }
        }

        @android.annotation.TargetApi(android.os.Build.VERSION_CODES.M)
        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: android.webkit.WebResourceError?
        ) {
            val uri = request?.url?.toString() ?: return
            if (!request.isForMainFrame) return
            // HTTPS upgrade failed: fall back to the plain-http original once.
            val fallback = httpFallbacks[uri]
            if (fallback != null && attemptedHttpFallbacks.add(fallback)) {
                webView.loadUrl(fallback)
            }
        }
    }

    private inner class EngineWebChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            mainHandler.post { listener.onProgressChanged(newProgress) }
        }

        override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrEmpty()) {
                mainHandler.post { listener.onTitleChanged(title) }
            }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (view == null) {
                callback?.onCustomViewHidden()
                return
            }
            customViewCallback = callback
            mainHandler.post { listener.onEnterFullscreen(view) }
        }

        override fun onHideCustomView() {
            val cb = customViewCallback
            customViewCallback = null
            mainHandler.post {
                listener.onExitFullscreen()
                cb?.onCustomViewHidden()
            }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?
        ) {
            // Privacy: never grant geolocation from the TV browser.
            callback?.invoke(origin, false, false)
        }

        override fun onJsAlert(
            view: WebView?,
            url: String?,
            message: String?,
            result: android.webkit.JsResult?
        ): Boolean {
            // Dismiss blocking JS alerts so they cannot trap the remote-driven UI.
            result?.confirm()
            return true
        }

        override fun onJsConfirm(
            view: WebView?,
            url: String?,
            message: String?,
            result: android.webkit.JsResult?
        ): Boolean {
            result?.cancel()
            return true
        }

        override fun onJsPrompt(
            view: WebView?,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: android.webkit.JsPromptResult?
        ): Boolean {
            result?.cancel()
            return true
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?
        ): Boolean {
            val parent = view ?: return false
            val temp = WebView(parent.context)
            temp.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView?, url: String): Boolean {
                    mainHandler.post { listener.onNewWindowRequested(url) }
                    v?.destroy()
                    return true
                }

                override fun shouldOverrideUrlLoading(
                    v: WebView?,
                    request: WebResourceRequest?
                ): Boolean {
                    val url = request?.url?.toString() ?: return false
                    mainHandler.post { listener.onNewWindowRequested(url) }
                    v?.destroy()
                    return true
                }
            }
            val transport = resultMsg?.obj as? WebView.WebViewTransport
            transport?.webView = temp
            resultMsg?.sendToTarget()
            return true
        }
    }

    private inner class EngineDownloadListener : DownloadListener {
        override fun onDownloadStart(
            url: String,
            userAgent: String,
            contentDisposition: String,
            mimeType: String,
            contentLength: Long
        ) {
            mainHandler.post {
                listener.onDownloadStart(url, userAgent, contentDisposition, mimeType, contentLength)
            }
        }
    }

    companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Safari/537.36"

        const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; TVBrave) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0.0.0 Mobile Safari/537.36"
    }
}
