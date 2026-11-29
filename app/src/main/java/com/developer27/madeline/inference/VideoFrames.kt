package com.developer27.madeline.inference

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.Image
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reads the frames of a video in their order, with the phone's own video decoder. Going
 * through a video from front to back this way is several times faster than asking for one
 * moment after the other, which decodes from the last full picture again every time.
 *
 * A frame is given upright, as a video player shows it, and no larger than [maxSide] on its
 * longer side. Used from one thread only.
 */
internal class VideoFrames(context: Context, uri: Uri, private val maxSide: Int) : Closeable {
    /** One frame of the video and the moment of the video it belongs to. */
    class Frame(val picture: Bitmap, val timeMs: Long)

    /** The length of the video, or 0 when the file does not say. */
    val durationMs: Long

    private val extractor = MediaExtractor()
    private var codec: MediaCodec? = null
    private var reader: ImageReader? = null
    private val rotation: Int
    private val colours: YuvColours
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var outputDone = false

    // The three planes of the frame being turned into a picture; kept from frame to frame.
    private var luma = ByteArray(0)
    private var blue = ByteArray(0)
    private var red = ByteArray(0)

    init {
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw IOException("The file holds no video.")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val type = format.getString(MediaFormat.KEY_MIME)!!
            val width = format.getInteger(MediaFormat.KEY_WIDTH)
            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
            durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000L else 0L

            // A phone held upright records lying frames and notes the turn that sets them
            // upright. The frames are turned here, so the decoder is told there is none.
            rotation = if (format.containsKey(MediaFormat.KEY_ROTATION)) {
                ((format.getInteger(MediaFormat.KEY_ROTATION) % 360) + 360) % 360
            } else {
                0
            }
            format.setInteger(MediaFormat.KEY_ROTATION, 0)
            colours = YuvColours.of(
                if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD)) format.getInteger(MediaFormat.KEY_COLOR_STANDARD) else null,
                if (format.containsKey(MediaFormat.KEY_COLOR_RANGE)) format.getInteger(MediaFormat.KEY_COLOR_RANGE) else null,
                height
            )

            val frames = ImageReader.newInstance(width, height, ImageFormat.YUV_420_888, 2)
            reader = frames
            val decoderName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)
            val decoder = if (decoderName != null) MediaCodec.createByCodecName(decoderName) else MediaCodec.createDecoderByType(type)
            codec = decoder
            decoder.configure(format, frames.surface, null, 0)
            decoder.start()
        } catch (error: Throwable) {
            close()
            throw if (error is IOException) error else IOException(error.message ?: error.javaClass.simpleName, error)
        }
    }

    /**
     * The first frame at or after [fromMs] of the video, or null when the video ends before
     * that. Frames are only ever read forward: each call goes on from the frame given last.
     */
    @Throws(IOException::class)
    fun next(fromMs: Long): Frame? {
        val decoder = codec ?: return null
        var lastProgress = SystemClock.elapsedRealtime()
        while (!outputDone) {
            var progressed = false
            if (!inputDone) {
                val index = decoder.dequeueInputBuffer(WAIT_US)
                if (index >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(index)!!, 0)
                    if (size < 0) {
                        decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                    progressed = true
                }
            }
            val index = decoder.dequeueOutputBuffer(info, WAIT_US)
            if (index >= 0) {
                progressed = true
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                val timeMs = info.presentationTimeUs / 1000L
                val wanted = info.size > 0 && timeMs >= fromMs
                // Only a frame that is wanted is handed on to be turned into a picture.
                decoder.releaseOutputBuffer(index, wanted)
                if (wanted) return Frame(awaitImage().use(::upright), timeMs)
            }
            val now = SystemClock.elapsedRealtime()
            if (progressed) {
                lastProgress = now
            } else if (now - lastProgress > STALLED_MS) {
                throw IOException("The video decoder stopped answering.")
            }
        }
        return null
    }

    override fun close() {
        try {
            codec?.stop()
        } catch (_: Exception) {
            // It may never have started.
        }
        try {
            codec?.release()
        } catch (_: Exception) {
        }
        codec = null
        try {
            reader?.close()
        } catch (_: Exception) {
        }
        reader = null
        try {
            extractor.release()
        } catch (_: Exception) {
        }
    }

    /** The frame the decoder was just told to hand on. It arrives a moment later. */
    private fun awaitImage(): Image {
        val frames = reader ?: throw IOException("The video is closed.")
        val deadline = SystemClock.elapsedRealtime() + STALLED_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            frames.acquireNextImage()?.let { return it }
            Thread.sleep(1)
        }
        throw IOException("The video decoder gave no picture.")
    }

    /** [image] as a picture: upright, in colour, and made smaller to fit [maxSide]. */
    private fun upright(image: Image): Bitmap {
        val crop = image.cropRect
        val sourceWidth = crop.width()
        val sourceHeight = crop.height()
        val turned = rotation == 90 || rotation == 270
        val fullWidth = if (turned) sourceHeight else sourceWidth
        val fullHeight = if (turned) sourceWidth else sourceHeight
        val scale = min(1f, maxSide.toFloat() / max(fullWidth, fullHeight))
        val width = (fullWidth * scale).roundToInt().coerceAtLeast(1)
        val height = (fullHeight * scale).roundToInt().coerceAtLeast(1)

        val planes = image.planes
        luma = copy(planes[0], luma)
        blue = copy(planes[1], blue)
        red = copy(planes[2], red)
        val lumaRow = planes[0].rowStride
        val lumaStep = planes[0].pixelStride
        val chromaRow = planes[1].rowStride
        val chromaStep = planes[1].pixelStride

        // For each column and row of the picture, the column and row of the upright frame.
        val columns = IntArray(width) { ((it + 0.5f) * fullWidth / width).toInt().coerceAtMost(fullWidth - 1) }
        val rows = IntArray(height) { ((it + 0.5f) * fullHeight / height).toInt().coerceAtMost(fullHeight - 1) }

        val pixels = IntArray(width * height)
        var to = 0
        for (row in 0 until height) {
            val y = rows[row]
            for (column in 0 until width) {
                val x = columns[column]
                // Where this point of the upright frame lies in the frame as it was decoded.
                val sourceX: Int
                val sourceY: Int
                when (rotation) {
                    90 -> { sourceX = y; sourceY = sourceHeight - 1 - x }
                    180 -> { sourceX = sourceWidth - 1 - x; sourceY = sourceHeight - 1 - y }
                    270 -> { sourceX = sourceWidth - 1 - y; sourceY = x }
                    else -> { sourceX = x; sourceY = y }
                }
                val atX = crop.left + sourceX
                val atY = crop.top + sourceY
                val chroma = (atY shr 1) * chromaRow + (atX shr 1) * chromaStep
                pixels[to++] = colours.argb(
                    luma[atY * lumaRow + atX * lumaStep].toInt() and 0xFF,
                    blue[chroma].toInt() and 0xFF,
                    red[chroma].toInt() and 0xFF
                )
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun copy(plane: Image.Plane, into: ByteArray): ByteArray {
        val buffer = plane.buffer
        buffer.rewind()
        val bytes = if (into.size >= buffer.remaining()) into else ByteArray(buffer.remaining())
        buffer.get(bytes, 0, buffer.remaining())
        return bytes
    }

    private companion object {
        /** How long the decoder is waited for in one go, in microseconds. */
        const val WAIT_US = 10_000L

        /** A decoder that does nothing for this long will not start again. */
        const val STALLED_MS = 5_000L
    }
}

/**
 * Turns the brightness and the two colour values a video stores for a point into red, green
 * and blue. Videos come in two standards for this and two ranges of values; the file says
 * which, and when it does not, a video of 720 lines or more is taken to follow the newer one.
 */
internal class YuvColours private constructor(
    private val offset: Int,
    private val gain: Int,
    private val redFromRed: Int,
    private val greenFromBlue: Int,
    private val greenFromRed: Int,
    private val blueFromBlue: Int
) {
    /** The colour of a point with brightness [y] and colour values [u] and [v], each 0 to 255. */
    fun argb(y: Int, u: Int, v: Int): Int {
        val light = gain * (y - offset)
        val d = u - 128
        val e = v - 128
        val red = ((light + redFromRed * e + ROUND) shr SHIFT).coerceIn(0, 255)
        val green = ((light - greenFromBlue * d - greenFromRed * e + ROUND) shr SHIFT).coerceIn(0, 255)
        val blue = ((light + blueFromBlue * d + ROUND) shr SHIFT).coerceIn(0, 255)
        return (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
    }

    companion object {
        private const val SHIFT = 16
        private const val ROUND = 1 shl (SHIFT - 1)

        /**
         * [standard] and [range] are the values of MediaFormat.KEY_COLOR_STANDARD and
         * KEY_COLOR_RANGE, or null where the file does not say; [height] is the height of the
         * frames as they are stored.
         */
        fun of(standard: Int?, range: Int?, height: Int): YuvColours {
            val newer = when (standard) {
                MediaFormat.COLOR_STANDARD_BT709 -> true
                MediaFormat.COLOR_STANDARD_BT601_PAL, MediaFormat.COLOR_STANDARD_BT601_NTSC -> false
                else -> height >= 720
            }
            val full = range == MediaFormat.COLOR_RANGE_FULL
            // The limited range keeps brightness to 16..235 and colour to 16..240.
            val light = if (full) 1.0 else 255.0 / 219.0
            val colour = if (full) 1.0 else 255.0 / 224.0
            fun fixed(value: Double) = (value * (1 shl SHIFT)).roundToInt()
            return if (newer) {
                YuvColours(
                    if (full) 0 else 16, fixed(light),
                    fixed(1.5748 * colour), fixed(0.1873 * colour), fixed(0.4681 * colour), fixed(1.8556 * colour)
                )
            } else {
                YuvColours(
                    if (full) 0 else 16, fixed(light),
                    fixed(1.402 * colour), fixed(0.3441 * colour), fixed(0.7141 * colour), fixed(1.772 * colour)
                )
            }
        }
    }
}
