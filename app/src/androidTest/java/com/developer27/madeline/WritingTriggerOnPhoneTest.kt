package com.developer27.madeline

import android.Manifest
import android.app.Activity
import android.app.Instrumentation
import android.content.DialogInterface
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerOverlayView
import com.developer27.madeline.inference.LiveFingerDetection
import com.developer27.madeline.trigger.AppTriggers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Writing and its trigger on the Inference screen, on a phone: Start Writing, Stop Writing and
 * C as in Xamera, and the triggers the user defines. A reading is put where the handwriting
 * model puts it, so no finger has to write. What the screen opens is caught on the way, so no
 * app really opens during the test.
 */
@RunWith(AndroidJUnit4::class)
class WritingTriggerOnPhoneTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val handedOver = ArrayList<Intent>()
    private lateinit var monitor: Instrumentation.ActivityMonitor
    private lateinit var scenario: ActivityScenario<InferenceActivity>

    @Before
    fun openInferenceMode() {
        // Without camera access Android's own question would lie over the screen.
        instrumentation.uiAutomation.grantRuntimePermission(
            instrumentation.targetContext.packageName, Manifest.permission.CAMERA
        )
        monitor = object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                // Only the apps of the triggers are caught: the test opens and closes its own
                // screens the way a launcher opens an app, and those have to go through.
                val opensAnApp = intent.component?.packageName.orEmpty().startsWith(EXAMPLE_APPS) &&
                    intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)
                val definesATrigger = intent.component?.className == TriggersActivity::class.java.name
                if (intent.action != Intent.ACTION_DIAL && !opensAnApp && !definesATrigger) return null
                // An app that is not on the phone is left to Android, which refuses it.
                if (intent.component?.packageName == GONE.packageName) return null
                handedOver.add(intent)
                return Instrumentation.ActivityResult(Activity.RESULT_OK, null)
            }
        }
        instrumentation.addMonitor(monitor)
        // Every test starts with the option for several letters or digits switched off, and
        // with the same three triggers.
        PreferenceManager.getDefaultSharedPreferences(instrumentation.targetContext)
            .edit().remove("air_writing_several_characters").commit()
        define(PHONE, MESSAGES, CHAT)
        scenario = ActivityScenario.launch(InferenceActivity::class.java)
    }

    @After
    fun close() {
        scenario.close()
        instrumentation.removeMonitor(monitor)
    }

    @Test
    fun thereIsNoPredictionAtFirst() {
        assertEquals("No Prediction Yet", text(R.id.predictedText))
        assertEquals("Start Writing", text(R.id.startWritingButton))
    }

    @Test
    fun outsideWritingEachReadingIsThePrediction() {
        read("A")
        assertEquals("A", text(R.id.predictedText))
        read("7")
        assertEquals("7", text(R.id.predictedText))
        // A trajectory that could not be read leaves no prediction.
        read(null)
        assertEquals("No Prediction Yet", text(R.id.predictedText))
    }

    @Test
    fun withSeveralLettersOrDigitsAllowedEachTrackingAddsToThePrediction() {
        read("X")
        allowSeveral(true)
        // What was there is kept, and each trajectory adds what it was read as.
        read("O")
        assertEquals("XO", text(R.id.predictedText))
        // One that could not be read changes nothing.
        read(null)
        assertEquals("XO", text(R.id.predictedText))
        // Several drawn in one trajectory stand apart.
        read("123")
        assertEquals("XO 123", text(R.id.predictedText))
        // The last one can be taken back, as while writing.
        assertEquals(View.VISIBLE, visibility(R.id.deleteCharacterButton))
        tap(R.id.deleteCharacterButton)
        assertEquals("XO 12", text(R.id.predictedText))
        // Start Writing is not on, so nothing was asked.
        scenario.onActivity { assertFalse(it.isWriting) }
        scenario.onActivity { assertNull(it.triggerDialog) }

        // Switched off again, each trajectory is the prediction.
        allowSeveral(false)
        read("7")
        assertEquals("7", text(R.id.predictedText))
        assertEquals(View.GONE, visibility(R.id.deleteCharacterButton))
    }

    @Test
    fun stopTrackingTakesTheDrawnPathOffThePreview() {
        scenario.onActivity { activity ->
            val overlay = activity.findViewById<FingerOverlayView>(R.id.fingerOverlay)
            trackAFinger(activity, overlay)

            activity.findViewById<View>(R.id.trackingButton).performClick()
            assertFalse(activity.fingerTracking.isTracking)
            // As in Xamera: the path is on the preview only while it is being drawn.
            assertTrue(overlay.shownTrajectory.isEmpty())
            assertEquals("Start Tracking", activity.findViewById<TextView>(R.id.trackingButton).text.toString())
        }
    }

    @Test
    fun cClearsTheScreenWhileAPathIsBeingDrawn() {
        read("7")
        scenario.onActivity { activity ->
            val overlay = activity.findViewById<FingerOverlayView>(R.id.fingerOverlay)
            trackAFinger(activity, overlay)

            activity.findViewById<View>(R.id.clearPredictionButton).performClick()
            assertFalse(activity.fingerTracking.isTracking)
            assertTrue(overlay.shownTrajectory.isEmpty())
        }
        assertEquals("No Prediction Yet", text(R.id.predictedText))
        assertEquals("Start Tracking", text(R.id.trackingButton))
    }

    @Test
    fun cClearsWhatTheTrackingsAddedUp() {
        allowSeveral(true)
        read("H", "I")
        assertEquals("HI", text(R.id.predictedText))
        tap(R.id.clearPredictionButton)
        assertEquals("No Prediction Yet", text(R.id.predictedText))
        read("A")
        assertEquals("A", text(R.id.predictedText))
    }

    @Test
    fun startWritingBeginsANewTextAndReadingsAreAddedToIt() {
        read("X")
        tap(R.id.startWritingButton)
        assertEquals("Stop Writing", text(R.id.startWritingButton))
        assertEquals("", writtenText())
        read("O")
        read("K")
        // One that could not be read changes nothing.
        read(null)
        assertEquals("OK", text(R.id.predictedText))
    }

    @Test
    fun stopWritingWithNothingWrittenAsksNothing() {
        tap(R.id.startWritingButton)
        tap(R.id.startWritingButton)
        scenario.onActivity { assertNull(it.triggerDialog) }
        assertEquals("Start Writing", text(R.id.startWritingButton))
    }

    @Test
    fun aWrittenNumberIsHandedToThePhoneApp() {
        tap(R.id.startWritingButton)
        read("1", "2", "3")
        tap(R.id.startWritingButton)
        answer(DialogInterface.BUTTON_POSITIVE)

        assertEquals(1, handedOver.size)
        assertEquals(Intent.ACTION_DIAL, handedOver[0].action)
        assertEquals("tel:123", handedOver[0].dataString)
        // Handed over: there is no prediction again.
        assertEquals("No Prediction Yet", text(R.id.predictedText))
    }

    @Test
    fun aWrittenTriggerOpensItsAppWithoutAsking() {
        tap(R.id.startWritingButton)
        read("C")
        tap(R.id.startWritingButton)

        scenario.onActivity { assertNull(it.triggerDialog) }
        assertOpened(PHONE)
        // Opened: there is no prediction again.
        assertEquals("No Prediction Yet", text(R.id.predictedText))
    }

    @Test
    fun aTriggerIsSpelledOneTrackingAfterAnother() {
        tap(R.id.startWritingButton)
        read("M", "E", "S")
        assertEquals("MES", text(R.id.predictedText))
        tap(R.id.startWritingButton)

        assertOpened(MESSAGES)
        assertEquals("", writtenText())
    }

    @Test
    fun aStrokeDownReadAsALetterStillFindsTheTriggerWithADigit() {
        // 1MG is defined. After letters the handwriting model reads a stroke down as I.
        tap(R.id.startWritingButton)
        read("I", "M", "G")
        tap(R.id.startWritingButton)

        assertOpened(CHAT)
    }

    @Test
    fun aNumberThatIsATriggerOpensItsAppInsteadOfBeingCalled() {
        define(PHONE, AppTrigger("7", MESSAGES.packageName, MESSAGES.activityName, MESSAGES.appName))
        tap(R.id.startWritingButton)
        read("7")
        tap(R.id.startWritingButton)

        scenario.onActivity { assertNull(it.triggerDialog) }
        assertEquals(1, handedOver.size)
        assertEquals(Intent.ACTION_MAIN, handedOver[0].action)
        assertEquals(MESSAGES.packageName, handedOver[0].component?.packageName)
    }

    @Test
    fun aTextWithoutATriggerOffersToChooseAnAppForIt() {
        tap(R.id.startWritingButton)
        read("X", "Y")
        tap(R.id.startWritingButton)
        answer(DialogInterface.BUTTON_POSITIVE)

        assertEquals(1, handedOver.size)
        assertEquals(TriggersActivity::class.java.name, handedOver[0].component?.className)
        assertEquals("XY", handedOver[0].getStringExtra(TriggersActivity.EXTRA_TEXT))
        // Nothing was opened, so the text stays.
        assertEquals("XY", text(R.id.predictedText))
    }

    @Test
    fun aTextWithoutATriggerAndNoLeavesItAsItIs() {
        tap(R.id.startWritingButton)
        read("X", "Y")
        tap(R.id.startWritingButton)
        answer(DialogInterface.BUTTON_NEGATIVE)

        assertTrue(handedOver.isEmpty())
        assertEquals("XY", text(R.id.predictedText))
    }

    @Test
    fun aTriggerWhoseAppHasLeftThePhoneOpensNothing() {
        define(GONE)
        tap(R.id.startWritingButton)
        read("G")
        tap(R.id.startWritingButton)

        assertTrue(handedOver.isEmpty())
        scenario.onActivity { assertNull(it.triggerDialog) }
        // The text stays, to be tried again once another app is chosen.
        assertEquals("G", text(R.id.predictedText))
    }

    @Test
    fun outsideWritingNothingIsSetOff() {
        // C is a trigger, but only Stop Writing sets one off.
        read("C")
        assertEquals("C", text(R.id.predictedText))
        assertTrue(handedOver.isEmpty())
        scenario.onActivity { assertNull(it.triggerDialog) }
    }

    @Test
    fun noLeavesTheWrittenTextAsItIs() {
        tap(R.id.startWritingButton)
        read("9", "1", "1")
        tap(R.id.startWritingButton)
        answer(DialogInterface.BUTTON_NEGATIVE)

        assertTrue(handedOver.isEmpty())
        assertEquals("911", text(R.id.predictedText))
        scenario.onActivity { assertNull(it.triggerDialog) }
    }

    @Test
    fun cClearsThePredictionAndEndsTheWriting() {
        tap(R.id.startWritingButton)
        read("4", "2")
        tap(R.id.clearPredictionButton)

        assertEquals("No Prediction Yet", text(R.id.predictedText))
        assertEquals("Start Writing", text(R.id.startWritingButton))
        scenario.onActivity { assertFalse(it.isWriting) }
    }

    /** These triggers and no others are the user's. */
    private fun define(vararg triggers: AppTrigger) {
        AppTriggers.save(instrumentation.targetContext, triggers.toList())
        // The screen reads them at Stop Writing; they have to be stored by then.
        instrumentation.waitForIdleSync()
    }

    private fun assertOpened(trigger: AppTrigger) {
        assertEquals(1, handedOver.size)
        val opened = handedOver[0]
        assertEquals(Intent.ACTION_MAIN, opened.action)
        assertTrue(opened.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertEquals(trigger.packageName, opened.component?.packageName)
        assertEquals(trigger.activityName, opened.component?.className)
        // As a launcher opens an app: in a task of its own.
        assertTrue(opened.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
    }

    /** What trajectories were read as, one after another. Null is one that could not be read. */
    private fun read(vararg readings: String?) =
        scenario.onActivity { activity -> readings.forEach(activity::takeReading) }

    private fun text(view: Int): String {
        var text = ""
        scenario.onActivity { text = it.findViewById<TextView>(view).text.toString() }
        return text
    }

    /**
     * Starts tracking and moves a finger through three frames, in place of the model: no
     * finger is in front of the camera during a test. Called on the main thread.
     */
    private fun trackAFinger(activity: InferenceActivity, overlay: FingerOverlayView) {
        val tracking = activity.fingerTracking
        // The preview starts it; behind a lock screen there may be no preview.
        tracking.start()
        // The model has answered once: tracking can begin.
        tracking.onResult(frame(null, 0))
        activity.findViewById<View>(R.id.trackingButton).performClick()
        assertTrue(tracking.isTracking)
        for (step in 1..3) {
            val at = 0.3f + 0.1f * step
            tracking.onResult(frame(FingerDetection(at, at, at + 0.1f, at + 0.1f, 0.9f), step))
        }
        assertEquals(3, overlay.shownTrajectory.size)
    }

    private fun frame(finger: FingerDetection?, step: Int) =
        LiveFingerDetection.Result(finger, 1080, 1920, 1_000_000_000L + step * 200_000_000L, 120L, null)

    private fun visibility(view: Int): Int {
        var visibility = -1
        scenario.onActivity { visibility = it.findViewById<View>(view).visibility }
        return visibility
    }

    /** Switches the one option under the preview, several letters or digits, on or off. */
    private fun allowSeveral(allowed: Boolean) {
        scenario.onActivity { it.findViewById<SwitchCompat>(R.id.severalCharactersSwitch).isChecked = allowed }
        instrumentation.waitForIdleSync()
    }

    private fun writtenText(): String {
        var text = "?"
        scenario.onActivity { text = it.writtenText }
        return text
    }

    private fun tap(view: Int) {
        scenario.onActivity { it.findViewById<View>(view).performClick() }
        instrumentation.waitForIdleSync()
    }

    /** Taps Yes or No in the question Stop Writing asks. The dialog answers through its own message queue, hence the wait. */
    private fun answer(button: Int) {
        scenario.onActivity {
            assertNotNull("Stop Writing asks what to do with the text", it.triggerDialog)
            it.triggerDialog!!.getButton(button).performClick()
        }
        instrumentation.waitForIdleSync()
    }

    private companion object {
        // The apps do not have to be on the phone: what is opened is caught on the way.
        const val EXAMPLE_APPS = "com.example."
        val PHONE = AppTrigger("C", "com.example.phone", "com.example.phone.Main", "Phone")
        val MESSAGES = AppTrigger("MES", "com.example.messages", "com.example.messages.Main", "Messages")
        val CHAT = AppTrigger("1MG", "com.example.chat", "com.example.chat.Home", "Chat")

        // This one is not caught, and is not on the phone.
        val GONE = AppTrigger("G", "com.developer27.madeline.nosuchapp", "com.developer27.madeline.nosuchapp.Main", "Gone")
    }
}
