package com.example.neuropal

import android.content.SharedPreferences
import android.util.Log
import com.example.neuropal.adultuser.HealthDataManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDateTime

fun syncHealthData(
    healthDataManager: HealthDataManager,
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    prefs: SharedPreferences,
    onSyncComplete: (LocalDateTime, Boolean) -> Unit
) {
    CoroutineScope(Dispatchers.IO).launch {
        try {
            // Check if last sync was within 10 minutes
            val lastSyncStr = prefs.getString("last_health_sync", null)
            val now = LocalDateTime.now()
            
            if (lastSyncStr != null) {
                try {
                    val lastSync = LocalDateTime.parse(lastSyncStr)
                    val minutesSinceLastSync = Duration.between(lastSync, now).toMinutes()
                    
                    if (minutesSinceLastSync < 10) {
                        Log.d("HealthSync", "Skipping sync - last sync was $minutesSinceLastSync minutes ago")
                        onSyncComplete(now, false)
                        return@launch
                    }
                } catch (e: Exception) {
                    Log.w("HealthSync", "Failed to parse last sync time: ${e.message}")
                }
            }
            
            val data = healthDataManager.readComprehensiveHealthData()
            val userId = auth.currentUser?.uid
            if (userId != null) {
                val timestamp = now.toString()
                val healthDoc = mapOf(
                    "userId" to userId,
                    "timestamp" to timestamp,
                    "steps" to data.steps.count,
                    "stepsGoal" to data.steps.goal,
                    "heartRateAvg" to data.heartRate.averageHeartRate,
                    "heartRateMax" to data.heartRate.maxHeartRate,
                    "heartRateMin" to data.heartRate.minHeartRate,
                    "sleepTotal" to data.sleep.totalSleepTime
                )
                db.collection("health_data")
                    .add(healthDoc)
                    .addOnSuccessListener {
                        val syncTime = LocalDateTime.now()
                        prefs.edit().putString("last_health_sync", syncTime.toString()).apply()
                        onSyncComplete(syncTime, true)
                        Log.d("HealthSync", "Health data synced to Firebase")
                    }
                    .addOnFailureListener { e ->
                        Log.e("HealthSync", "Failed to sync health data: ${e.message}")
                        onSyncComplete(now, false)
                    }
            }
        } catch (e: Exception) {
            Log.e("HealthSync", "Error during sync: ${e.message}")
            onSyncComplete(LocalDateTime.now(), false)
        }
    }
}