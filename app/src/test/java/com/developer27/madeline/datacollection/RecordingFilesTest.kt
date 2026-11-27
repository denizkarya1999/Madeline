package com.developer27.madeline.datacollection

import java.util.Calendar
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingFilesTest {
    @Test
    fun fileNameCarriesTheTimestamp() {
        val moment = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 27, 14, 30, 15)
            set(Calendar.MILLISECOND, 42)
        }.time
        assertEquals("Madeline_20261127_143015_042.mp4", RecordingFiles.newFileName(moment))
    }

    @Test
    fun fileNamesDifferByTheMillisecond() {
        val first = RecordingFiles.newFileName(Date(1_000_000_000_000L))
        val second = RecordingFiles.newFileName(Date(1_000_000_000_001L))
        assertNotEquals(first, second)
    }

    @Test
    fun fileNameHasTheExpectedShape() {
        assertTrue(RecordingFiles.newFileName().matches(Regex("""Madeline_\d{8}_\d{6}_\d{3}\.mp4""")))
    }

    @Test
    fun recordingsLiveInTheirOwnFolder() {
        assertEquals(
            "Movies/Madeline/Data Collection/Finger-Recognition",
            RecordingFiles.RELATIVE_DIRECTORY
        )
        assertEquals("Finger-Recognition", RecordingFiles.FOLDER_NAME)
    }
}
