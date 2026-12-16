package com.example.tvbrave

import com.example.tvbrave.ui.AddressBarState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the "can't search a second time" bug.
 * The state machine behind the address bar must:
 *  - select all + show the keyboard on focus,
 *  - block only unchanged double-fire submits,
 *  - allow every edited submission (i.e. the page loads each time).
 */
class AddressBarStateTest {

    @Test
    fun `focus selects all and shows the keyboard`() {
        val state = AddressBarState()
        val action = state.onFocusGained()
        assertTrue(action.selectAll)
        assertTrue(action.showKeyboard)
        assertTrue(state.isEditing)
    }

    @Test
    fun `submit loads the page`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("kotlin"))
    }

    @Test
    fun `blank submit is ignored`() {
        val state = AddressBarState()
        assertFalse(state.onSubmitRequested("   "))
    }

    @Test
    fun `double fire of the same submit loads only once`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("cats"))   // IME GO
        assertFalse(state.onSubmitRequested("cats"))  // hardware ENTER, unchanged
        assertFalse(state.onSubmitRequested("cats"))  // any further stray repeats
    }

    @Test
    fun `edited text can always be submitted again`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("cats"))
        state.onTextChanged()
        assertTrue(state.onSubmitRequested("cats"))   // re-typed same text loads again
    }

    @Test
    fun `different text can always be submitted`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("cats"))
        state.onTextChanged()
        assertTrue(state.onSubmitRequested("dogs"))
    }

    @Test
    fun `second search after scrolling works`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("brave search"))
        // user scrolls the page with the cursor...
        state.onFocusGained()     // focuses the bar again
        state.onTextChanged()     // types a new query
        assertTrue(state.onSubmitRequested("android tv"))
    }

    @Test
    fun `programmatic tab url sync is not a user edit`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("cats"))
        state.onProgrammaticTextChange() // PageStarted sets the address bar text
        // unchanged resubmission is still blocked
        assertFalse(state.onSubmitRequested(state.lastSubmittedForTest() ?: "cats"))
    }

    @Test
    fun `focus lost ends editing`() {
        val state = AddressBarState()
        state.onFocusGained()
        state.onFocusLost()
        assertFalse(state.isEditing)
    }

    @Test
    fun `trim happens before comparison`() {
        val state = AddressBarState()
        assertTrue(state.onSubmitRequested("  cats  "))
        assertFalse(state.onSubmitRequested("cats"))
    }
}

/** Test-only accessor: the last submitted text, for assertions. */
private fun AddressBarState.lastSubmittedForTest(): String? {
    val field = AddressBarState::class.java.getDeclaredField("lastSubmitted")
    field.isAccessible = true
    return field.get(this) as String?
}
