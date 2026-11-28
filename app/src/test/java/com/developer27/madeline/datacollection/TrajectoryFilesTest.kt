package com.developer27.madeline.datacollection

import com.developer27.madeline.inference.Trajectory
import com.developer27.madeline.inference.TrajectoryPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TrajectoryFilesTest {

    @Test
    fun `images and points go to folders of the same name under Pictures and Documents`() {
        assertEquals("Pictures/Madeline/Data Collection/Gesture-Recognition", TrajectoryFiles.IMAGE_DIRECTORY)
        assertEquals("Documents/Madeline/Data Collection/Gesture-Recognition", TrajectoryFiles.POINTS_DIRECTORY)
        assertEquals("Gesture-Recognition", TrajectoryFiles.FOLDER_NAME)
    }

    @Test
    fun `a plain label is kept as typed`() {
        assertEquals("Circle", TrajectoryFiles.cleanLabel("Circle"))
        assertEquals("Swipe Left", TrajectoryFiles.cleanLabel("Swipe Left"))
        assertEquals("letter_Z-2", TrajectoryFiles.cleanLabel("letter_Z-2"))
        assertEquals("Çember", TrajectoryFiles.cleanLabel("Çember"))
    }

    @Test
    fun `characters that cannot be in a folder name are dropped and spaces tidied`() {
        assertEquals("Swipe Left", TrajectoryFiles.cleanLabel("  Swipe /  Left? "))
        assertEquals("a b", TrajectoryFiles.cleanLabel("a/../b"))
        assertEquals("up down", TrajectoryFiles.cleanLabel("up\ndown"))
    }

    @Test
    fun `an empty label becomes Unlabeled`() {
        assertEquals("Unlabeled", TrajectoryFiles.cleanLabel(""))
        assertEquals("Unlabeled", TrajectoryFiles.cleanLabel("   "))
        assertEquals("Unlabeled", TrajectoryFiles.cleanLabel("/?*"))
    }

    @Test
    fun `a long label is cut to forty characters`() {
        val cleaned = TrajectoryFiles.cleanLabel("x".repeat(39) + " yz")
        assertEquals("x".repeat(39), cleaned)
    }

    @Test
    fun `file names carry the label and a timestamp down to the millisecond`() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 28, 14, 30, 15)
            set(Calendar.MILLISECOND, 42)
        }.time
        assertEquals("Madeline_Swipe-Left_20261128_143015_042", TrajectoryFiles.newBaseName("Swipe Left", now))
        assertEquals("Madeline_Unlabeled_20261128_143015_042", TrajectoryFiles.newBaseName("", now))
    }

    @Test
    fun `the points are written as CSV in pixels of the camera frame`() {
        val trajectory = Trajectory(
            listOf(
                TrajectoryPoint(0.5f, 0.25f, 5_000_000_000L, 0.912f),
                TrajectoryPoint(0.75f, 0.5f, 5_133_000_000L, 0.5f)
            ),
            1080,
            1920
        )
        assertEquals(
            "time_ms,x,y,confidence,frame_width,frame_height\n" +
                "0,540.0,480.0,0.912,1080,1920\n" +
                "133,810.0,960.0,0.500,1080,1920\n",
            TrajectoryFiles.csv(trajectory)
        )
    }

    @Test
    fun `a trajectory without points is only the header`() {
        val csv = TrajectoryFiles.csv(Trajectory(emptyList(), 1080, 1920))
        assertEquals(TrajectoryFiles.CSV_HEADER + "\n", csv)
        assertTrue(TrajectoryFiles.MIN_POINTS >= 2)
    }
}
