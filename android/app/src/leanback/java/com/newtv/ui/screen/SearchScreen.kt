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
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.ui.component.MediaRow
import com.newtv.ui.data.Media
import com.newtv.ui.preview.PreviewData
import com.newtv.ui.theme.CardShape
import com.newtv.ui.theme.NewTvTheme

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onMediaClick: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val results = if (searchQuery.isBlank()) PreviewData.category
    else PreviewData.category.filter { it.name.contains(searchQuery, ignoreCase = true) }

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            androidx.tv.material3.Button(onClick = onBack) { Text("返回") }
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
                    onValueChange = { searchQuery = it },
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
            MediaRow(modifier = Modifier.fillMaxSize().padding(top = 16.dp), title = "搜索结果", items = results, onMediaClick = onMediaClick)
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun SearchScreenPreview() {
    NewTvTheme { SearchScreen(onBack = {}, onMediaClick = {}) }
}
