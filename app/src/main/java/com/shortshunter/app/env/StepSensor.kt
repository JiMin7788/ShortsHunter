package com.shortshunter.app.env

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.shortshunter.app.alert.StepPort

/**
 * [StepPort] backed by [Sensor.TYPE_STEP_DETECTOR]. Listener runs on the main looper.
 * [start] replaces the callback if already started; [stop] is idempotent.
 */
class StepSensor(private val context: Context) : StepPort {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager?
    private val handler = Handler(Looper.getMainLooper())
    private var callback: (() -> Unit)? = null
    private var registered = false

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_STEP_DETECTOR) callback?.invoke()
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }

    /** True if ACTIVITY_RECOGNITION (API 29+) is granted and a step detector exists. Does not register. */
    override fun isAvailable(): Boolean = availableSensor() != null

    /** @return false if ACTIVITY_RECOGNITION (API 29+) is not granted or no step detector exists. */
    override fun start(onStep: () -> Unit): Boolean {
        if (registered) {
            callback = onStep
            return true
        }
        val sm = sensorManager ?: return false
        val sensor = availableSensor() ?: return false
        callback = onStep
        registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, handler)
        if (!registered) callback = null
        return registered
    }

    /** Unregisters the listener; no-op if not started. */
    override fun stop() {
        if (!registered) return
        registered = false
        callback = null
        sensorManager?.unregisterListener(listener)
    }

    /** Shared check for [isAvailable] and [start]: permission (API 29+) then step detector lookup. */
    private fun availableSensor(): Sensor? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) return null
        return sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    }
}
