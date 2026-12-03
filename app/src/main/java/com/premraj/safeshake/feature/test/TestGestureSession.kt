package com.premraj.safeshake.feature.test

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.premraj.safeshake.sensor.Sensitivity
import com.premraj.safeshake.sensor.ShakeDetector
import com.premraj.safeshake.sensor.ShakeSample

class TestGestureSession(
    context: Context,
    private val sensitivityProvider: () -> Sensitivity,
    private val onSample: (ShakeSample) -> Unit,
) : SensorEventListener {
    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val detector = ShakeDetector(sensitivityProvider)

    fun isAvailable(): Boolean = accelerometer != null

    fun start(): Boolean {
        val sensor = accelerometer ?: return false
        detector.reset()
        return sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
        detector.reset()
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        onSample(
            detector.process(
                timestampNanos = event.timestamp,
                x = event.values[0],
                y = event.values[1],
                z = event.values[2],
            ),
        )
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
