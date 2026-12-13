package id.geocam.tm3.location

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs

/**
 * Lightweight compass heading tracker using the fused rotation vector sensor.
 * Compensates for portrait/landscape device orientation and emits smoothed azimuth in [0, 360).
 */
class CompassTracker(context: Context) {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private var listener: SensorEventListener? = null
    private val rotationMatrix = FloatArray(9)
    private val remappedMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var lastAzimuth: Float? = null

    @Volatile
    private var deviceRotation: Float = 0f

    val isAvailable: Boolean get() = rotationSensor != null

    /** Keeps heading accurate when the phone is rotated to landscape (-90 / 90) or inverted (180). */
    fun setDeviceRotation(hudRotationDegrees: Float) {
        deviceRotation = hudRotationDegrees
    }

    fun start(onUpdate: (Float) -> Unit) {
        stop()
        val sensor = rotationSensor ?: return
        val sensorListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                // Remap axes to match the rear camera's forward viewing direction for current hold angle.
                val (axisX, axisY) = when (deviceRotation) {
                    -90f -> SensorManager.AXIS_Z to SensorManager.AXIS_MINUS_X
                    90f -> SensorManager.AXIS_MINUS_Z to SensorManager.AXIS_X
                    180f -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Z
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Z
                }
                SensorManager.remapCoordinateSystem(rotationMatrix, axisX, axisY, remappedMatrix)
                SensorManager.getOrientation(remappedMatrix, orientation)
                val rawDeg = ((Math.toDegrees(orientation[0].toDouble()).toFloat()) + 360f) % 360f
                val smoothed = smoothAngle(lastAzimuth, rawDeg)
                if (lastAzimuth == null || shortestDelta(lastAzimuth!!, smoothed) >= 1.5f) {
                    lastAzimuth = smoothed
                    onUpdate(smoothed)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        listener = sensorListener
        manager?.registerListener(sensorListener, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop() {
        listener?.let { manager?.unregisterListener(it) }
        listener = null
        lastAzimuth = null
    }

    private fun smoothAngle(previous: Float?, target: Float): Float {
        if (previous == null) return target
        var diff = target - previous
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return ((previous + diff * 0.25f) + 360f) % 360f
    }

    private fun shortestDelta(a: Float, b: Float): Float {
        var diff = abs(a - b) % 360f
        if (diff > 180f) diff = 360f - diff
        return diff
    }
}
