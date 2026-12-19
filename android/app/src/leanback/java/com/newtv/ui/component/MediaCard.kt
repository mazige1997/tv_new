/*
 * 结构对齐 tv-samples/JetStreamCompose 的 presentation/common/MovieCard.kt：
 * StandardCardContainer + Surface(onClick, shape, border=focusedBorder, scale) 。
 * 焦点由 tv-material 的 Surface 原生处理，不再有自研焦点管理器。
 */
package com.newtv.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.StandardCardContainer
import androidx.tv.material3.Surface
import com.newtv.ui.theme.CardBorderWidth
import com.newtv.ui.theme.CardShape

@Composable
fun MediaCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: @Composable () -> Unit = {},
    image: @Composable BoxScope.() -> Unit,
) {
    StandardCardContainer(
        modifier = modifier,
        title = title,
        imageCard = {
            Surface(
                onClick = onClick,
                shape = ClickableSurfaceDefaults.shape(CardShape),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(width = CardBorderWidth, color = MaterialTheme.colorScheme.onSurface),
                        shape = CardShape,
                    ),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                content = image,
            )
        },
    )
}
