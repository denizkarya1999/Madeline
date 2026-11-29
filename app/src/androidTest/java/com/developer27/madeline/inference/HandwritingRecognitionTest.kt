package com.developer27.madeline.inference

import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Air writing with the ResNet-50-based Handwriting Recognition Model, on a phone: PyTorch
 * Mobile has no version for a computer.
 *
 * The writing is drawn by rule (see [SyntheticAirWriting]), at the few positions a second the
 * Finger Recognition Model gives, and read as the app reads it: as one path from Start
 * Tracking to Stop Tracking, smoothed as it is unless Options says otherwise (Kalman
 * Filter-Based Smoothing), drawn as a picture and given to the model. The limits lie a little
 * under what the model reached, so they notice a change for the worse, not a single letter.
 * The counts are written to Logcat under the tag AirWritingTest.
 */
@RunWith(AndroidJUnit4::class)
class HandwritingRecognitionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var handwriting: AirWritingReader

    @Before
    fun open() {
        handwriting = AirWritingReader(context)
    }

    @After
    fun close() = handwriting.close()

    @Test
    fun theModelIsInTheAppAndKnowsDigitsAndCapitals() {
        assertTrue(HandwritingRecognition.isAvailable(context))
        assertTrue(ModelAvailability.isAvailable(context, InferenceModel.HANDWRITING_RECOGNITION))
        val wasLoaded = HandwritingRecognition.isLoaded
        val started = SystemClock.elapsedRealtime()
        HandwritingRecognition.load(context.assets)
        val loading = SystemClock.elapsedRealtime() - started

        val readings = read(SyntheticAirWriting.write("Z", false, 2.5f, seed = 1L))
        // Every character it knows, with probabilities that add up to one.
        assertEquals(SyntheticAirWriting.CHARACTERS.toSet(), readings.map { it.character }.toSet())
        assertEquals(1f, readings.sumOf { it.probability.toDouble() }.toFloat(), 1e-3f)
        assertEquals(readings.sortedByDescending { it.probability }, readings)

        var milliseconds = 0L
        repeat(TIMED_READINGS) {
            val before = SystemClock.elapsedRealtime()
            read(SyntheticAirWriting.write("Z", false, 2.5f, seed = 1L))
            milliseconds += SystemClock.elapsedRealtime() - before
        }
        Log.i(TAG, "model loaded in $loading ms (was loaded before: $wasLoaded), one reading takes ${milliseconds / TIMED_READINGS} ms")
    }

    @Test
    fun capitalsAndDigitsAreReadOneAtATime() {
        val right = countRight("one character, finger seen all the time", unseenBetweenStrokes = false)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_SEEN)
    }

    @Test
    fun theyAreStillReadWhenTheFingerIsNotSeenBetweenStrokes() {
        // The trajectory is one path whatever the detections: it goes straight on where the
        // finger is seen again.
        val right = countRight("one character, finger not seen between strokes", unseenBetweenStrokes = true)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_UNSEEN)
    }

    @Test
    fun withoutSmoothingTheyAreReadAsWell() {
        val right = countRight("one character, not smoothed", unseenBetweenStrokes = false, smoothing = false)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_SEEN)
        val unseen = countRight("one character, not smoothed, finger not seen between strokes", unseenBetweenStrokes = true, smoothing = false)
        assertTrue("$unseen of ${3 * SyntheticAirWriting.CHARACTERS.size} read", unseen >= MIN_ONE_UNSEEN)
    }

    @Test
    fun theTextDecidesBetweenLetterAndDigit() {
        // The same circle: the letter O after N and after SOL, the digit 0 after 2 and after 10.
        assertEquals("NO", spell("NO"))
        assertEquals("SOLO", spell("SOLO"))
        assertEquals("2026", spell("2026"))
        assertEquals("100", spell("100"))
        // At the beginning a circle is kept as 0 and a stroke down as 1 until the text tells.
        assertEquals("OK", spell("OK"))
        assertEquals("IN", spell("IN"))
        assertEquals("1024", spell("1024"))
    }

    @Test
    fun wordsAndNumbersAreSpelledOneTrackingAfterAnother() {
        val wrong = WORDS.mapNotNull { word -> spell(word).takeIf { it != word }?.let { "$word>$it" } }
        Log.i(TAG, "spelled: ${WORDS.size - wrong.size} of ${WORDS.size}, wrong: $wrong")
        assertTrue("${WORDS.size - wrong.size} of ${WORDS.size} spelled, wrong: $wrong", WORDS.size - wrong.size >= MIN_WORDS)
    }

    @Test
    fun theAnswerArrivesOnTheMainThreadAndNotAfterClosing() {
        val trajectory = SyntheticAirWriting.write("C", false, 2.5f, seed = 1L)
        val done = CountDownLatch(1)
        var onMain = false
        onMainThread {
            handwriting.recognize(trajectory) {
                onMain = Looper.myLooper() == Looper.getMainLooper()
                done.countDown()
            }
        }
        assertTrue("The model answered", done.await(60, TimeUnit.SECONDS))
        assertTrue(onMain)

        var answered = false
        onMainThread {
            handwriting.recognize(trajectory) { answered = true }
            // The screen is left while the model is still reading.
            handwriting.close()
        }
        // The model's thread takes one piece of work after the other: once this one is
        // through, the reading before it is too.
        val through = CountDownLatch(1)
        ModelWorker.execute { through.countDown() }
        assertTrue(through.await(60, TimeUnit.SECONDS))
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertFalse(answered)
    }

    /**
     * How many of the capitals and digits are read as what was drawn, each at three speeds. A
     * stroke down is I and 1, a circle O and 0: alone, either reading of those two is right.
     */
    private fun countRight(title: String, unseenBetweenStrokes: Boolean, smoothing: Boolean = true): Int {
        var right = 0
        val wrong = ArrayList<String>()
        for (character in SyntheticAirWriting.CHARACTERS) {
            val accepted = when (character) {
                'I', '1' -> setOf("I", "1")
                'O', '0' -> setOf("O", "0")
                else -> setOf(character.toString())
            }
            for (speed in SPEEDS) {
                val drawn = SyntheticAirWriting.write(character.toString(), unseenBetweenStrokes, speed, seed = 1L)
                val trajectory = if (smoothing) TrajectorySmoothing.smooth(drawn) else drawn
                val written = AirWriting.written(read(trajectory), "")
                if (written in accepted) right++ else wrong.add("$character>$written")
            }
        }
        Log.i(TAG, "$title: $right of ${SPEEDS.size * SyntheticAirWriting.CHARACTERS.size}, wrong: $wrong")
        return right
    }

    /** [word] written one character at a time, each one picked knowing what was read before it. */
    private fun spell(word: String): String {
        var text = ""
        word.forEachIndexed { index, character ->
            val trajectory = TrajectorySmoothing.smooth(
                SyntheticAirWriting.write(character.toString(), false, 2.5f, seed = 10L + index)
            )
            text = AirWriting.append(text, AirWriting.written(read(trajectory), text) ?: "?")
        }
        Log.i(TAG, "spelled $word: $text")
        return text
    }

    private fun read(trajectory: Trajectory): List<HandwritingReading> {
        val done = CountDownLatch(1)
        var readings = emptyList<HandwritingReading>()
        onMainThread {
            handwriting.recognize(trajectory) {
                readings = it
                done.countDown()
            }
        }
        assertTrue("The model answered", done.await(60, TimeUnit.SECONDS))
        assertTrue("The model could read: ${handwriting.failure}", readings.isNotEmpty())
        return readings
    }

    private fun onMainThread(work: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(work)

    private companion object {
        const val TAG = "AirWritingTest"
        const val TIMED_READINGS = 10

        /** Letter heights a second: slow, steady and quick. */
        val SPEEDS = listOf(1.5f, 2.5f, 4f)

        // A little under what the model reached on a Pixel 8a in November 2026, of 108 each:
        // 107 with the finger seen all the time (an H misread), 105 with it not seen between
        // strokes (H and K). Not smoothed: 107 and 105.
        const val MIN_ONE_SEEN = 103
        const val MIN_ONE_UNSEEN = 101

        val WORDS = listOf(
            "C", "CALL", "MES", "1MG", "MADELINE", "YES", "NO", "OK", "CAT", "STOP", "HOME", "ZOOM",
            "123", "911", "2026", "5550100", "A1", "B52"
        )
        const val MIN_WORDS = 13
    }
}
