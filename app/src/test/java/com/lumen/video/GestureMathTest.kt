package com.lumen.video

import com.lumen.video.engine.GestureMath
import com.lumen.video.engine.GestureZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureMathTest {

    @Test
    fun resolveZone_splits30_40_30_accurately() {
        assertEquals(GestureZone.LEFT_BRIGHTNESS, GestureMath.resolveZone(100f, 1000f))
        assertEquals(GestureZone.LEFT_BRIGHTNESS, GestureMath.resolveZone(299f, 1000f))
        assertEquals(GestureZone.CENTER_SEEK, GestureMath.resolveZone(300f, 1000f))
        assertEquals(GestureZone.CENTER_SEEK, GestureMath.resolveZone(500f, 1000f))
        assertEquals(GestureZone.CENTER_SEEK, GestureMath.resolveZone(700f, 1000f))
        assertEquals(GestureZone.RIGHT_VOLUME, GestureMath.resolveZone(701f, 1000f))
        assertEquals(GestureZone.RIGHT_VOLUME, GestureMath.resolveZone(990f, 1000f))
    }

    @Test
    fun brightness_allowsExtraDimBelowZeroAndClamps() {
        val dimmed = GestureMath.applyBrightnessDrag(0.0f, deltaY = 500f, heightPx = 1000f)
        assertTrue(dimmed < 0f)
        assertTrue(GestureMath.extraDimAlpha(dimmed) > 0f)
        assertEquals(0f, GestureMath.extraDimAlpha(0.4f), 0.0001f)
        assertEquals(GestureMath.MAX_BRIGHTNESS, GestureMath.applyBrightnessDrag(0.95f, -1000f, 1000f), 0.0001f)
        assertEquals(0.01f, GestureMath.systemWindowBrightness(-0.4f), 0.0001f)
    }

    @Test
    fun volume_boostsUpTo200Percent() {
        val boosted = GestureMath.applyVolumeDrag(1.0f, deltaY = -500f, heightPx = 1000f)
        assertTrue(boosted > 1.0f)
        assertEquals(2.0f, GestureMath.applyVolumeDrag(1.8f, -1000f, 1000f), 0.0001f)
        assertEquals(0.0f, GestureMath.applyVolumeDrag(0.2f, 1000f, 1000f), 0.0001f)
    }

    @Test
    fun seekDrag_clampsWithinDuration() {
        assertEquals(45_000L, GestureMath.applySeekDrag(0L, 500f, 1000f, 180_000L))
        assertEquals(0L, GestureMath.applySeekDrag(10_000L, -900f, 1000f, 180_000L))
        assertEquals(60_000L, GestureMath.applySeekDrag(50_000L, 900f, 1000f, 60_000L))
    }

    @Test
    fun doubleTapAndFormatHelpers_workCorrectly() {
        assertTrue(GestureMath.isDoubleTapLeft(200f, 1000f))
        assertFalse(GestureMath.isDoubleTapLeft(600f, 1000f))
        assertTrue(GestureMath.isDoubleTapRight(800f, 1000f))
        assertEquals("1:02:05", GestureMath.formatDurationMs(3_725_000L))
        assertEquals("4:09", GestureMath.formatDurationMs(249_000L))
        assertEquals("+12s", GestureMath.formatSeekDelta(12_000L))
        assertEquals("-10s", GestureMath.formatSeekDelta(-10_000L))
    }

    @Test
    fun pinchZoomAndPan_clampCleanly() {
        assertEquals(1.0f, GestureMath.clampZoom(0.4f), 0.001f)
        assertEquals(3.5f, GestureMath.clampZoom(6.0f), 0.001f)
        assertEquals(0f, GestureMath.clampPan(120f, 1000f, 1.0f), 0.001f)
        assertEquals(500f, GestureMath.clampPan(900f, 1000f, 2.0f), 0.001f)
    }
}
