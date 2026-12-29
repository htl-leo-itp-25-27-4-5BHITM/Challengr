package com.challengrapp.challengr.map

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Eigener Standort über Fused Location (genau, alle 2 s bzw. ab 2 m Bewegung) – wie iOS `LocationHelper`. */
object LocationTracker {
    private fun isFresh(location: Location) =
        SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos < 120_000_000_000L

    /** Standort-Schalter des Handys */
    fun isOn(context: Context) = LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))

    /** Nur aufrufen, wenn die Standort-Berechtigung erteilt ist. */
    @SuppressLint("MissingPermission")
    fun updates(context: Context, intervalMs: Long = 2_000, minMeters: Float = 2f): Flow<Location> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, intervalMs)
            .setMinUpdateDistanceMeters(minMeters)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }
        // Der letzte bekannte Punkt kann Stunden alt sein: Dann stünde man für andere kurz am falschen Ort
        client.lastLocation.addOnSuccessListener { it?.takeIf(::isFresh)?.let { loc -> trySend(loc) } }
        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
        awaitClose { client.removeLocationUpdates(callback) }
    }
}
