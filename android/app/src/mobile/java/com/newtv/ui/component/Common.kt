package com.newtv.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.newtv.data.Vod
import com.newtv.ui.theme.BrandBlue
import com.newtv.ui.theme.FillGray
import com.newtv.ui.theme.Ink
import com.newtv.ui.theme.InkSecondary
import com.newtv.ui.theme.InkTertiary

/** 海报图：Coil 加载 + 纯色占位，加载失败回退图标，避免空白块。 */
@Composable
fun PosterImage(url: String, name: String, modifier: Modifier = Modifier) {
    if (url.isBlank()) {
        PosterFallback(modifier)
        return
    }
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
        contentDescription = name,
        contentScale = ContentScale.Crop,
        modifier = modifier,
        loading = { Box(Modifier.fillMaxSize().background(FillGray)) },
        error = { PosterFallback(Modifier.fillMaxSize()) },
    )
}

@Composable
private fun PosterFallback(modifier: Modifier = Modifier) {
    Box(modifier.background(FillGray), contentAlignment = Alignment.Center) {
        Icon(
            Icons.Default.Movie,
            contentDescription = null,
            tint = Color(0xFFC4C9D2),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** 通用海报卡片：2:3 封面 + 集数角标 + 单行标题（首页/搜索/我的复用）。 */
@Composable
fun PosterCard(
    name: String,
    pic: String,
    remarks: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = Color.Transparent,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(FillGray),
            ) {
                PosterImage(pic, name, Modifier.fillMaxSize())
                if (remarks.isNotBlank()) {
                    Text(
                        text = remarks,
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .background(Color.Black.copy(alpha = 0.62f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = name,
                color = Ink,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 5.dp, start = 1.dp, end = 1.dp, bottom = 2.dp),
            )
        }
    }
}

@Composable
fun VodPosterCard(vod: Vod, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PosterCard(name = vod.name, pic = vod.pic, remarks = vod.remarks, onClick = onClick, modifier = modifier)
}

/** LazyVerticalGrid 的 3 列影片条目（索引参与 key，规避聚合搜索重复 id 崩溃）。 */
fun LazyGridScope.vodGridItems(items: List<Vod>, onClick: (Vod) -> Unit) {
    itemsIndexed(items, key = { index, vod -> "${vod.id}_${vod.name}_$index" }) { _, vod ->
        VodPosterCard(vod, onClick = { onClick(vod) })
    }
}

/** 主流 App 风格标签胶囊：选中蓝底蓝字，未选灰底深灰字（替代默认大号 FilterChip）。 */
@Composable
fun TagChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (selected) BrandBlue.copy(alpha = 0.10f) else FillGray,
        contentColor = if (selected) BrandBlue else InkSecondary,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingIcon != null) {
                Icon(
                    leadingIcon,
                    contentDescription = null,
                    tint = if (selected) BrandBlue else InkTertiary,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

/** 栏目标题：左侧加粗标题，右侧轻量操作（如 换一换 / 清空）。 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    actionIcon: ImageVector? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Ink,
            modifier = Modifier.weight(1f),
        )
        if (subtitle != null) {
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = InkTertiary)
        }
        if (onAction != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAction)
                    .padding(start = 8.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (actionIcon != null) {
                    Icon(actionIcon, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                }
                if (actionText != null) {
                    Text(text = actionText, fontSize = 12.sp, color = InkSecondary)
                }
            }
        }
    }
}

/** 空态：图标圆底 + 标题 + 说明 + 可选操作按钮。 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(50)).background(FillGray),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = InkTertiary, modifier = Modifier.size(28.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = Ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 14.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (onAction != null && actionText != null) {
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                modifier = Modifier.padding(top = 16.dp).height(38.dp),
            ) {
                Text(actionText, fontSize = 14.sp)
            }
        }
    }
}

/** 小号加载指示（28dp 细线，避免默认大号 spinner 喧宾夺主）。 */
@Composable
fun LoadingView(text: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = BrandBlue,
            strokeWidth = 3.dp,
        )
        if (!text.isNullOrBlank()) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = InkTertiary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}
