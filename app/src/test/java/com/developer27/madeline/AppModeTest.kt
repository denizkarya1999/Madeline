package com.developer27.madeline

import org.junit.Assert.assertEquals
import org.junit.Test

class AppModeTest {
    @Test
    fun theAppOpensInInferenceModeUntilAnotherModeIsChosen() {
        assertEquals(AppMode.INFERENCE, AppMode.fromStored(null))
        assertEquals(AppMode.INFERENCE, AppMode.DEFAULT)
    }

    @Test
    fun aChosenModeIsReadBackAsItWasStored() {
        for (mode in AppMode.values()) assertEquals(mode, AppMode.fromStored(mode.storedName))
    }

    @Test
    fun somethingUnknownInStorageCountsAsNothingChosen() {
        assertEquals(AppMode.INFERENCE, AppMode.fromStored("gesture"))
        assertEquals(AppMode.INFERENCE, AppMode.fromStored(""))
    }
}
