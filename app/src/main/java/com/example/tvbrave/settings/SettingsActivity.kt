package com.example.tvbrave.settings

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.tvbrave.R
import com.example.tvbrave.browser.SearchEngine
import com.example.tvbrave.cursor.CursorView
import com.example.tvbrave.data.UpdateChecker
import com.example.tvbrave.ui.TvFocus
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.launch

/**
 * Two-pane TV settings: category sidebar on the left, rounded setting cards
 * on the right. Strong D-pad focus (scale 1.05 + glowing orange border).
 * BACK returns focus to the sidebar first, then exits.
 */
class SettingsActivity : AppCompatActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    private lateinit var contentContainer: FrameLayout
    private lateinit var sidebarItems: Map<Int, View>

    private var selectedCategory = R.id.cat_general

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        contentContainer = findViewById(R.id.settings_category_container)

        sidebarItems = mapOf(
            R.id.cat_general to findViewById(R.id.cat_general),
            R.id.cat_cursor to findViewById(R.id.cat_cursor),
            R.id.cat_privacy to findViewById(R.id.cat_privacy),
            R.id.cat_search to findViewById(R.id.cat_search),
            R.id.cat_appearance to findViewById(R.id.cat_appearance),
            R.id.cat_about to findViewById(R.id.cat_about)
        )

        sidebarItems.forEach { (id, item) ->
            TvFocus.apply(item)
            item.setOnClickListener { selectCategory(id) }
        }

        selectCategory(R.id.cat_general)
        findViewById<View>(R.id.cat_general).requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_BACK) {
            // BACK returns to the sidebar first, then exits.
            val focus = currentFocus
            if (focus != null && isInside(focus, contentContainer)) {
                sidebarItems[selectedCategory]?.requestFocus()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun isInside(view: View, ancestor: ViewGroup): Boolean {
        var parent: ViewGroup? = view.parent as? ViewGroup
        while (parent != null) {
            if (parent === ancestor) return true
            parent = parent.parent as? ViewGroup
        }
        return false
    }

    private fun selectCategory(categoryId: Int) {
        selectedCategory = categoryId
        sidebarItems.forEach { (id, item) ->
            item.isSelected = id == categoryId
            if (item is MaterialCardView) {
                item.strokeWidth =
                    if (id == categoryId) TvFocus.dp(item, 3f).toInt() else TvFocus.dp(item, 1f).toInt()
                val strokeColor = androidx.core.content.ContextCompat.getColorStateList(
                    this,
                    if (id == categoryId) R.color.brave_orange else R.color.surface_highlight
                ) ?: android.content.res.ColorStateList.valueOf(TvFocus.FOCUS_COLOR)
                item.setStrokeColor(strokeColor)
            }
        }
        contentContainer.removeAllViews()
        val layout = when (categoryId) {
            R.id.cat_general -> R.layout.settings_category_general
            R.id.cat_cursor -> R.layout.settings_category_cursor
            R.id.cat_privacy -> R.layout.settings_category_privacy
            R.id.cat_search -> R.layout.settings_category_search
            R.id.cat_appearance -> R.layout.settings_category_appearance
            else -> R.layout.settings_category_about
        }
        layoutInflater.inflate(layout, contentContainer, true)
        bindControls(categoryId)
    }

    private fun bindControls(categoryId: Int) {
        when (categoryId) {
            R.id.cat_general -> bindGeneral()
            R.id.cat_cursor -> bindCursor()
            R.id.cat_privacy -> bindPrivacy()
            R.id.cat_search -> bindSearch()
            R.id.cat_appearance -> bindAppearance()
            R.id.cat_about -> bindAbout()
        }
    }

    // ---- General ----

    private fun bindGeneral() {
        bindSwitch(
            R.id.sw_desktop_ua,
            R.id.card_desktop_ua,
            valueId = R.id.value_desktop_ua,
            get = { viewModel.desktopUserAgent },
            set = { viewModel.desktopUserAgent = it }
        )
        bindSwitch(
            R.id.sw_restore_tabs,
            R.id.card_restore_tabs,
            valueId = R.id.value_restore_tabs,
            get = { viewModel.restoreTabsOnLaunch },
            set = { viewModel.restoreTabsOnLaunch = it }
        )
    }

    // ---- Cursor ----

    private fun bindCursor() {
        val preview = findViewById<CursorView>(R.id.cursor_preview)
        preview.setPointerColor(viewModel.cursorColor)
        preview.setPointerSize(viewModel.cursorSizeDp)
        preview.setPosition(TvFocus.dp(preview, 30f), TvFocus.dp(preview, 18f))

        val sizeSlider = findViewById<Slider>(R.id.sl_cursor_size)
        val speedSlider = findViewById<Slider>(R.id.sl_cursor_speed)
        val sizeValue = findViewById<TextView>(R.id.value_cursor_size)
        val speedValue = findViewById<TextView>(R.id.value_cursor_speed)

        sizeSlider.value = viewModel.cursorSizeDp
        sizeValue.text = getString(R.string.cursor_size_value, viewModel.cursorSizeDp)
        sizeSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.cursorSizeDp = value
                preview.setPointerSize(value)
                sizeValue.text = getString(R.string.cursor_size_value, value)
            }
        }

        speedSlider.value = viewModel.cursorSpeed
        speedValue.text = getString(R.string.cursor_speed_value, viewModel.cursorSpeed)
        speedSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                viewModel.cursorSpeed = value
                speedValue.text = getString(R.string.cursor_speed_value, value)
            }
        }

        val swatchIds = listOf(
            R.id.swatch_0, R.id.swatch_1, R.id.swatch_2,
            R.id.swatch_3, R.id.swatch_4, R.id.swatch_5
        )
        swatchIds.forEachIndexed { index, id ->
            val swatch = findViewById<View>(id)
            val color = SettingsRepository.CURSOR_COLORS[index]
            swatch.background.setTint(color)
            TvFocus.applySwatch(swatch)
            swatch.setOnClickListener {
                viewModel.cursorColor = color
                preview.setPointerColor(color)
                markSelectedSwatch(swatchIds, index)
            }
        }
        val selected = SettingsRepository.CURSOR_COLORS.indexOfFirst { it == viewModel.cursorColor }
        markSelectedSwatch(swatchIds, selected.coerceAtLeast(0))
    }

    private fun markSelectedSwatch(ids: List<Int>, selectedIndex: Int) {
        ids.forEachIndexed { index, id ->
            val swatch = findViewById<View>(id)
            swatch.alpha = if (index == selectedIndex) 1f else 0.55f
            (swatch.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
                it.setMargins(
                    if (index == selectedIndex) 6 else 2,
                    if (index == selectedIndex) 6 else 2,
                    if (index == selectedIndex) 6 else 2,
                    if (index == selectedIndex) 6 else 2
                )
                swatch.layoutParams = it
            }
        }
    }

    // ---- Privacy & Shields ----

    private fun bindPrivacy() {
        bindSwitch(
            R.id.sw_adblock,
            R.id.card_adblock,
            valueId = R.id.value_adblock,
            get = { viewModel.adBlockEnabled },
            set = { viewModel.adBlockEnabled = it }
        )
        bindSwitch(
            R.id.sw_cookies,
            R.id.card_cookies,
            valueId = R.id.value_cookies,
            get = { viewModel.blockThirdPartyCookies },
            set = { viewModel.blockThirdPartyCookies = it }
        )
        bindSwitch(
            R.id.sw_clear_on_exit,
            R.id.card_clear_on_exit,
            valueId = R.id.value_clear_on_exit,
            get = { viewModel.clearDataOnExit },
            set = { viewModel.clearDataOnExit = it }
        )
        val clearNow = findViewById<View>(R.id.card_clear_now)
        TvFocus.apply(clearNow)
        clearNow.setOnClickListener {
            com.example.tvbrave.browser.TabManager.currentTab()?.engine?.clearData(
                clearCookies = true
            )
            Toast.makeText(this, R.string.data_cleared, Toast.LENGTH_SHORT).show()
        }
    }

    // ---- Search ----

    private fun bindSearch() {
        val card = findViewById<View>(R.id.card_search_engine)
        val value = findViewById<TextView>(R.id.value_search_engine)
        value.text = viewModel.searchEngine.displayName
        TvFocus.apply(card)
        card.setOnClickListener {
            val engines = SearchEngine.values()
            val names = engines.map { it.displayName }.toTypedArray()
            val checked = engines.indexOf(viewModel.searchEngine)
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.setting_search_engine)
                .setSingleChoiceItems(names, checked) { dialog, which ->
                    viewModel.selectSearchEngine(engines[which])
                    value.text = engines[which].displayName
                    dialog.dismiss()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    // ---- Appearance ----

    private fun bindAppearance() {
        bindSwitch(
            R.id.sw_topbar_autohide,
            R.id.card_topbar_autohide,
            valueId = R.id.value_topbar_autohide,
            get = { viewModel.topBarAutoHide },
            set = { viewModel.topBarAutoHide = it }
        )
        bindSwitch(
            R.id.sw_blocked_badge,
            R.id.card_blocked_badge,
            valueId = R.id.value_blocked_badge,
            get = { viewModel.showBlockedBadge },
            set = { viewModel.showBlockedBadge = it }
        )
    }

    // ---- About ----

    private fun bindAbout() {
        val versionView = findViewById<TextView>(R.id.value_version)
        versionView.text = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.4"
        } catch (e: Exception) {
            "1.0.4"
        }

        val updateCard = findViewById<View>(R.id.card_check_update)
        val updateStatus = findViewById<TextView>(R.id.value_update_status)
        updateStatus.setText(R.string.update_not_checked)
        TvFocus.apply(updateCard)
        updateCard.setOnClickListener {
            updateStatus.setText(R.string.update_checking)
            lifecycleScope.launch {
                val tag = UpdateChecker.fetchLatestTag()
                when {
                    tag == null -> updateStatus.setText(R.string.update_failed)
                    UpdateChecker.isNewer(tag, versionView.text.toString()) -> {
                        updateStatus.text = getString(R.string.update_available, tag)
                        updateCard.setOnClickListener {
                            startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(UpdateChecker.RELEASES_PAGE)
                                )
                            )
                        }
                    }

                    else -> updateStatus.setText(R.string.update_up_to_date)
                }
            }
        }

        val licenseCard = findViewById<View>(R.id.card_license)
        TvFocus.apply(licenseCard)
        licenseCard.setOnClickListener {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.license)
                .setMessage(R.string.license_text)
                .setPositiveButton(R.string.ok, null)
                .show()
        }
    }

    // ---- Shared binding helpers ----

    private fun bindSwitch(
        switchId: Int,
        cardId: Int,
        valueId: Int,
        get: () -> Boolean,
        set: (Boolean) -> Unit
    ) {
        val toggle = findViewById<MaterialSwitch>(switchId)
        val card = findViewById<View>(cardId)
        val value = findViewById<TextView>(valueId)

        fun render(on: Boolean) {
            toggle.isChecked = on
            value.setText(if (on) R.string.on else R.string.off)
        }
        render(get())

        toggle.setOnCheckedChangeListener { _, isChecked ->
            set(isChecked)
            render(isChecked)
        }
        // The whole card toggles too — easy to hit with the cursor.
        TvFocus.apply(card)
        card.setOnClickListener {
            val next = !toggle.isChecked
            toggle.isChecked = next
            set(next)
            render(next)
        }
    }
}
