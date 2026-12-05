package com.developer27.madeline

import android.content.DialogInterface
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.trigger.AppTriggers
import com.developer27.madeline.trigger.LaunchableApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The triggers on a phone: the apps the phone offers for one, the screen they are defined on,
 * and what Options says about them. No app is opened here; that is in [WritingTriggerOnPhoneTest].
 */
@RunWith(AndroidJUnit4::class)
class TriggersOnPhoneTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Before
    fun startWithoutTriggers() {
        PreferenceManager.getDefaultSharedPreferences(context)
            .edit().remove(AppTriggers.PREFERENCE).commit()
    }

    @Test
    fun thePhoneOffersItsAppsByNameAndNotMadelineItself() {
        val apps = AppTriggers.launchableApps(context)

        // A phone has more than a handful of apps; seeing only a few would mean they are hidden from Madeline.
        assertTrue("only ${apps.size} apps are offered", apps.size >= 5)
        assertFalse(apps.any { it.packageName == context.packageName })
        assertEquals(apps.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }), apps)
        assertEquals(apps.size, apps.distinctBy { it.packageName to it.activityName }.size)
        for (app in apps) {
            assertTrue(app.name.isNotBlank())
            assertNotNull("${app.name} has no picture", AppTriggers.icon(context, app.packageName, app.activityName))
        }
    }

    @Test
    fun anOfferedAppIsOpenedByTheEntryThatWasChosen() {
        val app = AppTriggers.launchableApps(context).first()
        val trigger = AppTrigger("C", app.packageName, app.activityName, app.name)

        val first = AppTriggers.launchIntents(context, trigger).first()
        assertEquals(Intent.ACTION_MAIN, first.action)
        assertTrue(first.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertEquals(app.packageName, first.component?.packageName)
        assertEquals(app.activityName, first.component?.className)
        // Android knows an app for it.
        assertNotNull(context.packageManager.resolveActivity(first, 0))
    }

    @Test
    fun anAppThatIsNotOnThePhoneHasNoPictureAndOnlyOneWayToTryIt() {
        val gone = AppTrigger("G", "com.developer27.madeline.nosuchapp", "com.developer27.madeline.nosuchapp.Main", "Gone")
        assertEquals(null, AppTriggers.icon(context, gone.packageName, gone.activityName))
        assertEquals(1, AppTriggers.launchIntents(context, gone).size)
    }

    @Test
    fun triggersAreDefinedShownChangedAndRemoved() {
        val apps = AppTriggers.launchableApps(context)
        val first = apps[0]
        val second = apps[1]
        ActivityScenario.launch(TriggersActivity::class.java).use { screen ->
            screen.onActivity { activity ->
                val list = activity.findViewById<ViewGroup>(R.id.triggerList)
                assertEquals(0, list.childCount)
                assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.emptyHint).visibility)

                // What is typed is kept in capitals, with its letters and digits only.
                activity.define("mes", first)
                activity.define(" 1mg ", second)
                assertEquals(listOf("MES", "1MG"), activity.triggers.map { it.text })
                assertEquals(2, list.childCount)
                assertEquals(View.GONE, activity.findViewById<View>(R.id.emptyHint).visibility)
                assertEquals("MES", list.getChildAt(0).findViewById<TextView>(R.id.triggerText).text.toString())
                assertEquals(first.name, list.getChildAt(0).findViewById<TextView>(R.id.appName).text.toString())

                // Another app for the same text takes the place of the first one.
                activity.define("MES", second)
                assertEquals(listOf("MES", "1MG"), activity.triggers.map { it.text })
                assertEquals(second.packageName, activity.triggers[0].packageName)
                assertEquals(second.name, list.getChildAt(0).findViewById<TextView>(R.id.appName).text.toString())

                // They are stored as they are shown.
                assertEquals(activity.triggers, AppTriggers.load(context))

                // The cross on a trigger removes it.
                list.getChildAt(0).findViewById<View>(R.id.removeButton).performClick()
                assertEquals(listOf("1MG"), activity.triggers.map { it.text })
                assertEquals(1, list.childCount)
                assertEquals(activity.triggers, AppTriggers.load(context))
            }
        }
    }

    @Test
    fun addTriggerAsksForTheAppOfTheTypedTextAfterNext() {
        ActivityScenario.launch(TriggersActivity::class.java).use { screen ->
            screen.onActivity { it.findViewById<View>(R.id.addTriggerButton).performClick() }
            instrumentation.waitForIdleSync()
            screen.onActivity { activity ->
                val question = activity.dialog!!
                textFieldIn(question.window!!.decorView)!!.setText("mes")
                question.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            }
            // The apps are looked up off the main thread, and the question follows.
            val deadline = SystemClock.elapsedRealtime() + 10_000L
            var asked = false
            while (!asked && SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity { asked = it.dialog?.listView != null }
                SystemClock.sleep(50)
            }
            assertTrue("the app for MES was not asked for", asked)

            screen.onActivity { activity ->
                val offered = activity.dialog!!.listView
                offered.performItemClick(offered.adapter.getView(0, null, offered), 0, offered.adapter.getItemId(0))
            }
            instrumentation.waitForIdleSync()
            screen.onActivity { activity -> assertEquals(listOf("MES"), activity.triggers.map { it.text }) }
        }
    }

    private fun textFieldIn(view: View): EditText? {
        if (view is EditText) return view
        if (view !is ViewGroup) return null
        return (0 until view.childCount).firstNotNullOfOrNull { textFieldIn(view.getChildAt(it)) }
    }

    @Test
    fun openedWithATextTheScreenAsksForItsAppAtOnce() {
        val apps = AppTriggers.launchableApps(context)
        val intent = Intent(context, TriggersActivity::class.java).putExtra(TriggersActivity.EXTRA_TEXT, "XY")
        ActivityScenario.launch<TriggersActivity>(intent).use { screen ->
            // The apps are looked up off the main thread, and the question follows.
            val deadline = SystemClock.elapsedRealtime() + 10_000L
            var asked = false
            while (!asked && SystemClock.elapsedRealtime() < deadline) {
                screen.onActivity { asked = it.dialog != null }
                SystemClock.sleep(50)
            }
            assertTrue("the app for XY was not asked for", asked)

            screen.onActivity { activity ->
                val offered = activity.dialog!!.listView
                assertEquals(apps.size, offered.adapter.count)
                assertEquals(apps[0], offered.adapter.getItem(0) as LaunchableApp)
                // Choosing the first one.
                offered.performItemClick(offered.adapter.getView(0, null, offered), 0, offered.adapter.getItemId(0))
            }
            instrumentation.waitForIdleSync()
            screen.onActivity { activity ->
                assertEquals(listOf(AppTrigger("XY", apps[0].packageName, apps[0].activityName, apps[0].name)), activity.triggers)
            }
        }
    }

    @Test
    fun optionsSayWhichTriggersAreDefined() {
        ActivityScenario.launch(SettingsActivity::class.java).use { screen ->
            screen.onActivity { assertTrue(summary(it).contains("No trigger is defined yet")) }
        }
        AppTriggers.save(
            context,
            listOf(
                AppTrigger("C", "com.example.phone", "com.example.phone.Main", "Phone"),
                AppTrigger("MES", "com.example.messages", "com.example.messages.Main", "Messages")
            )
        )
        ActivityScenario.launch(SettingsActivity::class.java).use { screen ->
            screen.onActivity { assertTrue(summary(it), summary(it).contains("C, MES")) }
        }
    }

    private fun summary(options: SettingsActivity): String {
        val fragment = options.supportFragmentManager.findFragmentById(R.id.settings_container) as PreferenceFragmentCompat
        return fragment.findPreference<Preference>("writing_triggers_screen")!!.summary.toString()
    }
}
