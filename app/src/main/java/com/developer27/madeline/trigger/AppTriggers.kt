package com.developer27.madeline.trigger

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.preference.PreferenceManager
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.inference.WritingTrigger

/** An app of this phone that can be opened: one entry of its launcher. */
data class LaunchableApp(val name: String, val packageName: String, val activityName: String)

/**
 * The user's triggers on this phone: where they are kept, the apps a trigger can open, and
 * how one is opened. The rules of the triggers themselves are in [WritingTrigger].
 *
 * The apps are the ones with an entry in the launcher. The manifest asks to see exactly
 * those, so Madeline needs no permission for it, and the list never leaves the phone.
 */
object AppTriggers {
    /** The preference the triggers are stored under. */
    const val PREFERENCE = "writing_triggers"

    fun load(context: Context): List<AppTrigger> =
        WritingTrigger.decode(
            PreferenceManager.getDefaultSharedPreferences(context).getString(PREFERENCE, null)
        )

    fun save(context: Context, triggers: List<AppTrigger>) {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(PREFERENCE, WritingTrigger.encode(triggers))
            .apply()
    }

    /** The apps of this phone that can be opened, by name. Madeline itself is not one of them. */
    fun launchableApps(context: Context): List<LaunchableApp> {
        val packages = context.packageManager
        return packages.queryIntentActivities(launcherEntries(), 0)
            .asSequence()
            .map { it.activityInfo to it.loadLabel(packages).toString().trim() }
            .filter { (activity, _) -> activity.packageName != context.packageName }
            .map { (activity, name) ->
                LaunchableApp(name.ifEmpty { activity.packageName }, activity.packageName, activity.name)
            }
            .distinctBy { it.packageName to it.activityName }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            .toList()
    }

    /** The picture of an app in the launcher, or null when the app is not on the phone any more. */
    fun icon(context: Context, packageName: String, activityName: String): Drawable? =
        try {
            context.packageManager.getActivityIcon(ComponentName(packageName, activityName))
        } catch (_: PackageManager.NameNotFoundException) {
            try {
                context.packageManager.getApplicationIcon(packageName)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            }
        }

    /**
     * The ways to open the app of [trigger], the first one first: the launcher entry that was
     * chosen and, should the app have renamed it since, whatever the app opens with now.
     */
    fun launchIntents(context: Context, trigger: AppTrigger): List<Intent> {
        val chosen = launcherEntries()
            .setComponent(ComponentName(trigger.packageName, trigger.activityName))
            .addFlags(LAUNCH_FLAGS)
        val current = context.packageManager.getLaunchIntentForPackage(trigger.packageName)
            ?.addFlags(LAUNCH_FLAGS)
        return listOfNotNull(chosen, current)
    }

    private fun launcherEntries() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    // What a launcher opens an app with: in a task of its own, at the screen it was left on.
    private const val LAUNCH_FLAGS =
        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
}
