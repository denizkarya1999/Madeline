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
 * Finger Recognition Model gives. The limits below lie a little under what the model reached
 * on a Pixel 8a in November 2026, so they notice a change for the worse, not a single letter.
 * The counts are written to Logcat under the tag AirWritingTest.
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
    fun capitalsAndDigitsAreReadOneAtATimeWhenThePenIsLifted() {
        // A stroke down is I and 1, a circle O and 0. Alone, the model takes them for the digits.
        val expected = SyntheticAirWriting.CHARACTERS.associateWith { if (it == 'I') "1" else if (it == 'O') "0" else it.toString() }
        val right = countRight("one character, pen lifted", penLifts = true, expected)
        assertTrue("$right of ${3 * expected.size} read", right >= 3 * expected.size - 6)
    }

    @Test
    fun mostAreStillReadWhenTheFingerNeverLeavesThePicture() {
        // Letters of several strokes then have the way between the strokes in them: an H looks like an A.
        val expected = SyntheticAirWriting.CHARACTERS.associateWith { it.toString() }
        val right = countRight("one character, finger always up", penLifts = false, expected)
        assertTrue("$right of ${3 * expected.size} read", right >= 3 * expected.size * 3 / 4)
    }

    @Test
    fun severalAtOnceAreReadWhenThePenIsLifted() {
        var right = 0
        val wrong = ArrayList<String>()
        for (word in WORDS) {
            for (speed in SPEEDS) {
                val written = AirWriting.written(read(SyntheticAirWriting.write(word, true, speed, seed = 1L)), several = true)
                if (written == word) right++ else wrong.add("$word>$written")
            }
        }
        Log.i(TAG, "several at once, pen lifted: $right of ${WORDS.size * SPEEDS.size}, wrong: $wrong")
        assertTrue("$right of ${WORDS.size * SPEEDS.size} read, wrong: $wrong", right >= WORDS.size * SPEEDS.size - 3)
    }

    @Test
    fun theTextBeforeDecidesBetweenLetterAndDigit() {
        // The same circle: the letter O after HELL and after N, the digit 0 after 2 and after 10.
        assertEquals("HELLO", spell("HELLO"))
        assertEquals("NO", spell("NO"))
        assertEquals("2026", spell("2026"))
        assertEquals("100", spell("100"))
    }

    /** How many of the characters are read as [expected], each at three speeds. */
    private fun countRight(title: String, penLifts: Boolean, expected: Map<Char, String>): Int {
        var right = 0
        val wrong = ArrayList<String>()
        for ((character, reading) in expected) {
            for (speed in SPEEDS) {
                val trajectory = SyntheticAirWriting.write(character.toString(), penLifts, speed, seed = 1L)
                val written = AirWriting.written(read(trajectory), several = false)
                if (written == reading) right++ else wrong.add("$character>$written")
            }
        }
        Log.i(TAG, "$title: $right of ${SPEEDS.size * expected.size}, wrong: $wrong")
        return right
    }

    /** [word] written one character at a time, each one read after what was read before it. */
    private fun spell(word: String): String {
        var text = ""
        word.forEachIndexed { index, character ->
            val trajectory = SyntheticAirWriting.write(character.toString(), true, 2.5f, seed = 10L + index)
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
        val WORDS = listOf("C", "CALL", "1", "123", "HELLO", "MADELINE", "2026", "YES", "NO", "OK", "CAT", "STOP", "911", "HOME")
    }
}
