package com.aritxonly.bdfun.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridLayerTest {
    @Test fun smallCardsFitWithoutAllocatingOversizedSurfaces() {
        assertTrue(fitsHomeGridLayer(554f, 570f))
        assertTrue(fitsHomeGridLayer(1024f, 512f))
        assertFalse(fitsHomeGridLayer(1024f, 513f))
        assertFalse(fitsHomeGridLayer(1216f, 2640f))
    }

    @Test fun unmeasuredOrInvalidBoundsUseNormalCompositing() {
        assertFalse(fitsHomeGridLayer(0f, 100f))
        assertFalse(fitsHomeGridLayer(-10f, -10f))
        assertFalse(fitsHomeGridLayer(Float.NaN, 570f))
        assertFalse(fitsHomeGridLayer(554f, Float.POSITIVE_INFINITY))
    }
}
