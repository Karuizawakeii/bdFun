package com.aritxonly.teakui.material

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import kotlin.math.ceil
import kotlin.math.floor

internal val LocalGlassRegistry = staticCompositionLocalOf<GlassSamplingRegistry?> { null }

/** 按前置滤镜而非形状分组。折射、色调叠加、边缘和交互属于每个消费者。 */
internal data class GlassPrefix(
    val source: LayerBackdrop,
    val context: GraphicsContext,
    val x: Float,
    val y: Float,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
)

internal class GlassSamplingRegistry {
    private val buckets = mutableMapOf<GlassPrefix, MutableMap<GlassSampleStateHolder, GlassRegion>>()

    fun update(sample: GlassSampleStateHolder, bounds: GlassRegion?) {
        val key = sample.prefix
        val bucket = buckets[key] ?: if (bounds == null) return else
            linkedMapOf<GlassSampleStateHolder, GlassRegion>().also { buckets[key] = it }
        if (bounds == null) {
            if (bucket.remove(sample) == null) return
            sample.group = null
        } else if (bucket.put(sample, bounds) == bounds) return
        if (bucket.isEmpty()) {
            buckets.remove(key)
            return
        }
        val members = bucket.keys.toList()
        val plans = planGlassRegions(bucket.values.toList())
        val next = arrayOfNulls<GlassGroup>(members.size)
        for ((region, indices) in plans) {
            val group = indices.firstNotNullOfOrNull { i -> members[i].group?.takeIf { it.region == region } }
                ?: GlassGroup(key, region)
            indices.forEach { next[it] = group }
        }
        members.forEachIndexed { i, member -> member.group = next[i] }
    }
}

internal class GlassSampleStateHolder(
    private val registry: GlassSamplingRegistry,
    val prefix: GlassPrefix,
) {
    var group by mutableStateOf<GlassGroup?>(null)
    val position: Modifier = SamplePosition(this)

    fun placed(coordinates: LayoutCoordinates) {
        registry.update(this, bounds(coordinates))
    }

    fun detach() = registry.update(this, null)

    private fun bounds(coordinates: LayoutCoordinates): GlassRegion? {
        val source = prefix.source.backdropCoordinates ?: return null
        if (!coordinates.isAttached || source.findRootCoordinates() !== coordinates.findRootCoordinates()) return null
        val p = source.localPositionOf(coordinates, Offset.Zero)
        val size = coordinates.size
        if (!p.x.isFinite() || !p.y.isFinite() || size.width <= 0 || size.height <= 0) return null
        val right = source.localPositionOf(coordinates, Offset(size.width.toFloat(), 0f)) - p
        val bottom = source.localPositionOf(coordinates, Offset(0f, size.height.toFloat())) - p
        // 变换中的控件保持原生坐标处理。只编排同一坐标系内可见的平移矩形。
        if ((right - Offset(size.width.toFloat(), 0f)).getDistanceSquared() > .25f ||
            (bottom - Offset(0f, size.height.toFloat())).getDistanceSquared() > .25f) return null
        return GlassRegion(floor(p.x).toInt(), floor(p.y).toInt(),
            ceil(p.x + size.width).toInt(), ceil(p.y + size.height).toInt()).padded(
            ceil(3 * prefix.x).toInt(), ceil(3 * prefix.y).toInt(), source.size.width, source.size.height,
        )
    }
}

private data class SamplePosition(val sample: GlassSampleStateHolder) : ModifierNodeElement<PositionNode>() {
    override fun create() = PositionNode(sample)
    override fun update(node: PositionNode) {
        node.sample.detach()
        node.sample = sample
        if (node.isAttached) node.coordinates?.takeIf { it.isAttached }?.let(sample::placed)
    }
    override fun InspectorInfo.inspectableProperties() { name = "glassSample" }
}

private class PositionNode(var sample: GlassSampleStateHolder) : Modifier.Node(), GlobalPositionAwareModifierNode {
    var coordinates: LayoutCoordinates? = null
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        sample.placed(coordinates)
    }

    override fun onDetach() {
        coordinates = null
        sample.detach()
    }
}

@Composable
internal fun GlassSampleStateHolder.reader(): GlassReader? {
    val shared = group ?: return null
    val fallback = rememberGraphicsLayer()
    DisposableEffect(shared) {
        shared.retain()
        onDispose { shared.release() }
    }
    return remember(shared, fallback) { GlassReader(shared, fallback) }
}

@Composable
internal fun rememberGlassSample(
    source: Backdrop,
    spec: TeakMaterialSpec,
    maxRadius: Float,
): GlassSampleStateHolder? {
    val registry = LocalGlassRegistry.current ?: return null
    if (source !is LayerBackdrop || maxRadius <= 0f) return null
    val x = (spec.blurRadiusX ?: spec.blurRadius).coerceIn(0f, maxRadius)
    val y = (spec.blurRadiusY ?: spec.blurRadius).coerceIn(0f, maxRadius)
    if (x <= 0f || y <= 0f || !x.isFinite() || !y.isFinite()) return null
    val prefix = GlassPrefix(source, LocalGraphicsContext.current, x, y, spec.blurBrightness,
        spec.blurContrast, spec.blurSaturation)
    return remember(registry, prefix) { GlassSampleStateHolder(registry, prefix) }
}

@Composable
internal fun rememberGlassRegistry(): GlassSamplingRegistry? = remember {
    // 前两种路径仅用于同一签名包内的回归和性能对照。
    if (Log.isLoggable("BdFunGlassLegacy", Log.VERBOSE) ||
        Log.isLoggable("BdFunGlassBands", Log.VERBOSE)) null else GlassSamplingRegistry()
}
