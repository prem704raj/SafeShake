package com.premraj.safeshake.sensor

enum class GestureAction {
    FLASHLIGHT,
    SOS,
}

class GestureBurstInterpreter {
    private var firstPeakAtMs = Long.MIN_VALUE
    private var lastPeakAtMs = Long.MIN_VALUE
    private var peakCount = 0
    private var cooldownUntilMs = Long.MIN_VALUE

    fun recordPeak(timestampMs: Long): GestureAction? {
        if (timestampMs < cooldownUntilMs) return null

        val shouldStartNewBurst = firstPeakAtMs == Long.MIN_VALUE ||
            timestampMs - firstPeakAtMs > SOS_WINDOW_MS ||
            timestampMs - lastPeakAtMs > BURST_IDLE_MS

        if (shouldStartNewBurst) {
            firstPeakAtMs = timestampMs
            lastPeakAtMs = timestampMs
            peakCount = 1
            return null
        }

        lastPeakAtMs = timestampMs
        peakCount += 1

        if (peakCount >= SOS_SHAKE_COUNT && timestampMs - firstPeakAtMs <= SOS_WINDOW_MS) {
            resetBurst()
            cooldownUntilMs = timestampMs + SOS_COOLDOWN_MS
            return GestureAction.SOS
        }

        return null
    }

    fun resolveIdle(timestampMs: Long): GestureAction? {
        if (firstPeakAtMs == Long.MIN_VALUE) return null
        if (timestampMs - lastPeakAtMs < BURST_IDLE_MS) return null

        val action = if (peakCount == FLASHLIGHT_SHAKE_COUNT) GestureAction.FLASHLIGHT else null
        resetBurst()
        if (action != null) cooldownUntilMs = timestampMs + FLASHLIGHT_COOLDOWN_MS
        return action
    }

    fun reset() {
        resetBurst()
        cooldownUntilMs = Long.MIN_VALUE
    }

    private fun resetBurst() {
        firstPeakAtMs = Long.MIN_VALUE
        lastPeakAtMs = Long.MIN_VALUE
        peakCount = 0
    }

    companion object {
        const val FLASHLIGHT_SHAKE_COUNT = 2
        const val SOS_SHAKE_COUNT = 5
        const val BURST_IDLE_MS = 700L
        const val SOS_WINDOW_MS = 3_000L
        const val FLASHLIGHT_COOLDOWN_MS = 1_200L
        const val SOS_COOLDOWN_MS = 3_000L
    }
}
