package com.aritxonly.bdfun

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.view.View
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import kotlin.math.roundToInt

/** 背景来自静态截图。只缩小模糊用的离屏层，卡片与即将露出的清晰背景仍采原图。 */
internal class OneTakeBackdrop(context: Context, private val image: Bitmap) : View(context) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val blurred = RenderNode("OneTakeBackdrop")
    private val bounds = Rect()
    private val small = Rect()
    private var radius = 0
    private var dim = 0
    private var appliedRadius = -1

    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var sourceMask: android.graphics.Path? = null

    // 只遮底图里的原卡片。前景继续取原始像素，不修改截图，也不分配第二张位图。
    fun maskSource(rect: Rect, radius: Float, background: Int) {
        maskPaint.color = background
        val path = Path()
        if (radius > .5f) {
            path.addSquircleRect(width = rect.width().toFloat(), height = rect.height().toFloat(),
                cornerRadius = radius)
        } else {
            path.asAndroidPath().addRect(0f, 0f, rect.width().toFloat(), rect.height().toFloat(),
                android.graphics.Path.Direction.CW)
        }
        sourceMask = path.asAndroidPath().apply { offset(rect.left.toFloat(), rect.top.toFloat()) }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        bounds.set(0, 0, w, h)
        small.set(0, 0, (w / SAMPLE).coerceAtLeast(1), (h / SAMPLE).coerceAtLeast(1))
        blurred.setPosition(small)
        blurred.discardDisplayList()
    }

    fun setProgress(progress: Float) {
        val next = (40f * progress).roundToInt().coerceIn(0, 40)
        val shade = (127.5f * progress).roundToInt()
        if (next == radius && shade == dim) return
        radius = next
        dim = shade
        invalidate()
    }

    private var live = false
    private var offsetX = 0f
    private var offsetY = 0f

    fun revealList(x: Float, y: Float) {
        if (live && offsetX == x && offsetY == y) return
        live = true
        offsetX = x
        offsetY = y
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (live) {
            val checkpoint = canvas.save()
            canvas.translate(offsetX, offsetY)
            sourceMask?.let { canvas.drawPath(it, maskPaint) }
            canvas.restoreToCount(checkpoint)
        } else if (radius < SAMPLE || !canvas.isHardwareAccelerated) {
            canvas.drawBitmap(image, null, bounds, paint)
            sourceMask?.let { canvas.drawPath(it, maskPaint) }
        } else {
            if (!blurred.hasDisplayList()) {
                val recording = blurred.beginRecording()
                recording.drawBitmap(image, null, small, paint)
                sourceMask?.let {
                    recording.scale(small.width().toFloat() / width, small.height().toFloat() / height)
                    recording.drawPath(it, maskPaint)
                }
                blurred.endRecording()
            }
            // 同一模糊半径的帧只更新遮罩和位移，保留 RenderNode 已有的滤镜。
            if (radius != appliedRadius) {
                val r = radius.toFloat() / SAMPLE
                blurred.setRenderEffect(effects[radius] ?: RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                    .also { effects[radius] = it })
                appliedRadius = radius
            }
            val checkpoint = canvas.save()
            canvas.scale(width.toFloat() / small.width(), height.toFloat() / small.height())
            canvas.drawRenderNode(blurred)
            canvas.restoreToCount(checkpoint)
        }
        if (dim > 0) canvas.drawColor(dim shl 24)
    }

    private companion object {
        const val SAMPLE = 5
        val effects = arrayOfNulls<RenderEffect>(41)
    }
}
