package com.developer27.madeline

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.CheckBoxPreference
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.developer27.madeline.inference.GestureRecognition
import com.developer27.madeline.trigger.AppTriggers

/**
 * The Options screen. It is where the app is switched between its two modes, where the
 * triggers of air writing are defined, and where the two models are run on files of this
 * phone (Local File Inference).
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.settings_activity)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        private companion object {
            val MODE_PREFERENCES = mapOf(
                "mode_inference" to AppMode.INFERENCE,
                "mode_data_collection" to AppMode.DATA_COLLECTION
            )
        }

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey)

            val current = AppMode.current(requireContext())
            for ((key, mode) in MODE_PREFERENCES) {
                findPreference<CheckBoxPreference>(key)?.apply {
                    isChecked = mode == current
                    // The tap is answered here; the check box itself is never toggled.
                    setOnPreferenceChangeListener { _, _ ->
                        openMode(mode)
                        false
                    }
                }
            }

            findPreference<Preference>("writing_triggers_screen")?.opens(TriggersActivity::class.java)
            findPreference<Preference>("local_finger_inference")
                ?.opens(LocalFingerInferenceActivity::class.java)
            findPreference<Preference>("local_gesture_inference")?.apply {
                if (!GestureRecognition.isAvailable(requireContext())) {
                    setSummary(R.string.pref_local_gesture_summary_not_trained)
                }
                opens(LocalGestureInferenceActivity::class.java)
            }
        }

        override fun onResume() {
            super.onResume()
            // The triggers may have changed on their own screen.
            val triggers = AppTriggers.load(requireContext())
            findPreference<Preference>("writing_triggers_screen")?.summary =
                if (triggers.isEmpty()) {
                    getString(R.string.pref_triggers_summary_none)
                } else {
                    getString(R.string.pref_triggers_summary, triggers.joinToString(", ") { it.text })
                }
        }

        private fun Preference.opens(screen: Class<out Activity>) {
            setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), screen))
                true
            }
        }

        /**
         * Opens [mode] and remembers it as the mode the app opens with. The mode that is
         * already open lies under this screen, so for that one this screen only closes.
         */
        private fun openMode(mode: AppMode) {
            val activity = requireActivity()
            if (mode == AppMode.current(activity)) {
                activity.finish()
                return
            }
            AppMode.choose(activity, mode)
            // The screen of the other mode is closed with this one: Back then leaves the app.
            startActivity(
                Intent(activity, mode.screen)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
        }
    }
}
