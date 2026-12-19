/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 presentation/screens/search/SearchScreen.kt:
 * Surface(onClick=focusRequester.requestFocus) + BasicTextField(decorationBox/focusRequester/
 * onKeyEvent DPAD/keyboardActions Search) + MoviesRow 结果。
 */
package com.newtv.ui.screen

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.data.toMedia
import com.newtv.ui.component.MediaRow
import com.newtv.ui.data.Media
import com.newtv.ui.theme.CardShape
import com.newtv.ui.theme.NewTvTheme

@Composable
fun SearchScreen(
    vm: com.newtv.viewmodel.MainViewModel,
    onBack: () -> Unit,
    onMediaClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val searchState by vm.searchResult.collectAsStateWithLifecycle()
    val historyWords by vm.searchWords.collectAsStateWithLifecycle()
    val results: List<Media> = when (val s = searchState) {
        is com.newtv.data.LoadState.Success -> s.data.map { it.toMedia() }
        else -> emptyList()
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            androidx.compose.foundation.layout.Row {
                androidx.tv.material3.Button(onClick = onBack) { Text("返回") }
                androidx.tv.material3.Button(onClick = { vm.clearSearchWords() },
                    modifier = Modifier.padding(start = 12.dp)) { Text("清空历史") }
            }
        }
        if (historyWords.isNotEmpty()) {
            item {
                Text("搜索历史", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp))
                androidx.compose.foundation.layout.Row {
                    historyWords.take(6).forEach { w ->
                        androidx.tv.material3.Button(
                            onClick = { vm.setSearchQuery(w); vm.search(w) },
                            modifier = Modifier.padding(end = 8.dp),
                        ) { Text(w) }
                    }
                }
            }
        }
        item {
            Surface(
                onClick = { focusRequester.requestFocus() },
                shape = ClickableSurfaceDefaults.shape(CardShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(
                            width = if (isFocused) 2.dp else 1.dp,
                            color = animateColorAsState(
                                targetValue = if (isFocused) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                label = "",
                            ).value,
                        ),
                        shape = CardShape,
                    ),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            ) {
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { vm.setSearchQuery(it); vm.search(it) },
                    decorationBox = { inner ->
                        Box(Modifier.padding(vertical = 16.dp).padding(start = 20.dp)) {
                            inner()
                            if (searchQuery.isEmpty()) {
                                Text("输入片名搜索（聚合搜索）", style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = 8.dp)
                        .focusRequester(focusRequester)
                        .onKeyEvent {
                            if (it.nativeKeyEvent.action == KeyEvent.ACTION_UP) {
                                when (it.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_DOWN -> focusManager.moveFocus(FocusDirection.Down)
                                    KeyEvent.KEYCODE_DPAD_UP -> focusManager.moveFocus(FocusDirection.Up)
                                    KeyEvent.KEYCODE_BACK -> focusManager.moveFocus(FocusDirection.Exit)
                                }
                            }
                            true
                        },
                    cursorBrush = Brush.verticalGradient(
                        listOf(LocalContentColor.current, LocalContentColor.current),
                    ),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { /* 即时过滤，无需额外动作 */ }),
                    maxLines = 1,
                    interactionSource = interactionSource,
                    textStyle = MaterialTheme.typography.titleSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            }
        }
        item {
            if (results.isNotEmpty()) {
                MediaRow(modifier = Modifier.fillMaxSize().padding(top = 16.dp), title = "搜索结果", items = results, onMediaClick = onMediaClick)
            } else if (searchQuery.isNotBlank()) {
                Text("搜索中或无结果…", style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SearchScreenPreview() {
    NewTvTheme { Text("搜索预览") }
}
