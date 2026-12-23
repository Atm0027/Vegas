/**
 * Vegas desktop: «Atrás» and the search field, always at the top of the content.
 * Licensed under GPL-3.0
 */

package dev.alextorres.vegas.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import com.metrolist.innertube.YouTube
import dev.alextorres.vegas.desktop.ui.theme.panel
import kotlinx.coroutines.delay

private const val SUGGESTION_DELAY_MS = 300L

/** Long enough for a click on a suggestion to land before the list goes away. */
private const val BLUR_DELAY_MS = 200L

@Composable
fun TopBar(search: SearchState, canGoBack: Boolean, onBack: () -> Unit, onSearch: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = canGoBack, modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.panel, CircleShape)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, Strings.BACK)
        }
        SearchField(search, onSearch, Modifier.weight(1f, fill = false).widthIn(max = 560.dp))
    }
}

@Composable
private fun SearchField(search: SearchState, onSearch: (String) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf(emptyList<String>()) }
    val text = search.text

    LaunchedEffect(text, focused) {
        if (!focused) delay(BLUR_DELAY_MS)
        if (!focused || text.isBlank() || text == search.submitted) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(SUGGESTION_DELAY_MS)
        suggestions = YouTube.searchSuggestions(text).getOrNull()?.queries.orEmpty().take(8)
    }

    fun submit(query: String) {
        if (query.isBlank()) return
        suggestions = emptyList()
        onSearch(query)
        focusManager.clearFocus()
    }

    Box(modifier) {
        BasicTextField(
            value = search.value,
            onValueChange = { search.value = it },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit(text) }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(search.focus)
                .typingField { focused = it }
                .onPreviewKeyEvent { e ->
                    (e.key == Key.Escape).also { if (it && e.type == KeyEventType.KeyDown) focusManager.clearFocus() }
                },
            decorationBox = { field ->
                val shape = RoundedCornerShape(22.dp)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .background(colors.panel, shape)
                        .border(1.dp, if (focused) colors.primary else colors.onSurface.copy(alpha = 0f), shape)
                        .padding(start = 16.dp, end = 6.dp),
                ) {
                    Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
                    Box(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        if (text.isEmpty()) {
                            Text(Strings.SEARCH_HINT, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        field()
                    }
                    if (text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                search.value = TextFieldValue()
                                search.requestFocus()
                            },
                            modifier = Modifier.size(32.dp),
                        ) { Icon(Icons.Rounded.Close, Strings.CLEAR, Modifier.size(18.dp)) }
                    } else if (!focused) {
                        Text(
                            Strings.SEARCH_SHORTCUT,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier
                                .padding(end = 10.dp)
                                .border(1.dp, colors.onSurface.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            },
        )
        if (suggestions.isNotEmpty()) {
            val below = with(LocalDensity.current) { 50.dp.roundToPx() }
            Popup(offset = IntOffset(0, below)) {
                Surface(color = colors.surfaceContainerHigh, shape = RoundedCornerShape(20.dp), shadowElevation = 8.dp, modifier = Modifier.width(520.dp)) {
                    Column(Modifier.padding(8.dp)) {
                        suggestions.forEach { s ->
                            Text(
                                s,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { submit(s) }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
