package com.example.tvbrave.settings

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.example.tvbrave.R
import java.util.Locale

/**
 * 10-foot settings screen: large rows, each row steppable with D-pad
 * left/right or +/- buttons under the remote cursor.
 */
class SettingsActivity : AppCompatActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    private lateinit var searchEngineValue: TextView
    private lateinit var uaValue: TextView
    private lateinit var adBlockValue: TextView
    private lateinit var cookiesValue: TextView
    private lateinit var clearOnExitValue: TextView
    private lateinit var cursorSizeValue: TextView
    private lateinit var cursorSpeedValue: TextView
    private lateinit var cursorColorValue: TextView
    private lateinit var cursorColorPreview: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        searchEngineValue = findViewById(R.id.value_search_engine)
        uaValue = findViewById(R.id.value_ua)
        adBlockValue = findViewById(R.id.value_adblock)
        cookiesValue = findViewById(R.id.value_cookies)
        clearOnExitValue = findViewById(R.id.value_clear_on_exit)
        cursorSizeValue = findViewById(R.id.value_cursor_size)
        cursorSpeedValue = findViewById(R.id.value_cursor_speed)
        cursorColorValue = findViewById(R.id.value_cursor_color)
        cursorColorPreview = findViewById(R.id.preview_cursor_color)

        bindStepper(R.id.btn_search_engine_minus) { stepSearchEngine(-1) }
        bindStepper(R.id.btn_search_engine_plus) { stepSearchEngine(1) }
        bindStepper(R.id.btn_ua_minus) { stepUa(-1) }
        bindStepper(R.id.btn_ua_plus) { stepUa(1) }
        bindStepper(R.id.btn_adblock_minus) { stepAdBlock(-1) }
        bindStepper(R.id.btn_adblock_plus) { stepAdBlock(1) }
        bindStepper(R.id.btn_cookies_minus) { stepCookies(-1) }
        bindStepper(R.id.btn_cookies_plus) { stepCookies(1) }
        bindStepper(R.id.btn_clear_on_exit_minus) { stepClearOnExit(-1) }
        bindStepper(R.id.btn_clear_on_exit_plus) { stepClearOnExit(1) }
        bindStepper(R.id.btn_cursor_size_minus) { stepCursorSize(-1) }
        bindStepper(R.id.btn_cursor_size_plus) { stepCursorSize(1) }
        bindStepper(R.id.btn_cursor_speed_minus) { stepCursorSpeed(-1) }
        bindStepper(R.id.btn_cursor_speed_plus) { stepCursorSpeed(1) }
        bindStepper(R.id.btn_cursor_color_minus) { stepCursorColor(-1) }
        bindStepper(R.id.btn_cursor_color_plus) { stepCursorColor(1) }

        findViewById<Button>(R.id.btn_settings_back).setOnClickListener { finish() }

        refresh()
    }

    private fun bindStepper(id: Int, action: () -> Unit) {
        findViewById<Button>(id).setOnClickListener {
            action()
            refresh()
        }
    }

    private fun stepSearchEngine(direction: Int) {
        if (direction > 0) {
            viewModel.nextSearchEngine()
        } else {
            val all = com.example.tvbrave.browser.SearchEngine.values()
            val idx = all.indexOf(viewModel.searchEngine)
            viewModel.searchEngine = all[(idx + all.size - 1) % all.size]
        }
    }

    private fun stepUa(direction: Int) {
        viewModel.desktopUserAgent = direction > 0
    }

    private fun stepAdBlock(direction: Int) {
        viewModel.adBlockEnabled = direction > 0
    }

    private fun stepCookies(direction: Int) {
        viewModel.blockThirdPartyCookies = direction > 0
    }

    private fun stepClearOnExit(direction: Int) {
        viewModel.clearDataOnExit = direction > 0
    }

    private fun stepCursorSize(direction: Int) {
        viewModel.cursorSizeDp = viewModel.cursorSizeDp + direction * 4f
    }

    private fun stepCursorSpeed(direction: Int) {
        viewModel.cursorSpeed = (viewModel.cursorSpeed + direction * 0.25f)
    }

    private fun stepCursorColor(direction: Int) {
        if (direction > 0) {
            viewModel.nextCursorColor()
        } else {
            val colors = SettingsRepository.CURSOR_COLORS
            val idx = colors.indexOfFirst { it == viewModel.cursorColor }
            viewModel.cursorColor = colors[(idx + colors.size - 1) % colors.size]
        }
    }

    @SuppressLint("SetTextI18n")
    private fun refresh() {
        searchEngineValue.text = viewModel.searchEngine.displayName
        uaValue.text = onOff(viewModel.desktopUserAgent)
        adBlockValue.text = onOff(viewModel.adBlockEnabled)
        cookiesValue.text = onOff(viewModel.blockThirdPartyCookies)
        clearOnExitValue.text = onOff(viewModel.clearDataOnExit)
        cursorSizeValue.text = String.format(Locale.US, "%.0f dp", viewModel.cursorSizeDp)
        cursorSpeedValue.text = String.format(Locale.US, "%.2fx", viewModel.cursorSpeed)
        cursorColorValue.text = colorName(viewModel.cursorColor)
        cursorColorPreview.setBackgroundColor(viewModel.cursorColor)
    }

    private fun onOff(enabled: Boolean): String =
        getString(if (enabled) R.string.on else R.string.off)

    private fun colorName(color: Int): String = when (color) {
        0xFF3B82F6.toInt() -> getString(R.string.color_blue)
        0xFFEF4444.toInt() -> getString(R.string.color_red)
        0xFF22C55E.toInt() -> getString(R.string.color_green)
        0xFFF59E0B.toInt() -> getString(R.string.color_amber)
        0xFFF472B6.toInt() -> getString(R.string.color_pink)
        else -> getString(R.string.color_white)
    }
}
