package com.developer27.madeline.inference

import android.content.Context
import androidx.preference.PreferenceManager

/**
 * The option Kalman Filter-Based Smoothing under Options: whether a trajectory is smoothed
 * (see [TrajectorySmoothing]). It is on until it is switched off there.
 */
object SmoothingOption {
    /** The preference the option is stored under. Options shows it as a switch. */
    const val PREFERENCE = "kalman_smoothing"

    const val DEFAULT = true

    fun isOn(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREFERENCE, DEFAULT)
}
