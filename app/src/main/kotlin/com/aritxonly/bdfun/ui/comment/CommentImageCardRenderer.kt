package com.aritxonly.bdfun.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.ImageSpan
import com.aritxonly.bdfun.core.model.comment.CommentItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

internal data class CommentImageSlot(
    val index: Int,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val radius: Float,
    val animation: CommentImageAnimation?,
)

internal class CommentImageRender(val bitmap: Bitmap, val slots: List<CommentImageSlot>)

/** 评论卡片绘制：1080 宽基准坐标，预览与保存共用同一套排版和圆角参数。 */
internal object CommentImageCardRenderer {
    const val BASE_WIDTH = 1080
    const val GIF_WIDTH = 720

    // 1080 宽画布约等于 360dp 屏宽，BdFunContainerRadius(22dp) 折算约 66px。
    private const val PADDING = 56f
    private const val CARD_RADIUS = 66f
    private const val MEDIA_RADIUS = 66f
    private const val COVER_RADIUS = 26f
    private const val HEADER_TOP = 52f
    private const val AVATAR_SIZE = 128f
    private const val HEADER_GAP = 26f
    private const val CONTENT_GAP = 32f
    private const val FOOTER_HEIGHT = 232f
    private const val FOOTER_PADDING = 26f
    private const val COVER_WIDTH = 288f
    private const val COVER_HEIGHT = 180f
    private const val FOOTER_GAP = 34f
    private const val MAX_PICTURE_HEIGHT = 1200f
    private const val TITLE_MAX_LINES = 2
    /** 楼中楼评论链里相邻两块之间的分隔线上下留白。 */
    private const val SECTION_GAP = 44f
    /** 分隔线左右缩进，与内容边距对齐，不延伸到图片边缘。 */
    private const val DIVIDER_INSET = PADDING
    /** 根评论与楼中楼之间的粗圆角分隔线。 */
    private const val DIVIDER_ROOT_HEIGHT = 12f
    /** 楼中楼子评论之间的细圆角分隔线。 */
    private const val DIVIDER_CHILD_HEIGHT = 3f

    private class CardPalette(
        val card: Int,
        val foreground: Int,
        val secondary: Int,
        val vip: Int,
        val footer: Int,
        val divider: Int,
        val dividerStrong: Int,
    )

    private fun paletteFor(dark: Boolean): CardPalette = if (dark) {
        CardPalette(
            card = 0xFF24252A.toInt(),
            foreground = 0xFFECEFF4.toInt(),
            secondary = 0xFF9AA0AB.toInt(),
            vip = 0xFFFF7CA8.toInt(),
            footer = 0xFF3A2B33.toInt(),
            divider = 0xFF3A3D45.toInt(),
            dividerStrong = 0xFF4B505C.toInt(),
        )
    } else {
        CardPalette(
            card = 0xFFFFFFFF.toInt(),
            foreground = 0xFF282D35.toInt(),
            secondary = 0xFF858B95.toInt(),
            vip = 0xFFFF6699.toInt(),
            footer = 0xFFFFEDF3.toInt(),
            divider = 0xFFE3E6EB.toInt(),
            dividerStrong = 0xFFD3D8E0.toInt(),
        )
    }

    /** 单个评论区块（评论链里的祖先或当前回复）的排版结果。 */
    private class BlockGeometry(
        val item: CommentItem,
        val avatar: Bitmap?,
        val emotes: Map<String, Bitmap>,
        val pictures: List<Bitmap>,
        val top: Float,
        val body: StaticLayout,
        val bodyTop: Float,
        val pictureRects: List<RectF>,
        val bottom: Float,
    )

    private class CardGeometry(
        val ancestors: List<BlockGeometry>,
        val dividersY: List<Float>,
        val reply: BlockGeometry,
        val footer: RectF?,
        val cover: RectF?,
        val footerTextX: Float,
        val footerTextMaxWidth: Float,
        val title: StaticLayout?,
        val height: Int,
    )

    /** 静态导出（PNG 或预览底图）：animated 槽位在 blankAnimated 时留白，由预览层叠画动图帧。 */
    fun render(data: CommentImageCardData, widthPx: Int = BASE_WIDTH, timeMs: Long = 0L, blankAnimated: Boolean = false): CommentImageRender {
        val geometry = buildGeometry(data)
        val scale = widthPx.toFloat() / BASE_WIDTH
        val bitmap = Bitmap.createBitmap(widthPx, ceil(geometry.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        drawCard(canvas, data, geometry) { index ->
            val animation = data.animations.getOrNull(index)
            when {
                animation != null && blankAnimated -> null
                animation != null -> animation.frames[animation.frameAt(timeMs)]
                else -> data.pictures.getOrNull(index)
            }
        }
        val slots = geometry.reply.pictureRects.mapIndexed { index, rect ->
            CommentImageSlot(
                index = index,
                left = rect.left * scale,
                top = rect.top * scale,
                width = rect.width() * scale,
                height = rect.height() * scale,
                radius = MEDIA_RADIUS * scale,
                animation = data.animations.getOrNull(index),
            )
        }
        return CommentImageRender(bitmap, slots)
    }

    fun renderBase(data: CommentImageCardData): CommentImageRender = render(data, BASE_WIDTH, 0L, blankAnimated = true)

    private fun buildGeometry(data: CommentImageCardData): CardGeometry {
        val palette = paletteFor(data.dark)
        val contentWidth = BASE_WIDTH - (PADDING * 2).toInt()
        var cursor = HEADER_TOP
        val ancestorBlocks = ArrayList<BlockGeometry>(data.ancestors.size)
        val dividersY = ArrayList<Float>(data.ancestors.size)
        data.ancestors.forEach { ancestor ->
            val block = buildBlock(
                ancestor.item, ancestor.avatar, ancestor.emotes, ancestor.pictures,
                data.resources, palette, cursor, contentWidth,
            )
            ancestorBlocks += block
            val divider = block.bottom + SECTION_GAP
            dividersY += divider
            cursor = divider + SECTION_GAP
        }
        val reply = buildBlock(
            data.item, data.avatar, data.emotes, data.pictures,
            data.resources, palette, cursor, contentWidth,
        )
        val picturesBottom = reply.bottom
        val showFooter = data.title.isNotBlank() || data.cover != null
        var footer: RectF? = null
        var cover: RectF? = null
        var footerTextX = 0f
        var footerTextMaxWidth = 0f
        var titleLayout: StaticLayout? = null
        var bottom = picturesBottom
        if (showFooter) {
            val top = picturesBottom + 34f
            val rect = RectF(PADDING, top, BASE_WIDTH - PADDING, top + FOOTER_HEIGHT)
            footer = rect
            if (data.cover != null) {
                val coverRect = RectF(
                    rect.left + FOOTER_PADDING, top + FOOTER_PADDING,
                    rect.left + FOOTER_PADDING + COVER_WIDTH, top + FOOTER_PADDING + COVER_HEIGHT,
                )
                cover = coverRect
                footerTextX = coverRect.right + FOOTER_GAP
            } else {
                footerTextX = rect.left + 40f
            }
            footerTextMaxWidth = rect.right - 32f - footerTextX
            val rawTitle = data.title.ifBlank { data.item.message }.replace('\n', ' ').trim()
            titleLayout = buildTitleLayout(rawTitle, titlePaint(palette), footerTextMaxWidth)
            bottom = rect.bottom
        }
        val height = ceil(bottom + PADDING).toInt().coerceAtLeast(420)
        return CardGeometry(ancestorBlocks, dividersY, reply, footer, cover, footerTextX, footerTextMaxWidth, titleLayout, height)
    }

    private fun buildBlock(
        item: CommentItem, avatar: Bitmap?, emotes: Map<String, Bitmap>, pictures: List<Bitmap>,
        resources: Resources, palette: CardPalette, top: Float, contentWidth: Int,
    ): BlockGeometry {
        val body = buildBodyLayout(item.message, emotes, resources, bodyPaint(palette), contentWidth)
        val bodyTop = top + AVATAR_SIZE + 34f
        val bodyBottom = bodyTop + body.height
        val pictureRects = ArrayList<RectF>()
        var bottom = bodyBottom
        if (pictures.isNotEmpty()) {
            val pictureTop = bodyBottom + CONTENT_GAP
            if (pictures.size == 1) {
                val rect = singlePictureRect(pictures[0], pictureTop, contentWidth)
                pictureRects += rect
                bottom = rect.bottom
            } else {
                val columns = commentPictureColumns(pictures.size)
                val rows = (pictures.size + columns - 1) / columns
                val gap = 16f
                val cell = (contentWidth - (columns - 1) * gap) / columns
                pictures.indices.forEach { index ->
                    val left = PADDING + (index % columns) * (cell + gap)
                    val pictureY = pictureTop + (index / columns) * (cell + gap)
                    pictureRects += RectF(left, pictureY, left + cell, pictureY + cell)
                }
                bottom = pictureTop + rows * cell + (rows - 1) * gap
            }
        }
        return BlockGeometry(item, avatar, emotes, pictures, top, body, bodyTop, pictureRects, bottom)
    }

    private fun singlePictureRect(bitmap: Bitmap, top: Float, contentWidth: Int): RectF {
        val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
        val fraction = commentSingleImageWidthFraction(ratio)
        var width = contentWidth * fraction
        var height = width / ratio
        if (height > MAX_PICTURE_HEIGHT) {
            height = MAX_PICTURE_HEIGHT
            width = height * ratio
        }
        if (width > contentWidth) {
            width = contentWidth.toFloat()
            height = width / ratio
        }
        return RectF(PADDING, top, PADDING + width, top + height)
    }

    private fun bodyPaint(palette: CardPalette): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.foreground
        textSize = 40f
        isSubpixelText = true
    }

    private fun titlePaint(palette: CardPalette): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.foreground
        textSize = 36f
        isSubpixelText = true
    }

    private fun timePaint(palette: CardPalette): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = palette.secondary
        textSize = 27f
        letterSpacing = 0.02f
        isSubpixelText = true
    }

    private fun buildTitleLayout(rawTitle: String, paint: TextPaint, width: Float): StaticLayout? {
        if (rawTitle.isEmpty() || width <= 0f) return null
        return StaticLayout.Builder.obtain(rawTitle, 0, rawTitle.length, paint, width.toInt().coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(TITLE_MAX_LINES)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(6f, 1f)
            .setIncludePad(false)
            .build()
    }

    private fun buildBodyLayout(
        text: String, emotes: Map<String, Bitmap>, resources: Resources, paint: TextPaint, width: Int,
    ): StaticLayout {
        val builder = SpannableStringBuilder(text)
        val pattern = Regex("\\[([^\\]]+)]")
        val emoteSize = CommentTypography.emoteSize(paint.textSize).roundToInt()
        pattern.findAll(text).forEach { match ->
            val token = match.value.removePrefix("[").removeSuffix("]")
            val emote = emotes.entries.firstOrNull { entry ->
                entry.key.removePrefix("[").removeSuffix("]") == token || entry.key == match.value
            }?.value ?: return@forEach
            val scaled = Bitmap.createScaledBitmap(emote, emoteSize, emoteSize, true)
            val drawable = BitmapDrawable(resources, scaled).apply { setBounds(0, 0, emoteSize, emoteSize) }
            builder.setSpan(ImageSpan(drawable, ImageSpan.ALIGN_BASELINE), match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return StaticLayout.Builder.obtain(builder, 0, builder.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f, 1f)
            .setIncludePad(false)
            .build()
    }

    private fun drawCard(canvas: Canvas, data: CommentImageCardData, geometry: CardGeometry, pictureAt: (Int) -> Bitmap?) {
        val palette = paletteFor(data.dark)
        val cardRect = RectF(0f, 0f, BASE_WIDTH.toFloat(), geometry.height.toFloat())
        canvas.drawRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.card })
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(cardRect, CARD_RADIUS, CARD_RADIUS, Path.Direction.CW) })
        geometry.ancestors.forEachIndexed { index, ancestor ->
            drawBlock(canvas, palette, ancestor, data.resources) { pictureIndex -> ancestor.pictures.getOrNull(pictureIndex) }
            // 根评论之后用粗圆角线区分楼中楼，其余子评论之间保持细线。
            drawDivider(canvas, palette, geometry.dividersY[index], rootDivider = index == 0)
        }
        drawBlock(canvas, palette, geometry.reply, data.resources, pictureAt)
        geometry.footer?.let { drawFooter(canvas, data, geometry, it) }
        canvas.restore()
    }

    private fun drawDivider(canvas: Canvas, palette: CardPalette, y: Float, rootDivider: Boolean) {
        val height = if (rootDivider) DIVIDER_ROOT_HEIGHT else DIVIDER_CHILD_HEIGHT
        val radius = height / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (rootDivider) palette.dividerStrong else palette.divider
        }
        canvas.drawRoundRect(
            RectF(DIVIDER_INSET, y - radius, BASE_WIDTH - DIVIDER_INSET, y + radius),
            radius,
            radius,
            paint,
        )
    }

    private fun drawBlock(
        canvas: Canvas, palette: CardPalette, block: BlockGeometry,
        resources: Resources, pictureAt: (Int) -> Bitmap?,
    ) {
        drawHeader(canvas, palette, block, resources)
        canvas.save()
        canvas.translate(PADDING, block.bodyTop)
        block.body.draw(canvas)
        canvas.restore()
        block.pictureRects.forEachIndexed { index, rect ->
            pictureAt(index)?.let { drawCrop(canvas, it, rect, MEDIA_RADIUS) }
        }
    }

    private fun drawHeader(canvas: Canvas, palette: CardPalette, block: BlockGeometry, resources: Resources) {
        val item = block.item
        val avatarSize = AVATAR_SIZE.toInt()
        block.avatar?.let { drawCircleBitmap(canvas, it, PADDING.toInt(), block.top.toInt(), avatarSize) }
        val nameX = PADDING + AVATAR_SIZE + HEADER_GAP
        val nameY = block.top + 50f
        val metaY = block.top + 104f
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (item.isVip) palette.vip else palette.foreground
            textSize = 40f
            typeface = Typeface.DEFAULT_BOLD
            isSubpixelText = true
        }
        val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.secondary
            textSize = 27f
            isSubpixelText = true
        }
        val name = item.uname.ifBlank { "用户" }
        canvas.drawText(name, nameX, nameY, namePaint)
        var badgeX = nameX + namePaint.measureText(name) + 14f
        if (item.level in 1..6) {
            drawLevelBadge(item.level, canvas, resources, badgeX, nameY - 34f)
            badgeX += 80f + 12f
        }
        if (item.isUp) {
            val upPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.vip
                textSize = 26f
                typeface = Typeface.DEFAULT_BOLD
            }
            canvas.drawText("UP", badgeX, nameY, upPaint)
        }
        val date = formatCommentCardTime(item.ctime)
        val location = normalizeCommentIpLocation(item.ipLocation)
        val meta = if (location.isBlank()) date else "$date  ·  IP属地：$location"
        canvas.drawText(meta, nameX, metaY, metaPaint)
    }

    private fun drawFooter(canvas: Canvas, data: CommentImageCardData, geometry: CardGeometry, footer: RectF) {
        val palette = paletteFor(data.dark)
        canvas.drawRoundRect(footer, MEDIA_RADIUS, MEDIA_RADIUS, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.footer })
        geometry.cover?.let { coverRect ->
            data.cover?.let { drawCrop(canvas, it, coverRect, COVER_RADIUS) }
        }
        val timePaint = timePaint(palette)
        val timeMetrics = timePaint.fontMetrics
        val timeHeight = timeMetrics.descent - timeMetrics.ascent
        val title = geometry.title
        val gap = 16f
        val blockHeight = (title?.height?.toFloat() ?: 0f) + (if (title != null) gap else 0f) + timeHeight
        var cursorY = footer.top + (footer.height() - blockHeight) / 2f
        if (title != null) {
            canvas.save()
            canvas.translate(geometry.footerTextX, cursorY)
            title.draw(canvas)
            canvas.restore()
            cursorY += title.height + gap
        }
        canvas.drawText(formatCommentCardTime(data.videoPubdate), geometry.footerTextX, cursorY - timeMetrics.ascent, timePaint)
    }

    private fun formatCommentCardTime(seconds: Long): String =
        if (seconds <= 0L) "0000-00-00 00:00:00"
        else SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(seconds * 1000L))

    private fun drawLevelBadge(level: Int, canvas: Canvas, resources: Resources, x: Float, y: Float) {
        val res = when (level) {
            1 -> com.aritxonly.bdfun.R.drawable.bili_lv1
            2 -> com.aritxonly.bdfun.R.drawable.bili_lv2
            3 -> com.aritxonly.bdfun.R.drawable.bili_lv3
            4 -> com.aritxonly.bdfun.R.drawable.bili_lv4
            5 -> com.aritxonly.bdfun.R.drawable.bili_lv5
            else -> com.aritxonly.bdfun.R.drawable.bili_lv6
        }
        val badge = BitmapFactory.decodeResource(resources, res) ?: return
        drawCrop(canvas, badge, RectF(x, y, x + 80f, y + 40f), 6f)
        badge.recycle()
    }

    private fun drawCircleBitmap(canvas: Canvas, bitmap: Bitmap, x: Int, y: Int, size: Int) {
        val rect = RectF(x.toFloat(), y.toFloat(), (x + size).toFloat(), (y + size).toFloat())
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(rect.centerX(), rect.centerY(), size / 2f, Path.Direction.CW) })
        drawCrop(canvas, bitmap, rect, 0f)
        canvas.restore()
    }

    private fun drawCrop(canvas: Canvas, bitmap: Bitmap, target: RectF, radius: Float) {
        val scale = maxOf(target.width() / bitmap.width.coerceAtLeast(1), target.height() / bitmap.height.coerceAtLeast(1))
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = target.left + (target.width() - drawW) / 2f
        val top = target.top + (target.height() - drawH) / 2f
        canvas.save()
        if (radius > 0f) {
            canvas.clipPath(Path().apply { addRoundRect(target, radius, radius, Path.Direction.CW) })
        } else {
            canvas.clipRect(target)
        }
        canvas.drawBitmap(
            bitmap, null,
            RectF(left, top, left + drawW, top + drawH),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
        )
        canvas.restore()
    }
}
