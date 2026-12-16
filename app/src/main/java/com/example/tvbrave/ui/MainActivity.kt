package com.example.tvbrave.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.ContextMenu
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.URLUtil
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tvbrave.R
import com.example.tvbrave.browser.BrowserViewModel
import com.example.tvbrave.browser.ContextMenuData
import com.example.tvbrave.browser.Tab
import com.example.tvbrave.cursor.CursorController
import com.example.tvbrave.cursor.CursorView
import com.example.tvbrave.settings.SettingsActivity
import com.example.tvbrave.settings.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The browser screen: WebView + auto-hiding top bar + remote cursor overlay.
 *
 * Input model:
 *  - Cursor Mode (default): D-pad moves the on-screen pointer, CENTER clicks
 *    (hold = long press / context menu), edge-hits scroll the page.
 *  - Native Focus Mode: D-pad drives normal leanback focus navigation.
 *  - MEDIA_PLAY_PAUSE or MENU toggles between the two modes.
 *  - Real mouse/keyboard input is passed through natively.
 */
class MainActivity : AppCompatActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private lateinit var settings: SettingsRepository

    private lateinit var root: FrameLayout
    private lateinit var browserContainer: FrameLayout
    private lateinit var fullscreenContainer: FrameLayout
    private lateinit var topBar: ViewGroup
    private lateinit var cursorView: CursorView
    private lateinit var addressBar: EditText
    private lateinit var blockedCountView: TextView
    private lateinit var tabsButton: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var cursorController: CursorController

    private var cursorMode = true
    private var customView: View? = null
    private var exitDialog: AlertDialog? = null
    private var menuDialog: AlertDialog? = null
    private var contextDialog: AlertDialog? = null

    private val handler = Handler(Looper.getMainLooper())
    private val longBackRunnable = Runnable { showExitDialog() }
    private val hideTopBarRunnable = Runnable { topBar.visibility = View.GONE }

    private data class PendingDownload(
        val url: String,
        val userAgent: String,
        val contentDisposition: String,
        val mimeType: String
    )

    private var pendingDownload: PendingDownload? = null

    private val storagePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingDownload
            pendingDownload = null
            if (pending != null) {
                if (granted) {
                    performDownload(pending)
                } else {
                    Toast.makeText(this, R.string.download_failed, Toast.LENGTH_LONG).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        settings = SettingsRepository(this)

        root = findViewById(R.id.root_container)
        browserContainer = findViewById(R.id.browser_container)
        fullscreenContainer = findViewById(R.id.fullscreen_container)
        topBar = findViewById(R.id.top_bar)
        cursorView = findViewById(R.id.cursor_view)
        addressBar = findViewById(R.id.address_bar)
        blockedCountView = findViewById(R.id.blocked_count)
        tabsButton = findViewById(R.id.btn_tabs)
        progressBar = findViewById(R.id.page_progress)

        setupCursor()
        setupTopBar()
        setupAddressBar()
        setupEventCollection()

        if (viewModel.tabs.value.isEmpty()) {
            viewModel.newTab(viewModel.homeUrl())
        }

        handleViewIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent != null) handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) {
            val data = intent.data?.toString()
            if (!data.isNullOrBlank()) {
                viewModel.openOrReuse(data)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.applyPrivacySettings()
        cursorController.setSpeedScale(settings.cursorSpeed)
        cursorController.setPointerSize(settings.cursorSizeDp)
        cursorController.setPointerColor(settings.cursorColor)
        revealTopBar()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        cursorController.destroy()
        if (isFinishing) {
            viewModel.onExit()
        }
    }

    // ------------------------------------------------------------------
    // Cursor overlay
    // ------------------------------------------------------------------

    private fun setupCursor() {
        cursorController = CursorController(root, cursorView)
        cursorController.setSpeedScale(settings.cursorSpeed)
        cursorController.setPointerSize(settings.cursorSizeDp)
        cursorController.setPointerColor(settings.cursorColor)
        cursorController.onEdgeScroll = { deltaY ->
            viewModel.currentTab.value?.engine?.webView?.scrollBy(0, deltaY.toInt())
        }
        cursorController.onCursorMoved = { _, y ->
            if (cursorMode && y < topBar.height + resources.displayMetrics.density * 24) {
                revealTopBar()
            }
        }
    }

    private fun toggleCursorMode() {
        cursorMode = !cursorMode
        if (cursorMode) {
            cursorView.visibility = View.VISIBLE
            cursorController.bumpActivity()
            Toast.makeText(this, R.string.cursor_mode_on, Toast.LENGTH_SHORT).show()
        } else {
            cursorView.visibility = View.GONE
            Toast.makeText(this, R.string.native_mode_on, Toast.LENGTH_SHORT).show()
            viewModel.currentTab.value?.engine?.view?.requestFocus()
        }
    }

    // ------------------------------------------------------------------
    // Key / mouse input
    // ------------------------------------------------------------------

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return handleBackKey(event)
        }

        // Never steal keys from dialogs (their own windows usually get them first).
        if (exitDialog?.isShowing == true || menuDialog?.isShowing == true ||
            contextDialog?.isShowing == true
        ) {
            return super.dispatchKeyEvent(event)
        }

        // MEDIA_PLAY_PAUSE / MENU toggles Cursor Mode <-> Native Focus Mode.
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                toggleCursorMode()
            }
            return true
        }

        // While a text field is being edited, arrows type/scroll text.
        val focused = currentFocus
        if (focused is EditText) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER ||
                keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
            ) {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    submitAddressBar()
                }
                return true
            }
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            if (imm.isActive(focused)) {
                return super.dispatchKeyEvent(event)
            }
            // IME closed but the field still focused: release it and let the
            // cursor mode handle this key press.
            focused.clearFocus()
        }

        if (cursorMode) {
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> return handleDirection(CursorController.Dir.UP, event)
                KeyEvent.KEYCODE_DPAD_DOWN ->
                    return handleDirection(CursorController.Dir.DOWN, event)

                KeyEvent.KEYCODE_DPAD_LEFT ->
                    return handleDirection(CursorController.Dir.LEFT, event)

                KeyEvent.KEYCODE_DPAD_RIGHT ->
                    return handleDirection(CursorController.Dir.RIGHT, event)

                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_BUTTON_A -> return handleCenter(event)
            }
        }

        return super.dispatchKeyEvent(event)
    }

    private fun handleDirection(direction: Int, event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                cursorController.onDirectionDown(direction)
                cursorController.bumpActivity()
            }

            KeyEvent.ACTION_UP -> cursorController.onDirectionUp(direction)
        }
        return true
    }

    private fun handleCenter(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> cursorController.onCenterDown()
            KeyEvent.ACTION_UP -> cursorController.onCenterUp()
        }
        return true
    }

    private fun handleBackKey(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Long-press BACK (or key repeat) shows the exit confirmation.
                if (event.repeatCount > 0) {
                    handler.removeCallbacks(longBackRunnable)
                    showExitDialog()
                    return true
                }
                if (customView != null) {
                    exitFullscreen()
                    return true
                }
                val focused = currentFocus
                if (focused is EditText) {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    if (imm.isActive(focused)) {
                        imm.hideSoftInputFromWindow(focused.windowToken, 0)
                        focused.clearFocus()
                        return true
                    }
                }
                handler.postDelayed(longBackRunnable, LONG_BACK_PRESS_MS)
                return true
            }

            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longBackRunnable)
                if (customView == null && exitDialog?.isShowing != true) {
                    if (!viewModel.goBack()) {
                        showExitDialog()
                    }
                }
                return true
            }
        }
        return true
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        // Real mouse: keep the overlay cursor under the pointer.
        if (ev.isFromSource(InputDevice.SOURCE_MOUSE)) {
            cursorController.moveTo(ev.x, ev.y)
            if (ev.action == MotionEvent.ACTION_DOWN &&
                ev.buttonState and MotionEvent.BUTTON_SECONDARY != 0
            ) {
                showPageContextMenu()
                return true
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            event.action == MotionEvent.ACTION_HOVER_MOVE
        ) {
            cursorController.moveTo(event.x, event.y)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    // ------------------------------------------------------------------
    // Top bar / address bar
    // ------------------------------------------------------------------

    private fun setupTopBar() {
        findViewById<Button>(R.id.btn_back).setOnClickListener {
            if (!viewModel.goBack()) {
                Toast.makeText(this, R.string.no_history, Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<Button>(R.id.btn_forward).setOnClickListener { viewModel.goForward() }
        findViewById<Button>(R.id.btn_reload).setOnClickListener {
            if (viewModel.currentTab.value?.loading?.value == true) {
                viewModel.stopLoading()
            } else {
                viewModel.reload()
            }
        }
        findViewById<Button>(R.id.btn_home).setOnClickListener { viewModel.openHome() }
        tabsButton.setOnClickListener {
            startActivity(Intent(this, TabSwitcherActivity::class.java))
        }
        findViewById<Button>(R.id.btn_menu).setOnClickListener { openMenuDialog() }
        blockedCountView.setOnClickListener {
            val count = viewModel.currentTab.value?.blockedCount?.value ?: 0
            Toast.makeText(this, getString(R.string.blocked_toast, count), Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupAddressBar() {
        addressBar.setOnEditorActionListener { _, actionId, keyEvent ->
            val isGo = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE ||
                actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH ||
                (keyEvent?.keyCode == KeyEvent.KEYCODE_ENTER)
            if (isGo) {
                submitAddressBar()
                true
            } else {
                false
            }
        }
        addressBar.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                revealTopBar()
            }
        }
    }

    private fun submitAddressBar() {
        val text = addressBar.text.toString()
        if (text.isNotBlank()) {
            viewModel.loadInCurrentTab(text)
        }
        addressBar.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(addressBar.windowToken, 0)
    }

    private fun revealTopBar() {
        topBar.visibility = View.VISIBLE
        handler.removeCallbacks(hideTopBarRunnable)
        handler.postDelayed(hideTopBarRunnable, TOP_BAR_AUTO_HIDE_MS)
    }

    // ------------------------------------------------------------------
    // State collection
    // ------------------------------------------------------------------

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun setupEventCollection() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.currentTab.collect { tab -> if (tab != null) attachTab(tab) }
                }
                launch {
                    viewModel.tabs.collect { tabs ->
                        tabsButton.text = getString(R.string.tabs_count, tabs.size)
                    }
                }
                launch {
                    viewModel.currentTab.flatMapLatest { tab ->
                        tab?.url ?: flowOf("")
                    }.collect { url ->
                        if (!addressBar.hasFocus() && addressBar.text.toString() != url) {
                            addressBar.setText(url)
                        }
                    }
                }
                launch {
                    viewModel.currentTab.flatMapLatest { tab ->
                        tab?.blockedCount ?: flowOf(0)
                    }.collect { count ->
                        blockedCountView.text = count.toString()
                    }
                }
                launch {
                    viewModel.currentTab.flatMapLatest { tab ->
                        tab?.loading ?: flowOf(false)
                    }.collect { loading ->
                        if (loading) revealTopBar()
                    }
                }
                launch { viewModel.uiEvents.collect { handleUiEvent(it) } }
            }
        }
    }

    private fun attachTab(tab: Tab) {
        val engineView = tab.engine.view
        if (engineView.parent === browserContainer) return
        (engineView.parent as? ViewGroup)?.removeView(engineView)
        browserContainer.removeAllViews()
        browserContainer.addView(
            engineView,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        registerForContextMenu(engineView)
        tab.engine.setAdBlockEnabled(settings.adBlockEnabled)
        tab.engine.setThirdPartyCookiesBlocked(settings.blockThirdPartyCookies)
        tab.engine.setDesktopUserAgent(settings.desktopUserAgent)
        if (!addressBar.hasFocus()) {
            addressBar.setText(tab.url.value)
        }
    }

    private fun handleUiEvent(event: BrowserViewModel.UiEvent) {
        when (event) {
            is BrowserViewModel.UiEvent.Progress -> {
                if (event.progress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = event.progress
                } else {
                    progressBar.visibility = View.GONE
                }
            }

            is BrowserViewModel.UiEvent.PageStarted -> {
                if (!addressBar.hasFocus()) {
                    addressBar.setText(event.url)
                }
            }

            is BrowserViewModel.UiEvent.PageFinished -> Unit

            is BrowserViewModel.UiEvent.ExternalUri -> openExternalUri(event.uri)

            is BrowserViewModel.UiEvent.EnterFullscreen -> enterFullscreen(event.view)

            is BrowserViewModel.UiEvent.ExitFullscreen -> exitFullscreenUi()

            is BrowserViewModel.UiEvent.Download -> {
                enqueueDownload(
                    event.url,
                    event.userAgent,
                    event.contentDisposition,
                    event.mimeType
                )
            }

            is BrowserViewModel.UiEvent.Toast ->
                Toast.makeText(this, event.message, Toast.LENGTH_SHORT).show()
        }
    }

    // ------------------------------------------------------------------
    // Fullscreen video
    // ------------------------------------------------------------------

    private fun enterFullscreen(view: View) {
        customView = view
        browserContainer.visibility = View.GONE
        topBar.visibility = View.GONE
        cursorView.visibility = View.GONE
        progressBar.visibility = View.GONE
        fullscreenContainer.visibility = View.VISIBLE
        (view.parent as? ViewGroup)?.removeView(view)
        fullscreenContainer.addView(
            view,
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.getInsetsController(window, window.decorView).hide(
            androidx.core.view.WindowInsetsCompat.Type.systemBars()
        )
    }

    private fun exitFullscreenUi() {
        customView?.let { fullscreenContainer.removeView(it) }
        customView = null
        fullscreenContainer.visibility = View.GONE
        browserContainer.visibility = View.VISIBLE
        if (cursorMode) {
            cursorView.visibility = View.VISIBLE
        }
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        WindowCompat.getInsetsController(window, window.decorView).show(
            androidx.core.view.WindowInsetsCompat.Type.systemBars()
        )
    }

    private fun exitFullscreen() {
        val engine = viewModel.currentTab.value?.engine
        if (engine != null) {
            engine.exitFullscreen()
        } else {
            exitFullscreenUi()
        }
    }

    // ------------------------------------------------------------------
    // Context menu (CENTER long-press / mouse right-click)
    // ------------------------------------------------------------------

    override fun onCreateContextMenu(
        menu: ContextMenu?,
        v: View?,
        menuInfo: ContextMenu.ContextMenuInfo?
    ) {
        super.onCreateContextMenu(menu, v, menuInfo)
        val data = viewModel.currentTab.value?.engine?.contextMenuData()
            ?: ContextMenuData(ContextMenuData.Kind.NONE, null)
        when (data.kind) {
            ContextMenuData.Kind.LINK -> {
                menu?.add(0, MENU_OPEN_NEW_TAB, 0, R.string.open_in_new_tab)
                menu?.add(0, MENU_COPY_LINK, 1, R.string.copy_link)
                menu?.add(0, MENU_ADD_BOOKMARK, 2, R.string.add_bookmark)
            }

            ContextMenuData.Kind.IMAGE -> {
                menu?.add(0, MENU_OPEN_NEW_TAB, 0, R.string.open_in_new_tab)
                menu?.add(0, MENU_COPY_LINK, 1, R.string.copy_image_address)
            }

            else -> {
                menu?.add(0, MENU_RELOAD, 0, R.string.reload)
                menu?.add(0, MENU_ADD_BOOKMARK, 1, R.string.add_bookmark)
            }
        }
    }

    override fun onContextItemSelected(item: android.view.MenuItem): Boolean {
        val data = viewModel.currentTab.value?.engine?.contextMenuData()
            ?: ContextMenuData(ContextMenuData.Kind.NONE, null)
        return when (item.itemId) {
            MENU_OPEN_NEW_TAB -> {
                val url = data.extra
                if (!url.isNullOrBlank()) viewModel.openUrlInNewTab(url)
                true
            }

            MENU_COPY_LINK -> {
                val text = data.extra
                if (!text.isNullOrBlank()) copyToClipboard(text)
                true
            }

            MENU_RELOAD -> {
                viewModel.reload()
                true
            }

            MENU_ADD_BOOKMARK -> {
                viewModel.addBookmarkForCurrentTab()
                true
            }

            else -> super.onContextItemSelected(item)
        }
    }

    /** Programmatic context menu for mouse right-click (no long-press view chain). */
    private fun showPageContextMenu() {
        val data = viewModel.currentTab.value?.engine?.contextMenuData()
            ?: ContextMenuData(ContextMenuData.Kind.NONE, null)
        val labels = mutableListOf(getString(R.string.reload), getString(R.string.add_bookmark))
        val actions = mutableListOf<() -> Unit>(
            { viewModel.reload() },
            { viewModel.addBookmarkForCurrentTab() }
        )
        if (!data.extra.isNullOrBlank() && data.kind != ContextMenuData.Kind.NONE) {
            labels.add(0, getString(R.string.open_in_new_tab))
            actions.add(0, { viewModel.openUrlInNewTab(data.extra!!) })
            labels.add(1, getString(R.string.copy_link))
            actions.add(1, { copyToClipboard(data.extra!!) })
        }
        contextDialog = AlertDialog.Builder(this)
            .setTitle(R.string.page_menu)
            .setItems(labels.toTypedArray()) { _, which -> actions[which]() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("TVBrave", text))
        Toast.makeText(this, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    // ------------------------------------------------------------------
    // Menu dialog / exit dialog
    // ------------------------------------------------------------------

    private fun openMenuDialog() {
        val items = arrayOf(
            getString(R.string.new_tab),
            getString(R.string.add_bookmark),
            getString(R.string.bookmarks),
            getString(R.string.history),
            getString(R.string.zoom_in),
            getString(R.string.zoom_out),
            getString(if (isDesktopUa()) R.string.switch_to_mobile else R.string.switch_to_desktop),
            getString(R.string.clear_browsing_data),
            getString(R.string.settings)
        )
        menuDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> viewModel.newTab(viewModel.homeUrl())
                    1 -> viewModel.addBookmarkForCurrentTab()
                    2 -> startActivity(Intent(this, BookmarksActivity::class.java))
                    3 -> startActivity(Intent(this, HistoryActivity::class.java))
                    4 -> viewModel.zoomIn()
                    5 -> viewModel.zoomOut()
                    6 -> toggleUserAgent()
                    7 -> viewModel.clearBrowsingData()
                    8 -> startActivity(Intent(this, SettingsActivity::class.java))
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun isDesktopUa(): Boolean =
        viewModel.currentTab.value?.engine?.isDesktopUserAgent() ?: settings.desktopUserAgent

    private fun toggleUserAgent() {
        val tab = viewModel.currentTab.value ?: return
        val next = !tab.engine.isDesktopUserAgent()
        settings.desktopUserAgent = next
        tab.engine.setDesktopUserAgent(next)
        tab.engine.reload()
    }

    private fun showExitDialog() {
        if (exitDialog?.isShowing == true) return
        exitDialog = AlertDialog.Builder(this)
            .setTitle(R.string.exit_confirm_title)
            .setMessage(R.string.exit_confirm_message)
            .setPositiveButton(R.string.yes) { _, _ ->
                viewModel.onExit()
                finishAffinity()
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    // ------------------------------------------------------------------
    // Downloads / external links
    // ------------------------------------------------------------------

    private fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        val needsPermission =
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
                androidx.core.content.ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingDownload = PendingDownload(url, userAgent, contentDisposition, mimeType)
            storagePermissionLauncher.launch(
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            return
        }
        performDownload(PendingDownload(url, userAgent, contentDisposition, mimeType))
    }

    private fun performDownload(download: PendingDownload) {
        try {
            val fileName = URLUtil.guessFileName(
                download.url,
                download.contentDisposition,
                download.mimeType
            )
            val request = DownloadManager.Request(Uri.parse(download.url))
            request.setTitle(fileName)
            request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            if (download.mimeType.isNotBlank()) {
                request.setMimeType(download.mimeType)
            }
            val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
            Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun openExternalUri(uri: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val TOP_BAR_AUTO_HIDE_MS = 5_000L
        private const val LONG_BACK_PRESS_MS = 700L

        private const val MENU_OPEN_NEW_TAB = 1001
        private const val MENU_COPY_LINK = 1002
        private const val MENU_RELOAD = 1003
        private const val MENU_ADD_BOOKMARK = 1004
    }
}
