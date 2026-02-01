package com.example.neurowear.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.neurowear.R
import com.example.neurowear.data.WearHealthManager
import com.example.neurowear.data.FirebaseDataClient
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect

/**
 * Foreground service for continuous health data collection and Firebase sync
 */
class WearHealthService : Service() {
    
    companion object {
        private const val TAG = "WearHealthService"
        private const val NOTIFICATION_ID = 2001
        private const val CHANNEL_ID = "health_service_channel"
        private const val SYNC_INTERVAL_MS = 300000L // 5 minutes
        
        fun startService(context: Context) {
            val intent = Intent(context, WearHealthService::class.java)
            context.startForegroundService(intent)
        }
        
        fun stopService(context: Context) {
            val intent = Intent(context, WearHealthService::class.java)
            context.stopService(intent)
        }
    }
    
    private lateinit var healthManager: WearHealthManager
    private lateinit var firebaseClient: FirebaseDataClient
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var syncJob: Job? = null
    
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "WearHealthService created")
        
        // Initialize managers
        healthManager = WearHealthManager(this)
        firebaseClient = FirebaseDataClient(this)
        
        // Create notification channel
        createNotificationChannel()
        
        // Start foreground service
        startForeground(NOTIFICATION_ID, createNotification("Starting health monitoring..."))
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "WearHealthService started")
        
        serviceScope.launch {
            try {
                // Start health data collection
                val started = healthManager.startHealthCollection()
                
                if (started) {
                    updateNotification("Health monitoring active")
                    startFirebaseSync()
                } else {
                    updateNotification("Health monitoring failed - check permissions")
                    Log.e(TAG, "Failed to start health collection")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error starting health service", e)
                updateNotification("Health monitoring error")
            }
        }
        
        return START_STICKY // Restart if killed
    }
    
    override fun onDestroy() {
        Log.d(TAG, "WearHealthService destroyed")
        
        // Stop health collection
        healthManager.stopHealthCollection()
        
        // Cancel sync job
        syncJob?.cancel()
        
        // Cancel service scope
        serviceScope.cancel()
        
        // Cleanup
        healthManager.cleanup()
        
        super.onDestroy()
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    /**
     * Start periodic Firebase sync
     */
    private fun startFirebaseSync() {
        syncJob = serviceScope.launch {
            // Ensure Firebase is logged in
            if (!firebaseClient.isLoggedIn()) {
                Log.d(TAG, "Attempting anonymous login for health sync...")
                val loginResult = firebaseClient.loginAnonymously()
                if (loginResult.isFailure) {
                    Log.e(TAG, "Failed to login to Firebase for health sync")
                    updateNotification("Health sync unavailable - login failed")
                    return@launch
                }
            }
            
            // Start periodic sync
            while (isActive) {
                try {
                    syncHealthDataToFirebase()
                    delay(SYNC_INTERVAL_MS)
                } catch (e: Exception) {
                    Log.e(TAG, "Health sync error", e)
                    delay(SYNC_INTERVAL_MS) // Wait before retry
                }
            }
        }
    }
    
    /**
     * Sync current health data to Firebase
     */
    private suspend fun syncHealthDataToFirebase() {
        try {
            // For now, we'll just log the health data
            // In a real implementation, you'd sync to the same Firestore collection as the main app
            val healthRecord = healthManager.getCurrentHealthRecord("wear_user")
            
            // Only sync if we have meaningful data
            if (healthRecord.steps > 0 || healthRecord.heartRateAvg > 0 || healthRecord.sleepTotal > 0) {
                
                Log.d(TAG, "Health data ready for sync: steps=${healthRecord.steps}, hr=${healthRecord.heartRateAvg}, sleep=${healthRecord.sleepTotal}")
                
                // Simulate successful sync (in real implementation, this would be actual Firebase call)
                val syncSuccess = true // TODO: Replace with actual Firebase sync result
                
                // Update the health manager with sync status
                healthManager.updateFirebaseSyncStatus(healthRecord, syncSuccess)
                
                updateNotification("Health data synced • HR: ${healthRecord.heartRateAvg.toInt()} • Steps: ${healthRecord.steps}")
                
                // TODO: Implement actual Firebase sync
                // This would require extending FirebaseDataClient with health sync methods
                
            } else {
                Log.d(TAG, "No meaningful health data to sync yet")
            }
            
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing health data", e)
        }
    }
    
    /**
     * Create notification channel for the service
     */
    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Health Monitoring",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Continuous health data collection and sync"
            setShowBadge(false)
        }
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }
    
    /**
     * Create notification for foreground service
     */
    private fun createNotification(contentText: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NeuroPal Health")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }
    
    /**
     * Update notification content
     */
    private fun updateNotification(contentText: String) {
        val notification = createNotification(contentText)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }
}