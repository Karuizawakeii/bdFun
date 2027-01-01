package com.aritxonly.bdfun.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.design.BdFunContainerRadius
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.MiuixBottomSheet
import com.aritxonly.teakui.teakContainerShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentImagePreviewSheet(
    item: CommentItem?, ancestors: List<CommentItem>, videoTitle: String, videoCover: String, videoPubdate: Long, onDismiss: () -> Unit,
    onSave: (CommentImageCardData) -> Unit,
) {
    var displayed by remember { mutableStateOf<Pair<CommentItem, List<CommentItem>>?>(null) }
    if (item != null) displayed = item to ancestors
    val shown = displayed ?: return
    val content = shown.first
    val contentAncestors = shown.second
    val colors = MiuixTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val context = LocalContext.current
    val emoteState = LocalRichTextDependencies.current.emotes
    val showDecoration = com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.showDecoration
    val showFansMedal = com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.showFansMedal
    var card by remember(content, contentAncestors) { mutableStateOf<CommentImageCardData?>(null) }
    LaunchedEffect(content, contentAncestors, videoTitle, videoCover, videoPubdate, dark, showDecoration, showFansMedal) {
        card = null
        emoteState.ensure()
        card = CommentImageSaver.prepare(
            context, content, videoTitle, videoCover, videoPubdate, emoteState.byText, dark = dark,
            ancestors = contentAncestors, showDecoration = showDecoration, showFansMedal = showFansMedal,
        )
    }
    val rendered = remember(card) { card?.let { CommentImageCardRenderer.renderBase(it) } }
    val hint = if (card?.isAnimated == true) "动图将保存为 GIF，并存入 Pictures/bdFun" else "图片将保存到 Pictures/bdFun"
    MiuixBottomSheet(
        show = item != null,
        title = "保存评论",
        onDismissRequest = onDismiss,
        bottomBar = {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp),
            ) {
                Text(
                    text = hint,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                TeakSlotButton(
                    onClick = { card?.let(onSave) },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    cornerRadius = 20.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 12.dp),
                ) { Text("保存图片", color = colors.onPrimary) }
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxWidth().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            if (rendered != null) {
                CommentCardPreview(
                    render = rendered,
                    modifier = Modifier.fillMaxWidth().clip(teakContainerShape(BdFunContainerRadius)),
                )
            } else {
                Text("正在生成预览…", color = colors.onBackgroundVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun CommentCardPreview(render: CommentImageRender, modifier: Modifier = Modifier) {
    val baseImage = remember(render) { render.bitmap.asImageBitmap() }
    val animatedSlots = remember(render) { render.slots.filter { it.animation != null } }
    val frameImages = remember(render) {
        animatedSlots.associateWith { slot -> slot.animation!!.frames.map { it.asImageBitmap() } }
    }
    var elapsedMs by remember(render) { mutableLongStateOf(0L) }
    LaunchedEffect(render) {
        if (animatedSlots.isEmpty()) return@LaunchedEffect
        val startedAt = SystemClock.uptimeMillis()
        while (isActive) {
            elapsedMs = SystemClock.uptimeMillis() - startedAt
            delay(nextFrameDelayMs(animatedSlots, elapsedMs))
        }
    }
    val aspect = render.bitmap.width.toFloat() / render.bitmap.height.coerceAtLeast(1)
    Canvas(modifier.aspectRatio(aspect)) {
        drawImage(
            image = baseImage,
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        if (animatedSlots.isEmpty()) return@Canvas
        val scaleX = size.width / render.bitmap.width
        val scaleY = size.height / render.bitmap.height
        animatedSlots.forEach { slot ->
            val animation = slot.animation ?: return@forEach
            val frames = frameImages[slot] ?: return@forEach
            val frame = frames[animation.frameAt(elapsedMs).coerceIn(0, frames.lastIndex)]
            val left = slot.left * scaleX
            val top = slot.top * scaleY
            val dstWidth = slot.width * scaleX
            val dstHeight = slot.height * scaleY
            val clip = Path().apply {
                addRoundRect(RoundRect(Rect(left, top, left + dstWidth, top + dstHeight), CornerRadius(slot.radius * scaleX, slot.radius * scaleX)))
            }
            clipPath(clip) {
                val crop = centerCropSource(frame.width, frame.height, dstWidth / dstHeight.coerceAtLeast(1f))
                drawImage(
                    image = frame,
                    srcOffset = IntOffset(crop.x, crop.y),
                    srcSize = IntSize(crop.width, crop.height),
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(dstWidth.roundToInt().coerceAtLeast(1), dstHeight.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
    }
}

private class CropSource(val x: Int, val y: Int, val width: Int, val height: Int)

private fun centerCropSource(width: Int, height: Int, targetAspect: Float): CropSource {
    if (width <= 0 || height <= 0) return CropSource(0, 0, 1, 1)
    val sourceAspect = width.toFloat() / height
    return if (sourceAspect > targetAspect) {
        val cropWidth = (height * targetAspect).roundToInt().coerceIn(1, width)
        CropSource((width - cropWidth) / 2, 0, cropWidth, height)
    } else {
        val cropHeight = (width / targetAspect).roundToInt().coerceIn(1, height)
        CropSource(0, (height - cropHeight) / 2, width, cropHeight)
    }
}

private fun nextFrameDelayMs(slots: List<CommentImageSlot>, elapsedMs: Long): Long {
    var best = 1000L
    for (slot in slots) {
        val animation = slot.animation ?: continue
        var cursor = elapsedMs % animation.durationMs
        for (delay in animation.delaysMs) {
            val duration = delay.coerceAtLeast(1).toLong()
            if (cursor < duration) {
                best = minOf(best, duration - cursor)
                break
            }
            cursor -= duration
        }
    }
    return best.coerceIn(16L, 1000L)
}
