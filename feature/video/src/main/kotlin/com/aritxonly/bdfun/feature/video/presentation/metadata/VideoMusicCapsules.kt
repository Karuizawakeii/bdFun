package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Alignment
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoMusic
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.modal.MiuixBottomSheet
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Music
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMusicCapsules(music: List<VideoMusic>, slots: VideoDetailTailSlots) {
    val first = music.firstOrNull() ?: return
    var expanded by remember(music) { mutableStateOf(false) }
    val open = slots.openMusic(first.jumpUrl)
    val foreground = MiuixTheme.colorScheme.onBackground
    // 与合集对齐。下方推荐列表自带 14dp 顶部间距，无需叠加底部留白。
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = videoSectionGap)
        .widthIn(max = 320.dp).clip(RoundedCornerShape(50))
        .background(LocalTeakContentColors.current.groupedBackground)
        .clickable(enabled = first.hasLink || music.size > 1) {
            if (first.hasLink) open() else expanded = true
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(MiuixIcons.Regular.Music, "发现音乐", Modifier.size(17.dp), tint = foreground)
        Text(first.label, color = foreground, fontSize = 13.sp, maxLines = 1,
            modifier = Modifier.weight(1f, fill = false).padding(vertical = 7.dp)
                .musicMarquee())
        if (music.size > 1) {
            Box(Modifier.size(36.dp).clickable { expanded = true }, contentAlignment = Alignment.Center) {
                Icon(MiuixIcons.Regular.ChevronForward, "查看更多音乐", Modifier.size(16.dp), tint = foreground)
            }
        }
    }
    if (music.size > 1) {
        MiuixBottomSheet(show = expanded, title = "发现音乐", maxBodyHeight = slots.sheetHeight(),
            onDismissRequest = { expanded = false }) { padding ->
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = padding) {
                items(music.drop(1)) { song ->
                    val onOpen = slots.openMusic(song.jumpUrl)
                    Text(song.label, color = MiuixTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = song.hasLink) {
                            expanded = false
                            onOpen()
                        }.padding(horizontal = 20.dp, vertical = 16.dp))
                }
            }
        }
    }
}

private val VideoMusic.label get() = if (actor.isBlank()) title else "$title · $actor"
private val VideoMusic.hasLink get() = jumpUrl.startsWith("https://") || jumpUrl.startsWith("http://")

private fun Modifier.musicMarquee() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithCache {
        val edge = (10.dp.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(.5f)
        val mask = Brush.horizontalGradient(
            0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent,
        )
        onDrawWithContent {
            drawContent()
            drawRect(mask, blendMode = BlendMode.DstIn)
        }
    }.basicMarquee(iterations = Int.MAX_VALUE).padding(horizontal = 10.dp)
