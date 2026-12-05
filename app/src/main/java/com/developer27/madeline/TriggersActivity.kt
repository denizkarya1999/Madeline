package com.developer27.madeline

import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import com.developer27.madeline.databinding.ActivityTriggersBinding
import com.developer27.madeline.databinding.ItemTriggerBinding
import com.developer27.madeline.inference.AppTrigger
import com.developer27.madeline.inference.WritingTrigger
import com.developer27.madeline.trigger.AppTriggers
import com.developer27.madeline.trigger.LaunchableApp
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Triggers, opened from Options: the user defines what a written text opens. A trigger is a
 * text of letters and digits, such as C, MES or 1MG, and an app of this phone. Writing the
 * text in Inference mode and tapping Stop Writing opens the app.
 *
 * Add Trigger asks for the text and then for the app. Tapping a trigger chooses another app
 * for it, and its cross removes it. The Inference screen opens this screen with a text nothing
 * is defined for yet ([EXTRA_TEXT]); the app for it is then asked for at once.
 */
class TriggersActivity : AppCompatActivity() {
    companion object {
        /** A text to choose an app for as soon as the screen opens. */
        const val EXTRA_TEXT = "com.developer27.madeline.extra.TRIGGER_TEXT"
    }

    private lateinit var binding: ActivityTriggersBinding
    private val handler = Handler(Looper.getMainLooper())

    internal var triggers: List<AppTrigger> = emptyList()
        private set

    // The question on the screen, the text or the app, while there is one.
    internal var dialog: AlertDialog? = null
        private set

    // The apps of the phone are being looked up for a question that is about to be shown.
    private var lookingUpApps = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTriggersBinding.inflate(layoutInflater)
        setContentView(binding.root)

        triggers = AppTriggers.load(this)
        showTriggers()
        binding.addTriggerButton.setOnClickListener { askForText() }

        if (savedInstanceState == null) {
            val text = WritingTrigger.textOf(intent.getStringExtra(EXTRA_TEXT).orEmpty())
            if (text.isNotEmpty()) askForApp(text)
        }
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }

    /** Writing [text] opens [app] from now on. A trigger written the same way gives way to it. */
    internal fun define(text: String, app: LaunchableApp) {
        val kept = WritingTrigger.textOf(text)
        if (kept.isEmpty()) return
        triggers = WritingTrigger.with(
            triggers, AppTrigger(kept, app.packageName, app.activityName, app.name)
        )
        AppTriggers.save(this, triggers)
        showTriggers()
        Toast.makeText(this, getString(R.string.trigger_saved, kept, app.name), Toast.LENGTH_SHORT).show()
    }

    internal fun remove(trigger: AppTrigger) {
        triggers = WritingTrigger.without(triggers, trigger.text)
        AppTriggers.save(this, triggers)
        showTriggers()
        Toast.makeText(this, getString(R.string.trigger_removed, trigger.text), Toast.LENGTH_SHORT).show()
    }

    private fun showTriggers() {
        binding.triggerList.removeAllViews()
        for (trigger in triggers) {
            val row = ItemTriggerBinding.inflate(layoutInflater, binding.triggerList, false)
            val icon = AppTriggers.icon(this, trigger.packageName, trigger.activityName)
            row.triggerText.text = trigger.text
            row.appIcon.setImageDrawable(icon)
            // Without a picture the app is not on the phone any more.
            row.appName.text =
                if (icon != null) trigger.appName else getString(R.string.trigger_app_gone, trigger.appName)
            row.root.contentDescription = getString(R.string.trigger_description, trigger.text, trigger.appName)
            row.root.setOnClickListener { askForApp(trigger.text) }
            row.removeButton.contentDescription = getString(R.string.remove_trigger, trigger.text)
            row.removeButton.setOnClickListener { remove(trigger) }
            binding.triggerList.addView(row.root)
        }
        binding.emptyHint.visibility = if (triggers.isEmpty()) View.VISIBLE else View.GONE
    }

    /** Asks what is written for the new trigger, and then for its app. */
    private fun askForText() {
        if (dialog != null || lookingUpApps) return
        // The text field is made with the dialog's own colours: maize on blue.
        val builder = MaterialAlertDialogBuilder(this)
        val maize = ContextCompat.getColor(this, R.color.yellow)
        val input = AppCompatEditText(builder.context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or
                InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
                InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine()
            setHint(R.string.trigger_text_hint)
            filters = arrayOf(InputFilter.LengthFilter(WritingTrigger.MAX_LENGTH))
            setTextColor(maize)
            setHintTextColor(ContextCompat.getColor(context, R.color.dialogHint))
            backgroundTintList = ColorStateList.valueOf(maize)
        }
        val margin = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, 24f, resources.displayMetrics
        ).toInt()
        val container = FrameLayout(this).apply {
            setPadding(margin, 0, margin, 0)
            addView(input)
        }
        // The text Next was tapped with. Its app is asked for once this question has closed.
        var next = ""
        dialog = builder
            .setBackground(ContextCompat.getDrawable(this, R.drawable.dialog_background))
            .setTitle(R.string.trigger_text_dialog_title)
            .setMessage(getString(R.string.trigger_text_dialog_message, WritingTrigger.MAX_LENGTH))
            .setView(container)
            .setPositiveButton(R.string.next) { _, _ ->
                val text = WritingTrigger.textOf(input.text.toString())
                if (text.isEmpty()) {
                    Toast.makeText(this, R.string.trigger_text_empty, Toast.LENGTH_LONG).show()
                } else {
                    next = text
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener {
                dialog = null
                // Until now this question counted as open, and no other one is asked beside it.
                if (next.isNotEmpty() && !isDestroyed) askForApp(next)
            }
            .show()
    }

    /**
     * Asks which app writing [text] opens. The apps are looked up each time, off the main
     * thread, so one installed a moment ago is among them.
     */
    private fun askForApp(text: String) {
        if (dialog != null || lookingUpApps) return
        lookingUpApps = true
        binding.working.visibility = View.VISIBLE
        val context = applicationContext
        Thread {
            val apps = AppTriggers.launchableApps(context)
            handler.post {
                lookingUpApps = false
                if (isDestroyed) return@post
                binding.working.visibility = View.GONE
                showApps(text, apps)
            }
        }.start()
    }

    private fun showApps(text: String, apps: List<LaunchableApp>) {
        if (apps.isEmpty()) {
            Toast.makeText(this, R.string.trigger_no_apps, Toast.LENGTH_LONG).show()
            return
        }
        val builder = MaterialAlertDialogBuilder(this)
        dialog = builder
            .setBackground(ContextCompat.getDrawable(this, R.drawable.dialog_background))
            .setTitle(getString(R.string.trigger_app_dialog_title, text))
            .setAdapter(AppList(builder.context, apps)) { _, chosen -> define(text, apps[chosen]) }
            .setNegativeButton(R.string.cancel, null)
            .setOnDismissListener { dialog = null }
            .show()
    }

    /** The apps to choose from, each with its picture and its name. */
    private class AppList(
        context: android.content.Context,
        private val apps: List<LaunchableApp>
    ) : ArrayAdapter<LaunchableApp>(context, R.layout.item_app, R.id.appName, apps) {
        // Pictures are read as their rows come into view, and once.
        private val icons = HashMap<Int, Drawable?>()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView
                ?: LayoutInflater.from(context).inflate(R.layout.item_app, parent, false)
            val app = apps[position]
            row.findViewById<TextView>(R.id.appName).text = app.name
            row.findViewById<ImageView>(R.id.appIcon).setImageDrawable(
                icons.getOrPut(position) { AppTriggers.icon(context, app.packageName, app.activityName) }
            )
            return row
        }
    }
}
