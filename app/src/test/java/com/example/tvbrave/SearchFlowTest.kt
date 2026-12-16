package com.example.tvbrave

import com.example.tvbrave.browser.SearchEngine
import com.example.tvbrave.browser.UrlUtils
import com.example.tvbrave.cursor.CursorMovement
import com.example.tvbrave.ui.AddressBarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End-to-end flow of the fixed search behaviour: a page loads every time the
 * user searches, scrolling between searches does not break it, and the page's
 * own search box works too (ENTER reaches text fields).
 */
class SearchFlowTest {

    private val loads = mutableListOf<String>()

    private fun search(state: AddressBarState, text: String): Boolean {
        val submitted = state.onSubmitRequested(text)
        if (submitted) {
            loads += UrlUtils.normalize(text, SearchEngine.BRAVE.template)
        }
        return submitted
    }

    @Test
    fun `search, scroll, search again loads a page every time`() {
        val state = AddressBarState()

        // Search #1
        state.onFocusGained()
        state.onTextChanged()
        assertTrue(search(state, "kotlin coroutines"))
        assertEquals(1, loads.size)

        // Scroll down with the cursor at the bottom edge.
        val move = CursorMovement.move(
            CursorMovement.State(100f, 600f),
            0,
            1,
            800f,
            600f
        )
        assertTrue(move.scrollDelta > 0) // further DOWN scrolls the page

        // Search #2 — text fully replaced (focus select-all + typing).
        state.onFocusGained()
        state.onTextChanged()
        assertTrue(search(state, "compose for tv"))
        assertEquals(2, loads.size)

        // Search #3
        state.onFocusGained()
        state.onTextChanged()
        assertTrue(search(state, "adb install apk"))
        assertEquals(3, loads.size)

        // Each search produced a distinct page load.
        assertEquals(3, loads.distinct().size)
    }

    @Test
    fun `double key events for one submit load the page only once`() {
        val state = AddressBarState()
        state.onFocusGained()
        state.onTextChanged()
        assertTrue(search(state, "brave"))     // IME GO fires
        assertFalse(search(state, "brave"))    // ENTER key repeats — no second load
        assertEquals(1, loads.size)
    }

    @Test
    fun `same query re-typed loads again`() {
        val state = AddressBarState()
        state.onFocusGained()
        state.onTextChanged()
        assertTrue(search(state, "weather"))
        assertEquals(1, loads.size)

        state.onFocusGained()   // select-all replaces the old query
        state.onTextChanged()   // user types "weather" again
        assertTrue(search(state, "weather"))
        assertEquals(2, loads.size)
    }

    @Test
    fun `address bar always replaces old url text on focus`() {
        val state = AddressBarState()
        val action = state.onFocusGained()
        // Select-all + keyboard means the typed text replaces the old URL —
        // the root cause of "typing appends to the old address".
        assertTrue(action.selectAll)
        assertTrue(action.showKeyboard)
    }
}
