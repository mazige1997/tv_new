/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/common/Loading.kt & Error.kt。
 */
package com.newtv.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text

@Composable
fun Loading(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayMedium) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(text = "加载中…", style = style)
    }
}

@Composable
fun ErrorState(modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displayMedium) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Text(text = "加载失败", style = style)
    }
}
