package com.challengrapp.challengr.battle

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.challengrapp.challengr.logic.GeoPoint
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** Kompass und Beschleunigung. Gemessen wird nur, solange jemand den Flow sammelt; beides braucht keine Berechtigung. */
object MotionSensors {
    class Acceleration(val timeNs: Long, val x: Double, val y: Double, val z: Double)

    private fun manager(context: Context) = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

    /** Beide Sensoren brauchen ein Magnetfeld-Messgerät, das manche Handys nicht haben. */
    private fun compassSensor(manager: SensorManager): Sensor? {
        if (manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) == null) return null
        return manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: manager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    }

    fun hasCompass(context: Context): Boolean = compassSensor(manager(context)) != null

    /** Wohin die Oberkante des Handys zeigt: 0–360°, 0 = geografischer Norden (wie iOS `trueHeading`). */
    fun heading(context: Context, at: GeoPoint): Flow<Double> {
        // Der Kompass zeigt zum magnetischen Nordpol; in Österreich sind das rund 5° Unterschied
        val declination = GeomagneticField(at.latitude.toFloat(), at.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        val rotation = FloatArray(9)
        val angles = FloatArray(3)
        return events(context, SensorManager.SENSOR_DELAY_GAME, ::compassSensor) { event ->
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            SensorManager.getOrientation(rotation, angles)
            (Math.toDegrees(angles[0].toDouble()) + declination + 720) % 360
        }.conflate()
    }

    /** Etwa 100-mal pro Sekunde, mit Schwerkraft. */
    fun acceleration(context: Context): Flow<Acceleration> =
        events(context, 10_000, { it.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }) {
            Acceleration(it.timestamp, it.values[0].toDouble(), it.values[1].toDouble(), it.values[2].toDouble())
        }.buffer(Channel.UNLIMITED)

    private fun <T : Any> events(context: Context, rate: Int, pick: (SensorManager) -> Sensor?, read: (SensorEvent) -> T): Flow<T> = callbackFlow {
        val manager = manager(context)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { trySend(read(event)) }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
        }
        pick(manager)?.let { manager.registerListener(listener, it, rate) }
        awaitClose { manager.unregisterListener(listener) }
    }
}
