package com.developer27.madeline

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import com.developer27.madeline.datacollection.RecordingFiles
import com.developer27.madeline.datacollection.TrajectoryFiles

/** The Options screen. */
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
        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            setPreferencesFromResource(R.xml.root_preferences, rootKey)

            findPreference<Preference>("recordings_folder")?.apply {
                summary = getString(R.string.pref_recordings_summary, RecordingFiles.RELATIVE_DIRECTORY)
                setOnPreferenceClickListener {
                    openFolder(RecordingFiles.RELATIVE_DIRECTORY)
                    true
                }
            }

            findPreference<Preference>("trajectories_folder")?.apply {
                summary = getString(
                    R.string.pref_trajectory_summary,
                    TrajectoryFiles.IMAGE_DIRECTORY,
                    TrajectoryFiles.POINTS_DIRECTORY
                )
                setOnPreferenceClickListener {
                    openFolder(TrajectoryFiles.IMAGE_DIRECTORY)
                    true
                }
            }
        }

        /** Opens a folder of shared storage in the system Files app, when the phone has one. */
        private fun openFolder(relativeDirectory: String) {
            val folder = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:$relativeDirectory"
            )
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.recordings_folder_fallback, relativeDirectory),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
