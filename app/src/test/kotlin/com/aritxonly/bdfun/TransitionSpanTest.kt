package com.aritxonly.bdfun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitionSpanTest {
    @Test fun returnKeepsListTextAtNativeResolutionWithinCaptureBudget() {
        assertEquals(1.0, oneTakeCaptureScale(1220, 2656, false), 0.0)
        for (lowRam in listOf(true, false)) {
            val scale = oneTakeCaptureScale(2560, 3200, lowRam)
            val pixels = (2560 * scale).toInt() * (3200 * scale).toInt()
            assertTrue(pixels <= if (lowRam) 1_500_000 else 4_500_000)
        }
    }

    @Test fun windowOpensQuicklyAndSettlesWithoutOvershoot() {
        var previous = 0f
        for (ms in 0..Scale203.WINDOW_OPEN_MS) {
            val progress = Scale203.windowOpen(ms / 1000f)
            assertTrue(progress in previous..1f)
            if (ms == 0L) assertEquals(0f, progress, 0f)
            if (ms == 180L) assertTrue(progress > .8f)
            previous = progress
        }
        assertEquals(1f, previous, 0f)
    }

    @Test fun centerCrossesTargetBeforeSizeSettlesThenReversesOnce() {
        var size = 1f
        var center = 1f
        var turns = 0
        var crossed = false
        for (ms in 0..Scale203.WINDOW_CLOSE_MS) {
            val time = ms / 1000f
            val remaining = Scale203.closeRemaining(time)
            assertTrue(remaining in 0f..size)
            size = remaining
            val next = Scale203.centerRemaining(time)
            if (next < 0f && center >= 0f) {
                assertTrue(size > 0f && center - next > .0001f)
                crossed = true
            }
            if (ms <= 360) assertTrue(next <= center + 1e-6f)
            if (ms == 360L) assertEquals(-.010f, next, .0001f)
            if (ms > 360) {
                if (next > center && turns == 0) turns++
                assertTrue(next >= center && next <= 0f)
                assertEquals(0f, size, 0f)
            }
            center = next
        }
        assertTrue(crossed)
        assertEquals(1, turns)
        assertEquals(0f, center, 0f)
    }

    @Test fun axesMoveIndependentlyWithoutReversingOrResizingPastTheTarget() {
        val curves = listOf(Scale203::horizontalCenter, Scale203::widthProgress, Scale203::heightProgress)
        for (curve in curves) {
            var prev = 0f
            for (step in 0..1000) {
                val value = curve(step / 1000f)
                assertTrue(value in prev..1f)
                prev = value
            }
            assertEquals(1f, prev, 0f)
        }
        assertTrue(Scale203.horizontalCenter(.5f) > .55f)
        assertTrue(Scale203.widthProgress(.5f) > Scale203.heightProgress(.5f))
        assertTrue(Scale203.centerRemaining(.46f) < 0f)
        assertEquals(0f, Scale203.circularRemaining(.36f), 0f)
    }

    @Test fun portraitUsesRoomHintUntilDecodedDimensionsArrive() {
        assertTrue(isPortraitStream(0f, true))
        assertTrue(isPortraitStream(Float.NaN, true))
        assertTrue(isPortraitStream(9f / 16f, false))
        assertTrue(!isPortraitStream(16f / 9f, true))
        assertTrue(!isPortraitStream(1f, true))
    }

    @Test fun discOpensFromACircleWithNoInitialAspectJump() {
        var last = 0f
        for (step in 0..100) {
            val p = step / 100f
            val w = transitionSpan(100, 1080, 2400, p, true)
            val h = transitionSpan(100, 2400, 1080, p, true)
            assertTrue(h >= last && h >= w)
            assertEquals(1320f * p * p, h - w, .001f)
            last = h
        }
        assertEquals(100f, transitionSpan(100, 2400, 1080, 0f, true))
        assertEquals(2400f, last)
        assertEquals(1250f, transitionSpan(100, 2400, 1080, .5f, false))
    }
}
