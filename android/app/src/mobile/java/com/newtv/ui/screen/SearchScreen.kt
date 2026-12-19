package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.newtv.data.LoadState
import com.newtv.data.Vod
import com.newtv.viewmodel.MainViewModel

@Composable
fun SearchScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onMediaClick: (Vod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by vm.searchQuery.collectAsStateWithLifecycle()
    val result by vm.searchResult.collectAsStateWithLifecycle()
    val words by vm.searchWords.collectAsStateWithLifecycle()

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setSearchQuery(it) },
                placeholder = { Text("输入片名搜索（聚合搜索）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { Button(onClick = { vm.search(query) }) { Text("搜索") } },
            )
        }
        item {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onBack) { Text("返回") }
                androidx.compose.material3.TextButton(onClick = { vm.clearSearchWords() }) { Text("清空历史") }
            }
        }
        if (words.isNotEmpty()) {
            item {
                Text("搜索历史", style = MaterialTheme.typography.titleSmall)
                androidx.compose.foundation.layout.Row {
                    words.take(8).forEach { w ->
                        androidx.compose.material3.FilterChip(
                            selected = false,
                            onClick = { vm.setSearchQuery(w); vm.search(w) },
                            label = { Text(w) },
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
            }
        }
        when (val state = result) {
            is LoadState.Loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            is LoadState.NeedConfig -> item { Text("输入关键词搜索所有已配置站点",
                style = MaterialTheme.typography.bodyMedium) }
            is LoadState.Error -> item { Text(state.message, color = MaterialTheme.colorScheme.error) }
            is LoadState.Success -> items(state.data, key = { it.id }) { media ->
                Card(onClick = { onMediaClick(media) }, modifier = Modifier.fillMaxWidth()) {
                    Text(media.name, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
