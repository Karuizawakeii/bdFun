package com.aritxonly.teakui.material

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import top.yukonga.miuix.kmp.blur.Backdrop

/** 一组相邻玻璃共用一个带前置滤镜的 RenderNode。只持有当前源图层的引用，不留位图。 */
internal class GlassGroup(
    val prefix: GlassPrefix,
    val region: GlassRegion,
) {
    private var users = 0
    private var layer: GraphicsLayer? = null
    private var filter: RenderEffect? = null
    val scale = if (minOf(prefix.x, prefix.y) >= 8f) 2f else 1f

    fun retain() { users++ }

    fun release() {
        if (--users != 0) return
        layer?.let { prefix.context.releaseGraphicsLayer(it) }
        layer = null
        filter = null
    }

    fun bind(effect: RenderEffect?) {
        if (filter == null) filter = effect
    }

    private fun DrawScope.record(buffer: GraphicsLayer, region: GlassRegion): GraphicsLayer {
        val width = kotlin.math.ceil(region.width / scale).toInt()
        val height = kotlin.math.ceil(region.height / scale).toInt()
        buffer.clip = true
        buffer.renderEffect = filter
        buffer.record(this, layoutDirection, IntSize(width, height)) {
            scale(1f / scale, Offset.Zero) {
                translate(-region.left.toFloat(), -region.top.toFloat()) {
                    drawLayer(prefix.source.graphicsLayer)
                }
            }
        }
        return buffer
    }

    fun draw(scope: DrawScope, p: Offset, fallback: GraphicsLayer) = with(scope) {
        if (users == 0) return@with
        // 转场的位移可能先于下一次布局通知。越界的这一帧局部补绘，不能挪动其他控件的共享层。
        val fits = p.x >= region.left && p.y >= region.top &&
            p.x + size.width <= region.right && p.y + size.height <= region.bottom
        val rect = if (fits) region else GlassRegion(
            kotlin.math.floor(p.x).toInt(), kotlin.math.floor(p.y).toInt(),
            kotlin.math.ceil(p.x + size.width).toInt(), kotlin.math.ceil(p.y + size.height).toInt(),
        )
        val texture = if (fits) {
            layer ?: record(prefix.context.createGraphicsLayer(), rect).also { layer = it }
        } else record(fallback, rect)
        translate(rect.left - p.x, rect.top - p.y) {
            scale(scale, Offset.Zero) { drawLayer(texture) }
        }
    }
}

internal class GlassReader(
    val group: GlassGroup,
    private val fallback: GraphicsLayer,
) : Backdrop by group.prefix.source {
    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        val source = group.prefix.source.backdropCoordinates ?: return
        if (coordinates == null || !coordinates.isAttached) return
        val p = source.localPositionOf(coordinates, Offset.Zero)
        if (p.x.isFinite() && p.y.isFinite()) group.draw(this, p, fallback)
    }
}
