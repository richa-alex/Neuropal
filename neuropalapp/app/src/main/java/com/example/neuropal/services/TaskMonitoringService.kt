package com.example.neuropal.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.neuropal.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Service that monitors active tasks and notifies AppBlockingService
 * when tasks start/end to enable "Block During Tasks" functionality
 */
class TaskMonitoringService : Service() {
    
    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private val handler = Handler(Looper.getMainLooper())
    private var monitoringRunnable: Runnable? = null
    
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    
    private var tasksListener: ListenerRegistration? = null
    private var currentActiveTasks = mutableSetOf<String>()
    
    companion object {
        private const val TAG = "TaskMonitoringService"
        private const val NOTIFICATION_ID = 1002
        private const val CHANNEL_ID = "task_monitoring_service"
        private const val CHECK_INTERVAL = 30000L // Check every 30 seconds
    }
    
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startMonitoring()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, createNotification("Monitoring tasks"))
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Task Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors active tasks for app blocking"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NeuroPal Task Monitor")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    
    private fun startMonitoring() {
        val userId = auth.currentUser?.uid
        if (userId == null) {
            Log.w(TAG, "No user logged in, stopping service")
            stopSelf()
            return
        }
        
        // Listen for real-time task updates
        listenForTasks(userId)
        
        // Periodic check for task time windows
        monitoringRunnable = object : Runnable {
            override fun run() {
                checkActiveTasks()
                handler.postDelayed(this, CHECK_INTERVAL)
            }
        }
        handler.post(monitoringRunnable!!)
    }
    
    private fun listenForTasks(userId: String) {
        serviceScope.launch {
            try {
                // Determine user type
                val userDoc = db.collection("users").document(userId).get().await()
                val userType = userDoc.getString("userType") ?: "child"
                
                if (userType == "adult") {
                    listenForAdultTasks(userId)
                } else {
                    listenForChildTasks(userId)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error determining user type: ${e.message}")
            }
        }
    }
    
    private fun listenForAdultTasks(userId: String) {
        tasksListener = db.collection("users").document(userId)
            .collection("tasks")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to adult tasks: ${error.message}")
                    return@addSnapshotListener
                }
                
                checkActiveTasks()
            }
    }
    
    private fun listenForChildTasks(userId: String) {
        // For child users, we need to listen to all concepts
        tasksListener = db.collection("concepts")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error listening to child tasks: ${error.message}")
                    return@addSnapshotListener
                }
                
                checkActiveTasks()
            }
    }
    
    private fun checkActiveTasks() {
        val userId = auth.currentUser?.uid ?: return
        
        serviceScope.launch {
            try {
                val userDoc = db.collection("users").document(userId).get().await()
                val userType = userDoc.getString("userType") ?: "child"
                
                val activeTasks = if (userType == "adult") {
                    getActiveAdultTasks(userId)
                } else {
                    getActiveChildTasks(userId)
                }
                
                val hasActiveTasks = activeTasks.isNotEmpty()
                val hadActiveTasks = currentActiveTasks.isNotEmpty()
                
                currentActiveTasks = activeTasks.toMutableSet()
                
                // Notify app blocking service of task state change
                if (hasActiveTasks != hadActiveTasks) {
                    notifyAppBlockingService(hasActiveTasks)
                    Log.d(TAG, "Task state changed: hasActiveTasks=$hasActiveTasks, count=${activeTasks.size}")
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error checking active tasks: ${e.message}")
            }
        }
    }
    
    private suspend fun getActiveAdultTasks(userId: String): List<String> {
        val activeTasks = mutableListOf<String>()
        val currentTime = LocalTime.now()
        val today = LocalDate.now().toString()
        
        try {
            val tasksSnapshot = db.collection("users").document(userId)
                .collection("tasks")
                .get()
                .await()
            
            for (doc in tasksSnapshot.documents) {
                // Support both formats during migration: snake_case (new) and camelCase (old)
                val startTimeStr = doc.getString("start_time") ?: doc.getString("startTime") ?: continue
                val endTimeStr = doc.getString("end_time") ?: doc.getString("endTime") ?: continue
                val isDaily = doc.getBoolean("isDaily") ?: false
                val completed = doc.getBoolean("completed") ?: false
                val completedDates = doc.get("completedDates") as? List<String> ?: emptyList()
                
                try {
                    val startTime = LocalTime.parse(startTimeStr)
                    val endTime = LocalTime.parse(endTimeStr)
                    
                    val isInTimeWindow = currentTime.isAfter(startTime) && currentTime.isBefore(endTime)
                    val isCompletedToday = if (isDaily) {
                        completedDates.contains(today)
                    } else {
                        completed
                    }
                    
                    if (isInTimeWindow && !isCompletedToday) {
                        activeTasks.add(doc.id)
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Error parsing task times: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching adult tasks: ${e.message}")
        }
        
        return activeTasks
    }
    
    private suspend fun getActiveChildTasks(userId: String): List<String> {
        val activeTasks = mutableListOf<String>()
        val currentTime = LocalTime.now()
        val today = LocalDate.now().toString()
        
        try {
            val conceptsSnapshot = db.collection("concepts").get().await()
            
            for (conceptDoc in conceptsSnapshot.documents) {
                val conceptId = conceptDoc.id
                val tasksSnapshot = db.collection("concepts").document(conceptId)
                    .collection("tasks")
                    .get()
                    .await()
                
                for (taskDoc in tasksSnapshot.documents) {
                    // Support both formats during migration: snake_case (new) and camelCase (old)
                    val startTimeStr = taskDoc.getString("start_time") ?: taskDoc.getString("startTime") ?: continue
                    val endTimeStr = taskDoc.getString("end_time") ?: taskDoc.getString("endTime") ?: continue
                    
                    try {
                        val startTime = LocalTime.parse(startTimeStr)
                        val endTime = LocalTime.parse(endTimeStr)
                        
                        val isInTimeWindow = currentTime.isAfter(startTime) && currentTime.isBefore(endTime)
                        
                        if (isInTimeWindow) {
                            // Check if completed today
                            val completionDoc = db.collection("concepts").document(conceptId)
                                .collection("tasks").document(taskDoc.id)
                                .collection("completions").document(userId)
                                .get()
                                .await()
                            
                            val completedAt = completionDoc.getString("completed_at")
                            val isCompletedToday = completedAt?.startsWith(today) == true
                            
                            if (!isCompletedToday) {
                                activeTasks.add(taskDoc.id)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error parsing child task times: ${e.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching child tasks: ${e.message}")
        }
        
        return activeTasks
    }
    
    private fun notifyAppBlockingService(isTaskActive: Boolean) {
        val intent = Intent(this, AppBlockingService::class.java).apply {
            action = if (isTaskActive) "START_TASK" else "STOP_TASK"
        }
        
        try {
            startService(intent)
            Log.d(TAG, "Notified AppBlockingService: isTaskActive=$isTaskActive")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to notify AppBlockingService: ${e.message}")
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        monitoringRunnable?.let { handler.removeCallbacks(it) }
        tasksListener?.remove()
    }
}
