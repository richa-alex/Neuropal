package com.example.neuropal.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class PhoneDataService(private val context: Context) : DataClient.OnDataChangedListener {
    
    private val dataClient: DataClient = Wearable.getDataClient(context)
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val scope = CoroutineScope(Dispatchers.IO)
    
    companion object {
        private const val TAG = "PhoneDataService"
        private const val WEAR_DATA_PATH = "/neuropal_wear_data"
        private const val REQUEST_DATA_PATH = "/request_data"
        private const val TASK_COMPLETE_PATH = "/task_complete"
    }
    
    init {
        dataClient.addListener(this)
        Log.d(TAG, "PhoneDataService initialized")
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
                        scope.launch {
                            sendDataToWear()
                        }
                    }
                    TASK_COMPLETE_PATH -> {
                        Log.d(TAG, "Task completion from wear")
                        val dataMap = DataMapItem.fromDataItem(item).dataMap
                        val taskId = dataMap.getString("taskId")
                        val conceptId = dataMap.getString("conceptId")
                        if (taskId != null && conceptId != null) {
                            scope.launch {
                                completeTaskFromWear(conceptId, taskId)
                            }
                        }
                    }
                }
            }
        }
    }
    
    private suspend fun sendDataToWear() {
        try {
            Log.d(TAG, "Sending data to wear...")
            val currentTask = getCurrentTask()
            val nextTask = if (currentTask == null) getNextTask() else null // Only get next task if no current task
            val emergencyContacts = getEmergencyContacts()
            val userId = auth.currentUser?.uid ?: ""
            
            val wearData = WearAppData(
                currentTask = currentTask,
                nextTask = nextTask,
                emergencyContacts = emergencyContacts,
                lastUpdated = System.currentTimeMillis(),
                userId = userId
            )
            
            val jsonString = Json.encodeToString(WearAppData.serializer(), wearData)
            Log.d(TAG, "Wear data JSON: $jsonString")
            
            val request = PutDataMapRequest.create(WEAR_DATA_PATH).apply {
                dataMap.putString("data", jsonString)
                dataMap.putLong("timestamp", System.currentTimeMillis())
            }
            
            dataClient.putDataItem(request.asPutDataRequest()).await()
            Log.d(TAG, "Data sent to wear successfully")
        } catch (e: Exception) {
            Log.e(TAG, "Error sending data to wear", e)
        }
    }
    
    private suspend fun getCurrentTask(): CurrentTask? {
        val userId = auth.currentUser?.uid ?: return null
        
        try {
            Log.d(TAG, "Getting current task for user: $userId")
            
            // Get user's concepts
            val userDoc = db.collection("users").document(userId).get().await()
            val concepts = userDoc.get("concepts") as? List<String> ?: return null
            
            Log.d(TAG, "User has ${concepts.size} concepts")
            
            // Load current active task (similar to DashboardScreen logic)
            val currentTime = LocalTime.now()
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            
            for (conceptId in concepts) {
                val tasksSnapshot = db.collection("concepts")
                    .document(conceptId)
                    .collection("tasks")
                    .get()
                    .await()
                
                Log.d(TAG, "Concept $conceptId has ${tasksSnapshot.documents.size} tasks")
                
                for (taskDoc in tasksSnapshot.documents) {
                    val task = taskDoc.data ?: continue
                    val startTime = task["start_time"]?.toString()?.let { 
                        try { LocalTime.parse(it) } catch (e: Exception) { null }
                    }
                    val endTime = task["end_time"]?.toString()?.let { 
                        try { LocalTime.parse(it) } catch (e: Exception) { null }
                    }
                    val repetition = task["repetition"] as? String ?: "none"
                    val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                    
                    // Check if task is active now
                    val isActiveToday = repetition == "daily" || today in customDates
                    val isActiveTime = startTime != null && endTime != null && 
                                     currentTime >= startTime && currentTime <= endTime
                    
                    if (isActiveToday && isActiveTime) {
                        Log.d(TAG, "Found active task: ${task["title"]}")
                        
                        // Check if not already completed today
                        val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                        val completionsSnapshot = db.collection("concepts")
                            .document(conceptId)
                            .collection("tasks")
                            .document(taskDoc.id)
                            .collection("completions")
                            .whereEqualTo("userId", userId)
                            .whereEqualTo("status", "done")
                            .get()
                            .await()
                        
                        val isCompletedToday = completionsSnapshot.documents.any { completion ->
                            val completedAt = completion.getString("completed_at") ?: ""
                            completedAt.startsWith(today)
                        }
                        
                        if (!isCompletedToday) {
                            val timeRemaining = java.time.Duration.between(currentTime, endTime).seconds
                            
                            return CurrentTask(
                                id = taskDoc.id,
                                title = task["title"]?.toString() ?: "Unknown Task",
                                description = task["description"]?.toString() ?: "",
                                startTime = startTime.toString(),
                                endTime = endTime.toString(),
                                timeRemaining = timeRemaining,
                                isActive = true,
                                conceptId = conceptId
                            )
                        }
                    }
                }
            }
            
            Log.d(TAG, "No active task found")
            return null
        } catch (e: Exception) {
            Log.e(TAG, "Error getting current task", e)
            return null
        }
    }
    
    private suspend fun getNextTask(): NextTask? {
        val userId = auth.currentUser?.uid ?: return null
        
        try {
            Log.d(TAG, "Getting next task for user: $userId")
            
            // Get user's concepts
            val userDoc = db.collection("users").document(userId).get().await()
            val concepts = userDoc.get("concepts") as? List<String> ?: return null
            
            Log.d(TAG, "User has ${concepts.size} concepts")
            
            // Load next upcoming task (similar to DashboardScreen logic)
            val currentTime = LocalTime.now()
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            
            val upcomingTasks = mutableListOf<Map<String, Any>>()
            
            for (conceptId in concepts) {
                val tasksSnapshot = db.collection("concepts")
                    .document(conceptId)
                    .collection("tasks")
                    .get()
                    .await()
                
                Log.d(TAG, "Concept $conceptId has ${tasksSnapshot.documents.size} tasks")
                
                for (taskDoc in tasksSnapshot.documents) {
                    val task = taskDoc.data ?: continue
                    val startTime = task["start_time"]?.toString()?.let { 
                        try { LocalTime.parse(it) } catch (e: Exception) { null }
                    }
                    val endTime = task["end_time"]?.toString()?.let { 
                        try { LocalTime.parse(it) } catch (e: Exception) { null }
                    }
                    val repetition = task["repetition"] as? String ?: "none"
                    val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                    
                    // Check if task is for today and in the future
                    val isForToday = repetition == "daily" || today in customDates
                    val isFuture = startTime != null && currentTime < startTime
                    
                    if (isForToday && isFuture) {
                        // Check if not already completed today
                        val completionsSnapshot = db.collection("concepts")
                            .document(conceptId)
                            .collection("tasks")
                            .document(taskDoc.id)
                            .collection("completions")
                            .whereEqualTo("userId", userId)
                            .whereEqualTo("status", "done")
                            .get()
                            .await()
                        
                        val isCompletedToday = completionsSnapshot.documents.any { completion ->
                            val completedAt = completion.getString("completed_at") ?: ""
                            completedAt.startsWith(today)
                        }
                        
                        if (!isCompletedToday) {
                            val taskWithMeta = task.toMutableMap()
                            taskWithMeta["taskId"] = taskDoc.id
                            taskWithMeta["conceptId"] = conceptId
                            taskWithMeta["startTimeObj"] = startTime
                            taskWithMeta["endTimeObj"] = endTime
                            upcomingTasks.add(taskWithMeta)
                        }
                    }
                }
            }
            
            // Find the earliest upcoming task
            val nextTask = upcomingTasks.minByOrNull { 
                it["startTimeObj"] as? LocalTime ?: LocalTime.MAX 
            }
            
            if (nextTask != null) {
                val startTime = nextTask["startTimeObj"] as LocalTime
                val endTime = nextTask["endTimeObj"] as LocalTime
                val timeUntilStart = java.time.Duration.between(currentTime, startTime).seconds
                
                Log.d(TAG, "Found next task: ${nextTask["title"]} starting in $timeUntilStart seconds")
                
                return NextTask(
                    id = nextTask["taskId"] as String,
                    title = nextTask["title"]?.toString() ?: "Unknown Task",
                    description = nextTask["description"]?.toString() ?: "",
                    startTime = startTime.toString(),
                    endTime = endTime.toString(),
                    timeUntilStart = timeUntilStart,
                    conceptId = nextTask["conceptId"] as String
                )
            }
            
            Log.d(TAG, "No next task found")
            return null
        } catch (e: Exception) {
            Log.e(TAG, "Error getting next task", e)
            return null
        }
    }
    
    private suspend fun getEmergencyContacts(): List<EmergencyContact> {
        val userId = auth.currentUser?.uid ?: return getDefaultEmergencyContacts()
        
        try {
            Log.d(TAG, "Getting emergency contacts for user: $userId")
            
            val userDoc = db.collection("users").document(userId).get().await()
            val emergencyContactsData = userDoc.get("emergency_contacts") as? List<Map<String, Any>>
            
            return if (emergencyContactsData != null && emergencyContactsData.isNotEmpty()) {
                emergencyContactsData.map { contact ->
                    EmergencyContact(
                        name = contact["name"]?.toString() ?: "Unknown",
                        phoneNumber = contact["phone"]?.toString() ?: "",
                        relationship = contact["relationship"]?.toString() ?: "Contact"
                    )
                }
            } else {
                Log.d(TAG, "No emergency contacts found, using defaults")
                getDefaultEmergencyContacts()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting emergency contacts", e)
            return getDefaultEmergencyContacts()
        }
    }
    
    private fun getDefaultEmergencyContacts(): List<EmergencyContact> {
        return listOf(
            EmergencyContact(
                name = "Emergency Services",
                phoneNumber = "911",
                relationship = "Emergency"
            ),
            EmergencyContact(
                name = "Poison Control",
                phoneNumber = "1-800-222-1222",
                relationship = "Emergency"
            )
        )
    }
    
    private suspend fun completeTaskFromWear(conceptId: String, taskId: String) {
        completeTaskFromWear(conceptId, taskId, "ontime")
    }
    
    suspend fun completeTaskFromWear(conceptId: String, taskId: String, completionType: String) {
        val userId = auth.currentUser?.uid ?: return
        
        try {
            Log.d(TAG, "Completing task from wear: $taskId with type: $completionType")
            
            val completionId = "${userId}_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}"
            val completionData = mapOf(
                "userId" to userId,
                "status" to "done",
                "completed_at" to LocalDateTime.now().toString(),
                "completion_type" to completionType,
                "completed_via" to "wear"
            )
            
            db.collection("concepts")
                .document(conceptId)
                .collection("tasks")
                .document(taskId)
                .collection("completions")
                .document(completionId)
                .set(completionData)
                .await()
            
            // Award points based on completion type
            val pointsEarned = when (completionType) {
                "fast" -> 50
                "ontime" -> 30
                "late" -> 10
                else -> 20
            }
            
            // Update user points
            try {
                val userDoc = db.collection("users").document(userId).get().await()
                val currentPoints = userDoc.getLong("points")?.toInt() ?: 0
                val newPoints = currentPoints + pointsEarned
                
                db.collection("users").document(userId)
                    .update("points", newPoints)
                    .await()
                
                Log.d(TAG, "Task completed successfully from wear, awarded $pointsEarned points")
            } catch (e: Exception) {
                Log.e(TAG, "Error updating points for wear completion", e)
            }
            
            Log.d(TAG, "Task completed successfully from wear")
            
            // Send updated data back to wear
            sendDataToWear()
        } catch (e: Exception) {
            Log.e(TAG, "Error completing task from wear", e)
        }
    }
    
    suspend fun handleEmergencyFromWear(emergencyType: String, timestamp: Long) {
        val userId = auth.currentUser?.uid ?: return
        
        try {
            Log.d(TAG, "Handling emergency from wear: $emergencyType")
            
            // Store emergency event in Firestore
            val emergencyData = mapOf(
                "userId" to userId,
                "emergencyType" to emergencyType,
                "timestamp" to timestamp,
                "triggeredVia" to "wear",
                "handled" to false,
                "createdAt" to LocalDateTime.now().toString()
            )
            
            db.collection("emergency_events")
                .add(emergencyData)
                .await()
            
            Log.d(TAG, "Emergency event stored successfully")
            
            // Here you could add additional emergency handling logic:
            // - Send notifications to caregivers
            // - Trigger location sharing
            // - Call emergency services if configured
            
        } catch (e: Exception) {
            Log.e(TAG, "Error handling emergency from wear", e)
        }
    }
    
    // Public method to manually trigger data sync
    fun syncDataToWear() {
        scope.launch {
            sendDataToWear()
        }
    }
    
    fun cleanup() {
        dataClient.removeListener(this)
        Log.d(TAG, "PhoneDataService cleaned up")
    }
}