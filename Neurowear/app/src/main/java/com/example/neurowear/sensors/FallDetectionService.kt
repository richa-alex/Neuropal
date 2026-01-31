package com.example.neurowear.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Log
import kotlinx.coroutines.*
import kotlin.math.sqrt
import kotlin.math.abs

/**
 * Fall Detection Service for Galaxy Watch 4
 * Uses accelerometer and gyroscope to detect potential falls
 * Integrates with emergency system for automatic SOS triggering
 */
class FallDetectionService(
    private val context: Context,
    private val testMode: Boolean = false, // Enable easier testing
    private val debugMode: Boolean = false // Disable automatic fall detection for debugging
) : SensorEventListener {

    companion object {
        private const val TAG = "FallDetectionService"
        
        // Fall detection thresholds (tuned for Galaxy Watch 4)
        private const val FALL_THRESHOLD_HIGH = 25.0f // High impact threshold (m/s²)
        private const val FALL_THRESHOLD_LOW = 2.0f   // Low gravity threshold (m/s²)
        private const val GYRO_THRESHOLD = 5.0f       // Angular velocity threshold (rad/s)
        
        // Test mode thresholds (easier to trigger for testing)
        private const val TEST_FALL_THRESHOLD_HIGH = 25.0f // Higher impact threshold for testing
        private const val TEST_FALL_THRESHOLD_LOW = 3.0f   // Lower gravity threshold for testing  
        private const val TEST_GYRO_THRESHOLD = 5.0f       // Higher angular velocity for testing
        
        // Timing parameters
        private const val IMPACT_WINDOW_MS = 1000L    // 1 second window for impact detection
        private const val STILLNESS_WINDOW_MS = 3000L // 3 seconds to check for stillness after fall
        private const val CONFIRMATION_DELAY_MS = 10000L // 10 seconds before auto-trigger
        
        // Sensor sampling rates - Use GAME instead of FASTEST for compatibility
        private const val SENSOR_DELAY = SensorManager.SENSOR_DELAY_GAME // 20ms instead of 0ms
    }

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    
    private var isMonitoring = false // Emergency monitoring active
    private var sensorsActive = false // Sensors are collecting data
    private var fallDetectionJob: Job? = null
    
    // Sensor data buffers
    private val accelBuffer = mutableListOf<AccelData>()
    private val gyroBuffer = mutableListOf<GyroData>()
    
    // Fall detection state
    private var potentialFallTime: Long = 0
    private var isInFallSequence = false
    private var confirmationJob: Job? = null
    
    // Callback for fall detection events
    private var onFallDetectedCallback: ((FallEvent) -> Unit)? = null

    data class AccelData(val x: Float, val y: Float, val z: Float, val timestamp: Long, val magnitude: Float)
    data class GyroData(val x: Float, val y: Float, val z: Float, val timestamp: Long, val magnitude: Float)
    
    data class FallEvent(
        val timestamp: Long,
        val confidence: Float,
        val impactMagnitude: Float,
        val location: String = "Unknown"
    )

    /**
     * Set callback for fall detection events
     */
    fun setFallDetectionCallback(callback: (FallEvent) -> Unit) {
        onFallDetectedCallback = callback
    }

    /**
     * Start fall detection monitoring
     */
    fun startMonitoring() {
        Log.i(TAG, "🚨 Starting fall detection monitoring...")
        
        // Always ensure sensors are active first
        if (!sensorsActive) {
            startSensors()
        }
        
        // Enable emergency monitoring
        isMonitoring = true
        Log.i(TAG, "✅ Fall detection emergency monitoring enabled")
    }
    
    /**
     * Start sensors for data collection (always called)
     */
    private fun startSensors() {
        if (sensorsActive) {
            Log.d(TAG, "Sensors already active")
            return
        }
        
        Log.i(TAG, "🔧 Starting fall detection sensors...")
        
        // Check sensor availability
        if (accelerometer == null) {
            Log.e(TAG, "❌ Accelerometer not available")
            return
        }
        
        if (gyroscope == null) {
            Log.e(TAG, "❌ Gyroscope not available")
            return
        }

        // Register sensor listeners with error handling
        val accelRegistered = try {
            sensorManager.registerListener(this, accelerometer, SENSOR_DELAY)
        } catch (e: SecurityException) {
            Log.e(TAG, "❌ Failed to register accelerometer: ${e.message}")
            false
        }
        
        val gyroRegistered = try {
            sensorManager.registerListener(this, gyroscope, SENSOR_DELAY)
        } catch (e: SecurityException) {
            Log.e(TAG, "❌ Failed to register gyroscope: ${e.message}")
            false
        }
        
        if (accelRegistered && gyroRegistered) {
            sensorsActive = true
            Log.i(TAG, "✅ Fall detection sensors registered successfully")
            
            // Start fall detection processing after a small delay to ensure sensors are ready
            CoroutineScope(Dispatchers.Main).launch {
                delay(1000) // Wait 1 second for sensors to stabilize
                if (sensorsActive) { // Check if still active
                    startFallDetectionProcessing()
                }
            }
        } else {
            Log.e(TAG, "❌ Failed to register sensors")
            stopSensors()
        }
    }

    /**
     * Stop fall detection monitoring (but keep sensors active for debug)
     */
    fun stopMonitoring() {
        Log.i(TAG, "🛑 Stopping fall detection emergency monitoring...")
        
        isMonitoring = false
        // Keep sensors active for debug data collection
        // Keep processing job running for debug status updates
        
        // Only cancel confirmation job if active
        confirmationJob?.cancel()
        
        Log.i(TAG, "✅ Fall detection emergency monitoring stopped (sensors still active for debug)")
    }
    
    /**
     * Completely stop sensors (call this only when service is destroyed)
     */
    fun stopSensors() {
        Log.i(TAG, "🛑 Stopping all sensors...")
        
        isMonitoring = false
        sensorsActive = false
        sensorManager.unregisterListener(this)
        
        fallDetectionJob?.cancel()
        confirmationJob?.cancel()
        
        accelBuffer.clear()
        gyroBuffer.clear()
        
        Log.i(TAG, "✅ All sensors stopped")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        // Always collect sensor data for debug purposes, regardless of monitoring state

        val timestamp = System.currentTimeMillis()

        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val magnitude = sqrt(event.values[0] * event.values[0] + 
                                   event.values[1] * event.values[1] + 
                                   event.values[2] * event.values[2])
                
                synchronized(accelBuffer) {
                    accelBuffer.add(AccelData(event.values[0], event.values[1], event.values[2], timestamp, magnitude))
                    if (accelBuffer.size > 100) accelBuffer.removeAt(0)
                }
            }
            
            Sensor.TYPE_GYROSCOPE -> {
                val magnitude = sqrt(event.values[0] * event.values[0] + 
                                   event.values[1] * event.values[1] + 
                                   event.values[2] * event.values[2])
                
                synchronized(gyroBuffer) {
                    gyroBuffer.add(GyroData(event.values[0], event.values[1], event.values[2], timestamp, magnitude))
                    if (gyroBuffer.size > 100) gyroBuffer.removeAt(0)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not needed for this implementation
    }

    private fun startFallDetectionProcessing() {
        fallDetectionJob = CoroutineScope(Dispatchers.Default).launch {
            while (sensorsActive) { // Continue as long as sensors are active
                try {
                    processFallDetection() // Always process for debug status
                    delay(50) // Check every 50ms
                } catch (e: Exception) {
                    Log.e(TAG, "Error in fall detection processing", e)
                    // Don't crash the app, just log and continue
                    delay(100) // Wait a bit longer if there's an error
                }
            }
        }
    }

    private fun processFallDetection() {
        try {
            synchronized(accelBuffer) {
                synchronized(gyroBuffer) {
                    if (accelBuffer.size < 20 || gyroBuffer.size < 20) return
                    
                    val currentTime = System.currentTimeMillis()
                    
                    // Get recent data (last 2 seconds) - with null safety
                    val recentAccel = accelBuffer.filter { 
                        currentTime - it.timestamp < 2000 
                    }.takeIf { it.isNotEmpty() } ?: return
                    
                    val recentGyro = gyroBuffer.filter { 
                        currentTime - it.timestamp < 2000 
                    }.takeIf { it.isNotEmpty() } ?: return
                    
                    if (recentAccel.size < 10 || recentGyro.size < 10) return
                    
                    // Fall detection thresholds
                    val thresholdHigh = if (testMode) TEST_FALL_THRESHOLD_HIGH else FALL_THRESHOLD_HIGH
                    val thresholdLow = if (testMode) TEST_FALL_THRESHOLD_LOW else FALL_THRESHOLD_LOW
                    val thresholdGyro = if (testMode) TEST_GYRO_THRESHOLD else GYRO_THRESHOLD
                    
                    // Always update debug status regardless of monitoring state
                    updateDebugStatus(recentAccel, recentGyro, thresholdHigh, thresholdLow, thresholdGyro)
                    
                    // Only trigger emergency if monitoring is active and not in debug mode
                    if (isMonitoring && !debugMode && !isInFallSequence) {
                        checkForFallSequence(recentAccel, recentGyro, thresholdHigh, thresholdLow, thresholdGyro, currentTime)
                    } else if (isInFallSequence && isMonitoring && !debugMode) {
                        checkForStillness(recentAccel, currentTime)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error in processFallDetection", e)
            // Reset state on error to prevent continuous crashes
            isInFallSequence = false
            confirmationJob?.cancel()
        }
    }
    
    // Debug status for the debug screen
    private var debugImpactMet = false
    private var debugLowGravityMet = false
    private var debugRotationMet = false
    
    private fun updateDebugStatus(
        recentAccel: List<AccelData>,
        recentGyro: List<GyroData>,
        thresholdHigh: Float,
        thresholdLow: Float,
        thresholdGyro: Float
    ) {
        // Check current thresholds for debug display
        val maxAccel = recentAccel.maxOfOrNull { it.magnitude } ?: 0f
        val minAccel = recentAccel.minOfOrNull { it.magnitude } ?: 9.8f
        val maxGyro = recentGyro.maxOfOrNull { it.magnitude } ?: 0f
        
        debugImpactMet = maxAccel > thresholdHigh
        debugLowGravityMet = minAccel < thresholdLow
        debugRotationMet = maxGyro > thresholdGyro
    }
    
    private fun checkForFallSequence(
        recentAccel: List<AccelData>,
        recentGyro: List<GyroData>,
        thresholdHigh: Float,
        thresholdLow: Float,
        thresholdGyro: Float,
        currentTime: Long
    ) {
        // Look for free fall first (low gravity period)
        val freeFallData = recentAccel.filter { it.magnitude < thresholdLow }
        val hasFreeFall = freeFallData.isNotEmpty()
        
        if (hasFreeFall) {
            // Look for high impact after free fall
            val freeFallTime = freeFallData.maxOfOrNull { it.timestamp } ?: 0
            val impactData = recentAccel.filter { 
                it.timestamp > freeFallTime && it.magnitude > thresholdHigh 
            }
            val impactAfterFreeFall = impactData.isNotEmpty()
            
            // Look for high rotation during the sequence
            val rotationData = recentGyro.filter { 
                it.timestamp > freeFallTime && it.magnitude > thresholdGyro 
            }
            val hasHighRotation = rotationData.isNotEmpty()
            
            // All three conditions must be met for a fall
            if (impactAfterFreeFall && hasHighRotation) {
                val maxAccel = recentAccel.maxOfOrNull { it.magnitude } ?: 0f
                val maxGyro = recentGyro.maxOfOrNull { it.magnitude } ?: 0f
                
                Log.w(TAG, "🚨 Fall sequence detected! FreeFall->Impact($maxAccel)->Rotation($maxGyro)")
                
                isInFallSequence = true
                potentialFallTime = currentTime
                
                // Create fall event with higher confidence due to sequence detection
                val fallEvent = FallEvent(
                    timestamp = potentialFallTime,
                    confidence = calculateSequenceConfidence(maxAccel, maxGyro, hasFreeFall),
                    impactMagnitude = maxAccel
                )
                
                // Notify callback
                onFallDetectedCallback?.invoke(fallEvent)
                
                // Start confirmation timer
                startConfirmationTimer(fallEvent)
            }
        }
    }
    
    private fun checkForStillness(recentAccel: List<AccelData>, currentTime: Long) {
        // If in fall sequence, check for stillness (indicating person is down)
        val recentData = recentAccel.takeLast(10)
        if (recentData.isNotEmpty()) {
            val isStill = recentData.all { 
                abs(it.magnitude - 9.8f) < 2.0f // Close to gravity, indicating stillness
            }
            
            // If person has been still for a while, increase urgency
            if (isStill && currentTime - potentialFallTime > STILLNESS_WINDOW_MS) {
                Log.w(TAG, "⚠️ Person appears to be still after fall - increasing urgency")
                // Could reduce confirmation timer here if needed
            }
        }
    }

    private fun calculateSequenceConfidence(accelMagnitude: Float, gyroMagnitude: Float, hasFreeFall: Boolean): Float {
        var confidence = 0f
        
        // Impact scoring (0-40 points)
        val impactScore = when {
            accelMagnitude > 30f -> 40f
            accelMagnitude > 20f -> 30f
            accelMagnitude > 15f -> 20f
            else -> 0f
        }
        confidence += impactScore
        
        // Rotation scoring (0-30 points)
        val rotationScore = when {
            gyroMagnitude > 8f -> 30f
            gyroMagnitude > 5f -> 20f
            gyroMagnitude > 2f -> 10f
            else -> 0f
        }
        confidence += rotationScore
        
        // Free fall bonus (0-30 points)
        if (hasFreeFall) {
            confidence += 30f
        }
        
        return confidence.coerceIn(0f, 100f)
    }

    private fun startConfirmationTimer(fallEvent: FallEvent) {
        confirmationJob?.cancel()
        confirmationJob = CoroutineScope(Dispatchers.Main).launch {
            delay(CONFIRMATION_DELAY_MS)
            if (isInFallSequence) {
                Log.e(TAG, "🚨 Fall confirmation timeout - triggering emergency")
                triggerEmergency(fallEvent)
            }
        }
    }

    private fun triggerEmergency(fallEvent: FallEvent) {
        Log.e(TAG, "🚨 TRIGGERING FALL EMERGENCY RESPONSE")
        
        // Reset fall detection state
        isInFallSequence = false
        confirmationJob?.cancel()
        
        // Trigger emergency notification with SMS
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val emergencyService = com.example.neurowear.services.EmergencyNotificationService(context)
                val authManager = com.example.neurowear.auth.WearAuthManager(context)
                val locationService = com.example.neurowear.location.LocationService(context)
                
                val currentUser = authManager.getCurrentUser()
                if (currentUser == null) {
                    Log.e(TAG, "No authenticated user for fall emergency")
                    return@launch
                }
                
                // Get current location and trigger emergency alert
                val locationData = locationService.getCurrentLocation()
                Log.d(TAG, "Fall emergency location: ${locationData?.latitude}, ${locationData?.longitude}")
                
                val confidence = when {
                    fallEvent.confidence > 80f -> "Very High"
                    fallEvent.confidence > 60f -> "High"
                    fallEvent.confidence > 40f -> "Medium"
                    else -> "Low"
                }
                
                emergencyService.triggerFallDetectionAlert(
                    userId = currentUser.uid,
                    latitude = locationData?.latitude,
                    longitude = locationData?.longitude,
                    confidence = confidence
                ) { result ->
                    when (result) {
                        is com.example.neurowear.services.EmergencyResult.Success -> {
                            Log.d(TAG, "✅ Fall emergency alert with SMS sent successfully!")
                        }
                        is com.example.neurowear.services.EmergencyResult.SmsError -> {
                            Log.w(TAG, "⚠️ Fall emergency saved but SMS failed: ${result.error}")
                        }
                        is com.example.neurowear.services.EmergencyResult.Error -> {
                            Log.e(TAG, "❌ Fall emergency alert failed: ${result.error}")
                        }
                    }
                    
                    // Cleanup
                    emergencyService.cleanup()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error triggering fall emergency", e)
            }
        }
    }

    /**
     * Cancel fall detection (user responded)
     */
    fun cancelFallDetection() {
        Log.i(TAG, "✅ Fall detection cancelled by user")
        isInFallSequence = false
        confirmationJob?.cancel()
    }

    /**
     * Get current monitoring status
     */
    fun isMonitoringActive(): Boolean = isMonitoring

    /**
     * Get current sensor data for debugging
     */
    fun getCurrentSensorData(): com.example.neurowear.presentation.screens.FallSensorData {
        synchronized(accelBuffer) {
            synchronized(gyroBuffer) {
                val latestAccel = accelBuffer.lastOrNull()
                val latestGyro = gyroBuffer.lastOrNull()
                
                return com.example.neurowear.presentation.screens.FallSensorData(
                    accelX = latestAccel?.x ?: 0f,
                    accelY = latestAccel?.y ?: 0f,
                    accelZ = latestAccel?.z ?: 0f,
                    accelMagnitude = latestAccel?.magnitude ?: 9.8f,
                    gyroX = latestGyro?.x ?: 0f,
                    gyroY = latestGyro?.y ?: 0f,
                    gyroZ = latestGyro?.z ?: 0f,
                    gyroMagnitude = latestGyro?.magnitude ?: 0f,
                    inFallSequence = isInFallSequence,
                    // Add debug status
                    debugImpactMet = debugImpactMet,
                    debugLowGravityMet = debugLowGravityMet,
                    debugRotationMet = debugRotationMet
                )
            }
        }
    }

    /**
     * Get sensor availability status
     */
    fun getSensorStatus(): Map<String, Boolean> {
        return mapOf(
            "accelerometer" to (accelerometer != null),
            "gyroscope" to (gyroscope != null),
            "sensorsActive" to sensorsActive,
            "monitoring" to isMonitoring
        )
    }
    
    /**
     * Manually trigger a test fall (for debugging)
     * Works regardless of monitoring state, but only triggers emergency if monitoring is active
     */
    fun triggerTestFall() {
        Log.w(TAG, "🧪 Manual test fall triggered")
        
        val fallEvent = FallEvent(
            timestamp = System.currentTimeMillis(),
            confidence = 85f,
            impactMagnitude = 20f,
            location = "Test Location"
        )
        
        // Always notify callback for UI updates
        onFallDetectedCallback?.invoke(fallEvent)
        
        // Only trigger emergency sequence if monitoring is active and not in debug mode
        if (isMonitoring && !debugMode) {
            Log.w(TAG, "🧪 Test fall triggering emergency sequence (monitoring active)")
            // Temporarily set fall sequence state for the test
            isInFallSequence = true
            potentialFallTime = System.currentTimeMillis()
            
            // Start confirmation timer
            startConfirmationTimer(fallEvent)
        } else {
            Log.w(TAG, "🧪 Test fall - no emergency (monitoring: $isMonitoring, debug: $debugMode)")
        }
        
        Log.w(TAG, "🧪 Test fall event sent with confidence: ${fallEvent.confidence}%")
    }
}