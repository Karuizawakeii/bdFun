package com.aritxonly.bdfun.ui

import java.io.ByteArrayOutputStream

/**
 * 轻量 GIF 编解码器（纯 Kotlin，无 Android 依赖，便于 JVM 单测）：
 * - 解码：GIF87a/89a、全局/局部调色板、透明色、隔行、处置方式 0-3、NETSCAPE 循环次数。
 * - 编码：GIF89a、每帧中位切分 255 色 + 1 个透明索引、NETSCAPE 循环、LZW。
 */
internal object GifCodec {
    class Frame(val argb: IntArray, val delayMs: Int)

    class Animation(val width: Int, val height: Int, val frames: List<Frame>, val loopCount: Int) {
        val durationMs: Int = frames.sumOf { it.delayMs }.coerceAtLeast(1)
    }

    fun isGif(bytes: ByteArray): Boolean =
        bytes.size >= 6 && (bytes.startsWithAscii("GIF87a") || bytes.startsWithAscii("GIF89a"))

    fun decode(bytes: ByteArray, maxSide: Int = Int.MAX_VALUE, maxFrames: Int = Int.MAX_VALUE): Animation? =
        runCatching { decodeInternal(bytes, maxSide, maxFrames) }.getOrNull()

    private fun ByteArray.startsWithAscii(prefix: String): Boolean {
        if (size < prefix.length) return false
        for (i in prefix.indices) if (this[i].toInt() and 0xFF != prefix[i].code) return false
        return true
    }

    private fun decodeInternal(bytes: ByteArray, maxSide: Int, maxFrames: Int): Animation? {
        val r = Reader(bytes)
        r.skip(6)
        val width = r.u16()
        val height = r.u16()
        if (width <= 0 || height <= 0 || width > 4096 || height > 4096) return null
        val packed = r.u8()
        r.skip(2)
        val globalTable = if (packed and 0x80 != 0) readColorTable(r, 2 shl (packed and 7)) else null
        val scale = if (maxSide in 1 until maxOf(width, height)) maxSide.toFloat() / maxOf(width, height) else 1f
        val outW = (width * scale).toInt().coerceAtLeast(1)
        val outH = (height * scale).toInt().coerceAtLeast(1)
        val canvas = IntArray(width * height)
        val rawFrames = ArrayList<Frame>()
        var loopCount = 0
        var delayMs = 0
        var disposal = 0
        var transparent = -1
        var prevDisposal = 0
        var prevLeft = 0
        var prevTop = 0
        var prevW = 0
        var prevH = 0
        var prevSnapshot: IntArray? = null
        while (r.remaining() > 0) {
            when (r.u8()) {
                0x3B -> break
                0x21 -> {
                    when (r.u8()) {
                        0xF9 -> {
                            val size = r.u8()
                            val flags = r.u8()
                            delayMs = r.u16() * 10
                            val t = r.u8()
                            disposal = (flags ushr 2) and 7
                            transparent = if (flags and 1 != 0) t else -1
                            if (size > 4) r.skip(size - 4)
                            r.skipSubBlocks()
                        }
                        0xFF -> {
                            val size = r.u8()
                            val id = String(bytes, r.pos, minOf(size, r.remaining()), Charsets.US_ASCII)
                            r.skip(size)
                            val sub = r.subBlocks()
                            if (id == "NETSCAPE2.0" && sub.size >= 3) {
                                loopCount = (sub[1].toInt() and 0xFF) or ((sub[2].toInt() and 0xFF) shl 8)
                            }
                        }
                        else -> r.skipSubBlocks()
                    }
                }
                0x2C -> {
                    val left = r.u16()
                    val top = r.u16()
                    val w = r.u16()
                    val h = r.u16()
                    val ipacked = r.u8()
                    val localTable = if (ipacked and 0x80 != 0) readColorTable(r, 2 shl (ipacked and 7)) else null
                    val minCodeSize = r.u8()
                    val data = r.subBlocks()
                    applyDisposal(canvas, width, prevDisposal, prevLeft, prevTop, prevW, prevH, prevSnapshot)
                    prevSnapshot = if (disposal == 3) canvas.clone() else null
                    val indices = lzwDecode(data, minCodeSize, w * h)
                    drawFrame(canvas, width, height, left, top, w, h, localTable ?: globalTable, transparent, indices, ipacked and 0x40 != 0)
                    val composed = if (scale < 1f) scaleArgb(canvas, width, height, outW, outH) else canvas.clone()
                    rawFrames += Frame(composed, if (delayMs > 0) delayMs else 100)
                    prevDisposal = disposal
                    prevLeft = left
                    prevTop = top
                    prevW = w
                    prevH = h
                    delayMs = 0
                    disposal = 0
                    transparent = -1
                }
                else -> break
            }
        }
        if (rawFrames.isEmpty()) return null
        return Animation(outW, outH, resampleFrames(rawFrames, maxFrames), loopCount)
    }

    private fun resampleFrames(frames: List<Frame>, maxFrames: Int): List<Frame> {
        if (maxFrames <= 0 || frames.size <= maxFrames) return frames
        val out = ArrayList<Frame>(maxFrames)
        for (i in 0 until maxFrames) {
            val start = i * frames.size / maxFrames
            val end = ((i + 1) * frames.size / maxFrames).coerceAtLeast(start + 1)
            var delay = 0
            for (j in start until minOf(end, frames.size)) delay += frames[j].delayMs
            out += Frame(frames[start].argb, delay)
        }
        return out
    }

    private fun applyDisposal(
        canvas: IntArray, screenW: Int, disposal: Int, left: Int, top: Int, w: Int, h: Int, snapshot: IntArray?,
    ) {
        when (disposal) {
            2 -> for (y in top until top + h) {
                if (y !in 0 until canvas.size / screenW) continue
                for (x in left until left + w) {
                    if (x in 0 until screenW) canvas[y * screenW + x] = 0
                }
            }
            3 -> if (snapshot != null && snapshot.size == canvas.size) snapshot.copyInto(canvas)
        }
    }

    private fun drawFrame(
        canvas: IntArray, screenW: Int, screenH: Int, left: Int, top: Int, w: Int, h: Int,
        table: IntArray?, transparent: Int, indices: ByteArray, interlaced: Boolean,
    ) {
        val rows = if (interlaced) interlacedRows(h) else IntArray(h) { it }
        for (rowIndex in 0 until h) {
            val y = top + rows[rowIndex]
            val srcBase = rowIndex * w
            if (y !in 0 until screenH) continue
            for (x in 0 until w) {
                val dx = left + x
                if (dx !in 0 until screenW) continue
                val idx = indices[srcBase + x].toInt() and 0xFF
                if (idx == transparent) continue
                if (table != null && idx < table.size) canvas[y * screenW + dx] = table[idx]
            }
        }
    }

    private fun interlacedRows(h: Int): IntArray {
        val rows = IntArray(h)
        var out = 0
        val starts = intArrayOf(0, 4, 2, 1)
        val steps = intArrayOf(8, 8, 4, 2)
        for (pass in 0 until 4) {
            var y = starts[pass]
            while (y < h) {
                rows[out++] = y
                y += steps[pass]
            }
        }
        return rows
    }

    private fun readColorTable(r: Reader, size: Int): IntArray {
        val table = IntArray(size)
        for (i in 0 until size) {
            val r8 = r.u8()
            val g8 = r.u8()
            val b8 = r.u8()
            table[i] = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
        }
        return table
    }

    private fun lzwDecode(data: ByteArray, minCodeSize: Int, expected: Int): ByteArray {
        val out = ByteArray(expected)
        val clear = 1 shl minCodeSize
        val end = clear + 1
        val prefix = IntArray(4096)
        val suffix = ByteArray(4096)
        val stack = ByteArray(4096)
        for (i in 0 until clear) suffix[i] = i.toByte()
        var codeSize = minCodeSize + 1
        var codeMask = (1 shl codeSize) - 1
        var nextCode = clear + 2
        var oldCode = -1
        var firstChar = 0
        var top = 0
        var bits = 0
        var datum = 0
        var pos = 0
        var outPos = 0
        while (outPos < expected) {
            if (top == 0) {
                while (bits < codeSize) {
                    if (pos >= data.size) return out
                    datum = datum or ((data[pos++].toInt() and 0xFF) shl bits)
                    bits += 8
                }
                val code = datum and codeMask
                datum = datum ushr codeSize
                bits -= codeSize
                if (code == clear) {
                    codeSize = minCodeSize + 1
                    codeMask = (1 shl codeSize) - 1
                    nextCode = clear + 2
                    oldCode = -1
                    continue
                }
                if (code == end) return out
                if (oldCode == -1) {
                    if (code >= clear) return out
                    out[outPos++] = code.toByte()
                    oldCode = code
                    firstChar = code
                    continue
                }
                var current = code
                if (current >= nextCode) {
                    stack[top++] = firstChar.toByte()
                    current = oldCode
                }
                while (current >= clear) {
                    stack[top++] = suffix[current]
                    current = prefix[current]
                }
                firstChar = suffix[current].toInt() and 0xFF
                stack[top++] = firstChar.toByte()
                if (nextCode < 4096) {
                    prefix[nextCode] = oldCode
                    suffix[nextCode] = firstChar.toByte()
                    nextCode++
                    if (nextCode == (1 shl codeSize) && codeSize < 12) {
                        codeSize++
                        codeMask = (1 shl codeSize) - 1
                    }
                }
                oldCode = code
            }
            while (top > 0 && outPos < expected) out[outPos++] = stack[--top]
        }
        return out
    }

    private fun scaleArgb(src: IntArray, sw: Int, sh: Int, dw: Int, dh: Int): IntArray {
        val dst = IntArray(dw * dh)
        for (y in 0 until dh) {
            val fy = ((y + 0.5f) * sh / dh - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = minOf(y0 + 1, sh - 1)
            val wy = fy - y0
            for (x in 0 until dw) {
                val fx = ((x + 0.5f) * sw / dw - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = minOf(x0 + 1, sw - 1)
                val wx = fx - x0
                dst[y * dw + x] = blendArgb(
                    src[y0 * sw + x0], src[y0 * sw + x1], src[y1 * sw + x0], src[y1 * sw + x1],
                    (1 - wx) * (1 - wy), wx * (1 - wy), (1 - wx) * wy, wx * wy,
                )
            }
        }
        return dst
    }

    private fun blendArgb(c00: Int, c10: Int, c01: Int, c11: Int, w00: Float, w10: Float, w01: Float, w11: Float): Int {
        fun alpha(c: Int) = ((c ushr 24) and 0xFF) / 255f
        fun premul(c: Int, shift: Int) = ((c ushr shift) and 0xFF) * alpha(c)
        val a = alpha(c00) * w00 + alpha(c10) * w10 + alpha(c01) * w01 + alpha(c11) * w11
        if (a <= 0.001f) return 0
        val r = (premul(c00, 16) * w00 + premul(c10, 16) * w10 + premul(c01, 16) * w01 + premul(c11, 16) * w11) / a
        val g = (premul(c00, 8) * w00 + premul(c10, 8) * w10 + premul(c01, 8) * w01 + premul(c11, 8) * w11) / a
        val b = (premul(c00, 0) * w00 + premul(c10, 0) * w10 + premul(c01, 0) * w01 + premul(c11, 0) * w11) / a
        return ((a * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or
            (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
    }

    /** 流式编码器：一次只接收一帧 ARGB，避免长动图把所有原始帧同时留在内存里。 */
    class Encoder(private val width: Int, private val height: Int, private val loopCount: Int = 0) {
        private val out = ByteArrayOutputStream()
        private var frameCount = 0

        init {
            require(width in 1..4096 && height in 1..4096) { "GIF 尺寸超出范围" }
            writeHeader()
        }

        fun addFrame(argb: IntArray, delayMs: Int) {
            require(argb.size == width * height) { "帧尺寸与 GIF 尺寸不一致" }
            val palette = IntArray(PALETTE_SIZE)
            val indices = quantize(argb, palette)
            val delayCs = ((delayMs + 5) / 10).coerceIn(2, 65535)
            writeGraphicControl(delayCs)
            writeImageDescriptor()
            writeColorTable(palette)
            writeImageData(indices)
            frameCount++
        }

        fun finish(): ByteArray {
            out.write(0x3B)
            return out.toByteArray()
        }

        private fun writeHeader() {
            out.write("GIF89a".toByteArray(Charsets.US_ASCII))
            writeShort(width)
            writeShort(height)
            out.write(0x70)
            out.write(0x00)
            out.write(0x00)
            out.write(0x21)
            out.write(0xFF)
            out.write(0x0B)
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(0x03)
            out.write(0x01)
            writeShort(loopCount)
            out.write(0x00)
        }

        private fun writeShort(value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
        }

        private fun writeGraphicControl(delayCs: Int) {
            out.write(0x21)
            out.write(0xF9)
            out.write(0x04)
            out.write(0x05) // disposal=1，带透明色索引
            writeShort(delayCs)
            out.write(TRANSPARENT_INDEX)
            out.write(0x00)
        }

        private fun writeImageDescriptor() {
            out.write(0x2C)
            writeShort(0)
            writeShort(0)
            writeShort(width)
            writeShort(height)
            out.write(0x87) // 局部调色板，256 项；不隔行
        }

        private fun writeColorTable(palette: IntArray) {
            for (i in 0 until 256) {
                if (i < PALETTE_SIZE) {
                    out.write((palette[i] ushr 16) and 0xFF)
                    out.write((palette[i] ushr 8) and 0xFF)
                    out.write(palette[i] and 0xFF)
                } else {
                    out.write(0)
                    out.write(0)
                    out.write(0)
                }
            }
        }

        private fun writeImageData(indices: ByteArray) {
            val lzw = encodeLzw(indices)
            out.write(8)
            var offset = 0
            while (offset < lzw.size) {
                val count = minOf(255, lzw.size - offset)
                out.write(count)
                out.write(lzw, offset, count)
                offset += count
            }
            out.write(0x00)
        }
    }

    private const val PALETTE_SIZE = 255
    private const val TRANSPARENT_INDEX = 255

    private fun quantize(argb: IntArray, palette: IntArray): ByteArray {
        val counts = IntArray(32768)
        val sumR = IntArray(32768)
        val sumG = IntArray(32768)
        val sumB = IntArray(32768)
        for (color in argb) {
            if (((color ushr 24) and 0xFF) < 128) continue
            val r = (color ushr 16) and 0xFF
            val g = (color ushr 8) and 0xFF
            val b = color and 0xFF
            val key = bucketOf(r, g, b)
            counts[key]++
            sumR[key] += r
            sumG[key] += g
            sumB[key] += b
        }
        val used = ArrayList<Int>()
        for (i in 0 until 32768) if (counts[i] > 0) used += i
        val buckets = medianCut(used, counts)
        val paletteColors = Array(buckets.size) { i ->
            val box = buckets[i]
            var count = 0L
            var r = 0L
            var g = 0L
            var b = 0L
            for (key in box) {
                val c = counts[key]
                count += c
                r += sumR[key].toLong()
                g += sumG[key].toLong()
                b += sumB[key].toLong()
            }
            val rr = (r / count).toInt()
            val gg = (g / count).toInt()
            val bb = (b / count).toInt()
            palette[i] = (rr shl 16) or (gg shl 8) or bb
            intArrayOf(rr, gg, bb)
        }
        if (paletteColors.isEmpty()) return ByteArray(argb.size) { TRANSPARENT_INDEX.toByte() }
        val lookup = IntArray(32768) { -1 }
        for (key in used) {
            val count = counts[key]
            val r = sumR[key] / count
            val g = sumG[key] / count
            val b = sumB[key] / count
            var best = 0
            var bestDistance = Int.MAX_VALUE
            for (i in paletteColors.indices) {
                val dr = r - paletteColors[i][0]
                val dg = g - paletteColors[i][1]
                val db = b - paletteColors[i][2]
                val distance = dr * dr * 3 + dg * dg * 4 + db * db * 2
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = i
                }
            }
            lookup[key] = best
        }
        val indices = ByteArray(argb.size)
        for (i in argb.indices) {
            val color = argb[i]
            if (((color ushr 24) and 0xFF) < 128) {
                indices[i] = TRANSPARENT_INDEX.toByte()
            } else {
                val key = bucketOf((color ushr 16) and 0xFF, (color ushr 8) and 0xFF, color and 0xFF)
                indices[i] = lookup[key].coerceAtLeast(0).toByte()
            }
        }
        return indices
    }

    private fun bucketOf(r: Int, g: Int, b: Int): Int = ((r ushr 3) shl 10) or ((g ushr 3) shl 5) or (b ushr 3)

    private fun medianCut(used: List<Int>, counts: IntArray): List<MutableList<Int>> {
        val boxes = ArrayList<MutableList<Int>>()
        if (used.isNotEmpty()) boxes += used.toMutableList()
        while (boxes.size < PALETTE_SIZE) {
            var bestIndex = -1
            var bestRange = 0
            var bestChannel = 0
            for (i in boxes.indices) {
                val box = boxes[i]
                if (box.size < 2) continue
                val channel = widestChannel(box)
                val range = channelRange(box, channel)
                if (range > bestRange) {
                    bestRange = range
                    bestIndex = i
                    bestChannel = channel
                }
            }
            if (bestIndex < 0) break
            val box = boxes[bestIndex]
            box.sortBy { channelValue(it, bestChannel) }
            val total = box.sumOf { counts[it].toLong() }
            var acc = 0L
            var split = 1
            for (i in box.indices) {
                acc += counts[box[i]]
                if (acc * 2 >= total) {
                    split = (i + 1).coerceAtMost(box.size - 1)
                    break
                }
            }
            if (split <= 0 || split >= box.size) break
            val right = box.subList(split, box.size).toMutableList()
            val left = box.subList(0, split).toMutableList()
            boxes[bestIndex] = left
            boxes.add(right)
        }
        return boxes
    }

    private fun widestChannel(box: List<Int>): Int {
        var best = 0
        var bestRange = -1
        for (channel in 0..2) {
            val range = channelRange(box, channel)
            if (range > bestRange) {
                bestRange = range
                best = channel
            }
        }
        return best
    }

    private fun channelRange(box: List<Int>, channel: Int): Int {
        var min = 31
        var max = 0
        for (key in box) {
            val value = channelValue(key, channel)
            if (value < min) min = value
            if (value > max) max = value
        }
        return max - min
    }

    private fun channelValue(key: Int, channel: Int): Int = when (channel) {
        0 -> (key ushr 10) and 31
        1 -> (key ushr 5) and 31
        else -> key and 31
    }

    private fun encodeLzw(indices: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        val keys = IntArray(8192) { -1 }
        val values = IntArray(8192)
        var bitBuf = 0
        var bitCount = 0
        var codeSize = 9
        var nextCode = 258
        fun emit(code: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                out.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }
        fun slotOf(key: Int): Int = ((key * -1640531527) ushr 17) and 8191
        fun lookup(key: Int): Int {
            var slot = slotOf(key)
            while (true) {
                val k = keys[slot]
                if (k == -1) return -1
                if (k == key) return values[slot]
                slot = (slot + 1) and 8191
            }
        }
        fun insert(key: Int, value: Int) {
            var slot = slotOf(key)
            while (keys[slot] != -1) slot = (slot + 1) and 8191
            keys[slot] = key
            values[slot] = value
        }
        fun reset() {
            keys.fill(-1)
            codeSize = 9
            nextCode = 258
        }
        emit(256)
        if (indices.isEmpty()) {
            emit(257)
            if (bitCount > 0) out.write(bitBuf and 0xFF)
            return out.toByteArray()
        }
        var prefix = indices[0].toInt() and 0xFF
        for (i in 1 until indices.size) {
            val suffix = indices[i].toInt() and 0xFF
            val key = (prefix shl 8) or suffix
            val found = lookup(key)
            if (found >= 0) {
                prefix = found
                continue
            }
            emit(prefix)
            if (nextCode < 4096) {
                insert(key, nextCode)
                nextCode++
                // 解码端的码表比编码端慢一条码：编码端要等多写入一项后才升位宽。
                if (nextCode > (1 shl codeSize) && codeSize < 12) codeSize++
            } else {
                emit(256)
                reset()
            }
            prefix = suffix
        }
        emit(prefix)
        emit(257)
        if (bitCount > 0) out.write(bitBuf and 0xFF)
        return out.toByteArray()
    }

    private class Reader(private val bytes: ByteArray) {
        var pos = 0

        fun remaining(): Int = bytes.size - pos

        fun skip(count: Int) {
            pos = (pos + count).coerceAtMost(bytes.size)
        }

        fun u8(): Int = bytes[pos++].toInt() and 0xFF

        fun u16(): Int {
            val value = (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
            pos += 2
            return value
        }

        fun skipSubBlocks() {
            while (pos < bytes.size) {
                val size = u8()
                if (size == 0) return
                skip(size)
            }
        }

        fun subBlocks(): ByteArray {
            val out = ByteArrayOutputStream()
            while (pos < bytes.size) {
                val size = u8()
                if (size == 0) break
                val count = minOf(size, remaining())
                out.write(bytes, pos, count)
                skip(count)
                if (count < size) break
            }
            return out.toByteArray()
        }
    }
}
