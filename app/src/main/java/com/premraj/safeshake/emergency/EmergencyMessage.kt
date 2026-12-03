package com.premraj.safeshake.emergency

import com.premraj.safeshake.core.EmergencyLocation

enum class SmsOutcome { SENT, FAILED, UNKNOWN }

object EmergencyMessage {
    fun build(location: EmergencyLocation?, liveLink: String? = null): String = buildString {
        append("EMERGENCY ALERT: I triggered my SafeShake safety alert. Please check on me.")
        if (location == null) append(" Current location unavailable.")
        else append(" ${location.description()}: ${location.mapsLink()}")
        if (liveLink != null) append(" Live SOS updates (requires internet; expires within 2 hours): $liveLink")
        append(" Automated SOS message.")
    }
}

data class AlertDeliveryResult(
    val sentCount: Int = 0,
    val failedCount: Int = 0,
    val unknownCount: Int = 0,
    val problem: String? = null,
) {
    fun summary(): String = problem ?: "SMS: $sentCount phone-confirmed sent, $failedCount failed, $unknownCount unconfirmed. Recipient receipt is not confirmed."
}
