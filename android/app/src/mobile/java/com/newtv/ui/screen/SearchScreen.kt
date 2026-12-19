package com.newtv.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.newtv.ui.data.Media
import com.newtv.ui.preview.PreviewData
import com.newtv.ui.theme.NewTvTheme

@Composable
fun SearchScreen(onBack: () -> Unit, onMediaClick: (Media) -> Unit, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    val results = if (query.isBlank()) PreviewData.category else PreviewData.category.filter { it.name.contains(query, ignoreCase = true) }
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("输入片名搜索（聚合搜索）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        items(results, key = { it.id }) { media ->
            Card(onClick = { onMediaClick(media) }, modifier = Modifier.fillMaxWidth()) {
                Text(media.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SearchPreview() { NewTvTheme { SearchScreen(onBack = {}, onMediaClick = {}) } }
