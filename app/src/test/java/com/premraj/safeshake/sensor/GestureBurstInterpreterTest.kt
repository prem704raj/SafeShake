package com.premraj.safeshake.sensor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureBurstInterpreterTest {
    @Test
    fun `two shake burst resolves to flashlight after idle gap`() {
        val interpreter = GestureBurstInterpreter()

        assertNull(interpreter.recordPeak(1_000L))
        assertNull(interpreter.recordPeak(1_350L))
        assertNull(interpreter.resolveIdle(1_900L))
        assertEquals(GestureAction.FLASHLIGHT, interpreter.resolveIdle(2_100L))
    }

    @Test
    fun `five shake burst resolves to sos without flashlight`() {
        val interpreter = GestureBurstInterpreter()
        val actions = listOf(
            interpreter.recordPeak(1_000L),
            interpreter.recordPeak(1_350L),
            interpreter.recordPeak(1_700L),
            interpreter.recordPeak(2_050L),
            interpreter.recordPeak(2_400L),
        )

        assertEquals(listOf(null, null, null, null, GestureAction.SOS), actions)
        assertNull(interpreter.resolveIdle(3_500L))
    }

    @Test
    fun `three shake burst performs no action`() {
        val interpreter = GestureBurstInterpreter()

        interpreter.recordPeak(1_000L)
        interpreter.recordPeak(1_350L)
        interpreter.recordPeak(1_700L)

        assertNull(interpreter.resolveIdle(2_500L))
    }

    @Test
    fun `sos cooldown ignores immediate new burst`() {
        val interpreter = GestureBurstInterpreter()
        interpreter.recordPeak(1_000L)
        interpreter.recordPeak(1_300L)
        interpreter.recordPeak(1_600L)
        interpreter.recordPeak(1_900L)
        assertEquals(GestureAction.SOS, interpreter.recordPeak(2_200L))

        assertNull(interpreter.recordPeak(2_600L))
        assertNull(interpreter.recordPeak(2_900L))
        assertNull(interpreter.resolveIdle(3_800L))
    }
}
