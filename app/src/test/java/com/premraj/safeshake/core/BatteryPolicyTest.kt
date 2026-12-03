package com.premraj.safeshake.core

import org.junit.Assert.*
import org.junit.Test

class BatteryPolicyTest {
    @Test fun `missing or invalid battery readings remain unknown`() {
        assertNull(BatteryPolicy.percent(-1, 100)); assertNull(BatteryPolicy.percent(20, 0)); assertNull(BatteryPolicy.percent(101, 100))
    }
    @Test fun `scaled battery readings and warning boundary work`() {
        assertEquals(15, BatteryPolicy.percent(30, 200)); assertTrue(BatteryPolicy.low(15, false))
        assertFalse(BatteryPolicy.low(16, false)); assertFalse(BatteryPolicy.low(null, false)); assertFalse(BatteryPolicy.low(5, true))
    }
}
