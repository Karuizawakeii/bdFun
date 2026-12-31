package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GifCodecTest {
    private fun fixture(name: String): ByteArray =
        javaClass.classLoader!!.getResourceAsStream(name)!!.use { it.readBytes() }

    @Test
    fun decodesTransparentAnimatedGifFramesAndDelays() {
        val bytes = fixture("gif/transparent-animated.gif")
        assertTrue(GifCodec.isGif(bytes))
        val animation = GifCodec.decode(bytes)
        assertNotNull(animation)
        animation!!
        assertEquals(8, animation.width)
        assertEquals(8, animation.height)
        assertEquals(3, animation.frames.size)
        assertEquals(listOf(100, 200, 300), animation.frames.map { it.delayMs })
        assertEquals(0, animation.loopCount)
        val expected = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt())
        animation.frames.forEachIndexed { index, frame ->
            assertEquals(0, frame.argb[0] ushr 24)
            assertEquals(expected[index], frame.argb[1])
            assertEquals(expected[index], frame.argb[63])
        }
    }

    @Test
    fun decodesScaledGifWithinMaxSide() {
        val animation = GifCodec.decode(fixture("gif/transparent-animated.gif"), maxSide = 4)
        assertNotNull(animation)
        animation!!
        assertEquals(4, animation.width)
        assertEquals(4, animation.height)
        assertEquals(3, animation.frames.size)
    }

    @Test
    fun encodesAndDecodesLosslessPaletteFrames() {
        val width = 64
        val height = 48
        val colors = buildList {
            for (r in 0 until 5) for (g in 0 until 5) for (b in 0 until 5) {
                add((0xFF shl 24) or ((r * 48 + 24) shl 16) or ((g * 48 + 24) shl 8) or (b * 48 + 24))
            }
        }
        val frames = listOf(0, 1).map { shift ->
            IntArray(width * height) { i ->
                val x = i % width
                val y = i / width
                if (x < 3 && y < 3) 0 else colors[((x / 4 + y / 4 + shift * 7) % colors.size)]
            }
        }
        val encoder = GifCodec.Encoder(width, height, loopCount = 0)
        encoder.addFrame(frames[0], delayMs = 80)
        encoder.addFrame(frames[1], delayMs = 120)
        val encoded = encoder.finish()
        assertEquals("GIF89a", String(encoded, 0, 6, Charsets.US_ASCII))
        assertEquals(0x3B, encoded.last().toInt() and 0xFF)

        val decoded = GifCodec.decode(encoded)
        assertNotNull(decoded)
        decoded!!
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        assertEquals(listOf(80, 120), decoded.frames.map { it.delayMs })
        assertEquals(0, decoded.loopCount)
        decoded.frames.forEachIndexed { index, frame ->
            for (i in frames[index].indices) {
                assertEquals("frame=$index pixel=$i", frames[index][i], frame.argb[i])
            }
        }
    }

    @Test
    fun encodesMultiFrameLoopWithVaryingDelays() {
        val width = 180
        val height = 120
        val delays = listOf(60, 90, 120, 150, 180)
        val encoder = GifCodec.Encoder(width, height, loopCount = 0)
        delays.forEachIndexed { index, delay ->
            val pixels = IntArray(width * height) { i ->
                val x = i % width
                val y = i / width
                val inSquare = x in (index * 20) until (index * 20 + 40) && y in (index * 12) until (index * 12 + 30)
                if (inSquare) {
                    when (index % 3) {
                        0 -> 0xFFE53935.toInt()
                        1 -> 0xFF43A047.toInt()
                        else -> 0xFF1E88E5.toInt()
                    }
                } else {
                    0xFFFAFAFA.toInt()
                }
            }
            encoder.addFrame(pixels, delayMs = delay)
        }
        val decoded = GifCodec.decode(encoder.finish())
        assertNotNull(decoded)
        decoded!!
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        assertEquals(delays, decoded.frames.map { it.delayMs })
        assertEquals(0, decoded.loopCount)
        assertEquals(delays.size, decoded.frames.size)
        val markerColors = listOf(0xFFE53935.toInt(), 0xFF43A047.toInt(), 0xFF1E88E5.toInt())
        decoded.frames.forEachIndexed { index, frame ->
            val marker = frame.argb[(index * 12 + 10) * width + (index * 20 + 10)]
            assertEquals("frame=$index", markerColors[index % 3], marker)
        }
    }

    @Test
    fun quantizesImagesWithMoreThan256Colors() {
        val width = 160
        val height = 120
        var seed = 1234567
        val pixels = IntArray(width * height) {
            seed = seed * 1103515245 + 12345
            (0xFF shl 24) or ((seed ushr 16) and 0xFF shl 16) or ((seed ushr 8) and 0xFF shl 8) or (seed and 0xFF)
        }
        val encoder = GifCodec.Encoder(width, height)
        encoder.addFrame(pixels, delayMs = 40)
        val decoded = GifCodec.decode(encoder.finish())
        assertNotNull(decoded)
        decoded!!
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        assertEquals(1, decoded.frames.size)
        var totalError = 0L
        for (i in pixels.indices) {
            val a = pixels[i]
            val b = decoded.frames[0].argb[i]
            assertTrue((b ushr 24) and 0xFF == 0xFF)
            totalError += kotlin.math.abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)).toLong()
            totalError += kotlin.math.abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)).toLong()
            totalError += kotlin.math.abs((a and 0xFF) - (b and 0xFF)).toLong()
        }
        val avgError = totalError.toDouble() / (pixels.size * 3)
        assertTrue("平均量化误差过大: $avgError", avgError < 24.0)
    }
}
