package org.smartiscan.compass

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Choreographer

internal class CompassSensors(
    private val manager: SensorManager,
    private val render: (Heading) -> Unit,
    private val accuracy: (Boolean) -> Unit
) : SensorEventListener, Choreographer.FrameCallback {
    private val clock = Choreographer.getInstance()
    private val heading = Heading()
    private val basis = FloatArray(9)
    private val angles = FloatArray(3)
    private val gravity = FloatArray(3)
    private val field = FloatArray(3)
    private var haveGravity = false
    private var haveField = false
    private var activeType = 0
    private var posted = false
    private var magneticStatus = -1

    private fun listen(type: Int, delay: Int = SensorManager.SENSOR_DELAY_GAME): Boolean {
        val device = manager.getDefaultSensor(type) ?: return false
        return manager.registerListener(this, device, delay)
    }

    fun start() {
        activeType = when {
            listen(Sensor.TYPE_ROTATION_VECTOR) -> {
                // A16 assigns HIGH to rotation vectors. Only the magnetic field carries HAL accuracy.
                listen(Sensor.TYPE_MAGNETIC_FIELD, SensorManager.SENSOR_DELAY_NORMAL)
                Sensor.TYPE_ROTATION_VECTOR
            }
            listen(Sensor.TYPE_ACCELEROMETER) && listen(Sensor.TYPE_MAGNETIC_FIELD) -> Sensor.TYPE_MAGNETIC_FIELD
            else -> { manager.unregisterListener(this); 0 }
        }
    }

    fun stop() {
        activeType = 0
        magneticStatus = -1
        manager.unregisterListener(this)
        clock.removeFrameCallback(this)
        haveGravity = false
        haveField = false
        posted = false
        heading.reset()
    }

    override fun onAccuracyChanged(sensor: Sensor, status: Int) {
        if (activeType == 0 || sensor.type != Sensor.TYPE_MAGNETIC_FIELD || status < 0) return
        if (magneticStatus == status) return
        magneticStatus = status
        accuracy(status < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)
    }

    override fun onSensorChanged(event: SensorEvent) {
        // UNRELIABLE is zero, also the initial value of the framework accuracy cache.
        if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD && magneticStatus < 0) {
            onAccuracyChanged(event.sensor, event.accuracy)
        }
        when (activeType) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                if (event.sensor.type != activeType) return
                SensorManager.getRotationMatrixFromVector(basis, event.values)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                when (event.sensor.type) {
                    Sensor.TYPE_ACCELEROMETER -> { event.values.copyInto(gravity, endIndex = 3); haveGravity = true }
                    Sensor.TYPE_MAGNETIC_FIELD -> { event.values.copyInto(field, endIndex = 3); haveField = true }
                    else -> return
                }
                if (!haveGravity || !haveField || !SensorManager.getRotationMatrix(basis, null, gravity, field)) return
            }
            else -> return
        }
        SensorManager.getOrientation(basis, angles)
        val azimuth = Math.toDegrees(angles[0].toDouble()).toFloat()
        if (heading.sample(azimuth, event.timestamp) && !posted) {
            posted = true
            clock.postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        posted = heading.frame(frameTimeNanos)
        render(heading)
        if (posted) clock.postFrameCallback(this)
    }
}
