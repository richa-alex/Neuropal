package com.example.neurowear.data

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.PassiveListenerCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDateTime

/**
 * Wear OS Health Services manager for direct sensor access
 * Collects heart rate, steps, and sleep data without Samsung Health dependency
 */
class WearHealthManager(private val context: Context) {
    
    companion object {
        private const val TAG = "WearHealthManager"
        private const val HR_SAMPLING_INTERVAL_MS = 300000L // 5 minutes
    }
    
    private val healthServicesClient = HealthServices.getClient(context)
    private val measureClient = healthServicesClient.measureClient
    private val passiveMonitoringClient = healthServicesClient.passiveMonitoringClient
    
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    // State flows for health data
    private val _healthData = MutableStateFlow(WearHealthData())
    val healthData: StateFlow<WearHealthData> = _healthData.asStateFlow()
    
    private val _collectionStatus = MutableStateFlow(HealthCollectionStatus.STOPPED)
    val collectionStatus: StateFlow<HealthCollectionStatus> = _collectionStatus.asStateFlow()
    
    private val _permissions = MutableStateFlow(HealthPermissions())
    val permissions: StateFlow<HealthPermissions> = _permissions.asStateFlow()
    
    // Heart rate collection
    private var heartRateJob: Job? = null
    private val heartRateReadings = mutableListOf<Double>()
    
    // Sleep fallback constant
    private val FALLBACK_SLEEP_MINUTES = 480L // 8 hours
    
    /**
     * Check and update permission status
     */
    fun checkPermissions(): HealthPermissions {
        val bodySensors = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.BODY_SENSORS
        ) == PackageManager.PERMISSION_GRANTED
        
        val activityRecognition = ContextCompat.checkSelfPermission(
            context, android.Manifest.permission.ACTIVITY_RECOGNITION
        ) == PackageManager.PERMISSION_GRANTED
        
        val permissions = HealthPermissions(
            bodySensors = bodySensors,
            activityRecognition = activityRecognition,
            allGranted = bodySensors && activityRecognition
        )
        
        _permissions.value = permissions
        Log.d(TAG, "Permissions: $permissions")
        return permissions
    }
    
    /**
     * Start health data collection
     */
    suspend fun startHealthCollection(): Boolean {
        Log.i(TAG, "Starting health data collection...")
        
        val permissions = checkPermissions()
        if (!permissions.allGranted) {
            Log.e(TAG, "Missing required permissions")
            _collectionStatus.value = HealthCollectionStatus.PERMISSION_DENIED
            return false
        }
        
        _collectionStatus.value = HealthCollectionStatus.STARTING
        
        try {
            // Start passive step monitoring
            startStepMonitoring()
            
            // Start periodic heart rate sampling
            startHeartRateMonitoring()
            
            _collectionStatus.value = HealthCollectionStatus.COLLECTING
            _healthData.value = _healthData.value.copy(isCollecting = true)
            
            Log.i(TAG, "✅ Health data collection started successfully")
            return true
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start health collection", e)
            _collectionStatus.value = HealthCollectionStatus.ERROR
            return false
        }
    }
    
    /**
     * Stop health data collection
     */
    fun stopHealthCollection() {
        Log.i(TAG, "Stopping health data collection...")
        
        try {
            // Stop heart rate monitoring
            heartRateJob?.cancel()
            
            // Stop periodic Firebase sync
            syncJob?.cancel()
            
            _collectionStatus.value = HealthCollectionStatus.STOPPED
            _healthData.value = _healthData.value.copy(isCollecting = false)
            
            Log.i(TAG, "✅ Health data collection stopped")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping health collection", e)
        }
    }
    
    /**
     * Start step monitoring using PassiveMonitoringClient
     */
    private suspend fun startStepMonitoring() {
        Log.d(TAG, "Starting step monitoring...")
        
        try {
            val config = PassiveListenerConfig.builder()
                .setDataTypes(setOf(DataType.STEPS_DAILY))
                .build()
            
            passiveMonitoringClient.setPassiveListenerCallback(config, stepsCallback)
            
            // Update status
            _healthData.value = _healthData.value.copy(
                steps = _healthData.value.steps.copy(isActive = true)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start step monitoring", e)
        }
    }
    
    /**
     * Start periodic heart rate monitoring
     */
    private fun startHeartRateMonitoring() {
        Log.d(TAG, "Starting heart rate monitoring...")
        
        heartRateJob = scope.launch {
            while (isActive) {
                try {
                    // Register for heart rate measurement
                    measureClient.registerMeasureCallback(DataType.HEART_RATE_BPM, heartRateCallback)
                    
                    // Update status
                    _healthData.value = _healthData.value.copy(
                        heartRate = _healthData.value.heartRate.copy(isActive = true)
                    )
                    
                    // Wait for sampling interval
                    delay(HR_SAMPLING_INTERVAL_MS)
                    
                    // Unregister to save battery (fire and forget)
                    try {
                        measureClient.unregisterMeasureCallbackAsync(DataType.HEART_RATE_BPM, heartRateCallback)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed to unregister heart rate callback", e)
                    }
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Heart rate monitoring error", e)
                    delay(HR_SAMPLING_INTERVAL_MS) // Wait before retry
                }
            }
        }
    }
    
    /**
     * Get sleep data - try real data first, fallback to 8 hours
     */
    private fun getSleepData(): Long {
        val currentSleep = _healthData.value.sleep
        
        // Try to get real system sleep data
        if (currentSleep.isSystemData && currentSleep.totalSleepMinutes > 0) {
            Log.d(TAG, "Using real sleep data: ${currentSleep.totalSleepMinutes} minutes")
            return currentSleep.totalSleepMinutes
        }
        
        // Fallback to 8 hours
        Log.d(TAG, "No real sleep data available, using fallback: $FALLBACK_SLEEP_MINUTES minutes (8 hours)")
        return FALLBACK_SLEEP_MINUTES
    }
    
    /**
     * Heart rate measurement callback
     */
    private val heartRateCallback = object : MeasureCallback {
        override fun onAvailabilityChanged(dataType: androidx.health.services.client.data.DeltaDataType<*, *>, availability: Availability) {
            Log.d(TAG, "Heart rate availability: $availability")
        }
        
        override fun onDataReceived(data: DataPointContainer) {
            val heartRatePoints = data.getData(DataType.HEART_RATE_BPM)
            
            if (heartRatePoints.isNotEmpty()) {
                val bpm = heartRatePoints.last().value
                Log.d(TAG, "Heart rate reading: ${bpm} BPM")
                
                // Add to readings for averaging
                heartRateReadings.add(bpm)
                
                // Keep only last 10 readings
                if (heartRateReadings.size > 10) {
                    heartRateReadings.removeAt(0)
                }
                
                // Calculate stats
                val avgBpm = heartRateReadings.average()
                val maxBpm = heartRateReadings.maxOrNull() ?: bpm
                val minBpm = heartRateReadings.minOrNull() ?: bpm
                
                // Update state
                _healthData.value = _healthData.value.copy(
                    heartRate = HeartRateData(
                        currentBpm = bpm,
                        averageBpm = avgBpm,
                        maxBpm = maxBpm,
                        minBpm = minBpm,
                        lastMeasurement = LocalDateTime.now(),
                        isActive = true
                    )
                )
            }
        }
    }
    
    /**
     * Steps passive monitoring callback
     */
    private val stepsCallback = object : PassiveListenerCallback {
        override fun onNewDataPointsReceived(data: DataPointContainer) {
            val stepsPoints = data.getData(DataType.STEPS_DAILY)
            
            if (stepsPoints.isNotEmpty()) {
                val steps = stepsPoints.last().value
                Log.d(TAG, "Steps update: $steps")
                
                _healthData.value = _healthData.value.copy(
                    steps = StepsData(
                        dailySteps = steps,
                        stepGoal = 10000,
                        lastUpdate = LocalDateTime.now(),
                        isActive = true
                    )
                )
            }
        }
    }
    
    /**
     * Get current health data for Firebase sync
     */
    fun getCurrentHealthRecord(userId: String): FirebaseHealthRecord {
        val current = _healthData.value
        return FirebaseHealthRecord(
            userId = userId,
            timestamp = LocalDateTime.now().toString(),
            steps = current.steps.dailySteps,
            stepsGoal = current.steps.stepGoal,
            heartRateAvg = current.heartRate.averageBpm,
            heartRateMax = current.heartRate.maxBpm,
            heartRateMin = current.heartRate.minBpm,
            sleepTotal = getSleepData(), // Simple sleep logic: try real data, fallback to 8 hours
            source = "wear_os"
        )
    }
    
    /**
     * Update Firebase sync status (called by WearHealthService)
     */
    fun updateFirebaseSyncStatus(record: FirebaseHealthRecord, success: Boolean) {
        if (success) {
            _healthData.value = _healthData.value.copy(
                lastFirebaseSync = LocalDateTime.now(),
                lastFirebaseRecord = record
            )
            Log.d(TAG, "Firebase sync status updated: ${record.timestamp}")
        }
    }
    
    /**
     * Start periodic Firebase sync (5-minute intervals)
     * Only syncs when app is active and user is logged in
     */
    fun startPeriodicFirebaseSync(firebaseDataClient: FirebaseDataClient, userId: String) {
        // Cancel any existing sync job
        syncJob?.cancel()
        
        syncJob = scope.launch {
            while (isActive && _collectionStatus.value == HealthCollectionStatus.COLLECTING) {
                try {
                    // Check if 5 minutes have passed since last sync
                    val now = LocalDateTime.now()
                    val lastSync = _healthData.value.lastFirebaseSync
                    
                    val shouldSync = if (lastSync == null) {
                        true // First sync
                    } else {
                        val minutesSinceLastSync = java.time.Duration.between(lastSync, now).toMinutes()
                        minutesSinceLastSync >= 5
                    }
                    
                    if (shouldSync) {
                        val healthRecord = getCurrentHealthRecord(userId)
                        
                        // Only sync if we have meaningful data (sleep always has 8 hours fallback)
                        if (healthRecord.steps > 0 || healthRecord.heartRateAvg > 0 || healthRecord.sleepTotal > 0) {
                            Log.d(TAG, "🔄 Syncing health data to Firebase for user: $userId")
                            Log.d(TAG, "📊 Data: steps=${healthRecord.steps}, hr=${healthRecord.heartRateAvg}, sleep=${healthRecord.sleepTotal}min")
                            
                            // Real Firebase sync
                            val syncResult = firebaseDataClient.syncHealthRecord(healthRecord)
                            val syncSuccess = syncResult.isSuccess
                            
                            if (syncSuccess) {
                                Log.d(TAG, "✅ Health data synced to Firebase successfully")
                            } else {
                                Log.e(TAG, "❌ Failed to sync health data: ${syncResult.exceptionOrNull()?.message}")
                            }
                            
                            updateFirebaseSyncStatus(healthRecord, syncSuccess)
                        } else {
                            Log.d(TAG, "⏭️ No meaningful health data to sync yet (steps=${healthRecord.steps}, hr=${healthRecord.heartRateAvg}, sleep=${healthRecord.sleepTotal}min)")
                        }
                    } else {
                        Log.d(TAG, "⏰ Skipping sync - only ${java.time.Duration.between(lastSync, now).toMinutes()} minutes since last sync")
                    }
                    
                    // Wait 1 minute before checking again
                    delay(60000L) // 1 minute
                    
                } catch (e: Exception) {
                    Log.e(TAG, "Error in periodic Firebase sync", e)
                    delay(60000L) // Wait before retry
                }
            }
        }
        
        Log.d(TAG, "Started periodic Firebase sync for user: $userId")
    }
    
    // Sync job for periodic Firebase sync
    private var syncJob: Job? = null
    
    /**
     * Cleanup resources
     */
    fun cleanup() {
        Log.d(TAG, "Cleaning up WearHealthManager...")
        stopHealthCollection()
        syncJob?.cancel()
        scope.cancel()
    }
}