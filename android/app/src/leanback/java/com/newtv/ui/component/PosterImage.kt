/*
 * 逐行对齐 tv-samples/JetStreamCompose 的 presentation/common/PosterImage.kt:28-42。
 * coil 加载真实海报：订阅数据 vod_pic 经 TvCoreModule.imageUrl 代理后可加载。
 */
package com.newtv.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.newtv.ui.data.Media

@Composable
fun PosterImage(
    media: Media,
    modifier: Modifier = Modifier,
) {
    AsyncImage(
        modifier = modifier,
        model = ImageRequest.Builder(LocalContext.current)
            .crossfade(true)
            .data(media.posterUri.ifBlank { null })
            .build(),
        contentDescription = media.name,
        contentScale = ContentScale.Crop,
    )
}
