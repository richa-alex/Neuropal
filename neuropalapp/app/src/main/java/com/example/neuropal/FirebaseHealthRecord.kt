package com.example.neuropal

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.time.LocalDateTime

/**
 * Data class representing a health record from Firebase
 */
data class FirebaseHealthRecord(
    val id: String = "",
    val userId: String = "",
    val timestamp: String = "",
    val steps: Long = 0,
    val stepsGoal: Int = 0,
    val heartRateAvg: Double = 0.0,
    val heartRateMax: Double = 0.0,
    val heartRateMin: Double = 0.0,
    val sleepTotal: Long = 0,
    val source: String = "unknown" // Data source: "wear_os", "manual", "samsung_health", etc.
)

/**
 * Filter health records to only accept data from Wear OS source
 * Sorts by timestamp descending (newest first)
 */
fun filterDuplicateHealthRecords(records: List<FirebaseHealthRecord>): List<FirebaseHealthRecord> {
    if (records.isEmpty()) return records
    
    // Only accept Wear OS data
    val wearOsRecords = records.filter { record ->
        record.source == "wear_os"
    }
    
    // Sort by timestamp descending (newest first)
    return wearOsRecords.sortedByDescending { record ->
        try {
            LocalDateTime.parse(record.timestamp)
        } catch (e: Exception) {
            // Fallback for malformed timestamps
            LocalDateTime.MIN
        }
    }
}

/**
 * Load Firebase health records for adult users
 */
fun loadAdultFirebaseRecords(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onComplete: (List<FirebaseHealthRecord>) -> Unit
) {
    val userId = auth.currentUser?.uid ?: return
    
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .limit(100) // Get more records to filter duplicates properly
        .get()
        .addOnSuccessListener { documents ->
            val records = documents.map { doc ->
                FirebaseHealthRecord(
                    id = doc.id,
                    userId = doc.getString("userId") ?: "",
                    timestamp = doc.getString("timestamp") ?: "",
                    steps = doc.getLong("steps") ?: 0,
                    stepsGoal = doc.getLong("stepsGoal")?.toInt() ?: 0,
                    heartRateAvg = doc.getDouble("heartRateAvg") ?: 0.0,
                    heartRateMax = doc.getDouble("heartRateMax") ?: 0.0,
                    heartRateMin = doc.getDouble("heartRateMin") ?: 0.0,
                    sleepTotal = doc.getLong("sleepTotal") ?: 0,
                    source = doc.getString("source") ?: "unknown"
                )
            }
            // Apply filtering to remove duplicates
            val filteredRecords = filterDuplicateHealthRecords(records)
            onComplete(filteredRecords.take(50)) // Limit to 50 after filtering
        }
        .addOnFailureListener {
            onComplete(emptyList())
        }
}

/**
 * Load Firebase health records (general function)
 */
fun loadFirebaseRecords(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onResult: (List<FirebaseHealthRecord>) -> Unit
) {
    val userId = auth.currentUser?.uid ?: "0"
    Log.d("HealthScreen", "Loading records for user $userId")
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .limit(100) // Get more records to filter duplicates properly
        .get()
        .addOnSuccessListener { documents ->
            val records = documents.map { doc ->
                FirebaseHealthRecord(
                    id = doc.id,
                    userId = doc.getString("userId") ?: "",
                    timestamp = doc.getString("timestamp") ?: "",
                    steps = doc.getLong("steps") ?: 0,
                    stepsGoal = doc.getLong("stepsGoal")?.toInt() ?: 0,
                    heartRateAvg = doc.getDouble("heartRateAvg") ?: 0.0,
                    heartRateMax = doc.getDouble("heartRateMax") ?: 0.0,
                    heartRateMin = doc.getDouble("heartRateMin") ?: 0.0,
                    sleepTotal = doc.getLong("sleepTotal") ?: 0,
                    source = doc.getString("source") ?: "unknown"
                )
            }
            // Apply filtering to remove duplicates
            val filteredRecords = filterDuplicateHealthRecords(records)
            onResult(filteredRecords)
        }
        .addOnFailureListener { e ->
            Log.e("HealthScreen", "Error loading records: ${e.message}")
            onResult(emptyList())
        }
}

/**
 * Delete the last N health records
 */
fun deleteLast10Records(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onComplete: () -> Unit
) {
    val userId = auth.currentUser?.uid ?: return
    
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .limit(10)
        .get()
        .addOnSuccessListener { documents ->
            val batch = db.batch()
            documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit()
                .addOnSuccessListener {
                    Log.d("HealthScreen", "Successfully deleted last 10 records")
                    onComplete()
                }
                .addOnFailureListener { e ->
                    Log.e("HealthScreen", "Error deleting records: ${e.message}")
                }
        }
        .addOnFailureListener { e ->
            Log.e("HealthScreen", "Error fetching records to delete: ${e.message}")
        }
}

/**
 * Delete oldest health records
 */
fun deleteOldestHealthRecords(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    count: Int = 10,
    onComplete: (Boolean) -> Unit
) {
    val userId = auth.currentUser?.uid ?: run {
        Log.e("HealthRecords", "No user ID found")
        onComplete(false)
        return
    }
    
    Log.d("HealthRecords", "Starting deletion of oldest $count records for user: $userId")
    
    // First, get all records for this user
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .get()
        .addOnSuccessListener { documents ->
            Log.d("HealthRecords", "Found ${documents.size()} total records")
            
            if (documents.isEmpty) {
                Log.d("HealthRecords", "No records to delete")
                onComplete(true)
                return@addOnSuccessListener
            }
            
            // Sort by timestamp and take the oldest ones
            val sortedDocs = documents.sortedBy { doc ->
                doc.getString("timestamp") ?: ""
            }.take(count)
            
            Log.d("HealthRecords", "Will delete ${sortedDocs.size} oldest records")
            
            if (sortedDocs.isEmpty()) {
                onComplete(true)
                return@addOnSuccessListener
            }
            
            // Delete in batch
            val batch = db.batch()
            sortedDocs.forEach { doc ->
                Log.d("HealthRecords", "Marking for deletion: ${doc.id} - ${doc.getString("timestamp")}")
                batch.delete(doc.reference)
            }
            
            batch.commit()
                .addOnSuccessListener {
                    Log.d("HealthRecords", "Successfully deleted ${sortedDocs.size} oldest records")
                    onComplete(true)
                }
                .addOnFailureListener { e ->
                    Log.e("HealthRecords", "Failed to commit batch delete: ${e.message}", e)
                    onComplete(false)
                }
        }
        .addOnFailureListener { e ->
            Log.e("HealthRecords", "Failed to fetch records for deletion: ${e.message}", e)
            onComplete(false)
        }
}