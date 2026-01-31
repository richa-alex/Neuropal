package com.example.neurowear.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.util.Log
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume

/**
 * Location service for Wear OS to get GPS coordinates for emergency situations
 * Implements delivery app-style location acquisition like Android app
 */
class LocationService(private val context: Context) {
    
    private val fusedLocationClient: FusedLocationProviderClient = 
        LocationServices.getFusedLocationProviderClient(context)
    
    companion object {
        private const val TAG = "WearLocationService"
    }
    
    /**
     * Get current location for emergency purposes with aggressive strategies
     * Matches Android app implementation for consistency
     */
    suspend fun getCurrentLocation(): LocationData? {
        return try {
            if (!hasLocationPermissions()) {
                Log.w(TAG, "❌ Location permissions not granted")
                return null
            }
            
            Log.d(TAG, "🚨 EMERGENCY LOCATION REQUEST - Using delivery app strategy")
            
            // Use emergency location strategy like Android app
            val location = getEmergencyLocationWithMultipleStrategies()
            if (location != null) {
                val locationData = LocationData(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    timestamp = System.currentTimeMillis()
                )
                Log.d(TAG, "✅ Emergency location obtained: ${locationData.latitude}, ${locationData.longitude}, accuracy: ${locationData.accuracy}m")
                locationData
            } else {
                Log.w(TAG, "❌ Could not obtain emergency location")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error getting emergency location", e)
            null
        }
    }
    
    /**
     * Emergency location strategy with multiple fallbacks (like Android app)
     */
    private suspend fun getEmergencyLocationWithMultipleStrategies(): Location? {
        Log.d(TAG, "🚨 Emergency location strategy - like Zomato/Swiggy")
        
        // Strategy 1: Try immediate high-accuracy location
        Log.d(TAG, "📡 Strategy 1: Immediate high-accuracy GPS...")
        val startTime = System.currentTimeMillis()
        
        try {
            val immediateLocation = withTimeout(3000L) { // 3 second timeout for watch
                if (!hasLocationPermissions()) {
                    Log.w(TAG, "❌ Location permissions not granted")
                    return@withTimeout null
                }
                
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    null
                ).await()
            }
            
            if (immediateLocation != null && immediateLocation.accuracy <= 30f) { // Good accuracy for watch
                val endTime = System.currentTimeMillis()
                Log.d(TAG, "✅ Strategy 1 SUCCESS: High-accuracy location in ${endTime - startTime}ms")
                logLocationDetails(immediateLocation)
                return immediateLocation
            } else if (immediateLocation != null) {
                Log.d(TAG, "⚠️ Strategy 1: Got location but accuracy is poor (${immediateLocation.accuracy}m)")
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w(TAG, "⚠️ Strategy 1: Timed out after 3 seconds")
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Strategy 1 failed: ${e.message}")
        }
        
        // Strategy 2: Get last known location as immediate fallback
        Log.d(TAG, "📡 Strategy 2: Last known location fallback...")
        try {
            if (!hasLocationPermissions()) {
                Log.w(TAG, "⚠️ Strategy 2: No location permissions")
            } else {
                val lastKnownLocation = fusedLocationClient.lastLocation.await()
                if (lastKnownLocation != null) {
                    val locationAge = System.currentTimeMillis() - lastKnownLocation.time
                    Log.d(TAG, "📍 Last known location found (age: ${locationAge}ms, accuracy: ${lastKnownLocation.accuracy}m)")
                    
                    if (locationAge < 120000) { // Less than 2 minutes old (more lenient for watch)
                        Log.d(TAG, "✅ Strategy 2: Using recent last known location")
                        logLocationDetails(lastKnownLocation)
                        return lastKnownLocation
                    } else {
                        Log.w(TAG, "⚠️ Strategy 2: Last known location too old (${locationAge}ms)")
                    }
                } else {
                    Log.w(TAG, "⚠️ Strategy 2: No last known location available")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Strategy 2 failed: ${e.message}")
        }
        
        // Strategy 3: Aggressive location request with longer timeout
        Log.d(TAG, "📡 Strategy 3: Aggressive location request...")
        try {
            val aggressiveLocation = withTimeout(10000L) { // 10 second timeout
                getCurrentLocationWithPriority(Priority.PRIORITY_HIGH_ACCURACY)
            }
            
            if (aggressiveLocation != null) {
                Log.d(TAG, "✅ Strategy 3 SUCCESS: Aggressive request worked")
                logLocationDetails(aggressiveLocation)
                return aggressiveLocation
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w(TAG, "⚠️ Strategy 3: Timed out after 10 seconds")
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Strategy 3 failed: ${e.message}")
        }
        
        // Strategy 4: Network-based location as final fallback
        Log.d(TAG, "📡 Strategy 4: Network-based location fallback...")
        try {
            val networkLocation = withTimeout(5000L) { // 5 second timeout
                getCurrentLocationWithPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            }
            
            if (networkLocation != null) {
                Log.d(TAG, "✅ Strategy 4 SUCCESS: Network location obtained")
                logLocationDetails(networkLocation)
                return networkLocation
            }
        } catch (e: Exception) {
            Log.w(TAG, "⚠️ Strategy 4 failed: ${e.message}")
        }
        
        Log.e(TAG, "❌ All location strategies failed")
        return null
    }
    
    /**
     * Get current location with specific priority
     */
    private suspend fun getCurrentLocationWithPriority(priority: Int): Location? = 
        suspendCancellableCoroutine { continuation ->
            try {
                if (!hasLocationPermissions()) {
                    continuation.resume(null)
                    return@suspendCancellableCoroutine
                }
                
                val cancellationTokenSource = CancellationTokenSource()
                
                // Set up cancellation
                continuation.invokeOnCancellation {
                    cancellationTokenSource.cancel()
                }
                
                // Request current location with specified priority
                val locationRequest = CurrentLocationRequest.Builder()
                    .setPriority(priority)
                    .setMaxUpdateAgeMillis(60000) // 1 minute max age
                    .setDurationMillis(8000) // 8 seconds timeout
                    .build()
                
                fusedLocationClient.getCurrentLocation(
                    locationRequest,
                    cancellationTokenSource.token
                ).addOnSuccessListener { location ->
                    Log.d(TAG, "Location request successful: $location")
                    continuation.resume(location)
                }.addOnFailureListener { exception ->
                    Log.e(TAG, "Location request failed", exception)
                    continuation.resume(null)
                }.addOnCanceledListener {
                    Log.d(TAG, "Location request cancelled")
                    continuation.resume(null)
                }
                
            } catch (e: SecurityException) {
                Log.e(TAG, "Security exception getting location", e)
                continuation.resume(null)
            } catch (e: Exception) {
                Log.e(TAG, "Exception getting location", e)
                continuation.resume(null)
            }
        }
    
    /**
     * Log detailed location information
     */
    private fun logLocationDetails(location: Location) {
        Log.d(TAG, "📍 Location Details:")
        Log.d(TAG, "  Latitude: ${location.latitude}")
        Log.d(TAG, "  Longitude: ${location.longitude}")
        Log.d(TAG, "  Accuracy: ${location.accuracy} meters")
        Log.d(TAG, "  Provider: ${location.provider}")
        Log.d(TAG, "  Time: ${location.time}")
        if (location.hasSpeed()) Log.d(TAG, "  Speed: ${location.speed} m/s")
        if (location.hasBearing()) Log.d(TAG, "  Bearing: ${location.bearing}°")
        if (location.hasAltitude()) Log.d(TAG, "  Altitude: ${location.altitude} m")
    }
    
    /**
     * Check if location permissions are granted (enhanced like Android app)
     */
    private fun hasLocationPermissions(): Boolean {
        val fineLocationGranted = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        val coarseLocationGranted = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        Log.d(TAG, "📍 Permission check - Fine: $fineLocationGranted, Coarse: $coarseLocationGranted")
        
        // Check if location providers are enabled
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
        val hasGpsProvider = locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
        val hasNetworkProvider = locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
        
        Log.d(TAG, "📍 Provider check - GPS: $hasGpsProvider, Network: $hasNetworkProvider")
        
        return (fineLocationGranted || coarseLocationGranted) && (hasGpsProvider || hasNetworkProvider)
    }
}

/**
 * Data class for location information
 */
data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long
)