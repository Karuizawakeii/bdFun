package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentAnimationTimingTest {
    @Test
    fun mapsElapsedTimeToFrameByDelaysAndLoops() {
        val delays = listOf(100, 200, 300)
        assertEquals(0, animationFrameIndex(3, delays, 0))
        assertEquals(0, animationFrameIndex(3, delays, 99))
        assertEquals(1, animationFrameIndex(3, delays, 100))
        assertEquals(1, animationFrameIndex(3, delays, 299))
        assertEquals(2, animationFrameIndex(3, delays, 300))
        assertEquals(2, animationFrameIndex(3, delays, 599))
        assertEquals(0, animationFrameIndex(3, delays, 600))
        assertEquals(1, animationFrameIndex(3, delays, 750))
    }

    @Test
    fun handlesNegativeTimeSingleFrameAndMismatchedDelays() {
        val delays = listOf(100, 200, 300)
        assertEquals(2, animationFrameIndex(3, delays, -1))
        assertEquals(0, animationFrameIndex(1, listOf(100), 350))
        assertEquals(1, animationFrameIndex(2, listOf(100, 100, 100), 250))
    }

    @Test
    fun minimumDelayKeepsFrameIndexAdvanced() {
        val delays = listOf(0, 0, 50)
        assertEquals(2, animationFrameIndex(3, delays, 2))
        assertEquals(0, animationFrameIndex(3, delays, 52))
    }
}
