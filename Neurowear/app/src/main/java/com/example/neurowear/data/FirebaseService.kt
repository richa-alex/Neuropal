package com.example.neurowear.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.functions.FirebaseFunctions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Firebase service for direct database access from watch
 * Replaces unreliable Wear OS Data Layer with direct Firebase connection
 */
class FirebaseService {
    private val firestore = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val functions = FirebaseFunctions.getInstance()
    
    companion object {
        private const val TAG = "FirebaseService"
    }
    
    /**
     * Get current active task for the user
     */
    suspend fun getCurrentTask(): CurrentTask? {
        return try {
            // Get user ID from auth manager instead of Firebase Auth
            val userId = getCurrentUserId()
            if (userId == null) {
                Log.w(TAG, "No user ID available")
                return null
            }
            
            Log.d(TAG, "Getting current task for user: $userId")
            
            // Get user's concepts
            val userDoc = firestore.collection("users").document(userId).get().await()
            val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
            
            if (concepts.isEmpty()) {
                Log.d(TAG, "No concepts found for user")
                return null
            }
            
            Log.d(TAG, "User concepts: $concepts")
            
            // Load current active task (using phone app structure)
            val currentTime = LocalTime.now()
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            
            for (conceptId in concepts) {
                val tasksSnapshot = firestore.collection("concepts")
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
                        val completionsSnapshot = firestore.collection("concepts")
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
            
            Log.d(TAG, "No current active task found")
            null
            
        } catch (e: Exception) {
            Log.e(TAG, "Error getting current task", e)
            null
        }
    }
    
    /**
     * Get current user ID from auth manager
     */
    private fun getCurrentUserId(): String? {
        // First try to get from Firebase Auth (if properly authenticated)
        val firebaseUserId = auth.currentUser?.uid
        if (firebaseUserId != null) {
            Log.d(TAG, "Using Firebase Auth user ID: $firebaseUserId")
            return firebaseUserId
        }
        
        // Fallback to hardcoded user ID (for shared user approach)
        Log.d(TAG, "Using fallback user ID: BDl7TNChmYdqSWdd1a3q1ySC2YH2")
        return "BDl7TNChmYdqSWdd1a3q1ySC2YH2"
    }
    
    /**
     * Get next upcoming task
     */
    suspend fun getNextTask(): NextTask? {
        return try {
            val userId = getCurrentUserId()
            if (userId == null) {
                Log.w(TAG, "No user ID available")
                return null
            }
            
            Log.d(TAG, "Getting next task for user: $userId")
            
            // Get user's concepts
            val userDoc = firestore.collection("users").document(userId).get().await()
            val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
            
            if (concepts.isEmpty()) {
                Log.d(TAG, "No concepts found for user")
                return null
            }
            
            Log.d(TAG, "User has ${concepts.size} concepts")
            
            // Load next upcoming task (using phone app structure)
            val currentTime = LocalTime.now()
            val today = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            var nextTask: NextTask? = null
            var earliestTime: LocalTime? = null
            
            for (conceptId in concepts) {
                val tasksSnapshot = firestore.collection("concepts")
                    .document(conceptId)
                    .collection("tasks")
                    .get()
                    .await()
                
                for (taskDoc in tasksSnapshot.documents) {
                    val task = taskDoc.data ?: continue
                    val startTime = task["start_time"]?.toString()?.let { 
                        try { LocalTime.parse(it) } catch (e: Exception) { null }
                    }
                    val repetition = task["repetition"] as? String ?: "none"
                    val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                    
                    // Check if task is scheduled for today
                    val isActiveToday = repetition == "daily" || today in customDates
                    
                    if (isActiveToday && startTime != null && startTime > currentTime) {
                        // Check if not already completed today
                        val completionsSnapshot = firestore.collection("concepts")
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
                        
                        if (!isCompletedToday && (earliestTime == null || startTime < earliestTime)) {
                            earliestTime = startTime
                            val timeUntilStart = java.time.Duration.between(currentTime, startTime).seconds
                            nextTask = NextTask(
                                id = taskDoc.id,
                                title = task["title"]?.toString() ?: "Unknown Task",
                                description = task["description"]?.toString() ?: "",
                                startTime = startTime.toString(),
                                endTime = task["end_time"]?.toString() ?: "",
                                timeUntilStart = timeUntilStart,
                                conceptId = conceptId
                            )
                        }
                    }
                }
            }
            
            if (nextTask != null) {
                Log.d(TAG, "Found next task: ${nextTask.title} at ${nextTask.startTime}")
            } else {
                Log.d(TAG, "No next task found")
            }
            
            return nextTask
            
        } catch (e: Exception) {
            Log.e(TAG, "Error getting next task", e)
            null
        }
    }
    
    /**
     * Get emergency contacts for the user
     */
    suspend fun getEmergencyContacts(): List<EmergencyContact> {
        return try {
            val userId = getCurrentUserId()
            if (userId == null) {
                Log.w(TAG, "No user ID available")
                return getDefaultEmergencyContacts()
            }
            
            Log.d(TAG, "Getting emergency contacts for user: $userId")
            
            val userDoc = firestore.collection("users").document(userId).get().await()
            val emergencyContactsData = userDoc.get("emergencyContacts") as? List<Map<String, Any>> ?: emptyList()
            
            val contacts = emergencyContactsData.map { contactData ->
                EmergencyContact(
                    name = contactData["name"] as? String ?: "Unknown",
                    phoneNumber = contactData["phoneNumber"] as? String ?: "",
                    relationship = contactData["relationship"] as? String ?: "Emergency"
                )
            }
            
            // Add default emergency contacts if none exist
            if (contacts.isEmpty()) {
                return getDefaultEmergencyContacts()
            }
            
            Log.d(TAG, "Found ${contacts.size} emergency contacts")
            return contacts
            
        } catch (e: Exception) {
            Log.e(TAG, "Error getting emergency contacts", e)
            return getDefaultEmergencyContacts()
        }
    }
    
    private fun getDefaultEmergencyContacts(): List<EmergencyContact> {
        return listOf(
            EmergencyContact("Emergency Services", "911", "Emergency"),
            EmergencyContact("Poison Control", "1-800-222-1222", "Emergency")
        )
    }
    
    /**
     * Complete a task from the watch
     */
    suspend fun completeTask(taskId: String, conceptId: String): Result<Unit> {
        return try {
            val userId = getCurrentUserId()
            if (userId == null) {
                return Result.failure(Exception("No user ID available"))
            }
            
            Log.d(TAG, "Completing task: $taskId for user: $userId")
            
            // Use the same structure as phone app: concepts/{conceptId}/tasks/{taskId}/completions/{completionId}
            val completionId = "${userId}_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}"
            val completionData = mapOf(
                "userId" to userId,
                "status" to "done",
                "completed_at" to LocalDateTime.now().toString(),
                "completion_type" to "ontime",
                "completed_via" to "wear"
            )
            
            firestore.collection("concepts")
                .document(conceptId)
                .collection("tasks")
                .document(taskId)
                .collection("completions")
                .document(completionId)
                .set(completionData)
                .await()
            
            Log.d(TAG, "Task completed successfully")
            Result.success(Unit)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error completing task", e)
            Result.failure(e)
        }
    }
    
    /**
     * Trigger emergency from watch
     */
    suspend fun triggerEmergency(): Result<Unit> {
        return try {
            val userId = getCurrentUserId()
            if (userId == null) {
                return Result.failure(Exception("No user ID available"))
            }
            
            Log.d(TAG, "Triggering emergency for user: $userId")
            
            val timestamp = System.currentTimeMillis()
            
            // Create emergency record
            val emergencyData = mapOf(
                "userId" to userId,
                "triggeredAt" to timestamp,
                "triggeredFrom" to "wear",
                "emergencyType" to "manual_trigger",
                "status" to "active"
            )
            
            firestore.collection("emergencies").add(emergencyData).await()
            
            // Create basic location record (GPS will be added separately)
            val locationData = mapOf(
                "userId" to userId,
                "emergency" to true,
                "timestamp" to timestamp,
                "source" to "wear"
            )
            
            firestore.collection("locations").document(userId).set(locationData).await()
            
            // Trigger emergency function (if available)
            try {
                val data = mapOf("userId" to userId, "source" to "wear")
                functions.getHttpsCallable("triggerEmergency").call(data).await()
            } catch (e: Exception) {
                Log.w(TAG, "Emergency function call failed, but emergency recorded", e)
            }
            
            Log.d(TAG, "Emergency triggered successfully")
            Result.success(Unit)
            
        } catch (e: Exception) {
            Log.e(TAG, "Error triggering emergency", e)
            Result.failure(e)
        }
    }
    
    /**
     * Update location record with GPS coordinates (matches Android app format)
     */
    suspend fun updateEmergencyLocation(latitude: Double, longitude: Double, accuracy: Float): Result<Unit> {
        return try {
            val userId = getCurrentUserId()
            if (userId == null) {
                return Result.failure(Exception("No user ID available"))
            }
            
            Log.d(TAG, "✅ Updating emergency location: $latitude, $longitude, accuracy: ${accuracy}m")
            
            // Create location data matching Android app format exactly
            val locationData = mapOf(
                "userId" to userId,
                "latitude" to latitude,
                "longitude" to longitude,
                "accuracy" to accuracy,
                "timestamp" to System.currentTimeMillis(),
                "emergency" to true,
                "source" to "wear",
                "gpsTimestamp" to System.currentTimeMillis()
            )
            
            Log.d(TAG, "💾 Saving location data to 'locations' collection...")
            Log.d(TAG, "Location data: $locationData")
            
            // Use userId as document ID to match Android app behavior
            firestore.collection("locations").document(userId).set(locationData).await()
            
            Log.d(TAG, "✅ Emergency location data saved successfully!")
            Result.success(Unit)
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error updating emergency location", e)
            Result.failure(e)
        }
    }
    
    /**
     * Listen for real-time task updates
     */
    fun listenForTaskUpdates(): Flow<WearAppData?> = callbackFlow {
        val userId = getCurrentUserId()
        if (userId == null) {
            Log.w(TAG, "No user ID available for real-time updates")
            trySend(null)
            close()
            return@callbackFlow
        }
        
        Log.d(TAG, "Starting real-time task listener for user: $userId")
        
        // Listen for task changes
        val taskListener = firestore.collection("tasks")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Task listener error", error)
                    return@addSnapshotListener
                }
                
                Log.d(TAG, "Tasks updated, refreshing data")
                // Trigger data refresh
                CoroutineScope(Dispatchers.IO).launch {
                    val currentTask = getCurrentTask()
                    val nextTask = getNextTask()
                    val emergencyContacts = getEmergencyContacts()
                    
                    val wearData = WearAppData(
                        currentTask = currentTask,
                        nextTask = nextTask,
                        emergencyContacts = emergencyContacts,
                        lastUpdated = System.currentTimeMillis(),
                        userId = userId
                    )
                    
                    trySend(wearData)
                }
            }
        
        // Listen for completion changes
        val completionListener = firestore.collection("completions")
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Completion listener error", error)
                    return@addSnapshotListener
                }
                
                Log.d(TAG, "Completions updated, refreshing data")
                // Trigger data refresh
                CoroutineScope(Dispatchers.IO).launch {
                    val currentTask = getCurrentTask()
                    val nextTask = getNextTask()
                    val emergencyContacts = getEmergencyContacts()
                    
                    val wearData = WearAppData(
                        currentTask = currentTask,
                        nextTask = nextTask,
                        emergencyContacts = emergencyContacts,
                        lastUpdated = System.currentTimeMillis(),
                        userId = userId
                    )
                    
                    trySend(wearData)
                }
            }
        
        awaitClose {
            Log.d(TAG, "Stopping real-time listeners")
            taskListener.remove()
            completionListener.remove()
        }
    }
    
    // Helper functions
    private fun isTaskForToday(task: Map<String, Any>, today: String): Boolean {
        val repetition = task["repetition"] as? String ?: "daily"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        
        return when (repetition) {
            "daily" -> true
            "custom" -> customDates.contains(today)
            else -> true
        }
    }
    
    private fun isTimeInRange(currentTime: String, startTime: String, endTime: String): Boolean {
        return try {
            val current = LocalTime.parse(currentTime, DateTimeFormatter.ofPattern("HH:mm"))
            val start = LocalTime.parse(startTime, DateTimeFormatter.ofPattern("HH:mm"))
            val end = LocalTime.parse(endTime, DateTimeFormatter.ofPattern("HH:mm"))
            
            if (start.isBefore(end)) {
                // Same day range
                current.isAfter(start) && current.isBefore(end)
            } else {
                // Crosses midnight
                current.isAfter(start) || current.isBefore(end)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing time range", e)
            false
        }
    }
    
    private fun calculateTimeRemaining(currentTime: String, endTime: String): Long {
        return try {
            val current = LocalTime.parse(currentTime, DateTimeFormatter.ofPattern("HH:mm"))
            val end = LocalTime.parse(endTime, DateTimeFormatter.ofPattern("HH:mm"))
            
            val currentSeconds = current.toSecondOfDay()
            val endSeconds = end.toSecondOfDay()
            
            if (endSeconds > currentSeconds) {
                (endSeconds - currentSeconds).toLong()
            } else {
                // Task ends tomorrow
                (86400 - currentSeconds + endSeconds).toLong()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error calculating time remaining", e)
            0L
        }
    }
}