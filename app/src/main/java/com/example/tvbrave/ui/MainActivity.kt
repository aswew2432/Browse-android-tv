package com.example.tvbrave.ui

import android.Manifest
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
import android.text.Editable
import android.text.TextWatcher
import android.view.ContextMenu
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.webkit.URLUtil
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.tvbrave.R
import com.example.tvbrave.browser.BrowserViewModel
import com.example.tvbrave.browser.ContextMenuData
import com.example.tvbrave.browser.Tab
import com.example.tvbrave.cursor.CursorController
import com.example.tvbrave.cursor.CursorView
import com.example.tvbrave.data.SessionStore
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
 *  - ENTER/NUMPAD_ENTER never fabricate clicks: they reach text fields so a
 *    page's own search box submits correctly. Only CENTER (and gamepad A) click.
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
    private lateinit var addressClear: ImageButton
    private lateinit var blockedBadge: View
    private lateinit var blockedCountView: TextView
    private lateinit var tabsButton: View
    private lateinit var progressBar: ProgressBar
    private lateinit var menuSheet: ViewGroup
    private lateinit var menuScrim: View
    private lateinit var menuPanel: View
    private lateinit var newTabPage: ViewGroup
    private lateinit var newTabSearch: EditText
    private lateinit var recentList: LinearLayout
    private lateinit var cursorController: CursorController

    private val addressBarState = AddressBarState()
    private var updatingAddressBar = false

    private var cursorMode = true
    private var customView: View? = null
    private var exitDialog: AlertDialog? = null
    private var contextDialog: AlertDialog? = null
    private var menuOpen = false

    private val handler = Handler(Looper.getMainLooper())
    private val longBackRunnable = Runnable { showExitDialog() }
    private val hideTopBarRunnable = Runnable {
        // FIX(search bug 1): never auto-hide while the address bar is being
        // edited or the keyboard is open — retry later instead.
        if (addressBar.hasFocus() || isImeVisible() || menuOpen || settings.topBarAutoHide.not()) {
            if (settings.topBarAutoHide) {
                handler.postDelayed(hideTopBarRunnable, TOP_BAR_AUTO_HIDE_MS)
            }
        } else {
            topBar.visibility = View.GONE
            updateBrowserInsets()
        }
    }

    private lateinit var voiceSearch: VoiceSearchHelper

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

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startVoiceSearch()
            } else {
                Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_SHORT).show()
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
        addressClear = findViewById(R.id.address_clear)
        blockedBadge = findViewById(R.id.blocked_badge)
        blockedCountView = findViewById(R.id.blocked_count)
        tabsButton = findViewById(R.id.btn_tabs)
        progressBar = findViewById(R.id.page_progress)
        menuSheet = findViewById(R.id.menu_sheet)
        menuScrim = findViewById(R.id.menu_scrim)
        menuPanel = findViewById(R.id.menu_panel)
        newTabPage = findViewById(R.id.new_tab_page)
        newTabSearch = findViewById(R.id.new_tab_search)
        recentList = findViewById(R.id.recent_list)

        voiceSearch = VoiceSearchHelper(
            this,
            onResult = { phrase ->
                addressBar.setText(phrase)
                submitAddressBar()
            },
            onUnavailable = {
                Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_SHORT).show()
            }
        )

        setupCursor()
        setupTopBar()
        setupAddressBar()
        setupMenuSheet()
        setupNewTabPage()
        setupEventCollection()
        restoreOrCreateTabs()
        handleViewIntent(intent)

        topBar.addOnLayoutChangeListener { _, _, top, _, _, bottom, _, oldTop, oldBottom ->
            if (bottom - top != oldBottom - oldTop) updateBrowserInsets()
        }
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
        blockedBadge.visibility = if (settings.showBlockedBadge) View.VISIBLE else View.GONE
        revealTopBar()
    }

    override fun onPause() {
        super.onPause()
        saveSession()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        cursorController.destroy()
        voiceSearch.destroy()
        if (isFinishing) {
            viewModel.onExit()
            SessionStore.clear(this)
        }
    }

    private fun restoreOrCreateTabs() {
        if (viewModel.tabs.value.isNotEmpty()) return
        val session = SessionStore.load(this)
        if (settings.restoreTabsOnLaunch && session.urls.isNotEmpty()) {
            session.urls.forEach { url -> viewModel.newTab(url) }
            val tabs = viewModel.tabs.value
            val index = session.currentIndex.coerceIn(0, tabs.size - 1)
            viewModel.selectTab(tabs[index].id)
        } else {
            viewModel.newTab(null) // blank tab → new-tab page
        }
    }

    private fun saveSession() {
        val tabs = viewModel.tabs.value
        if (tabs.isEmpty()) return
        val urls = tabs.map { it.url.value }.filter { it.isNotBlank() }
        val currentUrl = viewModel.currentTab.value?.url?.value
        SessionStore.save(
            this,
            urls,
            urls.indexOfFirst { it == currentUrl }.coerceAtLeast(0)
        )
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

        if (exitDialog?.isShowing == true || contextDialog?.isShowing == true) {
            return super.dispatchKeyEvent(event)
        }

        // MEDIA_PLAY_PAUSE / MENU toggles Cursor Mode <-> Native Focus Mode.
        if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || keyCode == KeyEvent.KEYCODE_MENU) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                toggleCursorMode()
            }
            return true
        }

        // Colour-key shortcuts: red=new tab, green=bookmarks, yellow=history, blue=settings.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (keyCode) {
                KeyEvent.KEYCODE_PROG_RED -> {
                    viewModel.newTab(null)
                    return true
                }

                KeyEvent.KEYCODE_PROG_GREEN -> {
                    startActivity(Intent(this, BookmarksActivity::class.java))
                    return true
                }

                KeyEvent.KEYCODE_PROG_YELLOW -> {
                    startActivity(Intent(this, HistoryActivity::class.java))
                    return true
                }

                KeyEvent.KEYCODE_PROG_BLUE -> {
                    startActivity(Intent(this, SettingsActivity::class.java))
                    return true
                }
            }
        }

        // FIX(search bug 1): restart the auto-hide timer on every keystroke.
        if (event.action == KeyEvent.ACTION_DOWN) {
            revealTopBar()
        }

        val imeVisible = isImeVisible()

        // FIX(search bug 3): the address bar is only "active" while the
        // keyboard is actually visible.
        if (addressBar.hasFocus() && imeVisible) {
            return when (keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        submitAddressBar()
                    }
                    true
                }

                else -> super.dispatchKeyEvent(event) // arrows + typing edit the text
            }
        }

        // FIX(search bug 4): while editing a web text field, only CENTER
        // clicks. ENTER and typing keys reach the page (e.g. Enter submits
        // the site's own search box).
        val webFocused = viewModel.currentTab.value?.engine?.view?.isFocused == true
        if (webFocused && imeVisible) {
            return when (keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A -> handleCenter(event)
                else -> super.dispatchKeyEvent(event)
            }
        }

        // Address bar focused but keyboard hidden: release it on navigation keys.
        if (addressBar.hasFocus() && isNavigationKey(keyCode)) {
            addressBar.clearFocus()
            addressBarState.onFocusLost()
        }

        // The menu sheet uses native focus navigation while open.
        if (menuOpen) {
            return super.dispatchKeyEvent(event)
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

                // Only CENTER (and gamepad A) fabricate clicks — see doc comment.
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_BUTTON_A ->
                    return handleCenter(event)
            }
        }

        return super.dispatchKeyEvent(event)
    }

    private fun isNavigationKey(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_BUTTON_A -> true

        else -> false
    }

    /** FIX(search bug 3): keyboard visibility via WindowInsets, not focus alone. */
    private fun isImeVisible(): Boolean {
        val insets = ViewCompat.getRootWindowInsets(window.decorView)
        if (insets != null) {
            return insets.isVisible(WindowInsetsCompat.Type.ime())
        }
        // Pre-API-23 fallback.
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.isActive(addressBar) || imm.isActive(currentFocus)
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
                if (event.repeatCount > 0) {
                    handler.removeCallbacks(longBackRunnable)
                    showExitDialog()
                    return true
                }
                if (menuOpen) {
                    closeMenuSheet()
                    return true
                }
                if (customView != null) {
                    exitFullscreen()
                    return true
                }
                if (addressBar.hasFocus() && isImeVisible()) {
                    hideIme()
                    addressBar.clearFocus()
                    addressBarState.onFocusLost()
                    return true
                }
                handler.postDelayed(longBackRunnable, LONG_BACK_PRESS_MS)
                return true
            }

            KeyEvent.ACTION_UP -> {
                handler.removeCallbacks(longBackRunnable)
                if (customView == null && exitDialog?.isShowing != true && !menuOpen) {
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
        findViewById<ImageButton>(R.id.btn_back).setOnClickListener {
            if (!viewModel.goBack()) {
                Toast.makeText(this, R.string.no_history, Toast.LENGTH_SHORT).show()
            }
        }
        findViewById<ImageButton>(R.id.btn_forward).setOnClickListener { viewModel.goForward() }
        findViewById<ImageButton>(R.id.btn_reload).setOnClickListener {
            if (viewModel.currentTab.value?.loading?.value == true) {
                viewModel.stopLoading()
            } else {
                viewModel.reload()
            }
        }
        findViewById<ImageButton>(R.id.btn_home).setOnClickListener {
            // Home shows the new-tab page (search + favourites + recent).
            showNewTabPage()
        }
        tabsButton.setOnClickListener {
            startActivity(Intent(this, TabSwitcherActivity::class.java))
        }
        findViewById<ImageButton>(R.id.btn_menu).setOnClickListener { openMenuSheet() }
        findViewById<ImageButton>(R.id.btn_mic).setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                startVoiceSearch()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        blockedBadge.setOnClickListener {
            val count = viewModel.currentTab.value?.blockedCount?.value ?: 0
            Toast.makeText(this, getString(R.string.blocked_toast, count), Toast.LENGTH_SHORT).show()
        }
    }

    private fun startVoiceSearch() {
        if (!voiceSearch.isAvailable()) {
            Toast.makeText(this, R.string.voice_unavailable, Toast.LENGTH_SHORT).show()
            return
        }
        Toast.makeText(this, R.string.voice_listening, Toast.LENGTH_SHORT).show()
        voiceSearch.start()
    }

    private fun setupAddressBar() {
        // FIX(search bug 2): focus selects all so typing replaces the URL.
        addressBar.setSelectAllOnFocus(true)

        addressBar.setOnFocusChangeListener { view, hasFocus ->
            if (hasFocus) {
                val action = addressBarState.onFocusGained()
                if (action.selectAll) {
                    addressBar.selectAll()
                }
                if (action.showKeyboard) {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                }
                revealTopBar()
            } else {
                addressBarState.onFocusLost()
            }
        }

        addressBar.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) =
                Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (!updatingAddressBar) {
                    // FIX(search bug 1): a keystroke restarts the auto-hide timer.
                    addressBarState.onTextChanged()
                    revealTopBar()
                }
                addressClear.visibility =
                    if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
            }

            override fun afterTextChanged(s: Editable?) = Unit
        })

        addressClear.setOnClickListener {
            addressBar.setText("")
            addressBar.requestFocus()
        }

        addressBar.setOnEditorActionListener { _, actionId, keyEvent ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_DONE ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                (keyEvent?.keyCode == KeyEvent.KEYCODE_ENTER)
            if (isGo) {
                submitAddressBar()
                true
            } else {
                false
            }
        }
    }

    private fun submitAddressBar() {
        val text = addressBar.text.toString()
        // FIX(search bug 3): never resubmit unchanged text (double-fire guard).
        if (addressBarState.onSubmitRequested(text)) {
            viewModel.loadInCurrentTab(text)
        }
        // FIX(search bug 3): hide the IME, clear focus, focus the WebView and
        // give the cursor back control.
        hideIme()
        addressBar.clearFocus()
        addressBarState.onFocusLost()
        viewModel.currentTab.value?.engine?.view?.requestFocus()
        if (cursorMode) {
            cursorView.visibility = View.VISIBLE
            cursorController.bumpActivity()
        }
    }

    private fun hideIme() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(addressBar.windowToken, 0)
    }

    /** Sync the address bar from the tab URL — only when the user is not editing. */
    private fun syncAddressBarFromTab(url: String) {
        if (addressBar.hasFocus() || addressBarState.isEditing) return
        if (addressBar.text.toString() == url) return
        updatingAddressBar = true
        addressBarState.onProgrammaticTextChange()
        addressBar.setText(url)
        updatingAddressBar = false
        addressClear.visibility = if (url.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun revealTopBar() {
        topBar.visibility = View.VISIBLE
        updateBrowserInsets()
        handler.removeCallbacks(hideTopBarRunnable)
        if (settings.topBarAutoHide) {
            handler.postDelayed(hideTopBarRunnable, TOP_BAR_AUTO_HIDE_MS)
        }
    }

    /** FIX(search bug 5): the top bar pushes the page down instead of covering it. */
    private fun updateBrowserInsets() {
        val topInset =
            if (topBar.visibility == View.VISIBLE && customView == null) topBar.height else 0
        if (browserContainer.paddingTop != topInset) {
            browserContainer.setPadding(0, topInset, 0, 0)
        }
    }

    // ------------------------------------------------------------------
    // Menu side sheet
    // ------------------------------------------------------------------

    private fun setupMenuSheet() {
        menuScrim.setOnClickListener { closeMenuSheet() }
        bindMenuItem(R.id.menu_new_tab) {
            viewModel.newTab(null)
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_add_bookmark) {
            viewModel.addBookmarkForCurrentTab()
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_bookmarks) {
            startActivity(Intent(this, BookmarksActivity::class.java))
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_history) {
            startActivity(Intent(this, HistoryActivity::class.java))
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_zoom_in) {
            viewModel.zoomIn()
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_zoom_out) {
            viewModel.zoomOut()
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_ua_toggle) {
            toggleUserAgent()
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_voice) {
            closeMenuSheet()
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                startVoiceSearch()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        bindMenuItem(R.id.menu_clear_data) {
            viewModel.clearBrowsingData()
            Toast.makeText(this, R.string.data_cleared, Toast.LENGTH_SHORT).show()
            closeMenuSheet()
        }
        bindMenuItem(R.id.menu_settings) {
            startActivity(Intent(this, SettingsActivity::class.java))
            closeMenuSheet()
        }
    }

    private fun bindMenuItem(id: Int, action: () -> Unit) {
        val item = findViewById<View>(id)
        TvFocus.apply(item)
        item.setOnClickListener { action() }
    }

    private fun openMenuSheet() {
        menuOpen = true
        menuSheet.visibility = View.VISIBLE
        menuPanel.translationX = menuPanel.width.toFloat().coerceAtLeast(600f)
        menuPanel.animate().translationX(0f).setDuration(220).start()
        menuScrim.alpha = 0f
        menuScrim.animate().alpha(1f).setDuration(220).start()
        handler.removeCallbacks(hideTopBarRunnable)
        menuPanel.post {
            val first = findViewById<View>(R.id.menu_new_tab)
            if (cursorMode) first.isFocusable = false else first.requestFocus()
        }
    }

    private fun closeMenuSheet() {
        menuOpen = false
        menuPanel.animate().translationX(menuPanel.width.toFloat().coerceAtLeast(600f))
            .setDuration(180).withEndAction {
                if (!menuOpen) menuSheet.visibility = View.GONE
            }.start()
        menuScrim.animate().alpha(0f).setDuration(180).start()
        if (settings.topBarAutoHide) {
            handler.postDelayed(hideTopBarRunnable, TOP_BAR_AUTO_HIDE_MS)
        }
    }

    private fun toggleUserAgent() {
        val tab = viewModel.currentTab.value ?: return
        val next = !tab.engine.isDesktopUserAgent()
        settings.desktopUserAgent = next
        tab.engine.setDesktopUserAgent(next)
        tab.engine.reload()
    }

    // ------------------------------------------------------------------
    // New-tab page
    // ------------------------------------------------------------------

    private fun setupNewTabPage() {
        TvFocus.apply(newTabSearch)
        newTabSearch.setOnEditorActionListener { _, actionId, keyEvent ->
            val isGo = actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                (keyEvent?.keyCode == KeyEvent.KEYCODE_ENTER)
            if (isGo) {
                val text = newTabSearch.text.toString()
                if (addressBarState.onSubmitRequested(text)) {
                    viewModel.loadInCurrentTab(text)
                    hideIme()
                }
                true
            } else {
                false
            }
        }
        val tiles = mapOf(
            R.id.tile_youtube to "https://www.youtube.com",
            R.id.tile_wikipedia to "https://www.wikipedia.org",
            R.id.tile_reddit to "https://www.reddit.com",
            R.id.tile_twitch to "https://www.twitch.tv",
            R.id.tile_x to "https://x.com",
            R.id.tile_brave to viewModel.homeUrl()
        )
        tiles.forEach { (id, url) ->
            val tile = findViewById<View>(id)
            TvFocus.apply(tile as? com.google.android.material.card.MaterialCardView ?: tile)
            tile.setOnClickListener {
                viewModel.openOrReuse(url)
            }
        }
    }

    private fun showNewTabPage() {
        newTabPage.visibility = View.VISIBLE
        newTabPage.bringToFront()
        updateBrowserInsets()
    }

    private fun hideNewTabPage() {
        newTabPage.visibility = View.GONE
    }

    private fun renderRecentHistory() {
        recentList.removeAllViews()
        val recent = viewModel.recentHistory.value.distinctBy { it.url }.take(5)
        recent.forEach { entry ->
            val row = layoutInflater.inflate(R.layout.item_recent, recentList, false)
            val title = row.findViewById<TextView>(R.id.recent_title)
            val url = row.findViewById<TextView>(R.id.recent_url)
            title.text = entry.title
            url.text = entry.url
            TvFocus.apply(row)
            row.setOnClickListener {
                viewModel.openOrReuse(entry.url)
            }
            recentList.addView(row)
        }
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
                        tabsButton.findViewById<TextView>(R.id.tabs_count)?.text =
                            tabs.size.toString()
                    }
                }
                launch {
                    viewModel.currentTab.flatMapLatest { tab ->
                        tab?.url ?: flowOf("")
                    }.collect { url -> syncAddressBarFromTab(url) }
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
                launch {
                    viewModel.recentHistory.collect { renderRecentHistory() }
                }
                launch { viewModel.uiEvents.collect { handleUiEvent(it) } }
            }
        }
    }

    private fun attachTab(tab: Tab) {
        val engineView = tab.engine.view
        if (engineView.parent !== browserContainer) {
            (engineView.parent as? ViewGroup)?.removeView(engineView)
            // Keep the new-tab page above the engine view.
            val newIndex = browserContainer.indexOfChild(newTabPage)
            if (newIndex >= 0) {
                browserContainer.addView(
                    engineView,
                    newIndex,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            } else {
                browserContainer.addView(
                    engineView,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            registerForContextMenu(engineView)
            tab.engine.setAdBlockEnabled(settings.adBlockEnabled)
            tab.engine.setThirdPartyCookiesBlocked(settings.blockThirdPartyCookies)
            tab.engine.setDesktopUserAgent(settings.desktopUserAgent)
        }
        if (tab.url.value.isBlank()) {
            showNewTabPage()
        } else {
            hideNewTabPage()
            syncAddressBarFromTab(tab.url.value)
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
                hideNewTabPage()
                syncAddressBarFromTab(event.url)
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
            WindowInsetsCompat.Type.systemBars()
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
            WindowInsetsCompat.Type.systemBars()
        )
        updateBrowserInsets()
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
    // Exit dialog / downloads / external links
    // ------------------------------------------------------------------

    private fun showExitDialog() {
        if (exitDialog?.isShowing == true) return
        exitDialog = AlertDialog.Builder(this)
            .setTitle(R.string.exit_confirm_title)
            .setMessage(R.string.exit_confirm_message)
            .setPositiveButton(R.string.yes) { _, _ ->
                viewModel.onExit()
                SessionStore.clear(this)
                finishAffinity()
            }
            .setNegativeButton(R.string.no, null)
            .show()
    }

    private fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        val needsPermission =
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q &&
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            pendingDownload = PendingDownload(url, userAgent, contentDisposition, mimeType)
            storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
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
