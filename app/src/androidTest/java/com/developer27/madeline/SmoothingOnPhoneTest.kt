package com.developer27.madeline

import android.Manifest
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.developer27.madeline.inference.FingerDetection
import com.developer27.madeline.inference.FingerOverlayView
import com.developer27.madeline.inference.LiveFingerDetection
import com.developer27.madeline.inference.SmoothingOption
import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.TrajectorySmoothing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Kalman Filter-Based Smoothing on a phone: the switch under Options, on until it is switched
 * off, and what it does to a trajectory tracked on the Inference screen. The finger is moved
 * in place of the model, so nothing has to be in front of the camera.
 */
@RunWith(AndroidJUnit4::class)
class SmoothingOnPhoneTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before
    fun startAsInstalled() {
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().remove(SmoothingOption.PREFERENCE).commit()
    }

    @Test
    fun smoothingIsOnUntilItIsSwitchedOffUnderOptions() {
        assertTrue(SmoothingOption.isOn(context))
        ActivityScenario.launch(SettingsActivity::class.java).use { screen ->
            screen.onActivity { options ->
                val fragment = options.supportFragmentManager.findFragmentById(R.id.settings_container) as PreferenceFragmentCompat
                val switch = fragment.findPreference<SwitchPreferenceCompat>(SmoothingOption.PREFERENCE)!!
                assertEquals("Kalman Filter-Based Smoothing", switch.title.toString())
                assertTrue(switch.isChecked)
                // The card says which of the two it is.
                assertTrue(switch.summaryOn.toString().startsWith("On."))
                assertTrue(switch.summaryOff.toString().startsWith("Off."))

                // A tap on the card switches it off.
                switch.performClick()
                assertFalse(switch.isChecked)
            }
        }
        assertFalse(SmoothingOption.isOn(context))
    }

    @Test
    fun aTrackedTrajectoryIsSmoothedIntoACurve() {
        val trajectory = track()
        assertTrue(trajectory.smoothed)
        // A curve through the five positions: several points for each stretch between two.
        assertEquals(4 * TrajectorySmoothing.POINTS_PER_SEGMENT + 1, trajectory.points.size)
        // It starts where the finger was first seen.
        assertEquals(0.35f, trajectory.points.first().x, 1e-4f)
        assertEquals(0.35f, trajectory.points.first().y, 1e-4f)
    }

    @Test
    fun switchedOffTheTrajectoryIsThePositionsAsDetected() {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().putBoolean(SmoothingOption.PREFERENCE, false).commit()
        val trajectory = track()
        assertFalse(trajectory.smoothed)
        assertEquals(POSITIONS.size, trajectory.points.size)
        POSITIONS.forEachIndexed { index, (x, y) ->
            assertEquals(x + 0.05f, trajectory.points[index].x, 1e-5f)
            assertEquals(y + 0.05f, trajectory.points[index].y, 1e-5f)
        }
    }

    /** Tracks a finger through [POSITIONS] on the Inference screen and returns the trajectory. */
    private fun track(): Trajectory {
        var tracked: Trajectory? = null
        ActivityScenario.launch(InferenceActivity::class.java).use { screen ->
            screen.onActivity { activity ->
                val tracking = activity.fingerTracking
                val overlay = activity.findViewById<FingerOverlayView>(R.id.fingerOverlay)
                // The preview starts it; behind a lock screen there may be no preview.
                tracking.start()
                tracking.onResult(frame(null, 0))
                assertTrue(tracking.startTracking())
                POSITIONS.forEachIndexed { index, (x, y) ->
                    tracking.onResult(frame(FingerDetection(x, y, x + 0.1f, y + 0.1f, 0.9f), index + 1))
                }
                // While tracking the overlay has one position for each detection.
                assertEquals(POSITIONS.size, overlay.shownTrajectory.size)
                tracked = tracking.stopTracking()
            }
        }
        assertNotNull(tracked)
        return tracked!!
    }

    private fun frame(finger: FingerDetection?, step: Int) =
        LiveFingerDetection.Result(finger, 1080, 1920, 1_000_000_000L + step * 200_000_000L, 120L, null)

    private companion object {
        /** The top left corners of the fingertip boxes, each a tenth of the frame wide and high. */
        val POSITIONS = listOf(0.3f to 0.3f, 0.4f to 0.35f, 0.5f to 0.3f, 0.55f to 0.45f, 0.4f to 0.5f)
    }
}
