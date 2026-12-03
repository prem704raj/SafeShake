package com.premraj.safeshake.emergency

import com.premraj.safeshake.core.EmergencyLocation
import com.premraj.safeshake.core.LocationFreshness
import org.junit.Assert.*
import org.junit.Test

class Phase3PolicyTest {
    @Test fun staleAndFutureLocationMustBeRejected() {
        assertTrue(LocationFreshness.usable(899_999L, 900_000L))
        assertFalse(LocationFreshness.usable(900_001L, 900_000L))
        assertFalse(LocationFreshness.usable(-1L, 900_000L))
    }
    @Test fun missingLocationStillBuildsUsefulAlert() {
        val message = EmergencyMessage.build(null)
        assertTrue(message.contains("Please check on me"))
        assertTrue(message.contains("Current location unavailable"))
        assertFalse(message.contains("maps.google.com"))
    }
    @Test fun cachedLocationIsLabelledAndTimedInsteadOfClaimedCurrent() {
        val fix = EmergencyLocation(-12.0, 77.2, 180f, 0L, true)
        val message = EmergencyMessage.build(fix)
        assertTrue(message.contains("Last known"))
        assertTrue(message.contains("1970-01-01T00:00:00Z"))
        assertTrue(message.contains("accuracy about 180 m"))
        assertTrue(message.contains(fix.mapsLink()))
    }
    @Test fun unconfirmedSmsIsNotReportedAsDelivered() {
        val summary = AlertDeliveryResult(sentCount = 1, failedCount = 1, unknownCount = 3).summary()
        assertTrue(summary.contains("1 phone-confirmed sent"))
        assertTrue(summary.contains("3 unconfirmed"))
        assertTrue(summary.contains("Recipient receipt is not confirmed"))
    }
}
