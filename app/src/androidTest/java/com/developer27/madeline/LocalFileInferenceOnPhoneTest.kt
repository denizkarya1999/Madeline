package com.developer27.madeline

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Local File Inference on a phone. The files are written by the test and handed to the screen
 * where the file chooser would hand them over, so nothing has to be chosen by hand.
 *
 * No picture of a hand is kept with the tests, so the Finger Recognition Model is only shown
 * pictures without one here. The Handwriting Recognition Model is shown characters the test
 * draws.
 */
@RunWith(AndroidJUnit4::class)
class LocalFileInferenceOnPhoneTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var folder: File

    @Before
    fun makeFolder() {
        folder = File(instrumentation.targetContext.cacheDir, "local-file-inference-test")
        folder.deleteRecursively()
        assertTrue(folder.mkdirs())
    }

    @After
    fun removeFolder() {
        folder.deleteRecursively()
    }

    // ---- Finger Recognition Model ----

    @Test
    fun aPictureWithoutAFingerShowsNoFinger() {
        val file = picture("grey.png", solid(720, 1280, Color.GRAY))
        ActivityScenario.launch(LocalFingerInferenceActivity::class.java).use { screen ->
            assertEquals("No file chosen yet", text(screen, R.id.resultTitle))
            screen.onActivity { it.openImage(Uri.fromFile(file)) }

            val shown = await(screen) { it.shown } as LocalFingerInferenceActivity.Shown.Image
            assertNull(shown.detection)
            assertEquals(720, shown.width)
            assertEquals(1280, shown.height)
            assertEquals("No finger detected", text(screen, R.id.resultTitle))
            assertTrue(text(screen, R.id.resultDetail).startsWith("grey.png · 720 × 1280 pixels · model "))
        }
    }

    @Test
    fun aLargePictureIsReadSmallerInItsProportions() {
        val file = picture("large.png", solid(3000, 4000, Color.DKGRAY))
        ActivityScenario.launch(LocalFingerInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.openImage(Uri.fromFile(file)) }

            val shown = await(screen) { it.shown } as LocalFingerInferenceActivity.Shown.Image
            assertEquals(1440, shown.width)
            assertEquals(1920, shown.height)
        }
    }

    @Test
    fun aFileThatIsNoPictureAndNoVideoIsRefused() {
        val file = File(folder, "notes.png").apply { writeText("These are words, not a picture.") }
        ActivityScenario.launch(LocalFingerInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.openImage(Uri.fromFile(file)) }
            assertTrue(await(screen) { it.shown } is LocalFingerInferenceActivity.Shown.Failed)
            assertEquals("This file could not be read", text(screen, R.id.resultTitle))

            screen.onActivity { it.openVideo(Uri.fromFile(file)) }
            assertTrue(await(screen) { it.shown } is LocalFingerInferenceActivity.Shown.Failed)
            assertEquals("This file could not be read", text(screen, R.id.resultTitle))
            // The buttons that choose a file are back in place of Stop.
            assertEquals("Choose Video", text(screen, R.id.chooseVideoButton))
        }
    }

    // ---- Handwriting Recognition Model ----

    @Test
    fun aHandwrittenCharacterIsRead() {
        // A 7 in a dark pen on light paper, off the middle of the picture.
        val seven = picture("seven.png", drawn(900, 700, Color.rgb(236, 232, 224), Color.rgb(30, 30, 60), 14f) {
            moveTo(480f, 130f)
            lineTo(740f, 130f)
            lineTo(580f, 590f)
        })
        ActivityScenario.launch(LocalHandwritingInferenceActivity::class.java).use { screen ->
            assertEquals("No file chosen yet", text(screen, R.id.resultTitle))
            assertEquals(View.GONE, visibility(screen, R.id.inputPanel))
            screen.onActivity { it.open(Uri.fromFile(seven)) }

            val shown = await(screen) { it.shown } as LocalHandwritingInferenceActivity.Shown.Read
            assertEquals('7', shown.readings.first().character)
            assertEquals(900, shown.width)
            assertEquals(700, shown.height)
            assertTrue(text(screen, R.id.resultTitle).startsWith("Read as 7 · "))
            val detail = text(screen, R.id.resultDetail)
            assertTrue(detail, detail.startsWith("seven.png · 900 × 700 pixels · model "))
            assertTrue(detail, detail.contains("\nOther readings: "))
            // The picture the model was given is shown beside the file.
            assertEquals(View.VISIBLE, visibility(screen, R.id.inputPanel))
        }
    }

    @Test
    fun lightWritingOnADarkGroundIsReadAsWell() {
        // An L in chalk on a board.
        val chalk = picture("chalk.png", drawn(640, 960, Color.rgb(20, 28, 24), Color.rgb(240, 240, 235), 70f) {
            moveTo(200f, 160f)
            lineTo(200f, 800f)
            lineTo(500f, 800f)
        })
        ActivityScenario.launch(LocalHandwritingInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(chalk)) }
            val shown = await(screen) { it.shown } as LocalHandwritingInferenceActivity.Shown.Read
            assertEquals('L', shown.readings.first().character)
        }
    }

    @Test
    fun aPictureWithoutWritingIsNotRead() {
        val empty = picture("paper.png", solid(800, 600, Color.rgb(236, 232, 224)))
        ActivityScenario.launch(LocalHandwritingInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(empty)) }
            val shown = await(screen) { it.shown } as LocalHandwritingInferenceActivity.Shown.NoWriting
            assertEquals(800, shown.width)
            assertEquals("No writing found", text(screen, R.id.resultTitle))
            assertEquals(View.GONE, visibility(screen, R.id.inputPanel))
        }
    }

    @Test
    fun aFileThatIsNoPictureIsRefusedByTheHandwritingScreen() {
        val file = File(folder, "notes.png").apply { writeText("These are words, not a picture.") }
        ActivityScenario.launch(LocalHandwritingInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(file)) }
            assertTrue(await(screen) { it.shown } is LocalHandwritingInferenceActivity.Shown.Failed)
            assertEquals("This file could not be read", text(screen, R.id.resultTitle))
        }
    }

    /** A picture of one line drawn through [path] with a round pen [pen] pixels wide. */
    private fun drawn(width: Int, height: Int, ground: Int, ink: Int, pen: Float, path: Path.() -> Unit): Bitmap =
        solid(width, height, ground).also { bitmap ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                style = Paint.Style.STROKE
                strokeWidth = pen
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            Canvas(bitmap).drawPath(Path().apply(path), paint)
        }

    private fun <A : Activity> visibility(screen: ActivityScenario<A>, id: Int): Int {
        var visibility = -1
        screen.onActivity { visibility = it.findViewById<View>(id).visibility }
        return visibility
    }

    private fun solid(width: Int, height: Int, colour: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }

    private fun picture(name: String, bitmap: Bitmap): File =
        File(folder, name).apply {
            outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }

    private fun <A : Activity> text(screen: ActivityScenario<A>, id: Int): String {
        var text = ""
        screen.onActivity { text = it.findViewById<TextView>(id).text.toString() }
        return text
    }

    /** Waits until [read] gives something: the models answer on a thread of their own. */
    private fun <A : Activity, T : Any> await(screen: ActivityScenario<A>, read: (A) -> T?): T {
        val deadline = SystemClock.elapsedRealtime() + 60_000L
        while (SystemClock.elapsedRealtime() < deadline) {
            var value: T? = null
            screen.onActivity { value = read(it) }
            value?.let { return it }
            SystemClock.sleep(50)
        }
        throw AssertionError("The screen showed nothing within a minute.")
    }
}
