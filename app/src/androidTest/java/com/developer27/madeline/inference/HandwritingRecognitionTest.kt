package com.developer27.madeline.inference

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Air writing with the Handwriting Recognition Model, on a phone: ML Kit has no version for a
 * computer, and its model is downloaded by the phone, which needs an internet connection the
 * first time.
 *
 * The writing is drawn by rule (see [SyntheticAirWriting]), at the few positions a second the
 * Finger Recognition Model gives, and read as the app reads it: as one stroke from Start
 * Tracking to Stop Tracking, smoothed as it is unless Options says otherwise (Kalman
 * Filter-Based Smoothing). The limits lie a little under what the model reached, so they
 * notice a change for the worse, not a single letter. The counts are written to Logcat under
 * the tag AirWritingTest.
 */
@RunWith(AndroidJUnit4::class)
class HandwritingRecognitionTest {
    private lateinit var handwriting: HandwritingRecognition

    @Before
    fun downloadTheModel() {
        val ready = CountDownLatch(1)
        onMainThread {
            handwriting = HandwritingRecognition()
            handwriting.prepare { state ->
                if (state == HandwritingRecognition.State.READY || state == HandwritingRecognition.State.FAILED) {
                    ready.countDown()
                }
            }
        }
        ready.await(5, TimeUnit.MINUTES)
        assertEquals("The model is on the phone", HandwritingRecognition.State.READY, handwriting.state)
    }

    @After
    fun close() = onMainThread { handwriting.close() }

    @Test
    fun capitalsAndDigitsAreReadOneAtATime() {
        val right = countRight("one character, finger seen all the time", unseenBetweenStrokes = false)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_SEEN)
    }

    @Test
    fun theyAreStillReadWhenTheFingerIsNotSeenBetweenStrokes() {
        // The trajectory is one stroke whatever the detections: it goes straight on where the
        // finger is seen again.
        val right = countRight("one character, finger not seen between strokes", unseenBetweenStrokes = true)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_UNSEEN)
    }

    @Test
    fun withoutSmoothingTheyAreReadAsWell() {
        val right = countRight("one character, not smoothed", unseenBetweenStrokes = false, smoothing = false)
        assertTrue("$right of ${3 * SyntheticAirWriting.CHARACTERS.size} read", right >= MIN_ONE_SEEN)
    }

    @Test
    fun severalAtOnceAreReadAboutHalfTheTime() {
        var right = 0
        val wrong = ArrayList<String>()
        for (word in WORDS) {
            for (speed in SPEEDS) {
                val trajectory = TrajectorySmoothing.smooth(SyntheticAirWriting.write(word, false, speed, seed = 1L))
                val written = AirWriting.written(read(trajectory), several = true)
                if (written == word) right++ else wrong.add("$word>$written")
            }
        }
        Log.i(TAG, "several at once: $right of ${WORDS.size * SPEEDS.size}, wrong: $wrong")
        assertTrue("$right of ${WORDS.size * SPEEDS.size} read, wrong: $wrong", right >= MIN_SEVERAL)
    }

    @Test
    fun theTextBeforeDecidesBetweenLetterAndDigit() {
        // The same circle: the letter O after N and after SOL, the digit 0 after 2 and after 10.
        // The words are of letters drawn in one stroke: H and E are misread as one line.
        assertEquals("NO", spell("NO"))
        assertEquals("SOLO", spell("SOLO"))
        assertEquals("2026", spell("2026"))
        assertEquals("100", spell("100"))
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
                val written = AirWriting.written(read(trajectory), several = false)
                if (written in accepted) right++ else wrong.add("$character>$written")
            }
        }
        Log.i(TAG, "$title: $right of ${SPEEDS.size * SyntheticAirWriting.CHARACTERS.size}, wrong: $wrong")
        return right
    }

    /** [word] written one character at a time, each one read after what was read before it. */
    private fun spell(word: String): String {
        var text = ""
        word.forEachIndexed { index, character ->
            val trajectory = TrajectorySmoothing.smooth(
                SyntheticAirWriting.write(character.toString(), false, 2.5f, seed = 10L + index)
            )
            text = AirWriting.append(text, AirWriting.written(read(trajectory, text), several = false) ?: "?")
        }
        Log.i(TAG, "spelled $word: $text")
        return text
    }

    private fun read(trajectory: Trajectory, before: String = ""): List<String> {
        val done = CountDownLatch(1)
        var readings = emptyList<String>()
        onMainThread {
            handwriting.recognize(trajectory, before) {
                readings = it
                done.countDown()
            }
        }
        assertTrue("The model answered", done.await(30, TimeUnit.SECONDS))
        return readings
    }

    private fun onMainThread(work: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(work)

    private companion object {
        const val TAG = "AirWritingTest"

        /** Letter heights a second: slow, steady and quick. */
        val SPEEDS = listOf(1.5f, 2.5f, 4f)
        // A little under what the model reached on a Pixel 8a in November 2026, of 108, 108
        // and 42: 101 (5, E and H misread), 100 (5, H, K and Q) and 21. Not smoothed: 100,
        // 101 and 21.
        const val MIN_ONE_SEEN = 94
        const val MIN_ONE_UNSEEN = 95
        const val MIN_SEVERAL = 17
        val WORDS = listOf("C", "CALL", "1", "123", "HELLO", "MADELINE", "2026", "YES", "NO", "OK", "CAT", "STOP", "911", "HOME")
    }
}
