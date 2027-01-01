package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.common.biliImageThumbUrl
import com.aritxonly.bdfun.design.AdaptiveCardShape
import com.aritxonly.bdfun.design.rememberMediaCardShape
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 评论图片网格列数：4 张以内 2 列（4 张为 2×2），超过 4 张 3 列（9 张为 3×3）。 */
internal fun commentPictureColumns(count: Int): Int = when {
    count <= 1 -> 1
    count <= 4 -> 2
    else -> 3
}

/** 按图片数量选择缩略图宽度，避免 2 列大格子使用过小的缩略图。 */
private fun commentPictureThumbWidth(count: Int): Int = when {
    count == 1 -> 720
    count <= 4 -> 480
    else -> 320
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommentPictures(urls: List<String>, onOpen: (Int, Rect, Float, List<Rect?>) -> Unit) {
    val density = LocalDensity.current
    val shape = rememberMediaCardShape()
    // 缩略图在窗口里的矩形要交给查看器做共享元素入场，所以这里逐张记录。
    val coordinates = remember(urls) { arrayOfNulls<LayoutCoordinates>(urls.size) }
    if (urls.size == 1) {
        val url = urls[0]
        var ratio by remember(url) { mutableFloatStateOf(0f) }
        CommentPicture(
            url = url,
            index = 0,
            total = 1,
            modifier = Modifier
                .fillMaxWidth(commentSingleImageWidthFraction(ratio))
                .aspectRatio(feedSingleImageAspect(ratio.toDouble())),
            shape = shape,
            density = density,
            coordinates = coordinates,
            onOpen = onOpen,
            onRatio = { ratio = it },
        )
        return
    }
    val columns = commentPictureColumns(urls.size)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 6.dp
        val cellSize = ((maxWidth - gap * (columns - 1)) / columns.toFloat()).coerceAtLeast(1.dp)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            urls.withIndex().chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { (index, url) ->
                        CommentPicture(
                            url = url,
                            index = index,
                            total = urls.size,
                            modifier = Modifier.size(cellSize),
                            shape = shape,
                            density = density,
                            coordinates = coordinates,
                            onOpen = onOpen,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentPicture(
    url: String,
    index: Int,
    total: Int,
    modifier: Modifier,
    shape: AdaptiveCardShape,
    density: Density,
    coordinates: Array<LayoutCoordinates?>,
    onOpen: (Int, Rect, Float, List<Rect?>) -> Unit,
    onRatio: (Float) -> Unit = {},
) {
    val colors = MiuixTheme.colorScheme
    AsyncImage(
        model = rememberImageRequest(biliImageThumbUrl(url, commentPictureThumbWidth(total))),
        contentDescription = "查看评论图片 ${index + 1}/$total",
        contentScale = ContentScale.Crop,
        onSuccess = {
            val drawable = it.result.drawable
            PhotoThumbCache.put(url, drawable.toPhotoBitmapOrNull())
            if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                onRatio(drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight)
            }
        },
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .onPlaced { coordinates[index] = it }
            .clickable(interactionSource = null, indication = null) {
                val origins = coordinates.map { it?.takeIf { node -> node.isAttached }?.boundsInRoot() }
                onOpen(index, origins[index] ?: Rect.Zero, shape.radiusPx(coordinates[index], density), origins)
            },
    )
}

internal fun commentSingleImageWidthFraction(ratio: Float): Float = when {
    ratio <= 0f -> 1f
    ratio < 0.9f -> 0.6f
    ratio <= 1.1f -> 0.8f
    else -> 1f
}
