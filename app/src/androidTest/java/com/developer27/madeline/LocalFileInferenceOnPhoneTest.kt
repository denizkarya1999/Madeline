package com.developer27.madeline

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.developer27.madeline.datacollection.TrajectoryFiles
import com.developer27.madeline.inference.GesturePrediction
import com.developer27.madeline.inference.GestureRecognition
import com.developer27.madeline.inference.ModelWorker
import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.TrajectoryImage
import com.developer27.madeline.inference.TrajectoryPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.sin

/**
 * Local File Inference on a phone. The files are written by the test and handed to the two
 * screens where the file chooser would hand them over, so nothing has to be chosen by hand.
 *
 * No picture of a hand is kept with the tests, so the Finger Recognition Model is only shown
 * pictures without one here. The Gesture Recognition Model is not trained: the last test runs
 * the code that will ask it on a stand-in of three scores, the mean red, green and blue of its
 * input, which is kept with the tests and is not in the app.
 */
@RunWith(AndroidJUnit4::class)
class LocalFileInferenceOnPhoneTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var folder: File

    // A circle, as a finger would be tracked drawing one in two seconds.
    private val circle = Trajectory(
        List(40) { index ->
            val angle = 2 * Math.PI * index / 39
            TrajectoryPoint(
                0.5f + 0.2f * cos(angle).toFloat(),
                0.5f + 0.15f * sin(angle).toFloat(),
                7_000_000_000L + index * 50_000_000L,
                0.9f
            )
        },
        1080,
        1920
    )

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

    // ---- Gesture Recognition Model ----

    @Test
    fun aSavedPointsFileBecomesThePictureForTheModelAndNoGestureIsPredicted() {
        val file = File(folder, "Madeline_Circle_20261128_143015_042.csv").apply {
            writeText(TrajectoryFiles.csv(circle))
        }
        ActivityScenario.launch(LocalGestureInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(file)) }

            val shown = await(screen) { it.shown } as LocalGestureInferenceActivity.Shown.Read
            assertEquals(40, shown.points)
            assertEquals(TrajectoryImage.SIZE, shown.input.width)
            assertEquals(TrajectoryImage.SIZE, shown.input.height)
            // The picture is the one the trajectory read back from the file is drawn as.
            assertTrue(shown.input.sameAs(TrajectoryImage.encode(TrajectoryFiles.parse(file.readText())!!)))
            assertTrue("A path is drawn", coloured(shown.input) > 500)

            // The model is not trained, so there is nothing to predict and nothing is made up.
            assertFalse(GestureRecognition.isAvailable(instrumentation.targetContext))
            assertNull(shown.prediction)
            assertEquals("No gesture predicted", text(screen, R.id.resultTitle))
            val detail = text(screen, R.id.resultDetail)
            assertTrue(detail, detail.startsWith("Madeline_Circle_20261128_143015_042.csv · 40 points · 2.0 s\n"))
            assertTrue(detail, detail.contains("is not trained yet"))
        }
    }

    @Test
    fun aSavedTrajectoryImageIsTakenAsItIs() {
        val saved = TrajectoryImage.encode(circle)
        val file = picture("Madeline_Circle_20261128_143015_042.png", saved)
        ActivityScenario.launch(LocalGestureInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(file)) }

            val shown = await(screen) { it.shown } as LocalGestureInferenceActivity.Shown.Read
            assertNull(shown.points)
            assertTrue(shown.input.sameAs(saved))
            assertNull(shown.prediction)
            assertEquals("No gesture predicted", text(screen, R.id.resultTitle))
        }
    }

    @Test
    fun aPictureOfAnotherSizeIsFittedIntoTheSquareOnBlack() {
        val file = picture("wide.png", solid(448, 224, Color.WHITE))
        ActivityScenario.launch(LocalGestureInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(file)) }

            val shown = await(screen) { it.shown } as LocalGestureInferenceActivity.Shown.Read
            assertEquals(TrajectoryImage.SIZE, shown.input.width)
            assertEquals(TrajectoryImage.SIZE, shown.input.height)
            // Twice as wide as high: it fills the middle half, with black above and below.
            assertEquals(Color.WHITE, shown.input.getPixel(112, 112))
            assertEquals(Color.WHITE, shown.input.getPixel(4, 112))
            assertEquals(Color.BLACK, shown.input.getPixel(112, 20))
            assertEquals(Color.BLACK, shown.input.getPixel(112, 204))
        }
    }

    @Test
    fun aTextFileThatIsNoTrajectoryIsRefused() {
        val file = File(folder, "shopping.csv").apply { writeText("item,price\nmilk,2\n") }
        ActivityScenario.launch(LocalGestureInferenceActivity::class.java).use { screen ->
            screen.onActivity { it.open(Uri.fromFile(file)) }

            assertTrue(await(screen) { it.shown } is LocalGestureInferenceActivity.Shown.Failed)
            assertEquals("This file could not be read", text(screen, R.id.resultTitle))
            assertEquals(
                "shopping.csv · It is not a trajectory saved by Madeline.",
                text(screen, R.id.resultDetail)
            )
        }
    }

    @Test
    fun theCodeThatWillAskTheGestureModelRunsATorchScriptClassifier() {
        val answers = ArrayList<GesturePrediction>()
        var failure: Throwable? = null
        val done = CountDownLatch(1)
        ModelWorker.execute {
            try {
                // The stand-in is among the files of the tests, not among those of the app.
                GestureRecognition.load(instrumentation.context.assets, "channel_means_model.pt", "channel_means_labels.txt")
                for (colour in intArrayOf(Color.RED, Color.GREEN, Color.BLUE)) {
                    answers.add(GestureRecognition.classify(solid(TrajectoryImage.SIZE, TrajectoryImage.SIZE, colour)))
                }
            } catch (error: Throwable) {
                failure = error
            }
            done.countDown()
        }
        assertTrue("The stand-in answered in time", done.await(60, TimeUnit.SECONDS))
        failure?.let { throw AssertionError("The stand-in could not be asked", it) }

        // Each plane reaches the model as its own colour, and the labels are in their order.
        assertEquals(listOf("Red", "Green", "Blue"), answers.map { it.label })
        // Red: the scores are (1 - 0.485) / 0.229, -0.456 / 0.224 and -0.406 / 0.225.
        assertEquals(0.970f, answers[0].confidence, 0.005f)
    }

    // ---- Helpers ----

    private fun solid(width: Int, height: Int, colour: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }

    private fun picture(name: String, bitmap: Bitmap): File =
        File(folder, name).apply {
            outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        }

    /** How many pixels of [bitmap] are not black. */
    private fun coloured(bitmap: Bitmap): Int {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return pixels.count { it != Color.BLACK }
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
