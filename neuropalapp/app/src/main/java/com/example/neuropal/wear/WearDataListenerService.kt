package com.example.neuropal.wear

import android.util.Log
import com.google.android.gms.wearable.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WearDataListenerService : WearableListenerService() {
    
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var phoneDataService: PhoneDataService
    
    companion object {
        private const val TAG = "WearDataListenerService"
        private const val REQUEST_DATA_PATH = "/request_data"
        private const val TASK_COMPLETE_PATH = "/task_complete"
        private const val EMERGENCY_TRIGGER_PATH = "/emergency_trigger"
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "WearDataListenerService created")
        phoneDataService = PhoneDataService(this)
    }
    
    override fun onDataChanged(dataEvents: DataEventBuffer) {
        Log.d(TAG, "onDataChanged called with ${dataEvents.count} events")
        
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED) {
                val item = event.dataItem
                Log.d(TAG, "Data changed for path: ${item.uri.path}")
                
                when (item.uri.path) {
                    REQUEST_DATA_PATH -> {
                        Log.d(TAG, "Wear app requesting data update")
                        serviceScope.launch {
                            phoneDataService.syncDataToWear()
                        }
                    }
                    TASK_COMPLETE_PATH -> {
                        Log.d(TAG, "Task completion from wear")
                        handleTaskCompletion(item)
                    }
                    EMERGENCY_TRIGGER_PATH -> {
                        Log.d(TAG, "Emergency trigger from wear")
                        handleEmergencyTrigger(item)
                    }
                }
            }
        }
    }
    
    override fun onMessageReceived(messageEvent: MessageEvent) {
        Log.d(TAG, "Message received: ${messageEvent.path}")
        
        when (messageEvent.path) {
            REQUEST_DATA_PATH -> {
                Log.d(TAG, "Wear app requesting data via message")
                serviceScope.launch {
                    phoneDataService.syncDataToWear()
                }
            }
            EMERGENCY_TRIGGER_PATH -> {
                Log.d(TAG, "Emergency message from wear")
                // Handle emergency via message if needed
            }
        }
    }
    
    override fun onCapabilityChanged(capabilityInfo: CapabilityInfo) {
        Log.d(TAG, "Capability changed: ${capabilityInfo.name}, nodes: ${capabilityInfo.nodes.size}")
        // When wear device connects/disconnects, sync data
        if (capabilityInfo.nodes.isNotEmpty()) {
            Log.d(TAG, "Wear device connected, syncing data")
            serviceScope.launch {
                phoneDataService.syncDataToWear()
            }
        }
    }
    
    private fun handleTaskCompletion(dataItem: DataItem) {
        try {
            val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
            val taskId = dataMap.getString("taskId")
            val conceptId = dataMap.getString("conceptId")
            val completionType = dataMap.getString("completionType", "ontime")
            
            Log.d(TAG, "Task completion - TaskID: $taskId, ConceptID: $conceptId, Type: $completionType")
            
            if (taskId != null && conceptId != null) {
                serviceScope.launch {
                    phoneDataService.completeTaskFromWear(conceptId, taskId, completionType)
                }
            } else {
                Log.w(TAG, "Invalid task completion data - missing taskId or conceptId")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling task completion", e)
        }
    }
    
    private fun handleEmergencyTrigger(dataItem: DataItem) {
        try {
            val dataMap = DataMapItem.fromDataItem(dataItem).dataMap
            val emergencyType = dataMap.getString("emergencyType", "general")
            val timestamp = dataMap.getLong("timestamp", System.currentTimeMillis())
            
            Log.d(TAG, "Emergency trigger - Type: $emergencyType, Timestamp: $timestamp")
            
            serviceScope.launch {
                phoneDataService.handleEmergencyFromWear(emergencyType, timestamp)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling emergency trigger", e)
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "WearDataListenerService destroyed")
        phoneDataService.cleanup()
    }
}