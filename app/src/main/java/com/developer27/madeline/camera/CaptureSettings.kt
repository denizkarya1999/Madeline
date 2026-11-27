package com.developer27.madeline.camera

/**
 * Capture decisions that do not depend on Android classes, so they can be unit tested.
 */
internal object CaptureSettings {
    const val TARGET_WIDTH = 1920
    const val TARGET_HEIGHT = 1080
    const val FRAME_RATE = 30

    const val MIN_ZOOM = 1.0f
    const val ZOOM_STEP = 0.1f

    data class Dimensions(val width: Int, val height: Int) {
        val pixels: Long get() = width.toLong() * height
    }

    /**
     * Picks 1920x1080 when the camera offers it. Otherwise falls back to the largest 16:9 size
     * below that, then the largest size below that, then the smallest size on offer.
     */
    fun chooseSize(choices: List<Dimensions>): Dimensions? {
        val target = Dimensions(TARGET_WIDTH, TARGET_HEIGHT)
        if (target in choices) return target

        val fitting = choices.filter { it.width <= TARGET_WIDTH && it.height <= TARGET_HEIGHT }
        return fitting.filter { it.width * 9 == it.height * 16 }.maxByOrNull { it.pixels }
            ?: fitting.maxByOrNull { it.pixels }
            ?: choices.minByOrNull { it.pixels }
    }

    /** H.264 bit rate high enough to keep fine detail in frames extracted for annotation. */
    fun videoBitRate(width: Int, height: Int): Int {
        val pixels = width.toLong() * height
        return when {
            pixels >= 1920L * 1080L -> 16_000_000
            pixels >= 1280L * 720L -> 8_000_000
            else -> 4_000_000
        }
    }

    fun clampZoom(zoom: Float, maxZoom: Float): Float =
        zoom.coerceIn(MIN_ZOOM, maxZoom.coerceAtLeast(MIN_ZOOM))

    /** Rounds a raw orientation sensor reading (0..359) to 0, 90, 180 or 270. */
    fun snapOrientation(degrees: Int): Int = ((degrees + 45) / 90 * 90) % 360

    /**
     * Rotation stored in the video so it plays upright however the phone was held.
     * [deviceOrientation] is the physical rotation of the phone, snapped to a right angle.
     */
    fun orientationHint(sensorOrientation: Int, deviceOrientation: Int, frontCamera: Boolean): Int =
        if (frontCamera) {
            (sensorOrientation - deviceOrientation + 360) % 360
        } else {
            (sensorOrientation + deviceOrientation) % 360
        }
}
