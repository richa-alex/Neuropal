package com.example.neuropal

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class LocationService(
    private val context: Context,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore
) {
    private val fusedLocationClient: FusedLocationProviderClient = 
        LocationServices.getFusedLocationProviderClient(context)
    
    private val regularLocationRequest = LocationRequest.Builder(
        Priority.PRIORITY_HIGH_ACCURACY,
        5000L // 5 seconds for regular tracking
    ).apply {
        setMinUpdateIntervalMillis(2000L) // 2 seconds minimum
        setMaxUpdateDelayMillis(10000L) // 10 seconds maximum delay
        setWaitForAccurateLocation(false) // Don't wait for perfect accuracy
        setMaxUpdateAgeMillis(30000L) // Accept locations up to 30 seconds old
        setMinUpdateDistanceMeters(1f) // Update if moved 1 meter
        setGranularity(Granularity.GRANULARITY_FINE) // Fine granularity
    }.build()

    private val emergencyLocationRequest = LocationRequest.Builder(
        Priority.PRIORITY_HIGH_ACCURACY,
        250L // 0.25 seconds - very aggressive like delivery apps
    ).apply {
        setMinUpdateIntervalMillis(100L) // 0.1 seconds minimum - ultra aggressive
        setMaxUpdateDelayMillis(500L) // 0.5 second maximum delay
        setWaitForAccurateLocation(false) // Don't wait for high accuracy in emergency
        setMaxUpdateAgeMillis(10000L) // Accept locations up to 10 seconds old
        setMinUpdateDistanceMeters(0f) // Accept any distance change
        setGranularity(Granularity.GRANULARITY_FINE) // Finest granularity
        setPriority(Priority.PRIORITY_HIGH_ACCURACY) // Explicit high accuracy
    }.build()
    
    private val locationRequest = regularLocationRequest

    private var locationCallback: LocationCallback? = null
    private var isTrackingEnabled = false

    fun hasLocationPermission(): Boolean {
        val fineLocationGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        val coarseLocationGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        // For Android 12+, check if we have precise location
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            Log.d("LocationService", "📍 Android 12+ detected - checking precise location permission")
            
            // Check if location manager indicates precise location
            val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            val hasGpsProvider = locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)
            val hasNetworkProvider = locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)
            
            Log.d("LocationService", "📍 GPS provider enabled: $hasGpsProvider")
            Log.d("LocationService", "📍 Network provider enabled: $hasNetworkProvider")
            
            return fineLocationGranted && (hasGpsProvider || hasNetworkProvider)
        }
        
        return fineLocationGranted || coarseLocationGranted
    }

    suspend fun sendEmergencyLocation(): Boolean {
        Log.d("LocationService", "=== EMERGENCY TRIGGER STARTED ===")
        
        if (!hasLocationPermission()) {
            Log.e("LocationService", "❌ Location permission not granted - cannot send emergency location")
            return false
        }
        Log.d("LocationService", "✅ Location permission granted")

        return try {
            val userId = auth.currentUser?.uid
            if (userId == null) {
                Log.e("LocationService", "❌ No authenticated user - cannot send emergency")
                return false
            }
            Log.d("LocationService", "✅ User authenticated: $userId")
            
            // Play emergency sound
            Log.d("LocationService", "🔊 Emergency sound disabled")
            // playEmergencySound() // Commented out - no sound needed
            
            Log.d("LocationService", "📍 Attempting to get GPS location for emergency...")
            val timestamp = System.currentTimeMillis()
            Log.d("LocationService", "⏰ Emergency timestamp: $timestamp")
            
            // Create emergency record (matching Wear app implementation)
            val emergencyData = mapOf(
                "userId" to userId,
                "triggeredAt" to timestamp,
                "triggeredFrom" to "android",
                "emergencyType" to "manual_trigger",
                "status" to "active"
            )
            
            Log.d("LocationService", "💾 Creating emergency record in 'emergencies' collection...")
            Log.d("LocationService", "Emergency data: $emergencyData")
            
             db.collection("emergencies").add(emergencyData).await()
            Log.d("LocationService", "✅ Emergency record created successfully")
            
            // Get current location with high priority
            if (!hasLocationPermission()) {
                Log.w("LocationService", "❌ Location permissions not granted for emergency location")
                return false
            }
            
            val location = getCurrentLocation(true)
            if (location != null) {
                Log.d("LocationService", "✅ GPS location obtained successfully!")
                Log.d("LocationService", "📍 Latitude: ${location.latitude}")
                Log.d("LocationService", "📍 Longitude: ${location.longitude}")
                Log.d("LocationService", "📍 Accuracy: ${location.accuracy} meters")
                Log.d("LocationService", "📍 Has speed: ${location.hasSpeed()}")
                Log.d("LocationService", "📍 Has bearing: ${location.hasBearing()}")
                Log.d("LocationService", "📍 Has altitude: ${location.hasAltitude()}")
                
                // Create location record with GPS coordinates (matching Wear app)
                val locationData = mapOf(
                    "userId" to userId,
                    "latitude" to location.latitude,
                    "longitude" to location.longitude,
                    "accuracy" to location.accuracy,
                    "timestamp" to timestamp,
                    "emergency" to true,
                    "source" to "android",
                    "speed" to if (location.hasSpeed()) location.speed else null,
                    "bearing" to if (location.hasBearing()) location.bearing else null,
                    "altitude" to if (location.hasAltitude()) location.altitude else null,
                    "gpsTimestamp" to System.currentTimeMillis()
                )
                
                Log.d("LocationService", "💾 Saving location data to 'locations' collection...")
                Log.d("LocationService", "Location data: $locationData")
                
                // Use userId as document ID to update the same document
                db.collection("locations").document(userId).set(locationData).await()
                
                Log.d("LocationService", "✅ Emergency location data saved successfully!")
                Log.d("LocationService", "=== EMERGENCY TRIGGER COMPLETED WITH GPS ===")
                true
            } else {
                Log.w("LocationService", "⚠️ Could not obtain GPS location")
                
                // Create basic emergency record even without GPS
                val locationData = mapOf(
                    "userId" to userId,
                    "emergency" to true,
                    "timestamp" to timestamp,
                    "source" to "android"
                )
                
                Log.d("LocationService", "💾 Saving basic emergency record without GPS...")
                Log.d("LocationService", "Basic location data: $locationData")
                
                db.collection("locations").document(userId).set(locationData).await()
                Log.w("LocationService", "⚠️ Emergency triggered without GPS location")
                Log.d("LocationService", "=== EMERGENCY TRIGGER COMPLETED WITHOUT GPS ===")
                true
            }
        } catch (e: Exception) {
            Log.e("LocationService", "❌ EMERGENCY TRIGGER FAILED: ${e.message}", e)
            Log.e("LocationService", "Exception details: ${e.javaClass.simpleName}")
            Log.d("LocationService", "=== EMERGENCY TRIGGER FAILED ===")
            false
        }
    }

    private fun playEmergencySound() {
        try {
            val toneGenerator = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            // Play emergency tone for 3 seconds
            toneGenerator.startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 3000)
            
            // Also try to play at maximum volume
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val originalVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)
            
            // Restore original volume after 5 seconds
            android.os.Handler(Looper.getMainLooper()).postDelayed({
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, originalVolume, 0)
                toneGenerator.release()
            }, 5000)
            
        } catch (e: Exception) {
            Log.e("LocationService", "Error playing emergency sound: ${e.message}", e)
        }
    }

    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    suspend fun getCurrentLocation(isEmergency: Boolean = false): Location? {
        Log.d("LocationService", "--- GPS LOCATION REQUEST START ---")
        Log.d("LocationService", "Emergency mode: $isEmergency")
        
        if (!hasLocationPermission()) {
            Log.e("LocationService", "❌ No location permission for GPS request")
            return null
        }
        Log.d("LocationService", "✅ Location permission confirmed")

        return try {
            if (isEmergency) {
                Log.d("LocationService", "🚨 EMERGENCY MODE: Using delivery app-style location strategy")
                return getEmergencyLocationWithMultipleStrategies()
            } else {
                Log.d("LocationService", "📍 REGULAR MODE: Using standard location request")
                return getRegularLocation()
            }
        } catch (e: Exception) {
            Log.e("LocationService", "❌ GPS location request failed: ${e.message}", e)
            Log.e("LocationService", "Exception type: ${e.javaClass.simpleName}")
            Log.d("LocationService", "--- GPS LOCATION REQUEST FAILED (EXCEPTION) ---")
            null
        }
    }
    
    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private suspend fun getEmergencyLocationWithMultipleStrategies(): Location? {
        Log.d("LocationService", "🚨 Emergency location strategy - like Zomato/Swiggy")
        
        // Strategy 1: Try to get immediate high-accuracy location
        Log.d("LocationService", "📡 Strategy 1: Immediate high-accuracy GPS...")
        val startTime = System.currentTimeMillis()
        
        try {
            val immediateLocation = kotlinx.coroutines.withTimeout(2000L) { // 2 second timeout
                if (!hasLocationPermission()) {
                    Log.w("LocationService", "❌ Location permissions not granted")
                    return@withTimeout null
                }
                
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    null
                ).await()
            }
            
            if (immediateLocation != null && immediateLocation.accuracy <= 20f) { // Good accuracy
                val endTime = System.currentTimeMillis()
                Log.d("LocationService", "✅ Strategy 1 SUCCESS: High-accuracy location in ${endTime - startTime}ms")
                logLocationDetails(immediateLocation)
                return immediateLocation
            } else if (immediateLocation != null) {
                Log.d("LocationService", "⚠️ Strategy 1: Got location but accuracy is poor (${immediateLocation.accuracy}m)")
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w("LocationService", "⚠️ Strategy 1: Timed out after 2 seconds")
        }
        
        // Strategy 2: Get last known location as immediate fallback
        Log.d("LocationService", "📡 Strategy 2: Last known location fallback...")
        try {
            if (!hasLocationPermission()) {
                Log.w("LocationService", "⚠️ Strategy 2: No location permissions")
            } else {
                val lastKnownLocation = fusedLocationClient.lastLocation.await()
                if (lastKnownLocation != null) {
                    val locationAge = System.currentTimeMillis() - lastKnownLocation.time
                    Log.d("LocationService", "📍 Last known location found (age: ${locationAge}ms, accuracy: ${lastKnownLocation.accuracy}m)")
                    
                    if (locationAge < 60000) { // Less than 1 minute old
                        Log.d("LocationService", "✅ Strategy 2: Using recent last known location")
                        logLocationDetails(lastKnownLocation)
                        
                        // Continue trying to get better location in background
                        startBackgroundLocationImprovement()
                        return lastKnownLocation
                    } else {
                        Log.w("LocationService", "⚠️ Strategy 2: Last known location too old (${locationAge}ms)")
                    }
                } else {
                    Log.w("LocationService", "⚠️ Strategy 2: No last known location available")
                }
            }
        } catch (e: Exception) {
            Log.w("LocationService", "⚠️ Strategy 2 failed: ${e.message}")
        }
        
        // Strategy 3: Aggressive location request with longer timeout
        Log.d("LocationService", "📡 Strategy 3: Aggressive location request (like delivery apps)...")
        try {
            val aggressiveLocation = kotlinx.coroutines.withTimeout(8000L) { // 8 second timeout
                if (!hasLocationPermission()) {
                    Log.w("LocationService", "❌ Location permissions not granted")
                    return@withTimeout null
                }
                
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    null
                ).await()
            }
            
            if (aggressiveLocation != null) {
                val endTime = System.currentTimeMillis()
                Log.d("LocationService", "✅ Strategy 3 SUCCESS: Got location in ${endTime - startTime}ms")
                logLocationDetails(aggressiveLocation)
                return aggressiveLocation
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w("LocationService", "⚠️ Strategy 3: Timed out after 8 seconds")
        }
        
        // Strategy 4: Try network-based location as final fallback
        Log.d("LocationService", "📡 Strategy 4: Network-based location fallback...")
        try {
            val networkLocation = kotlinx.coroutines.withTimeout(3000L) { // 3 second timeout
                if (!hasLocationPermission()) {
                    Log.w("LocationService", "❌ Location permissions not granted")
                    return@withTimeout null
                }
                
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY, // Network-based
                    null
                ).await()
            }
            
            if (networkLocation != null) {
                Log.d("LocationService", "✅ Strategy 4 SUCCESS: Network-based location")
                logLocationDetails(networkLocation)
                return networkLocation
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.w("LocationService", "⚠️ Strategy 4: Network location timed out")
        }
        
        Log.e("LocationService", "❌ ALL STRATEGIES FAILED: No location available")
        return null
    }
    
    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private suspend fun getRegularLocation(): Location? {
        val startTime = System.currentTimeMillis()
        
        if (!hasLocationPermission()) {
            Log.w("LocationService", "❌ Location permissions not granted for regular location")
            return null
        }
        
        val location = fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            null
        ).await()
        
        val endTime = System.currentTimeMillis()
        
        if (location != null) {
            Log.d("LocationService", "✅ Regular location acquired in ${endTime - startTime}ms")
            logLocationDetails(location)
        } else {
            Log.w("LocationService", "⚠️ Regular location request returned null after ${endTime - startTime}ms")
        }
        
        return location
    }
    
    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    private fun startBackgroundLocationImprovement() {
        Log.d("LocationService", "🔄 Starting background location improvement...")
        
        val improvementCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    Log.d("LocationService", "🔄 Background location improvement: accuracy ${location.accuracy}m")
                    
                    // If we get a significantly better location, update the emergency record
                    if (location.accuracy <= 10f) { // Very good accuracy
                        Log.d("LocationService", "✅ Got improved location, updating emergency record...")
                        CoroutineScope(Dispatchers.IO).launch {
                            updateEmergencyLocationInBackground(location)
                        }
                        
                        // Stop the improvement callback
                        fusedLocationClient.removeLocationUpdates(this)
                    }
                }
            }
        }
        
        try {
            fusedLocationClient.requestLocationUpdates(
                emergencyLocationRequest,
                improvementCallback,
                Looper.getMainLooper()
            )
            
            // Stop trying after 30 seconds
            android.os.Handler(Looper.getMainLooper()).postDelayed({
                fusedLocationClient.removeLocationUpdates(improvementCallback)
                Log.d("LocationService", "🔄 Background location improvement stopped")
            }, 30000)
            
        } catch (e: SecurityException) {
            Log.e("LocationService", "❌ Security exception in background improvement: ${e.message}")
        }
    }
    
    private suspend fun updateEmergencyLocationInBackground(location: Location) {
        try {
            val userId = auth.currentUser?.uid ?: return
            val timestamp = System.currentTimeMillis()
            
            val locationUpdate = mapOf(
                "latitude" to location.latitude,
                "longitude" to location.longitude,
                "accuracy" to location.accuracy,
                "gpsTimestamp" to timestamp,
                "improvedLocation" to true,
                "speed" to if (location.hasSpeed()) location.speed else null,
                "bearing" to if (location.hasBearing()) location.bearing else null,
                "altitude" to if (location.hasAltitude()) location.altitude else null
            )
            
            db.collection("locations").document(userId).update(locationUpdate).await()
            Log.d("LocationService", "✅ Emergency location improved in background")
            
        } catch (e: Exception) {
            Log.e("LocationService", "❌ Failed to update improved location: ${e.message}")
        }
    }
    
    private fun logLocationDetails(location: Location) {
        Log.d("LocationService", "📍 Location details:")
        Log.d("LocationService", "   - Latitude: ${location.latitude}")
        Log.d("LocationService", "   - Longitude: ${location.longitude}")
        Log.d("LocationService", "   - Accuracy: ${location.accuracy}m")
        Log.d("LocationService", "   - Provider: ${location.provider}")
        Log.d("LocationService", "   - Time: ${location.time}")
        Log.d("LocationService", "   - Age: ${System.currentTimeMillis() - location.time}ms")
        Log.d("LocationService", "   - Speed available: ${location.hasSpeed()}")
        if (location.hasSpeed()) {
            Log.d("LocationService", "   - Speed: ${location.speed} m/s")
        }
        Log.d("LocationService", "   - Bearing available: ${location.hasBearing()}")
        if (location.hasBearing()) {
            Log.d("LocationService", "   - Bearing: ${location.bearing}°")
        }
        Log.d("LocationService", "   - Altitude available: ${location.hasAltitude()}")
        if (location.hasAltitude()) {
            Log.d("LocationService", "   - Altitude: ${location.altitude}m")
        }
        
        // Log accuracy quality assessment
        val accuracyQuality = when {
            location.accuracy <= 5f -> "EXCELLENT (±${location.accuracy.toInt()}m)"
            location.accuracy <= 15f -> "GOOD (±${location.accuracy.toInt()}m)"
            location.accuracy <= 50f -> "FAIR (±${location.accuracy.toInt()}m)"
            else -> "POOR (±${location.accuracy.toInt()}m)"
        }
        Log.d("LocationService", "   - Accuracy Quality: $accuracyQuality")
        
        Log.d("LocationService", "--- GPS LOCATION REQUEST SUCCESS ---")
    }

    private suspend fun saveLocationToFirestore(location: Location, isEmergency: Boolean) {
        Log.d("LocationService", "--- SAVING LOCATION TO FIRESTORE ---")
        Log.d("LocationService", "Emergency: $isEmergency")
        
        try {
            val userId = auth.currentUser?.uid
            if (userId == null) {
                Log.e("LocationService", "❌ No user ID available for location save")
                return
            }
            Log.d("LocationService", "✅ User ID: $userId")
            
            val timestamp = System.currentTimeMillis()
            Log.d("LocationService", "⏰ Timestamp: $timestamp")
            
            val locationData = mapOf(
                "userId" to userId,
                "latitude" to location.latitude,
                "longitude" to location.longitude,
                "accuracy" to location.accuracy,
                "timestamp" to timestamp,
                "emergency" to isEmergency,
                "source" to "android",
                "speed" to if (location.hasSpeed()) location.speed else null,
                "bearing" to if (location.hasBearing()) location.bearing else null,
                "altitude" to if (location.hasAltitude()) location.altitude else null,
                "gpsTimestamp" to System.currentTimeMillis()
            )

            Log.d("LocationService", "💾 Location data to save:")
            Log.d("LocationService", "   - Latitude: ${location.latitude}")
            Log.d("LocationService", "   - Longitude: ${location.longitude}")
            Log.d("LocationService", "   - Accuracy: ${location.accuracy}m")
            Log.d("LocationService", "   - Emergency: $isEmergency")
            Log.d("LocationService", "   - Source: android")
            Log.d("LocationService", "   - Speed: ${if (location.hasSpeed()) location.speed else "N/A"}")
            Log.d("LocationService", "   - Bearing: ${if (location.hasBearing()) location.bearing else "N/A"}")
            Log.d("LocationService", "   - Altitude: ${if (location.hasAltitude()) location.altitude else "N/A"}")

            // Use userId as document ID to update the same document instead of creating new ones
            db.collection("locations")
                .document(userId)
                .set(locationData)
                .await()
                
            Log.d("LocationService", "✅ Location saved to Firestore successfully")
            Log.d("LocationService", "📄 Document path: locations/$userId")
            Log.d("LocationService", "--- LOCATION SAVE COMPLETED ---")
        } catch (e: Exception) {
            Log.e("LocationService", "❌ Error saving location to Firestore: ${e.message}", e)
            Log.e("LocationService", "Exception type: ${e.javaClass.simpleName}")
            Log.d("LocationService", "--- LOCATION SAVE FAILED ---")
        }
    }

    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    fun startLocationTracking() {
        Log.d("LocationService", "=== STARTING LOCATION TRACKING ===")
        
        if (!hasLocationPermission()) {
            Log.e("LocationService", "❌ Cannot start location tracking - no permission")
            return
        }
        
        if (isTrackingEnabled) {
            Log.w("LocationService", "⚠️ Location tracking already enabled")
            return
        }
        
        Log.d("LocationService", "✅ Permission granted, setting up location callback")

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                Log.d("LocationService", "📍 Location update received")
                locationResult.lastLocation?.let { location ->
                    Log.d("LocationService", "📍 New location: ${location.latitude}, ${location.longitude} (accuracy: ${location.accuracy}m)")
                    CoroutineScope(Dispatchers.IO).launch {
                        saveLocationToFirestore(location, false)
                    }
                } ?: Log.w("LocationService", "⚠️ Location result was null")
            }
            
            override fun onLocationAvailability(availability: LocationAvailability) {
                Log.d("LocationService", "📡 Location availability changed: ${availability.isLocationAvailable}")
            }
        }

        try {
            Log.d("LocationService", "📡 Requesting location updates...")
            Log.d("LocationService", "   - Priority: ${locationRequest.priority}")
            Log.d("LocationService", "   - Interval: ${locationRequest.intervalMillis}ms")
            Log.d("LocationService", "   - Min interval: ${locationRequest.minUpdateIntervalMillis}ms")
            
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback!!,
                Looper.getMainLooper()
            )
            isTrackingEnabled = true
            Log.d("LocationService", "✅ Location tracking started successfully")
            Log.d("LocationService", "=== LOCATION TRACKING ACTIVE ===")
        } catch (e: SecurityException) {
            Log.e("LocationService", "❌ Security exception starting location tracking: ${e.message}", e)
            Log.d("LocationService", "=== LOCATION TRACKING FAILED ===")
        }
    }

    fun stopLocationTracking() {
        Log.d("LocationService", "=== STOPPING LOCATION TRACKING ===")
        
        locationCallback?.let { callback ->
            Log.d("LocationService", "🛑 Removing location updates...")
            fusedLocationClient.removeLocationUpdates(callback)
            locationCallback = null
            isTrackingEnabled = false
            Log.d("LocationService", "✅ Location tracking stopped successfully")
        } ?: Log.w("LocationService", "⚠️ No location callback to remove")
        
        Log.d("LocationService", "=== LOCATION TRACKING STOPPED ===")
    }

    /**
     * Pre-warm GPS to improve emergency response time
     * Call this when the app starts or when location tracking is enabled
     */
    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    fun preWarmGPS() {
        if (!hasLocationPermission()) {
            Log.d("LocationService", "❌ Cannot pre-warm GPS - no permission")
            return
        }
        
        Log.d("LocationService", "🔥 Pre-warming GPS for faster emergency response...")
        
        try {
            // Request a single location update to wake up the GPS
            val preWarmRequest = LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY,
                1000L
            ).apply {
                setMaxUpdates(1) // Only one update needed
                setWaitForAccurateLocation(false)
            }.build()
            
            val preWarmCallback = object : LocationCallback() {
                override fun onLocationResult(locationResult: LocationResult) {
                    locationResult.lastLocation?.let { location ->
                        Log.d("LocationService", "🔥 GPS pre-warmed successfully - accuracy: ${location.accuracy}m")
                    }
                    // Remove the callback after getting one location
                    fusedLocationClient.removeLocationUpdates(this)
                }
                
                override fun onLocationAvailability(availability: LocationAvailability) {
                    Log.d("LocationService", "🔥 GPS availability during pre-warm: ${availability.isLocationAvailable}")
                }
            }
            
            fusedLocationClient.requestLocationUpdates(
                preWarmRequest,
                preWarmCallback,
                Looper.getMainLooper()
            )
            
            // Remove callback after 10 seconds if no location received
            android.os.Handler(Looper.getMainLooper()).postDelayed({
                fusedLocationClient.removeLocationUpdates(preWarmCallback)
                Log.d("LocationService", "🔥 GPS pre-warm timeout - callback removed")
            }, 10000)
            
        } catch (e: SecurityException) {
            Log.e("LocationService", "❌ Security exception during GPS pre-warm: ${e.message}")
        }
    }

    fun isTrackingActive(): Boolean = isTrackingEnabled

    /**
     * Get current location with callback pattern for UI components
     */
    @RequiresPermission(anyOf = [Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION])
    fun getCurrentLocation(callback: (latitude: Double, longitude: Double) -> Unit) {
        if (!hasLocationPermission()) {
            Log.e("LocationService", "❌ No location permission for getCurrentLocation callback")
            return
        }
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val location = getCurrentLocation(isEmergency = true)
                if (location != null) {
                    CoroutineScope(Dispatchers.Main).launch {
                        callback(location.latitude, location.longitude)
                    }
                } else {
                    Log.w("LocationService", "⚠️ Could not get location for callback")
                }
            } catch (e: Exception) {
                Log.e("LocationService", "❌ Error getting location for callback: ${e.message}", e)
            }
        }
    }

    // Get location tracking preference from SharedPreferences
    fun isLocationTrackingEnabled(): Boolean {
        val prefs = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
        return prefs.getBoolean("location_tracking_enabled", false)
    }

    // Save location tracking preference to SharedPreferences
    fun setLocationTrackingEnabled(enabled: Boolean) {
        val prefs = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("location_tracking_enabled", enabled).apply()
        
        if (enabled && hasLocationPermission()) {
            // Pre-warm GPS when enabling location tracking
            preWarmGPS()
            startLocationTracking()
        } else {
            stopLocationTracking()
        }
    }
}