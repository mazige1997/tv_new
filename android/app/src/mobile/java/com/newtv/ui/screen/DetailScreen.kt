package com.newtv.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.viewmodel.MainViewModel

@Composable
fun DetailScreen(vm: MainViewModel, itemId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    BackHandler(onBack = onBack)
    androidx.compose.runtime.LaunchedEffect(itemId) { vm.loadDetail(itemId) }

    val state by vm.detail.collectAsStateWithLifecycle()
    Column(modifier = modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(16.dp)) {
            Button(onClick = onBack) { Text("返回") }
        }
        when (val s = state) {
            is LoadState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is LoadState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.message, color = MaterialTheme.colorScheme.error)
            }
            is LoadState.NeedConfig -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("尚未加载站点")
            }
            is LoadState.Success -> {
                val media = s.data
                Card(modifier = Modifier.fillMaxWidth().height(180.dp).padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(media.name, style = MaterialTheme.typography.titleLarge)
                        Text(media.remarks, style = MaterialTheme.typography.bodyMedium)
                        Row(modifier = Modifier.padding(top = 12.dp)) {
                            Button(onClick = {}) { Text("▶ 播放") }
                        }
                    }
                }
            }
        }
    }
}
