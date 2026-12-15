package com.retrobit.app.ui.screens

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import coil.compose.AsyncImage
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.ui.components.RetroPanel
import com.retrobit.app.ui.components.tvFocus
import kotlinx.coroutines.launch

/**
 * Web image picker for custom covers: the title is editable, results are plain image links,
 * and choosing one downloads it into the same custom-cover slot as a local pick.
 */
@Composable
fun CoverWebSearchDialog(
    vm: AppViewModel,
    game: LibraryGame,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    // The visible query matches what the web search sends, so "box art" can be edited out.
    val defaultQuery = remember(game.id) {
        listOf(game.title, ConsoleCatalog.searchLabel(game.consoleId, game.fileName), "box art")
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }
    var query by remember(game.id) { mutableStateOf(defaultQuery) }
    var results by remember(game.id) { mutableStateOf<List<String>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var applied by remember { mutableStateOf(false) }
    var fieldFocusable by remember(game.id) { mutableStateOf(false) }
    var queryFieldFocused by remember { mutableStateOf(false) }
    var searchButtonFocused by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val firstResultFocus = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    fun runSearch() {
        val term = query.trim()
        if (term.isEmpty() || loading) return
        keyboardController?.hide()
        scope.launch {
            loading = true
            results = vm.searchCoverImages(term)
            loading = false
            withFrameNanos { }
            if (applied) return@launch
            runCatching { firstResultFocus.requestFocus() }
        }
    }

    LaunchedEffect(game.id) {
        keyboardController?.hide()
        withFrameNanos { }
        // Focus the search button, not the field: focusing a text box pops the keyboard on
        // phones/tablets, and the keyboard should only open after the user focuses the field.
        runCatching { searchFocus.requestFocus() }
        withFrameNanos { }
        fieldFocusable = true
        loading = true
        results = vm.searchCoverImages(defaultQuery)
        loading = false
        withFrameNanos { }
        if (!applied && !queryFieldFocused && !results.isNullOrEmpty()) {
            runCatching { firstResultFocus.requestFocus() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BindPhonePadDialog(onDismiss = onDismiss)
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
            )
        }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.78f)),
            contentAlignment = Alignment.Center
        ) {
            RetroPanel(
                Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.9f)
                    .padding(12.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.cover_web_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                game.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.cancel))
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            // The field and the search button sit above the gallery; D-pad Down
                            // jumps straight to the first image instead of an invisible scroll
                            // container, so a gamepad can reach the results in one press.
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown &&
                                    (queryFieldFocused || searchButtonFocused) && !results.isNullOrEmpty()
                                ) {
                                    runCatching { firstResultFocus.requestFocus() }.isSuccess
                                } else {
                                    false
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text(stringResource(R.string.cover_web_query)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                            modifier = Modifier
                                .weight(1f)
                                .focusProperties { canFocus = fieldFocusable }
                                .onFocusChanged {
                                    queryFieldFocused = it.hasFocus
                                    if (it.isFocused) keyboardController?.show()
                                }
                        )
                        Spacer(Modifier.width(10.dp))
                        OutlinedButton(
                            onClick = { runSearch() },
                            enabled = !loading && query.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .focusRequester(searchFocus)
                                .tvFocus(RoundedCornerShape(12.dp))
                                .onFocusChanged { searchButtonFocused = it.isFocused }
                        ) {
                            Icon(Icons.Rounded.Search, null, Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.search))
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).padding(top = 12.dp)) {
                        when {
                            loading -> Row(
                                Modifier.align(Alignment.Center),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.cover_web_loading),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            results == null -> Text(
                                stringResource(R.string.cover_web_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp)
                            )
                            results.isNullOrEmpty() -> Text(
                                stringResource(R.string.cover_web_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp)
                            )
                            else -> LazyVerticalGrid(
                                columns = GridCells.Adaptive(118.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                // The scroll container would otherwise take D-pad focus first,
                                // leaving one invisible stop between the field and the gallery.
                                modifier = Modifier.focusProperties { canFocus = false }
                            ) {
                                itemsIndexed(results.orEmpty(), key = { _, url -> url }) { index, url ->
                                    val shape = RoundedCornerShape(10.dp)
                                    AsyncImage(
                                        model = url,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(3f / 4f)
                                            .clip(shape)
                                            .tvFocus(shape)
                                            .then(if (index == 0) Modifier.focusRequester(firstResultFocus) else Modifier)
                                            .clickable {
                                                if (applied) return@clickable
                                                applied = true
                                                vm.setCustomCoverFromUrl(game.id, url)
                                                onDismiss()
                                            }
                                            .background(Color(0xFF101318))
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        stringResource(R.string.cover_web_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
