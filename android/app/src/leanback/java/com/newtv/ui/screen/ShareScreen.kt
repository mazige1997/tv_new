/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/screens/profile/ProfileScreen.kt：
 * Surface 卡片布局 + @Preview。
 */
package com.newtv.ui.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.newtv.ui.theme.NewTvTheme

@Composable
fun ShareScreen(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(onClick = {}, modifier = Modifier.fillMaxWidth(0.6f)) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    onClick = {},
                    modifier = Modifier.padding(16.dp).fillMaxWidth(0.5f),
                    colors = androidx.tv.material3.ClickableSurfaceDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Text("QR", color = MaterialTheme.colorScheme.surface, modifier = Modifier.padding(48.dp))
                }
                Text("远程推送 / 传输", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 12.dp))
                Text(
                    "手机扫码后可向电视推送搜索与配置。\n本地 Rust HTTP 服务提供文件传输与管理页。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Preview(device = Devices.TV_1080p, showBackground = true, name = "TV")
@Composable
private fun ShareScreenPreview() {
    NewTvTheme { ShareScreen() }
}
