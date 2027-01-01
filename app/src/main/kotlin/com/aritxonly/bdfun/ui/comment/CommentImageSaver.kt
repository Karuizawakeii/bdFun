package com.aritxonly.bdfun.ui

import android.content.ContentValues
import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import android.provider.MediaStore
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.infra.bili.BiliBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.OutputStream
import java.util.concurrent.TimeUnit

/** 评论附图里的动图：预览按帧播放，保存时按相同节奏逐帧合成 GIF。 */
internal class CommentImageAnimation(
    val frames: List<Bitmap>,
    val delaysMs: List<Int>,
    val loopCount: Int,
) {
    val durationMs: Long = delaysMs.sumOf { it.coerceAtLeast(1).toLong() }.coerceAtLeast(1L)

    fun frameAt(timeMs: Long): Int = animationFrameIndex(frames.size, delaysMs, timeMs)
}

/** 按累计延迟把播放时间映射到帧下标，循环播放由取模实现。 */
internal fun animationFrameIndex(frameCount: Int, delaysMs: List<Int>, timeMs: Long): Int {
    if (frameCount <= 1) return 0
    val duration = delaysMs.sumOf { it.coerceAtLeast(1).toLong() }.coerceAtLeast(1L)
    var cursor = ((timeMs % duration) + duration) % duration
    for (index in delaysMs.indices) {
        val delay = delaysMs[index].coerceAtLeast(1).toLong()
        if (cursor < delay) return index.coerceAtMost(frameCount - 1)
        cursor -= delay
    }
    return frameCount - 1
}

/** 楼中楼评论链里的祖先评论：作为静态区块依次显示在当前回复上方，不包含视频卡片。 */
internal data class CommentImageAncestor(
    val item: CommentItem,
    val avatar: Bitmap?,
    val pictures: List<Bitmap>,
    val emotes: Map<String, Bitmap>,
    /** 头像框位图（未开启装扮或未佩戴时为 null）。 */
    val pendant: Bitmap? = null,
    /** 评论背景卡位图（未开启装扮或未佩戴时为 null）。 */
    val card: Bitmap? = null,
)

/** 评论卡片渲染数据；预览和保存共用同一组位图、动图帧与排版参数。 */
internal data class CommentImageCardData(
    val item: CommentItem,
    val title: String,
    val videoPubdate: Long,
    val resources: Resources,
    val cover: Bitmap?,
    val avatar: Bitmap?,
    val pictures: List<Bitmap>,
    val animations: List<CommentImageAnimation?>,
    val emotes: Map<String, Bitmap>,
    val dark: Boolean = false,
    /** 楼中楼完整评论链（根评论在最前，最后一项是当前回复的直接上级）。 */
    val ancestors: List<CommentImageAncestor> = emptyList(),
    /** 当前评论的头像框位图（未开启装扮或未佩戴时为 null）。 */
    val pendant: Bitmap? = null,
    /** 当前评论的评论背景卡位图（未开启装扮或未佩戴时为 null）。 */
    val card: Bitmap? = null,
    /** 是否绘制评论区粉丝勋章（独立于装扮总开关，对应「显示粉丝勋章」）。 */
    val showFansMedal: Boolean = true,
) {
    val isAnimated: Boolean get() = animations.any { it != null }
}

internal object CommentImageSaver {
    private const val GIF_MAX_SIDE = 520
    private const val GIF_MAX_FRAMES = 60
    private const val STATIC_MAX_SIDE = 1600

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }

    suspend fun prepare(
        context: Context, item: CommentItem, title: String, coverUrl: String, videoPubdate: Long = 0L,
        extraEmotes: Map<String, String> = emptyMap(), dark: Boolean = false, ancestors: List<CommentItem> = emptyList(),
        showDecoration: Boolean = true, showFansMedal: Boolean = true,
    ): CommentImageCardData = withContext(Dispatchers.IO) {
        val neededEmotes = selectEmotes(item.message, item.emotes, extraEmotes)
        val ancestorEmoteKeys = ancestors.map { selectEmotes(it.message, it.emotes, extraEmotes) }
        coroutineScope {
            val cover = async { loadBitmap(context, coverUrl) }
            val avatar = async { loadBitmap(context, item.avatar) }
            val pendant = async { loadDecoration(context, item.decoration.pendantImage, showDecoration) }
            val card = async { loadDecoration(context, item.decoration.cardImage, showDecoration) }
            val pictures = async { item.pictures.take(9).map { loadPicture(context, it) } }
            val emotes = async { loadEmoteBitmaps(context, neededEmotes) }
            val ancestorAvatars = ancestors.map { async { loadBitmap(context, it.avatar) } }
            val ancestorPendants = ancestors.map { ancestor ->
                async { loadDecoration(context, ancestor.decoration.pendantImage, showDecoration) }
            }
            val ancestorCards = ancestors.map { ancestor ->
                async { loadDecoration(context, ancestor.decoration.cardImage, showDecoration) }
            }
            val ancestorPictures = ancestors.map { ancestor ->
                async { ancestor.pictures.take(9).map { loadStaticPicture(context, it) }.filterNotNull() }
            }
            val ancestorEmotes = ancestors.indices.map { index ->
                async { loadEmoteBitmaps(context, ancestorEmoteKeys[index]) }
            }
            val loaded = pictures.await().filterNotNull()
            CommentImageCardData(
                item = item,
                title = title,
                videoPubdate = videoPubdate,
                resources = context.resources,
                cover = cover.await(),
                avatar = avatar.await(),
                pictures = loaded.map { it.bitmap },
                animations = loaded.map { it.animation },
                emotes = emotes.await(),
                dark = dark,
                ancestors = ancestors.mapIndexed { index, ancestor ->
                    CommentImageAncestor(
                        item = ancestor,
                        avatar = ancestorAvatars[index].await(),
                        pictures = ancestorPictures[index].await(),
                        emotes = ancestorEmotes[index].await(),
                        pendant = ancestorPendants[index].await(),
                        card = ancestorCards[index].await(),
                    )
                },
                pendant = pendant.await(),
                card = card.await(),
                showFansMedal = showFansMedal,
            )
        }
    }

    /** 装扮位图按静态图加载；关闭「显示评论装扮」或地址为空时跳过。 */
    private suspend fun loadDecoration(context: Context, url: String, enabled: Boolean): Bitmap? {
        if (!enabled || url.isBlank()) return null
        return loadStaticPicture(context, url)
    }

    /** 只下载正文里实际出现的表情：优先评论自带 URL，其次全局表情表。 */
    private fun selectEmotes(message: String, own: Map<String, String>, extra: Map<String, String>): Map<String, String> {
        val tokens = Regex("\\[([^\\]]+)]").findAll(message)
            .map { it.value.removePrefix("[").removeSuffix("]") }
            .toSet()
        return (extra + own).filterKeys { key ->
            val normalized = key.removePrefix("[").removeSuffix("]")
            normalized in tokens || own.containsKey(key) && message.contains(normalized)
        }
    }

    private suspend fun loadEmoteBitmaps(context: Context, emotes: Map<String, String>): Map<String, Bitmap> =
        emotes.mapNotNull { (token, url) -> loadBitmap(context, url)?.let { token to it } }.toMap()

    suspend fun save(context: Context, data: CommentImageCardData): Boolean = withContext(Dispatchers.IO) {
        if (data.isAnimated) saveAnimatedGif(context, data) else savePng(context, data)
    }

    private fun savePng(context: Context, data: CommentImageCardData): Boolean {
        val rendered = CommentImageCardRenderer.render(data, CommentImageCardRenderer.BASE_WIDTH, 0L, blankAnimated = false)
        val bitmap = rendered.bitmap
        return try {
            writeMediaImage(context, data, "png", "image/png") { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun saveAnimatedGif(context: Context, data: CommentImageCardData): Boolean {
        val animation = data.animations.firstOrNull { it != null } ?: return savePng(context, data)
        val gif = runCatching { encodeAnimatedGif(data, animation) }.getOrNull() ?: return savePng(context, data)
        return writeMediaImage(context, data, "gif", "image/gif") { stream -> stream.write(gif) }
    }

    private fun encodeAnimatedGif(data: CommentImageCardData, animation: CommentImageAnimation): ByteArray {
        val width = CommentImageCardRenderer.GIF_WIDTH
        var timeMs = 0L
        var encoder: GifCodec.Encoder? = null
        for (index in animation.frames.indices) {
            val frame = CommentImageCardRenderer.render(data, width, timeMs, blankAnimated = false)
            val bitmap = frame.bitmap
            try {
                val active = encoder ?: GifCodec.Encoder(width, bitmap.height, animation.loopCount).also { encoder = it }
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                active.addFrame(pixels, animation.delaysMs.getOrElse(index) { 100 })
            } finally {
                bitmap.recycle()
            }
            timeMs += animation.delaysMs.getOrElse(index) { 100 }
        }
        return encoder?.finish() ?: error("动图没有可保存的帧")
    }

    private inline fun writeMediaImage(
        context: Context, data: CommentImageCardData, extension: String, mime: String, write: (OutputStream) -> Unit,
    ): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "comment_${data.item.rpid}_${System.currentTimeMillis()}.$extension")
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/bdFun")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            context.contentResolver.openOutputStream(uri)?.use { stream -> write(stream) } ?: error("无法打开图片输出流")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            true
        } catch (_: Exception) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            false
        }
    }

    private class LoadedPicture(val bitmap: Bitmap, val animation: CommentImageAnimation?)

    private suspend fun loadPicture(context: Context, url: String): LoadedPicture? {
        if (url.isBlank()) return null
        val bytes = fetchBytes(url)
        if (bytes != null) {
            if (GifCodec.isGif(bytes)) {
                decodeAnimation(bytes)?.let { animation ->
                    return LoadedPicture(animation.frames.first(), animation)
                }
            }
            decodeStaticBitmap(bytes)?.let { return LoadedPicture(it, null) }
        }
        val fallback = loadBitmap(context, url) ?: return null
        return LoadedPicture(fallback, null)
    }

    /** 上一级评论里的图片按静态首帧加载，不做动图解码。 */
    private suspend fun loadStaticPicture(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        fetchBytes(url)?.let { decodeStaticBitmap(it) }?.let { return it }
        return loadBitmap(context, url)
    }

    private fun decodeAnimation(bytes: ByteArray): CommentImageAnimation? {
        val decoded = GifCodec.decode(bytes, maxSide = GIF_MAX_SIDE, maxFrames = GIF_MAX_FRAMES) ?: return null
        if (decoded.frames.size <= 1) return null
        val frames = decoded.frames.map { Bitmap.createBitmap(it.argb, decoded.width, decoded.height, Bitmap.Config.ARGB_8888) }
        val delays = decoded.frames.map { it.delayMs.coerceAtLeast(20) }
        return CommentImageAnimation(frames, delays, decoded.loopCount)
    }

    private fun decodeStaticBitmap(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= STATIC_MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun fetchBytes(url: String): ByteArray? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("Referer", "https://www.bilibili.com/")
            .header("User-Agent", BiliBackend.UA)
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.bytes() else null
        }
    }.getOrNull()

    private suspend fun loadBitmap(context: Context, url: String): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val result = Coil.imageLoader(context).execute(
                ImageRequest.Builder(context).data(url).allowHardware(false).build(),
            )
            (result.drawable ?: return null).toBitmap()
        }.getOrNull()
    }
}

internal fun normalizeCommentIpLocation(raw: String): String {
    var value = raw.trim()
    while (value.startsWith("IP属地：") || value.startsWith("IP属地:")) {
        value = value.substringAfter(if (value.startsWith("IP属地：")) "IP属地：" else "IP属地:").trim()
    }
    return value
}

/**
 * 为楼中楼回复整理要展示在保存卡片上的完整评论链，顺序为根评论 → 中间回复 → 直接上级（均不含当前回复）。
 * 只使用当前已加载的主评论区与楼中楼列表；根评论一定会排在第一位，找不到根评论或非楼中楼回复时返回空列表。
 */
internal fun findCommentChain(
    item: CommentItem,
    mainComments: List<CommentItem>,
    threadRoot: CommentItem?,
    threadReplies: List<CommentItem>,
): List<CommentItem> {
    val rootId = item.root
    if (rootId <= 0L || rootId == item.rpid) return emptyList()
    val threadMatches = threadRoot?.rpid == rootId
    val root = (if (threadMatches) threadRoot else null)
        ?: mainComments.firstOrNull { it.rpid == rootId }
        ?: return emptyList()
    val byId = HashMap<Long, CommentItem>()
    fun register(comment: CommentItem) {
        if (comment.rpid == rootId || comment.root == rootId) {
            if (comment.rpid !in byId) byId[comment.rpid] = comment
        }
    }
    mainComments.forEach { comment ->
        register(comment)
        comment.previewReplies.forEach(::register)
    }
    root.previewReplies.forEach(::register)
    threadRoot?.let(::register)
    if (threadMatches) threadReplies.forEach(::register)

    val upward = ArrayList<CommentItem>()
    val visited = HashSet<Long>()
    var currentId = item.parent
    while (currentId > 0L && currentId != rootId && currentId != item.rpid && visited.add(currentId)) {
        val comment = byId[currentId] ?: break
        upward += comment
        currentId = comment.parent
    }
    val chain = ArrayList<CommentItem>(upward.size + 1)
    chain += root
    for (index in upward.indices.reversed()) {
        val comment = upward[index]
        if (comment.rpid == rootId || comment.rpid == item.rpid) continue
        if (chain.none { it.rpid == comment.rpid }) chain += comment
    }
    return chain
}
