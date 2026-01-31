package com.example.neurowear.data

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.android.gms.wearable.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlin.math.min
import kotlin.math.pow

/**
 * Implementation of WearDataClient for managing communication between watch and phone apps
 */
class WearDataClientImpl(
    private val context: Context
) : WearDataClient, DataClient.OnDataChangedListener, CapabilityClient.OnCapabilityChangedListener {

    private val dataClient: DataClient = Wearable.getDataClient(context)
    private val capabilityClient: CapabilityClient = Wearable.getCapabilityClient(context)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val offlineDataManager = OfflineDataManager(context)
    
    private val _wearData = MutableStateFlow<WearAppData?>(null)
    override val wearData: StateFlow<WearAppData?> = _wearData.asStateFlow()
    
    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()
    
    private val json = Json { 
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    
    // Retry mechanism with exponential backoff
    private val retryStrategy = RetryStrategy()
    private var currentRetryAttempt = 0
    private var retryJob: Job? = null
    
    // Circuit breaker pattern
    private var circuitBreakerState = CircuitBreakerState.CLOSED
    private var failureCount = 0
    private var lastFailureTime = 0L
    
    companion object {
        private const val TAG = "WearDataClient"
        private const val DATA_PATH = "/neuropal_wear_data"
        private const val REQUEST_PATH = "/request_data"
        private const val TASK_COMPLETE_PATH = "/task_complete"
        private const val EMERGENCY_TRIGGER_PATH = "/emergency_trigger"
        private const val DATA_KEY = "data" // Fixed: Changed from "wear_app_data" to "data"
        private const val PHONE_APP_CAPABILITY = "neuropal_phone_app"
        
        private const val MAX_FAILURES = 5
        private const val CIRCUIT_BREAKER_TIMEOUT = 30000L // 30 seconds
    }
    
    override fun startListening() {
        Log.d(TAG, "Starting to listen for data changes")
        dataClient.addListener(this)
        capabilityClient.addListener(this, PHONE_APP_CAPABILITY)
        
        // Load offline data first
        loadOfflineDataIfAvailable()
        
        _connectionState.value = ConnectionState.Connecting
        
        // Check phone app capability and request initial data
        scope.launch {
            checkPhoneAppCapability()
            delay(2000) // Give capability check time to complete
            
            // Always try to request data, even if capability check fails
            // The phone might be available but capability discovery isn't working
            Log.d(TAG, "Attempting initial data request regardless of capability status")
            requestDataWithRetry()
            
            // Also query for any existing data items
            delay(3000) // Wait for request to be processed
            queryExistingDataItems()
        }
    }
    
    private fun loadOfflineDataIfAvailable() {
        val offlineData = offlineDataManager.loadLastKnownData()
        if (offlineData != null) {
            _wearData.value = offlineData
            
            if (offlineDataManager.isDataStale()) {
                _connectionState.value = ConnectionState.Disconnected
                Log.d(TAG, "Loaded stale offline data, will try to connect")
            } else {
                // If we have recent offline data, show as connected until we try to refresh
                _connectionState.value = ConnectionState.Connected
                Log.d(TAG, "Loaded recent offline data, showing as connected")
            }
        } else if (!offlineDataManager.wasPhoneAppAvailable()) {
            _connectionState.value = ConnectionState.Error("Phone app not found. Please install NeuroPal on your phone.")
        }
    }
    
    override fun stopListening() {
        Log.d(TAG, "Stopping data listener")
        dataClient.removeListener(this)
        capabilityClient.removeListener(this)
        retryJob?.cancel()
        scope.cancel()
    }
    
    override suspend fun requestDataFromPhone() {
        Log.d(TAG, "Manual data request triggered")
        
        // First try the normal request
        requestDataWithRetry()
        
        // Also immediately try to query all existing data items more aggressively
        scope.launch {
            delay(2000) // Wait 2 seconds for the request to be processed
            Log.d(TAG, "Performing aggressive data search")
            queryAllDataItemsAggressively()
        }
    }
    
    private suspend fun queryAllDataItemsAggressively() {
        try {
            Log.d(TAG, "Aggressive search: Querying ALL data items")
            val dataItems = dataClient.getDataItems().await()
            
            Log.d(TAG, "Aggressive search: Found ${dataItems.count} total data items")
            for (dataItem in dataItems) {
                val path = dataItem.uri.path
                Log.d(TAG, "Aggressive search: Checking item at path: $path")
                
                // Try to get data from ANY item that might have JSON data
                try {
                    val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
                    Log.d(TAG, "Aggressive search: DataMap keys for $path: ${dataMap.keySet()}")
                    
                    // Look for any key that might contain our data
                    for (key in dataMap.keySet()) {
                        val value = dataMap.getString(key)
                        if (value != null && value.contains("currentTask") && value.contains("emergencyContacts")) {
                            Log.d(TAG, "Aggressive search: Found potential task data in $path with key $key")
                            Log.d(TAG, "Aggressive search: Data preview: ${value.take(200)}...")
                            
                            // Try to parse this as our data
                            try {
                                val wearAppData = json.decodeFromString<WearAppData>(value)
                                Log.d(TAG, "Aggressive search: Successfully parsed data from $path!")
                                _wearData.value = wearAppData
                                _connectionState.value = ConnectionState.Connected
                                offlineDataManager.saveWearData(wearAppData)
                                return // Success! Exit the search
                            } catch (e: Exception) {
                                Log.w(TAG, "Aggressive search: Failed to parse data from $path: ${e.message}")
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Aggressive search: Failed to read data from $path: ${e.message}")
                }
            }
            dataItems.release()
            Log.d(TAG, "Aggressive search: No valid task data found in any data item")
        } catch (e: Exception) {
            Log.e(TAG, "Aggressive search failed", e)
        }
    }
    
    private suspend fun queryExistingDataItems() {
        try {
            Log.d(TAG, "Querying existing data items")
            val dataItems = dataClient.getDataItems().await()
            
            Log.d(TAG, "Found ${dataItems.count} existing data items")
            for (dataItem in dataItems) {
                Log.d(TAG, "Existing data item: ${dataItem.uri.path}")
                
                // Try to handle any data item that might contain our data
                when {
                    dataItem.uri.path == DATA_PATH -> {
                        Log.d(TAG, "Found exact match for DATA_PATH, processing")
                        handleWearDataUpdate(dataItem)
                        break
                    }
                    dataItem.uri.path == "/neuropal_wear_data" -> {
                        Log.d(TAG, "Found legacy neuropal_wear_data path, processing")
                        handleWearDataUpdate(dataItem)
                        break
                    }
                    dataItem.uri.path?.contains("neuropal") == true -> {
                        Log.d(TAG, "Found potential neuropal data at ${dataItem.uri.path}, trying to process")
                        handleWearDataUpdate(dataItem)
                        break
                    }
                    dataItem.uri.path?.contains("wear") == true -> {
                        Log.d(TAG, "Found potential wear data at ${dataItem.uri.path}, trying to process")
                        handleWearDataUpdate(dataItem)
                        break
                    }
                }
            }
            dataItems.release()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query existing data items", e)
        }
    }
    
    // Diagnostic method for debugging
    suspend fun testConnection(): String {
        return try {
            val capabilityInfo = capabilityClient.getCapability(PHONE_APP_CAPABILITY, CapabilityClient.FILTER_ALL).await()
            val hasPhoneApp = capabilityInfo.nodes.isNotEmpty()
            
            val diagnostics = buildString {
                appendLine("=== Wear Data Client Diagnostics ===")
                appendLine("Phone app capability: $hasPhoneApp")
                appendLine("Available nodes: ${capabilityInfo.nodes.size}")
                capabilityInfo.nodes.forEach { node ->
                    appendLine("  - Node: ${node.displayName} (${node.id})")
                }
                appendLine("Connection state: ${_connectionState.value}")
                appendLine("Current data: ${if (_wearData.value != null) "Available" else "None"}")
                appendLine("Circuit breaker: $circuitBreakerState")
                appendLine("Retry attempt: $currentRetryAttempt")
                appendLine("Failure count: $failureCount")
            }
            
            Log.d(TAG, diagnostics)
            diagnostics
        } catch (e: Exception) {
            val error = "Diagnostics failed: ${e.message}"
            Log.e(TAG, error, e)
            error
        }
    }
    
    private suspend fun requestDataWithRetry() {
        if (circuitBreakerState == CircuitBreakerState.OPEN) {
            if (System.currentTimeMillis() - lastFailureTime > CIRCUIT_BREAKER_TIMEOUT) {
                circuitBreakerState = CircuitBreakerState.HALF_OPEN
                Log.d(TAG, "Circuit breaker moving to HALF_OPEN state")
            } else {
                Log.d(TAG, "Circuit breaker is OPEN, skipping request")
                _connectionState.value = ConnectionState.Error("Service temporarily unavailable")
                return
            }
        }
        
        // Check if phone app is available before sending request
        val phoneAvailable = isPhoneAppAvailable()
        Log.d(TAG, "Phone app availability: $phoneAvailable")
        
        if (!phoneAvailable) {
            Log.w(TAG, "Phone app not available via capability, but trying request anyway")
            // Don't return here - try the request anyway as capability discovery might be failing
        }
        
        try {
            Log.d(TAG, "Requesting data from phone (attempt ${currentRetryAttempt + 1})")
            _connectionState.value = ConnectionState.Connecting
            
            val request = PutDataMapRequest.create(REQUEST_PATH).apply {
                dataMap.putLong("timestamp", System.currentTimeMillis())
                dataMap.putInt("retryAttempt", currentRetryAttempt)
            }
            
            dataClient.putDataItem(request.asPutDataRequest()).await()
            Log.d(TAG, "Data request sent successfully")
            
            // Schedule a timeout to check if we got a response
            scope.launch {
                delay(10000) // Wait 10 seconds for phone response
                if (_connectionState.value is ConnectionState.Connecting) {
                    Log.w(TAG, "No response from phone after 10 seconds, trying query existing data")
                    queryExistingDataItems()
                    
                    // If still no data after querying, try one more request
                    delay(5000)
                    if (_connectionState.value is ConnectionState.Connecting) {
                        Log.w(TAG, "Still no data, attempting final retry")
                        if (currentRetryAttempt < retryStrategy.maxRetries) {
                            currentRetryAttempt++
                            requestDataWithRetry()
                        } else {
                            _connectionState.value = ConnectionState.Error("Phone app not responding")
                        }
                    }
                }
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Failed to request data from phone", e)
            handleRequestFailure(e)
        }
    }
    
    private suspend fun handleRequestFailure(exception: Exception) {
        failureCount++
        lastFailureTime = System.currentTimeMillis()
        
        if (failureCount >= MAX_FAILURES) {
            circuitBreakerState = CircuitBreakerState.OPEN
            Log.w(TAG, "Circuit breaker opened due to repeated failures")
            _connectionState.value = ConnectionState.Error("Connection failed repeatedly")
            return
        }
        
        currentRetryAttempt++
        val delay = retryStrategy.calculateDelay(currentRetryAttempt)
        
        _connectionState.value = ConnectionState.Error("Retrying in ${delay / 1000}s...")
        
        if (currentRetryAttempt <= retryStrategy.maxRetries) {
            Log.d(TAG, "Scheduling retry in ${delay}ms")
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(delay)
                requestDataWithRetry()
            }
        } else {
            Log.e(TAG, "Max retry attempts reached")
            
            // Check if we have offline data to fall back to
            val offlineData = offlineDataManager.loadLastKnownData()
            if (offlineData != null) {
                _wearData.value = offlineData
                _connectionState.value = ConnectionState.Disconnected
                Log.d(TAG, "Falling back to offline data")
            } else {
                offlineDataManager.markPhoneAppUnavailable()
                _connectionState.value = ConnectionState.Error("Phone app not available. Please check your phone.")
            }
        }
    }
    
    override suspend fun completeTask(taskId: String, conceptId: String): Result<Unit> {
        return try {
            Log.d(TAG, "Completing task: $taskId")
            
            val request = PutDataMapRequest.create(TASK_COMPLETE_PATH).apply {
                dataMap.putString("taskId", taskId)
                dataMap.putString("conceptId", conceptId)
                dataMap.putLong("timestamp", System.currentTimeMillis())
                dataMap.putString("completedVia", "wear")
            }
            
            dataClient.putDataItem(request.asPutDataRequest()).await()
            Log.d(TAG, "Task completion sent successfully")
            
            // Request updated data after completion
            requestDataFromPhone()
            
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to complete task", e)
            Result.failure(e)
        }
    }
    
    override suspend fun triggerEmergencyOnPhone(): Result<Unit> {
        return try {
            Log.d(TAG, "Triggering emergency on phone")
            
            val request = PutDataMapRequest.create(EMERGENCY_TRIGGER_PATH).apply {
                dataMap.putLong("timestamp", System.currentTimeMillis())
                dataMap.putString("triggeredFrom", "wear")
                dataMap.putString("emergencyType", "manual_trigger")
            }
            
            dataClient.putDataItem(request.asPutDataRequest()).await()
            Log.d(TAG, "Emergency trigger sent successfully")
            
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger emergency on phone", e)
            Result.failure(e)
        }
    }
    
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        Log.d(TAG, "Data changed event received with ${dataEvents.count} events")
        
        for (event in dataEvents) {
            Log.d(TAG, "Processing event type: ${event.type}")
            if (event.type == DataEvent.TYPE_CHANGED) {
                val dataItem = event.dataItem
                Log.d(TAG, "Data item changed: ${dataItem.uri.path}")
                Log.d(TAG, "Data item URI: ${dataItem.uri}")
                
                when (dataItem.uri.path) {
                    DATA_PATH -> {
                        Log.d(TAG, "Handling wear data update for correct path")
                        handleWearDataUpdate(dataItem)
                    }
                    "/neuropal_wear_data" -> {
                        Log.d(TAG, "Handling wear data update for legacy path")
                        handleWearDataUpdate(dataItem)
                    }
                    REQUEST_PATH -> {
                        Log.d(TAG, "Received our own request data event, waiting for phone response")
                        // Don't immediately retry - let the phone respond first
                        // The phone should see this request and send data back
                        // We'll only retry if we don't get data within a reasonable time
                    }
                    else -> {
                        Log.d(TAG, "Checking unknown data item with path: ${dataItem.uri.path}")
                        // Let's also try to handle any data that might contain our data
                        val path = dataItem.uri.path
                        if (path != null && (path.contains("neuropal") || path.contains("wear") || path.contains("data"))) {
                            Log.d(TAG, "Attempting to handle potential neuropal data from path: $path")
                            handleWearDataUpdate(dataItem)
                        } else {
                            Log.d(TAG, "Ignoring data item with path: ${dataItem.uri.path}")
                        }
                    }
                }
            } else {
                Log.d(TAG, "Ignoring event type: ${event.type}")
            }
        }
    }
    
    private fun handleWearDataUpdate(dataItem: DataItem) {
        try {
            Log.d(TAG, "Starting to handle wear data update")
            val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
            Log.d(TAG, "DataMap keys: ${dataMap.keySet()}")
            
            val jsonData = dataMap.getString(DATA_KEY)
            Log.d(TAG, "Retrieved JSON data: $jsonData")
            
            if (jsonData != null) {
                Log.d(TAG, "JSON data is not null, length: ${jsonData.length}")
                
                // Validate JSON before parsing
                if (isValidJson(jsonData)) {
                    Log.d(TAG, "JSON is valid, attempting to parse")
                    val wearAppData = json.decodeFromString<WearAppData>(jsonData)
                    Log.d(TAG, "Successfully parsed wear data: currentTask=${wearAppData.currentTask?.title}, nextTask=${wearAppData.nextTask?.title}, contacts=${wearAppData.emergencyContacts.size}")
                    
                    _wearData.value = wearAppData
                    _connectionState.value = ConnectionState.Connected
                    
                    // Save data for offline access
                    offlineDataManager.saveWearData(wearAppData)
                    
                    Log.d(TAG, "Successfully processed and saved wear data")
                    
                    // Reset retry state on successful data reception
                    currentRetryAttempt = 0
                    failureCount = 0
                    circuitBreakerState = CircuitBreakerState.CLOSED
                } else {
                    Log.w(TAG, "Received invalid JSON data: $jsonData")
                    _connectionState.value = ConnectionState.Error("Invalid data format")
                    // Retry on invalid data after a delay
                    scope.launch {
                        delay(2000) // Wait 2 seconds before retrying
                        requestDataWithRetry()
                    }
                }
            } else {
                Log.w(TAG, "No data found in data item with key: $DATA_KEY")
                Log.w(TAG, "Available keys: ${dataMap.keySet()}")
                _connectionState.value = ConnectionState.Error("No data received")
                // Retry on missing data after a delay
                scope.launch {
                    delay(1000) // Wait 1 second before retrying
                    requestDataWithRetry()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse wear data", e)
            Log.e(TAG, "Exception details: ${e.message}")
            _connectionState.value = ConnectionState.Error("Failed to parse data: ${e.message}")
            // Retry on parsing error after a delay
            scope.launch {
                delay(3000) // Wait 3 seconds before retrying
                requestDataWithRetry()
            }
        }
    }
    
    private fun isValidJson(jsonString: String): Boolean {
        return try {
            json.parseToJsonElement(jsonString)
            true
        } catch (e: Exception) {
            false
        }
    }
    
    // Capability checking methods
    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        Log.d(TAG, "Capability changed: ${capabilityInfo.name}, nodes: ${capabilityInfo.nodes.size}")
        
        if (capabilityInfo.name == PHONE_APP_CAPABILITY) {
            val hasPhoneApp = capabilityInfo.nodes.isNotEmpty()
            Log.d(TAG, "Phone app capability: $hasPhoneApp")
            
            if (hasPhoneApp) {
                Log.d(TAG, "Phone app detected, requesting data")
                scope.launch {
                    requestDataWithRetry()
                }
            } else {
                Log.w(TAG, "Phone app not available")
                _connectionState.value = ConnectionState.Error("Phone app not available")
            }
        }
    }
    
    private suspend fun checkPhoneAppCapability() {
        try {
            Log.d(TAG, "Checking phone app capability")
            val capabilityInfo = capabilityClient.getCapability(PHONE_APP_CAPABILITY, CapabilityClient.FILTER_ALL).await()
            val hasPhoneApp = capabilityInfo.nodes.isNotEmpty()
            
            Log.d(TAG, "Phone app capability check result: $hasPhoneApp")
            
            if (!hasPhoneApp) {
                _connectionState.value = ConnectionState.Error("Phone app not found. Please install NeuroPal on your phone.")
                offlineDataManager.markPhoneAppUnavailable()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check phone app capability", e)
            _connectionState.value = ConnectionState.Error("Failed to check phone connection")
        }
    }
    
    private suspend fun isPhoneAppAvailable(): Boolean {
        return try {
            val capabilityInfo = capabilityClient.getCapability(PHONE_APP_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await()
            val isAvailable = capabilityInfo.nodes.isNotEmpty()
            Log.d(TAG, "Phone app availability check: $isAvailable")
            isAvailable
        } catch (e: Exception) {
            Log.e(TAG, "Failed to check phone app availability", e)
            false
        }
    }
}

/**
 * Retry strategy with exponential backoff
 */
private class RetryStrategy {
    val baseDelay = 1000L // 1 second
    val maxDelay = 30000L // 30 seconds
    val maxRetries = 5
    
    fun calculateDelay(attemptNumber: Int): Long {
        return min(baseDelay * (2.0.pow(attemptNumber)).toLong(), maxDelay)
    }
}

/**
 * Circuit breaker states
 */
private enum class CircuitBreakerState {
    CLOSED,    // Normal operation
    OPEN,      // Fast-fail mode
    HALF_OPEN  // Testing recovery
}

/**
 * Extension function to await DataClient operations
 */
private suspend fun <T> Task<T>.await(): T {
    return suspendCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (task.exception != null) {
                continuation.resumeWithException(task.exception!!)
            } else {
                continuation.resume(task.result)
            }
        }
    }
}