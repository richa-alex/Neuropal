package com.example.neuropal

import android.util.Log
import java.time.LocalDateTime

fun loadAdultFirebaseRecords(
    auth: com.google.firebase.auth.FirebaseAuth,
    db: com.google.firebase.firestore.FirebaseFirestore,
    onComplete: (List<com.example.neuropal.FirebaseHealthRecord>) -> Unit
) {
    val userId = auth.currentUser?.uid ?: return
    
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
        .limit(50)
        .get()
        .addOnSuccessListener { documents ->
            val records = documents.map { doc ->
                com.example.neuropal.FirebaseHealthRecord(
                    id = doc.id,
                    userId = doc.getString("userId") ?: "",
                    timestamp = doc.getString("timestamp") ?: "",
                    steps = doc.getLong("steps") ?: 0,
                    stepsGoal = doc.getLong("stepsGoal")?.toInt() ?: 0,
                    heartRateAvg = doc.getDouble("heartRateAvg") ?: 0.0,
                    heartRateMax = doc.getDouble("heartRateMax") ?: 0.0,
                    heartRateMin = doc.getDouble("heartRateMin") ?: 0.0,
                    sleepTotal = doc.getLong("sleepTotal") ?: 0
                )
            }
            onComplete(records)
        }
        .addOnFailureListener {
            onComplete(emptyList())
        }
}

fun deleteOldestHealthRecords(
    auth: com.google.firebase.auth.FirebaseAuth,
    db: com.google.firebase.firestore.FirebaseFirestore,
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