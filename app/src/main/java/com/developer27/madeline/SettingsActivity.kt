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
                    openRecordingsFolder()
                    true
                }
            }
        }

        /** Opens the recordings folder in the system Files app, when the phone has one. */
        private fun openRecordingsFolder() {
            val folder = DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:${RecordingFiles.RELATIVE_DIRECTORY}"
            )
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(folder, DocumentsContract.Document.MIME_TYPE_DIR)
            try {
                startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.recordings_folder_fallback, RecordingFiles.RELATIVE_DIRECTORY),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
