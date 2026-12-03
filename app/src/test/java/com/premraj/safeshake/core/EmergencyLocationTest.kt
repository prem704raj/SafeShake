package com.premraj.safeshake.core

import org.junit.Assert.assertEquals
import org.junit.Test

class EmergencyLocationTest {
    @Test
    fun `maps link contains exact latitude and longitude`() {
        val location = EmergencyLocation(
            latitude = 25.5788,
            longitude = 91.8933,
            accuracyMeters = 12f,
            timestampEpochMs = 1L,
            fromFallback = false,
        )

        assertEquals("https://maps.google.com/?q=25.5788,91.8933", location.mapsLink())
    }
}
