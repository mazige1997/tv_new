/*
 * 结构对齐 tv-samples/JetStreamCompose 的 DashboardTopBar.kt：
 * tv.material3 TabRow + Tab(onFocus/onClick)；本版用默认 indicator 简化。
 */
package com.newtv.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import com.newtv.ui.Screens

@Composable
fun TopBar(
    selected: Screens,
    tabs: List<Screens>,
    onSelect: (Screens) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    TabRow(
        modifier = modifier.fillMaxWidth().padding(horizontal = 48.dp, vertical = 12.dp),
        selectedTabIndex = selectedIndex,
    ) {
        tabs.forEachIndexed { index, screen ->
            Tab(
                modifier = Modifier.height(36.dp),
                selected = index == selectedIndex,
                onFocus = { onSelect(screen) },
                onClick = { onSelect(screen) },
            ) {
                Text(
                    text = screen.label.ifEmpty { screen.name },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}
