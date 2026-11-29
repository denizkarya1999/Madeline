package com.developer27.madeline

import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.trigger.AppTriggers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * What the handwriting library of versions 1.3 and 1.4 left in the app's storage is removed,
 * and nothing else is. The files are made by the test under the names that library used.
 */
@RunWith(AndroidJUnit4::class)
class FormerHandwritingModelOnPhoneTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theFilesOfTheFormerModelAreRemovedAndNothingElse() {
        val model = File(context.filesDir, "mlkit_digital_ink_recognition/shared/datadownload/public/datadownloadfile_1")
        val state = File(context.filesDir, "mdd_pds_config/shared/LoggingStatemlkit_digital_ink_recognition.pb")
        val workQueue = File(context.noBackupFilesDir, "androidx.work.workdb")
        for (file in listOf(model, state, workQueue)) {
            file.parentFile!!.mkdirs()
            file.writeText("left over")
        }
        val settings = listOf("com.google.mlkit.internal", "gms_icing_mdd_migrations", "gms_icing_mdd_groupsmlkit_digital_ink_recognition")
        for (name in settings) context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putInt("version", 1).commit()
        context.openOrCreateDatabase("com.google.android.datatransport.events", Context.MODE_PRIVATE, null).close()

        // What is the app's own.
        val kept = File(context.filesDir, "kept.txt").apply { writeText("the app's own") }
        val trigger = AppTrigger("C", "com.example.phone", "com.example.phone.Main", "Phone")
        AppTriggers.save(context, listOf(trigger))
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean("kalman_smoothing", false).commit()

        FormerHandwritingModel.remove(context)

        assertFalse(File(context.filesDir, "mlkit_digital_ink_recognition").exists())
        assertFalse(File(context.filesDir, "mdd_pds_config").exists())
        assertFalse(workQueue.exists())
        val settingsFolder = File(context.dataDir, "shared_prefs")
        for (name in settings) assertFalse(name, File(settingsFolder, "$name.xml").exists())
        assertFalse("com.google.android.datatransport.events" in context.databaseList())

        assertTrue(kept.exists())
        assertEquals(listOf(trigger), AppTriggers.load(context))
        assertFalse(PreferenceManager.getDefaultSharedPreferences(context).getBoolean("kalman_smoothing", true))

        // A second time there is nothing to remove, and nothing goes wrong.
        FormerHandwritingModel.remove(context)
        assertTrue(kept.delete())
        PreferenceManager.getDefaultSharedPreferences(context).edit().remove("kalman_smoothing").commit()
        AppTriggers.save(context, emptyList())
    }
}
