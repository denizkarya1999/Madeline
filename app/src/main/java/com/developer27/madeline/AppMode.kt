package com.developer27.madeline

import android.app.Activity
import android.content.Context
import androidx.preference.PreferenceManager

/**
 * The two modes of the app. The app opens with one of them, Inference unless Options says
 * otherwise, and Options is where the other one is chosen.
 */
enum class AppMode(val storedName: String) {
    INFERENCE("inference"),
    DATA_COLLECTION("data_collection");

    companion object {
        /** The preference the chosen mode is stored under. */
        const val PREFERENCE = "app_mode"

        /** The mode the app opens with until another one is chosen. */
        val DEFAULT = INFERENCE

        /** The mode stored as [name], or the default when nothing, or nothing known, is stored. */
        fun fromStored(name: String?): AppMode = values().firstOrNull { it.storedName == name } ?: DEFAULT

        fun current(context: Context): AppMode =
            fromStored(PreferenceManager.getDefaultSharedPreferences(context).getString(PREFERENCE, null))

        fun choose(context: Context, mode: AppMode) {
            PreferenceManager.getDefaultSharedPreferences(context).edit()
                .putString(PREFERENCE, mode.storedName)
                .apply()
        }
    }
}

/** The screen of a mode. */
val AppMode.screen: Class<out Activity>
    get() = when (this) {
        AppMode.INFERENCE -> InferenceActivity::class.java
        AppMode.DATA_COLLECTION -> MainActivity::class.java
    }
