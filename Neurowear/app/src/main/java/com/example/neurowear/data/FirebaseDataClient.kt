package com.example.neurowear.data

import android.content.Context
import android.util.Log
import com.example.neurowear.auth.WearAuthManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Firebase-based data client for watch app
 * Replaces unreliable Wear OS Data Layer with direct Firebase access
 */
class FirebaseDataClient(private val context: Context) : WearDataClient {
    
    private val authManager = WearAuthManager(context)
    private val firebaseService = FirebaseService(authManager)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    
    private val _wearData = MutableStateFlow<WearAppData?>(null)
    override val wearData: StateFlow<WearAppData?> = _wearData.asStateFlow()
    
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
    
    companion object {
        private const val TAG = "FirebaseDataClient"
    }
    
    /**
     * Check if user is logged in
     */
    fun isLoggedIn(): Boolean {
        return authManager.isLoggedIn()
    }
    
    /**
     * Perform anonymous login
     */
    suspend fun loginAnonymously(): Result<Unit> {
        _connectionState.value = ConnectionState.Connecting
        
        return try {
            val result = authManager.loginAnonymously()
            if (result.isSuccess) {
                Log.d(TAG, "Login successful, starting data sync")
                startDataSync()
                Result.success(Unit)
            } else {
                _connectionState.value = ConnectionState.Error("Login failed: ${result.exceptionOrNull()?.message}")
                Result.failure(result.exceptionOrNull() ?: Exception("Login failed"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Login error", e)
            _connectionState.value = ConnectionState.Error("Login error: ${e.message}")
            Result.failure(e)
        }
    }
    
    /**
     * Login with email and password
     */
    suspend fun loginWithEmailPassword(email: String, password: String): Result<Unit> {
        _connectionState.value = ConnectionState.Connecting
        
        return try {
            // Use the callback-based method from WearAuthManager
            var loginResult: Result<Unit>? = null
            
            authManager.signInWithEmailAndPassword(
                email = email,
                password = password,
                onSuccess = {
                    loginResult = Result.success(Unit)
                },
                onError = { error ->
                    loginResult = Result.failure(Exception(error))
                }
            )
            
            // Wait for callback (simplified - in production use proper coroutine approach)
            while (loginResult == null) {
                kotlinx.coroutines.delay(100)
            }
            
            if (loginResult!!.isSuccess) {
                Log.d(TAG, "Email login successful, starting data sync")
                startDataSync()
                Result.success(Unit)
            } else {
                _connectionState.value = ConnectionState.Error("Login failed")
                loginResult!!
            }
        } catch (e: Exception) {
            Log.e(TAG, "Email login error", e)
            _connectionState.value = ConnectionState.Error("Login error: ${e.message}")
            Result.failure(e)
        }
    }
    
    override fun startListening() {
        Log.d(TAG, "Starting Firebase data client")
        
        if (!isLoggedIn()) {
            Log.d(TAG, "User not logged in, waiting for login")
            _connectionState.value = ConnectionState.Disconnected
            return
        }
        
        // Start data sync directly without Firebase Auth initialization
        startDataSync()
    }
    
    private fun startDataSync() {
        Log.d(TAG, "Starting data synchronization")
        _connectionState.value = ConnectionState.Connecting
        
        // Start real-time listeners
        firebaseService.listenForTaskUpdates()
            .catch { error ->
                Log.e(TAG, "Real-time listener error", error)
                _connectionState.value = ConnectionState.Error("Connection failed: ${error.message}")
                
                // Retry after delay
                delay(5000)
                requestDataFromPhone()
            }
            .onEach { wearData ->
                if (wearData != null) {
                    Log.d(TAG, "Received real-time data update")
                    _wearData.value = wearData
                    _connectionState.value = ConnectionState.Connected
                } else {
                    Log.w(TAG, "Received null data update")
                    _connectionState.value = ConnectionState.Error("No data available")
                }
            }
            .launchIn(scope)
        
        // Initial data load
        scope.launch {
            requestDataFromPhone()
        }
    }
    
    override fun stopListening() {
        Log.d(TAG, "Stopping Firebase data client")
        scope.cancel()
        _connectionState.value = ConnectionState.Disconnected
    }
    
    override suspend fun requestDataFromPhone() {
        Log.d(TAG, "Requesting data from Firebase")
        _connectionState.value = ConnectionState.Connecting
        
        try {
            val currentTask = firebaseService.getCurrentTask()
            val nextTask = firebaseService.getNextTask()
            val emergencyContacts = firebaseService.getEmergencyContacts()
            
            val wearData = WearAppData(
                currentTask = currentTask,
                nextTask = nextTask,
                emergencyContacts = emergencyContacts,
                lastUpdated = System.currentTimeMillis(),
                userId = authManager.getCurrentUserId() ?: ""
            )
            
            _wearData.value = wearData
            _connectionState.value = ConnectionState.Connected
            
            Log.d(TAG, "Data loaded successfully: currentTask=${currentTask?.title}, contacts=${emergencyContacts.size}")
            
        } catch (e: Exception) {
            Log.e(TAG, "Error requesting data", e)
            _connectionState.value = ConnectionState.Error("Failed to load data: ${e.message}")
        }
    }
    
    override suspend fun completeTask(taskId: String, conceptId: String): Result<Unit> {
        Log.d(TAG, "Completing task: $taskId")
        
        return try {
            val result = firebaseService.completeTask(taskId, conceptId)
            
            if (result.isSuccess) {
                // Refresh data after completion
                requestDataFromPhone()
            }
            
            result
        } catch (e: Exception) {
            Log.e(TAG, "Error completing task", e)
            Result.failure(e)
        }
    }
    
    /**
     * Sync health record to Firebase
     */
    suspend fun syncHealthRecord(healthRecord: FirebaseHealthRecord): Result<Unit> {
        Log.d(TAG, "Syncing health record to Firebase: steps=${healthRecord.steps}, hr=${healthRecord.heartRateAvg}")
        
        return try {
            val result = firebaseService.syncHealthRecord(healthRecord)
            
            if (result.isSuccess) {
                Log.d(TAG, "✅ Health record synced successfully")
            } else {
                Log.e(TAG, "❌ Failed to sync health record: ${result.exceptionOrNull()?.message}")
            }
            
            result
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing health record", e)
            Result.failure(e)
        }
    }
    
    override suspend fun triggerEmergencyOnPhone(): Result<Unit> {
        Log.d(TAG, "Triggering emergency with GPS location")
        
        return try {
            // First trigger the emergency
            val emergencyResult = firebaseService.triggerEmergency()
            
            if (emergencyResult.isFailure) {
                return emergencyResult
            }
            
            // Try to get GPS location and update the emergency record
            try {
                val locationService = com.example.neurowear.location.LocationService(context)
                val location = locationService.getCurrentLocation()
                
                if (location != null) {
                    Log.d(TAG, "GPS location obtained, updating emergency record")
                    firebaseService.updateEmergencyLocation(
                        location.latitude,
                        location.longitude,
                        location.accuracy
                    )
                } else {
                    Log.w(TAG, "Could not obtain GPS location for emergency")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error getting GPS location, emergency still triggered", e)
                // Don't fail the emergency trigger if GPS fails
            }
            
            Result.success(Unit)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error triggering emergency", e)
            Result.failure(e)
        }
    }
}