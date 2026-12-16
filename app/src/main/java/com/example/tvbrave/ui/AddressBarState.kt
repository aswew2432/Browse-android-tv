package com.example.tvbrave.ui

/**
 * Pure (JVM-testable) state machine behind the address bar.
 *
 * Fixes the "can't search a second time" bug class:
 *  - [onFocusGained] always selects all + shows the keyboard so typing
 *    replaces the old URL instead of appending to it.
 *  - [onSubmitRequested] blocks only *double fires* of an unchanged submit
 *    (e.g. IME GO + hardware ENTER for one user action); any edit makes the
 *    text submittable again, so the page loads every time the user searches.
 */
class AddressBarState {

    data class FocusAction(val selectAll: Boolean, val showKeyboard: Boolean)

    /** True while the bar is focused and being edited. */
    var isEditing: Boolean = false
        private set

    private var lastSubmitted: String? = null
    private var editedSinceSubmit: Boolean = true

    fun onFocusGained(): FocusAction {
        isEditing = true
        return FocusAction(selectAll = true, showKeyboard = true)
    }

    fun onFocusLost() {
        isEditing = false
    }

    /** The user typed something — the text is submittable again. */
    fun onTextChanged() {
        editedSinceSubmit = true
    }

    /** Programmatic text update (tab URL sync) — not a user edit. */
    fun onProgrammaticTextChange() {
        editedSinceSubmit = false
    }

    /**
     * @return true when the text should be loaded. Blank text and repeated
     * unchanged submissions (double fires) return false.
     */
    fun onSubmitRequested(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty()) return false
        if (!editedSinceSubmit && text == lastSubmitted) return false
        lastSubmitted = text
        editedSinceSubmit = false
        isEditing = false
        return true
    }
}
