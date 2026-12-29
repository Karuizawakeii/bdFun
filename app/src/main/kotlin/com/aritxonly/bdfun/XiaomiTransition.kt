package com.aritxonly.bdfun

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.view.*
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import androidx.core.view.doOnPreDraw

// 仅在进程内传递源窗口。保留真实目标 View，播放器与异步加载内容可在转场期间更新。
internal class XiaomiTransition private constructor(
    private val activity: Activity, private val frame: Frame,
) {
    internal data class Frame(val image: Bitmap, val width: Int, val height: Int, val bounds: Rect, val radius: Float, val color: Int) {
        val edgeColors by lazy(LazyThreadSafetyMode.NONE) { image.edgeTones() }
    }

    companion object {
        private const val EXTRA = "bdfun.scale203"
        private val pending = mutableMapOf<Long, Frame>()

        fun attach(intent: Intent, frame: Frame) {
            val key = System.nanoTime()
            intent.putExtra(EXTRA, key)
            pending[key] = frame
            Handler(Looper.getMainLooper()).postDelayed({ pending.remove(key) }, 4000L)
        }

        fun consume(activity: Activity): XiaomiTransition? {
            val key = activity.intent.getLongExtra(EXTRA, 0L)
            val frame = pending.remove(key) ?: return null
            activity.intent.removeExtra(EXTRA)
            return XiaomiTransition(activity, frame).also { effect ->
                activity.window.decorView.doOnPreDraw {
                    if (!activity.isFinishing && !activity.isDestroyed && !effect.closing) effect.animate(true) {}
                }
            }
        }

        fun capture(activity: Activity, anchor: Rect, radius: Float, color: Int, done: (Frame?) -> Unit) {
            val decor = activity.window.decorView
            if (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) return done(null)
            val origin = IntArray(2)
            decor.getLocationOnScreen(origin)
            val bounds = Rect(anchor).apply { offset(-origin[0], -origin[1]) }
            if (!bounds.intersect(0, 0, decor.width, decor.height)) return done(null)
            captureOneTakeWindow(activity) { bitmap ->
                done(bitmap?.let { Frame(it, decor.width, decor.height, bounds, radius, color) })
            }
        }
    }

    private val root get() = activity.findViewById<FrameLayout>(android.R.id.content)
    private var animator: ValueAnimator? = null
    internal var closing = false
        private set
    private var previewing = false
    private var opened = false
    internal val running get() = !opened || closing || previewing || animator != null

    private val cleanup = TransitionCleanup()
    private val handler = Handler(Looper.getMainLooper())
    private val drain = Runnable { cleanup.finish() }

    fun afterAnimation(action: () -> Unit) {
        cleanup.enqueue(action)
        // 窗口可能在首次绘制前进入后台。不能无限期持有已经停止的播放器。
        handler.postDelayed(drain, 1500L)
    }

    private fun finishAnimation() {
        handler.removeCallbacks(drain)
        if (cleanup.pending) handler.post(drain)
    }

    fun preview(progress: Float) {
        if (!opened || closing || activity.isDestroyed || activity.isInPictureInPictureMode) return
        val parent = root
        if (parent.width != frame.width || parent.height != frame.height || parent.childCount == 0) return
        if (!previewing) {
            stopAnimator()
            previewing = true
        }
        val layer = requireLayers(parent)
        fraction = 1f - 0.80f * progress.coerceIn(0f, 1f)
        layer.update(fraction, 0f)
    }

    fun restorePreview() {
        if (!previewing || closing) return
        previewing = false
        if (activity.isDestroyed || activity.isFinishing || activity.isInPictureInPictureMode ||
            root.width != frame.width || root.height != frame.height) {
            dispose()
            fraction = 1f
        } else animate(true) {}
    }

    private fun requireLayers(parent: FrameLayout): Layers =
        layers ?: Layers(
            parent, parent.getChildAt(0), frame, activity is VideoActivity,
            (activity.window.decorView.background as? ColorDrawable)?.color ?: Color.BLACK,
        )
            .also { layers = it }

    private fun stopAnimator() {
        animator?.removeAllListeners()
        animator?.removeAllUpdateListeners()
        animator?.cancel()
        animator = null
    }
    private var fraction = 0f
    private var layers: Layers? = null

    fun close(finish: () -> Unit): Boolean {
        if (closing) return true
        if (!AppGraph.settings.animationsEnabled || !activity.hasWindowFocus() || activity.isInPictureInPictureMode) return false
        closing = true
        if (activity is VideoActivity && opened && !previewing && root.isAttachedToWindow) {
            activity.holdDetailUpdates()
            // 播放器暂停和最后一次 Surface 提交可能落在点击帧，下一次 vsync 再建立转场图层。
            root.postOnAnimation {
                if (!activity.isDestroyed && !activity.isFinishing) animate(false, finish)
            }
        } else animate(false, finish)
        return true
    }

    private fun animate(open: Boolean, end: () -> Unit) {
        val parent = root
        if (parent.width != frame.width || parent.height != frame.height || parent.childCount == 0) {
            finishAnimation()
            end()
            return
        }
        val layer = requireLayers(parent)
        val from = fraction
        val restoring = open && opened
        stopAnimator()
        // 展开尚未完成就返回，首帧沿用当前封面透明度，避免突然露出播放器。
        val startAlpha = if (restoring) 0f else if (open) 1f else layer.thumbnailAlpha
        layer.update(from, startAlpha)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (open) Scale203.WINDOW_OPEN_MS else layer.closeDuration
            interpolator = LinearInterpolator()
            addUpdateListener {
                val time = it.animatedFraction * duration / 1000f
                fraction = layer.animateFrame(open, time, from, startAlpha)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    animator = null
                    if (open) {
                        opened = true
                        fraction = 1f
                        layer.reset()
                        layers = null
                    }
                    finishAnimation()
                    end()
                }
            })
            start()
            // 首次 pre-draw 已进入一帧的后半段，首屏直接绘制起步位置，避免再提交两次静止的列表。
            if (open && !restoring && activity is VideoActivity) currentPlayTime = 10L
        }
    }

    fun dispose() {
        finishAnimation()
        stopAnimator()
        layers?.reset()
        layers = null
    }

    private class Layers(val host: FrameLayout, val page: View, val frame: Frame, cachePage: Boolean, windowColor: Int) {
        private val useLayer = cachePage && page.isHardwareAccelerated && page.layerType == View.LAYER_TYPE_NONE &&
            host.width.toLong() * host.height <= 4_500_000L
        private val originalBackground = host.background
        private val originalOutline = page.outlineProvider
        private val clipped = page.clipToOutline
        private val bg = OneTakeBackdrop(host.context, frame.image)
        private val card = object : View(host.context) {
            // 截图和补色区域互不重叠，共用卡片透明度，无需额外的全屏透明层。
            override fun hasOverlappingRendering() = false
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            private val fill = Paint().apply { color = if (frame.color != 0) frame.color else windowColor }
            override fun onDraw(canvas: Canvas) {
                val b = frame.bounds
                val scale = if (circular) {
                    val zoom = maxOf(crop.width().toFloat() / b.width(), crop.height().toFloat() / b.height())
                    canvas.translate((crop.width() - b.width() * zoom) / 2f, (crop.height() - b.height() * zoom) / 2f)
                    zoom
                } else minOf(width.toFloat() / b.width(), height.toFloat() / b.height())
                // 截图等比缩放后，裁剪框仍可能比截图高或宽。让剩余区域的详情随截图淡入而消失。
                if (!circular) {
                    val right = kotlin.math.round(b.width() * scale)
                    val bottom = kotlin.math.round(b.height() * scale)
                    if (bottom < height) canvas.drawRect(0f, bottom, width.toFloat(), height.toFloat(), fill)
                    if (right < width) canvas.drawRect(right, 0f, width.toFloat(), bottom, fill)
                }
                if (circular) canvas.scale(scale, scale) else {
                    // 用同一条整像素边界裁剪图片和补色，消除缩放后两者之间的细缝。
                    canvas.clipRect(0f, 0f, kotlin.math.round(b.width() * scale), kotlin.math.round(b.height() * scale))
                    canvas.scale(scale, scale)
                }
                if (circular) canvas.clipRect(0, 0, b.width(), b.height())
                canvas.translate(-b.left.toFloat(), -b.top.toFloat())
                canvas.scale(frame.width.toFloat() / frame.image.width, frame.height.toFloat() / frame.image.height)
                canvas.drawBitmap(frame.image, 0f, 0f, paint)
            }
        }
        // 转场圆角只跟随屏幕物理圆角；方屏或模拟器上报 0 时保持直角。
        private val corner = host.rootWindowInsets.deviceCornerRadiusPx()
        private val startRadius = frame.radius.coerceIn(0f, minOf(frame.bounds.width(), frame.bounds.height()) / 2f)
        private val circular = kotlin.math.abs(frame.bounds.width() - frame.bounds.height()) <= 2 &&
            startRadius * 2f >= minOf(frame.bounds.width(), frame.bounds.height()) - 2f
        private val crop = Rect()
        private val outline = OneTakeCorners()
        private val backgroundCorners = OneTakeCorners()

        private val targets = arrayOf(page, card)

        init {
            // 视频详情开合期间临时缓存页面，独立的播放器 Surface 仍由系统合成。
            if (useLayer) page.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            host.background = frame.edgeColors.edgeFill()
            if (!circular) bg.maskSource(frame.bounds, startRadius, if (frame.color != 0) frame.color else windowColor)
            bg.outlineProvider = backgroundCorners
            bg.clipToOutline = corner > 0f
            host.addView(bg, 0, FrameLayout.LayoutParams(-1, -1))
            card.alpha = 0f
            host.addView(card, FrameLayout.LayoutParams(-1, -1))
            for (view in targets) {
                view.pivotX = 0f
                view.pivotY = 0f
                view.outlineProvider = outline
                view.clipToOutline = true
            }
            for (view in listOf(bg, card)) {
                view.measure(View.MeasureSpec.makeMeasureSpec(host.width, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(host.height, View.MeasureSpec.EXACTLY))
                view.layout(0, 0, host.width, host.height)
            }
        }

        val thumbnailAlpha get() = card.alpha

        private val dx = frame.bounds.exactCenterX() - host.width * .5f
        private val dy = frame.bounds.exactCenterY() - host.height * .5f
        private val centerWeight = minOf(1f, 2.75f * host.resources.displayMetrics.density /
            maxOf(.001f, Scale203.OVERSHOOT * kotlin.math.sqrt(dx * dx + dy * dy)))
        private var landed = false
        val closeDuration get() = if (circular) Scale203.CLOSE_MS else Scale203.WINDOW_CLOSE_MS

        fun animateFrame(open: Boolean, time: Float, from: Float, startAlpha: Float): Float {
            val p = when {
                open -> from + (1f - from) * Scale203.windowOpen(time)
                circular -> from * Scale203.circularRemaining(time)
                else -> from * Scale203.closeRemaining(time)
            }
            val center = if (open || circular) p else from * Scale203.centerRemaining(time)
            val alpha = when {
                open -> startAlpha * (1f - Scale203.fade(time))
                p == 0f -> 1f
                else -> startAlpha + (1f - startAlpha) * Scale203.fade(Scale203.closeTime(time) - .1f)
            }
            update(p, alpha, center)
            return p
        }

        fun update(p: Float, thumbAlpha: Float, center: Float = p) {
            val b = frame.bounds
            val py = p + (center - p) * centerWeight
            val px = if (circular) p else Scale203.horizontalCenter(py)
            // 尺寸收完后只做原像素平移，避免文字在亚像素位置反复插值。
            val atSize = p == 0f && thumbAlpha == 1f
            val left = if (atSize) kotlin.math.round(b.left - dx * px) else b.left - dx * px
            val top = if (atSize) kotlin.math.round(b.top - dy * py) else b.top - dy * py
            if (landed && atSize) {
                if (card.translationX != left) card.translationX = left
                if (card.translationY != top) card.translationY = top
                return
            }
            landed = atSize
            val w = transitionSpan(b.width(), host.width, host.height, if (circular) p else Scale203.widthProgress(p), circular)
            val h = transitionSpan(b.height(), host.height, host.width, if (circular) p else Scale203.heightProgress(p), circular)
            val scale = maxOf(w / host.width, h / host.height)
            crop.set(0, 0, (w / scale).toInt(), (h / scale).toInt())
            val shortSide = minOf(w, h)
            val start = if (circular) shortSide * .5f else startRadius
            val shape = if (circular) p * p * (3f - 2f * p) else (p * 2f).coerceAtMost(1f)
            val end = corner
            val radius = minOf(shortSide * .5f, start + (end - start) * shape) / scale
            val changed = outline.update(crop.width(), crop.height(), radius)
            // 唱片透明度随几何进度同步，反向拖动和取消手势时不切换时间轴。
            val reveal = (p / .32f).coerceIn(0f, 1f)
            val alpha = when {
                circular -> 1f - reveal * reveal * (3f - 2f * reveal)
                thumbAlpha < 1f / 255f -> 0f
                else -> thumbAlpha
            }
            if (circular && alpha > .001f) card.invalidate()
            val x = left + (b.width() - w) * .5f
            val y = top + (b.height() - h) * .5f
            // 视频页有不透明的全屏底色。仅在其裁剪轮廓完全遮住缩小的截图时跳过底图。
            val insetX = host.width * .05f * p
            val insetY = host.height * .05f * p
            val margin = radius * scale + 1f
            val covered = useLayer && alpha <= .4f &&
                x + margin <= insetX && y + margin <= insetY &&
                x + w - margin >= host.width - insetX && y + h - margin >= host.height - insetY
            bg.alpha = if (covered) 0f else 1f
            if (!covered) {
                bg.scaleX = 1f - 0.1f * p
                bg.scaleY = bg.scaleX
                if (corner > 0f && backgroundCorners.update(host.width, host.height, corner / bg.scaleX)) bg.invalidateOutline()
                bg.setProgress(p)
            }
            for (view in targets) {
                if ((view === card && alpha == 0f) || (view === page && alpha >= .9f)) continue
                view.translationX = x
                view.translationY = y
                view.scaleX = scale
                view.scaleY = scale
                if (changed || view.alpha == 0f) view.invalidateOutline()
            }
            // 两层共用抗锯齿轮廓，黑色播放器在半透明边缘仍可见。利用已有缓存提前淡出详情。
            val fade = ((alpha - .4f) / .5f).coerceIn(0f, 1f)
            page.alpha = when {
                alpha >= .9f -> 0f
                useLayer -> 1f - fade * fade * (3f - 2f * fade)
                else -> 1f
            }
            card.alpha = alpha
        }

        fun reset() {
            if (useLayer) page.setLayerType(View.LAYER_TYPE_NONE, null)
            host.background = originalBackground
            host.removeView(bg)
            host.removeView(card)
            page.scaleX = 1f
            page.scaleY = 1f
            page.translationX = 0f
            page.translationY = 0f
            page.resetPivot()
            page.alpha = 1f
            page.outlineProvider = originalOutline
            page.clipToOutline = clipped
        }
    }
}

// 唱片先等比放大，长边随后展开。保持中心轨迹不变，返回手势沿原路径逆行。
internal fun transitionSpan(source: Int, target: Int, other: Int, p: Float, circular: Boolean): Float {
    val extra = if (circular) (target - other).coerceAtLeast(0) else 0
    return source + (target - source - extra) * p + extra * p * p
}

internal fun smoothFraction(fraction: Float): Float {
    val t = fraction.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
