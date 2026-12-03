package com.premraj.safeshake.sensor

import kotlin.math.sqrt

data class ShakeSample(
    val linearAcceleration: Float,
    val peakDetected: Boolean,
)

class ShakeDetector(
    private val sensitivityProvider: () -> Sensitivity,
) {
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var gravityInitialized = false
    private var lastPeakAtMs = Long.MIN_VALUE
    private var readyForPeak = true

    fun process(timestampNanos: Long, x: Float, y: Float, z: Float): ShakeSample {
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return ShakeSample(0f, false)
        val timestampMs = timestampNanos / NANOS_PER_MILLISECOND

        if (!gravityInitialized) {
            gravityX = x
            gravityY = y
            gravityZ = z
            gravityInitialized = true
            return ShakeSample(0f, peakDetected = false)
        }

        gravityX = GRAVITY_ALPHA * gravityX + (1f - GRAVITY_ALPHA) * x
        gravityY = GRAVITY_ALPHA * gravityY + (1f - GRAVITY_ALPHA) * y
        gravityZ = GRAVITY_ALPHA * gravityZ + (1f - GRAVITY_ALPHA) * z

        val linearX = x - gravityX
        val linearY = y - gravityY
        val linearZ = z - gravityZ
        val magnitude = sqrt(linearX * linearX + linearY * linearY + linearZ * linearZ)

        val threshold = sensitivityProvider().thresholdMps2
        // Require a valley before another peak; a sustained acceleration is one movement.
        if (magnitude < threshold * 0.55f) readyForPeak = true
        val enoughSpacing = lastPeakAtMs == Long.MIN_VALUE || timestampMs - lastPeakAtMs >= MIN_PEAK_SPACING_MS
        val peak = magnitude >= threshold && enoughSpacing && readyForPeak

        if (!peak) {
            return ShakeSample(magnitude, peakDetected = false)
        }

        lastPeakAtMs = timestampMs
        readyForPeak = false
        return ShakeSample(linearAcceleration = magnitude, peakDetected = true)
    }

    fun reset() {
        gravityInitialized = false
        gravityX = 0f
        gravityY = 0f
        gravityZ = 0f
        lastPeakAtMs = Long.MIN_VALUE
        readyForPeak = true
    }

    internal companion object {
        const val MIN_PEAK_SPACING_MS = 220L
        const val GRAVITY_ALPHA = 0.82f
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
