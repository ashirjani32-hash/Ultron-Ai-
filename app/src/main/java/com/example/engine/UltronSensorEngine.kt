package com.example.engine

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.sqrt

class UltronSensorEngine(context: Context) : SensorEventListener {
    private val sensorManager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val proximitySensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    private val accelSensor: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    var airWaveWakeEnabled: Boolean = false
        private set
    var motionSentryEnabled: Boolean = false
        private set

    private var onAirWaveWake: (() -> Unit)? = null
    private var onMotionAlert: ((Float) -> Unit)? = null

    private var lastWaveNearMs = 0L
    private var waveTriggerCooldownMs = 0L
    private var lastGravityMag = SensorManager.GRAVITY_EARTH
    private var motionCooldownMs = 0L

    fun setCallbacks(
        onAirWave: () -> Unit,
        onMotion: (Float) -> Unit
    ) {
        onAirWaveWake = onAirWave
        onMotionAlert = onMotion
    }

    fun updateModes(airWave: Boolean, motionSentry: Boolean) {
        airWaveWakeEnabled = airWave
        motionSentryEnabled = motionSentry
        sensorManager.unregisterListener(this)
        if (airWave && proximitySensor != null) {
            sensorManager.registerListener(this, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        }
        if (motionSentry && accelSensor != null) {
            sensorManager.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        val now = System.currentTimeMillis()
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                if (!airWaveWakeEnabled) return
                val maxRange = event.sensor.maximumRange
                val dist = event.values.firstOrNull() ?: return
                val isNear = dist < maxRange && dist < 5f
                if (isNear) {
                    lastWaveNearMs = now
                } else if (lastWaveNearMs > 0L && (now - lastWaveNearMs) in 60L..850L) {
                    lastWaveNearMs = 0L
                    if (now - waveTriggerCooldownMs > 2200L) {
                        waveTriggerCooldownMs = now
                        onAirWaveWake?.invoke()
                    }
                }
            }

            Sensor.TYPE_ACCELEROMETER -> {
                if (!motionSentryEnabled) return
                val x = event.values[0]
                val y = event.values[1]
                val z = event.values[2]
                val mag = sqrt(x * x + y * y + z * z)
                val delta = abs(mag - lastGravityMag)
                lastGravityMag = lastGravityMag * 0.85f + mag * 0.15f
                if (delta > 3.2f && (now - motionCooldownMs > 6000L)) {
                    motionCooldownMs = now
                    onMotionAlert?.invoke(delta)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    fun destroy() {
        sensorManager.unregisterListener(this)
    }
}
