package com.developer27.madeline.camera

import com.developer27.madeline.camera.CaptureSettings.Dimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptureSettingsTest {
    @Test
    fun choosesFullHdWhenAvailable() {
        val choices = listOf(Dimensions(3840, 2160), Dimensions(1920, 1080), Dimensions(1280, 720))
        assertEquals(Dimensions(1920, 1080), CaptureSettings.chooseSize(choices))
    }

    @Test
    fun fallsBackToLargestWidescreenSizeBelowFullHd() {
        val choices = listOf(
            Dimensions(3840, 2160),
            Dimensions(1440, 1080),
            Dimensions(1280, 720),
            Dimensions(640, 360)
        )
        assertEquals(Dimensions(1280, 720), CaptureSettings.chooseSize(choices))
    }

    @Test
    fun fallsBackToLargestFittingSizeWithoutWidescreen() {
        val choices = listOf(Dimensions(1440, 1080), Dimensions(640, 480))
        assertEquals(Dimensions(1440, 1080), CaptureSettings.chooseSize(choices))
    }

    @Test
    fun fallsBackToSmallestSizeWhenNothingFits() {
        val choices = listOf(Dimensions(4032, 3024), Dimensions(3840, 2160))
        assertEquals(Dimensions(3840, 2160), CaptureSettings.chooseSize(choices))
    }

    @Test
    fun returnsNullWithoutChoices() {
        assertNull(CaptureSettings.chooseSize(emptyList()))
    }

    @Test
    fun bitRateGrowsWithResolution() {
        assertEquals(16_000_000, CaptureSettings.videoBitRate(1920, 1080))
        assertEquals(8_000_000, CaptureSettings.videoBitRate(1280, 720))
        assertEquals(4_000_000, CaptureSettings.videoBitRate(640, 480))
    }

    @Test
    fun zoomStaysWithinCameraLimits() {
        assertEquals(1.0f, CaptureSettings.clampZoom(0.4f, 8.0f), 0f)
        assertEquals(3.5f, CaptureSettings.clampZoom(3.5f, 8.0f), 0f)
        assertEquals(8.0f, CaptureSettings.clampZoom(9.1f, 8.0f), 0f)
        // A camera that reports no zoom at all still allows 1.0x.
        assertEquals(1.0f, CaptureSettings.clampZoom(2.0f, 0.0f), 0f)
    }

    @Test
    fun orientationSnapsToRightAngles() {
        assertEquals(0, CaptureSettings.snapOrientation(0))
        assertEquals(0, CaptureSettings.snapOrientation(44))
        assertEquals(90, CaptureSettings.snapOrientation(45))
        assertEquals(180, CaptureSettings.snapOrientation(200))
        assertEquals(270, CaptureSettings.snapOrientation(300))
        assertEquals(0, CaptureSettings.snapOrientation(359))
    }

    @Test
    fun orientationHintKeepsVideosUpright() {
        // Rear sensor mounted at 90 degrees.
        assertEquals(90, CaptureSettings.orientationHint(90, 0, frontCamera = false))
        assertEquals(180, CaptureSettings.orientationHint(90, 90, frontCamera = false))
        assertEquals(0, CaptureSettings.orientationHint(90, 270, frontCamera = false))
        // Front sensor mounted at 270 degrees mirrors the rotation.
        assertEquals(270, CaptureSettings.orientationHint(270, 0, frontCamera = true))
        assertEquals(180, CaptureSettings.orientationHint(270, 90, frontCamera = true))
        assertEquals(0, CaptureSettings.orientationHint(270, 270, frontCamera = true))
    }
}
