/**
 * Vegas desktop: what is written in the search field at the top and what was last searched. It lives
 * as long as the window, so results are still there after leaving and coming back.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

class SearchState {
    val focus = FocusRequester()
    var value by mutableStateOf(TextFieldValue())
    var submitted by mutableStateOf("")
        private set

    val text: String get() = value.text

    fun submit(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        value = TextFieldValue(q, TextRange(q.length))
        submitted = q
    }

    /** Puts the cursor in the field with its text selected, ready to be replaced. */
    fun requestFocus() {
        value = value.copy(selection = TextRange(0, text.length))
        runCatching { focus.requestFocus() }
    }
}
