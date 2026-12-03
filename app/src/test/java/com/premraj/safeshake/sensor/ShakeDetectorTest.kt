package com.premraj.safeshake.sensor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShakeDetectorTest {
    @Test
    fun `strong separated acceleration peaks are detected`() {
        val detector = ShakeDetector { Sensitivity.NORMAL }
        detector.process(nanos(0), 0f, 0f, 9.81f)

        val first = detector.process(nanos(300), 12f, 0f, 9.81f)
        val tooSoon = detector.process(nanos(400), -12f, 0f, 9.81f)
        detector.process(nanos(500), 0f, 0f, 9.81f) // A real shake crosses a low-acceleration valley.
        val second = detector.process(nanos(650), -12f, 0f, 9.81f)

        assertTrue(first.peakDetected)
        assertFalse(tooSoon.peakDetected)
        assertTrue(second.peakDetected)
    }

    @Test
    fun `sustained acceleration is not counted as multiple shakes`() {
        val detector = ShakeDetector { Sensitivity.NORMAL }
        detector.process(nanos(0), 0f, 0f, 9.81f)
        var peaks = 0
        for (time in 300L..3000L step 20L) if (detector.process(nanos(time), 18f, 0f, 9.81f).peakDetected) peaks++
        org.junit.Assert.assertEquals(1, peaks)
    }

    @Test
    fun `invalid sensor sample does not poison subsequent detection`() {
        val detector = ShakeDetector { Sensitivity.NORMAL }
        assertFalse(detector.process(nanos(0), Float.NaN, 0f, 9.81f).peakDetected)
        detector.process(nanos(100), 0f, 0f, 9.81f)
        assertTrue(detector.process(nanos(400), 12f, 0f, 9.81f).peakDetected)
    }

    @Test
    fun `small movement stays below normal threshold`() {
        val detector = ShakeDetector { Sensitivity.NORMAL }
        detector.process(nanos(0), 0f, 0f, 9.81f)

        val sample = detector.process(nanos(300), 1.5f, 0.5f, 9.81f)

        assertFalse(sample.peakDetected)
    }

    private fun nanos(milliseconds: Long): Long = milliseconds * 1_000_000L
}
