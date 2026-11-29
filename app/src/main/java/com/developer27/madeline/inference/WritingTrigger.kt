package com.developer27.madeline.inference

import java.util.Locale

/**
 * A trigger, defined by the user under Options: writing [text] opens an app. The app is the
 * launcher entry [activityName] of the package [packageName]; [appName] is its name as the
 * phone showed it when it was chosen.
 */
data class AppTrigger(
    val text: String,
    val packageName: String,
    val activityName: String,
    val appName: String
)

/** What a written text sets off. */
sealed class TriggerAction {
    /** The written text is one of the user's triggers: its app opens. */
    data class OpenApp(val trigger: AppTrigger) : TriggerAction()

    /** The written text is a number and no trigger: the phone app opens with it, ready to be called. */
    data class CallNumber(val number: String) : TriggerAction()

    /** The written text is neither. Nothing is set off; a trigger can be defined for [text]. */
    data class Undefined(val text: String) : TriggerAction()
}

/**
 * The trigger of air writing. The user defines it: a text of letters and digits, such as C,
 * MES or 1MG, and the app that writing it opens. Once the text is written, Stop Writing looks
 * it up among those triggers.
 *
 * A written number that is no trigger can be called, as in Xamera. The writer is asked first.
 *
 * Air writing gives capitals, so a trigger is kept in capitals. A stroke down is both I and 1,
 * and a circle both O and 0; the handwriting model cannot tell them apart, so a trigger is
 * found whichever of the two was read.
 */
object WritingTrigger {
    /** The longest text a trigger is written with. */
    const val MAX_LENGTH = 12

    /** The text a trigger is kept with for what was [typed]: its letters as capitals, and its digits. */
    fun textOf(typed: String): String = characters(typed).take(MAX_LENGTH)

    /** The trigger among [triggers] that [text] is written like, if there is one. */
    fun find(triggers: List<AppTrigger>, text: String): AppTrigger? {
        val key = key(text)
        return if (key.isEmpty()) null else triggers.firstOrNull { key(it.text) == key }
    }

    /**
     * [triggers] with [trigger] among them. It takes the place of one that is written the same
     * way, so no text ever has two apps.
     */
    fun with(triggers: List<AppTrigger>, trigger: AppTrigger): List<AppTrigger> {
        val key = key(trigger.text)
        if (key.isEmpty()) return triggers
        val place = triggers.indexOfFirst { key(it.text) == key }
        if (place < 0) return triggers + trigger
        return triggers.filterIndexed { index, other -> index <= place || key(other.text) != key }
            .mapIndexed { index, other -> if (index == place) trigger else other }
    }

    /** [triggers] without the one written like [text]. */
    fun without(triggers: List<AppTrigger>, text: String): List<AppTrigger> {
        val key = key(text)
        return triggers.filter { key(it.text) != key }
    }

    /** What [writtenText] sets off with these [triggers], or null when nothing is written. */
    fun actionFor(writtenText: String, triggers: List<AppTrigger>): TriggerAction? {
        // Strings written several at once stand apart with a space: ME S is the trigger MES.
        val written = writtenText.filterNot { it.isWhitespace() }
        if (written.isEmpty()) return null
        find(triggers, written)?.let { return TriggerAction.OpenApp(it) }
        return if (written.all { it in '0'..'9' }) {
            TriggerAction.CallNumber(written)
        } else {
            TriggerAction.Undefined(written)
        }
    }

    /** The triggers as one text to store: a line for each, its parts set apart with tabs. */
    fun encode(triggers: List<AppTrigger>): String =
        triggers.joinToString("\n") { trigger ->
            listOf(trigger.text, trigger.packageName, trigger.activityName, oneLine(trigger.appName))
                .joinToString("\t")
        }

    /** The triggers stored as [stored]. A line that is not a trigger is left out. */
    fun decode(stored: String?): List<AppTrigger> {
        var triggers = emptyList<AppTrigger>()
        for (line in stored.orEmpty().lineSequence()) {
            val parts = line.split('\t', limit = 4)
            if (parts.size < 4) continue
            val text = textOf(parts[0])
            if (text.isEmpty() || parts[1].isBlank() || parts[2].isBlank()) continue
            if (find(triggers, text) != null) continue
            triggers = triggers + AppTrigger(text, parts[1], parts[2], parts[3].ifBlank { parts[1] })
        }
        return triggers
    }

    // Locale.ROOT: in a Turkish locale a small i would otherwise become a dotted capital.
    private fun characters(text: String): String =
        text.uppercase(Locale.ROOT).filter { it in 'A'..'Z' || it in '0'..'9' }

    /** What [text] is compared by: I counts as 1 and O as 0, as they are drawn the same way. */
    private fun key(text: String): String = characters(text).replace('I', '1').replace('O', '0')

    private fun oneLine(name: String): String = name.replace('\t', ' ').replace('\n', ' ').replace('\r', ' ').trim()
}
