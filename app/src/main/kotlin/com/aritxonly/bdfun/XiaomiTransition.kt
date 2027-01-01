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
import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.ui.OneTakeAnchor
import java.lang.ref.WeakReference

// 仅在进程内传递源窗口。保留真实目标 View，播放器与异步加载内容可在转场期间更新。
internal class XiaomiTransition private constructor(
    private val activity: Activity, private val frame: Frame,
) {
    internal class ReturnTarget(activity: Activity, anchor: OneTakeAnchor, val origin: Offset) {
        val owner = WeakReference(activity)
        val item = WeakReference(anchor)
    }

    internal data class Frame(
        val image: Bitmap, val width: Int, val height: Int, val bounds: Rect,
        val radius: Float, val color: Int, val target: ReturnTarget? = null,
    ) {
        val edgeColors by lazy(LazyThreadSafetyMode.NONE) { image.edgeTones() }
    }

    companion object {
        // 同一调试包在同一设备上对照原来的 finish 时序。
        internal val legacyReturn get() = BuildConfig.DEBUG &&
            android.util.Log.isLoggable("BdFunReturnLegacy", android.util.Log.VERBOSE)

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

        fun capture(activity: Activity, anchor: Rect, radius: Float, color: Int, source: OneTakeAnchor? = null, done: (Frame?) -> Unit) {
            val decor = activity.window.decorView
            if (activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) return done(null)
            val origin = IntArray(2)
            decor.getLocationOnScreen(origin)
            val bounds = Rect(anchor).apply { offset(-origin[0], -origin[1]) }
            if (!bounds.intersect(0, 0, decor.width, decor.height)) return done(null)
            val target = source?.let { item ->
                item.position()?.let { ReturnTarget(activity, item, it) }
            }
            captureOneTakeWindow(activity) { bitmap ->
                done(bitmap?.let { Frame(it, decor.width, decor.height, bounds, radius, color, target) })
            }
        }
    }

    private val root get() = activity.findViewById<FrameLayout>(android.R.id.content)
    private var animator: ValueAnimator? = null
    internal var closing = false
        private set
    private var returnWindow: ReturnWindow? = null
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

    private fun requireLayers(parent: FrameLayout): OneTakeLayers =
        layers ?: OneTakeLayers(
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
    private var layers: OneTakeLayers? = null

    fun close(finish: () -> Unit): Boolean {
        if (closing) {
            returnWindow?.complete()
            return true
        }
        if (!AppGraph.settings.animationsEnabled || !activity.hasWindowFocus() || activity.isInPictureInPictureMode) return false
        closing = true
        // 仅在确认返回后暂停详情重组。手势预览和取消期间播放器照常更新。
        if (activity is VideoActivity && opened && root.isAttachedToWindow) {
            activity.holdDetailUpdates()
            if (previewing) {
                animate(false, finish)
                return true
            }
            // 播放器暂停和最后一次 Surface 提交可能落在点击帧，下一次 vsync 再建立转场图层。
            root.postOnAnimation {
                if (!activity.isDestroyed && !activity.isFinishing) animate(false, finish)
            }
        } else animate(false, finish)
        return true
    }

    private fun finishAfterDraw(activity: VideoActivity, parent: FrameLayout, end: () -> Unit) {
        // 当前帧先提交合成，窗口管理器的同步 IPC 不阻塞本帧的绘制。
        handler.post {
            if (!activity.isDestroyed && !activity.isFinishing) {
                androidx.core.os.trace("OneTake.finish") { end() }
                // 详情已完全透明且列表接管了回弹。把 Media3 等待解码器解绑
                // 与窗口销毁分开；预览、取消和后台接管均不走这里。
                if (activity.isFinishing && !AppGraph.settings.continueAfterVideoExit) {
                    parent.postOnAnimation {
                        if (!activity.isDestroyed) androidx.core.os.trace("OneTake.clearSurface") {
                            activity.closingOutput?.get()?.clearClosingSurface()
                        }
                    }
                }
            }
        }
    }

    private fun prepareSource(layer: OneTakeLayers): Boolean {
        // 详情仍然完整遮挡下层，先让系统恢复来源窗口的 Surface 和布局。
        // 预览/取消不触发来源 Activity 的生命周期。
        return activity is VideoActivity && layer.closeDuration == Scale203.WINDOW_CLOSE_MS &&
            !legacyReturn && frame.target?.let { target ->
                val owner = target.owner.get()
                owner != null && !owner.isDestroyed && !owner.isFinishing && owner.taskId == activity.taskId &&
                    target.item.get()?.position() != null
            } == true &&
            activity.setTranslucent(true)
    }

    private fun handOff(
        activity: VideoActivity, parent: FrameLayout, next: ReturnTail, wakeSource: Boolean, end: () -> Unit,
    ) {
        val finishVideo = {
            if (!activity.isDestroyed && !AppGraph.settings.continueAfterVideoExit) {
                activity.returnDisposal?.deferUntilIdle(next.parent)
            }
            finishAfterDraw(activity, parent, end)
        }
        // 后台接管依赖播放器的 onDispose，不能把它推迟到回弹结束。
        val background = com.aritxonly.bdfun.ui.BackgroundPlayback
        val handingOff = background.ownsForeground(activity) && background.state.value.handOffRequested
        if (wakeSource && !handingOff && next.canPresent()) {
            returnWindow = ReturnWindow(activity, next.parent, next::canPresent, finishVideo)
            returnWindow?.awaitSource()
        } else finishVideo()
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
        val wakeSource = !open && prepareSource(layer)
        var tail: ReturnTail? = null
        var prepared: ReturnTail? = null
        var attempted = false
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (open) Scale203.WINDOW_OPEN_MS else layer.closeDuration
            interpolator = LinearInterpolator()
            addUpdateListener {
                val time = it.animatedFraction * duration / 1000f
                // 同一个时钟跨窗口运行。预测性返回和详情仍可见的帧始终由原窗口绘制。
                val active = tail
                if (active != null) {
                    // 列表提交前系统仍在合成旧窗口。两边绘制同一时刻，
                    // 避免视频窗口停在交接帧、列表出现时突然跳到回弹末段。
                    if (!(returnWindow?.yielded ?: active.presenting) && layers === layer && parent.isShown) {
                        layer.animateFrame(false, time, from, startAlpha)
                    }
                    active.draw(time)
                    return@addUpdateListener
                }
                fraction = layer.animateFrame(open, time, from, startAlpha)
                // 提前构造回弹图层，交接帧只挂载，不占用列表恢复时的布局预算。
                if (!open && activity is VideoActivity && layer.closeDuration == Scale203.WINDOW_CLOSE_MS &&
                    it.animatedFraction < 1f && (time >= .08f || layer.page.alpha == 0f)) {
                    if (!attempted) {
                        attempted = true
                        prepared = frame.target?.let { returnTail(it, from, startAlpha) }
                    }
                    val next = prepared
                    if (next != null && layer.page.alpha == 0f && next.attach()) {
                        tail = next
                        next.draw(time)
                        animator = null // 详情销毁时不再取消列表持有的动画。
                        finishAnimation()
                        handOff(activity, parent, next, wakeSource, end)
                    }
                }
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    tail?.let {
                        it.remove()
                        returnWindow?.afterLastDraw(it.scrolled)
                        return
                    }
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

    private fun returnTail(target: ReturnTarget, from: Float, startAlpha: Float): ReturnTail? {
        val owner = target.owner.get() ?: return null
        if (owner.isDestroyed || owner.isFinishing || owner.taskId != activity.taskId) return null
        val parent = owner.findViewById<FrameLayout>(android.R.id.content) ?: return null
        val item = target.item.get() ?: return null
        if (!parent.isAttachedToWindow || parent.width != frame.width || parent.height != frame.height ||
            item.hostView?.rootView !== parent.rootView || item.position() == null) return null
        return ReturnTail(parent, target, frame, from, startAlpha)
    }

    // ViewGroupOverlay 不参与触摸分发。每次列表完成布局后读取未裁剪坐标，
    // 即使卡片只剩一部分可见，回弹位移仍然相对原卡片中心计算。
    private class ReturnTail(
        val parent: FrameLayout, val target: ReturnTarget, val frame: Frame,
        val from: Float, val startAlpha: Float,
    ) : ViewTreeObserver.OnPreDrawListener {
        // LazyColumn 可在 Android 的 pre-draw 之后才完成放置。Overlay 在内容之后
        // 录制，必须在这里取本帧最终坐标，否则快速拖动会露出上一帧的卡片。
        private val host = object : FrameLayout(parent.context) {
            init {
                setWillNotDraw(false)
                layout(0, 0, frame.width, frame.height)
            }

            override fun draw(canvas: Canvas) {
                val position = target.item.get()?.position() ?: return
                drawAt(position)
                super.draw(canvas)
            }
        }
        private val layer = OneTakeLayers(host, View(parent.context), frame, false, Color.BLACK,
            parent.rootWindowInsets.deviceCornerRadiusPx())
        var scrolled = false
            private set
        var presenting = false
            private set
        private var removed = false
        private var time = 0f

        fun canPresent() = !removed && parent.isHardwareAccelerated && parent.isShown &&
            parent.width == frame.width && parent.height == frame.height &&
            target.owner.get()?.let { !it.isFinishing && !it.isDestroyed } == true &&
            target.item.get()?.let { it.hostView?.rootView === parent.rootView && it.position() != null } == true

        fun attach(): Boolean {
            val owner = target.owner.get() ?: return false
            if (owner.isDestroyed || owner.isFinishing || !parent.isAttachedToWindow ||
                parent.width != frame.width || parent.height != frame.height ||
                target.item.get()?.position() == null) return false
            parent.overlay.add(host)
            parent.viewTreeObserver.addOnPreDrawListener(this)
            return true
        }

        fun draw(seconds: Float) {
            time = seconds
            if (!removed) host.invalidate()
        }

        // 同一帧只算一次几何位置，避免先按旧坐标更新、列表放置后再重算。
        private fun drawAt(position: Offset) {
            if (position != target.origin) scrolled = true
            layer.moveTo(position - target.origin)
            layer.animateFrame(false, time, from, startAlpha)
        }

        override fun onPreDraw(): Boolean {
            if (target.item.get()?.position() == null || parent.width != frame.width || parent.height != frame.height) {
                remove()
            } else {
                presenting = true
                host.invalidate()
            }
            return true
        }

        fun remove() {
            if (removed) return
            removed = true
            parent.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(this)
            parent.overlay.remove(host)
        }
    }

    fun dispose() {
        returnWindow?.complete()
        returnWindow = null
        finishAnimation()
        stopAnimator()
        // 已交接的窗口随 Activity 销毁，无需再次显示详情、拆层并触发布局。
        if (!closing || !activity.isFinishing) layers?.reset()
        layers = null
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
