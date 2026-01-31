package com.example.neuropal.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.neuropal.R
import com.example.neuropal.models.BlockMode
import com.example.neuropal.models.BlockedApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AppBlockingService : Service() {
    
    private val serviceScope = CoroutineScope(Dispatchers.IO + Job())
    private val handler = Handler(Looper.getMainLooper())
    private var monitoringRunnable: Runnable? = null
    
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    
    private var blockedApps = mutableMapOf<String, BlockedApp>()
    private var isTaskActive = false
    
    companion object {
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "app_blocking_service"
        private const val MONITORING_INTERVAL = 1000L // Check every second
    }
    
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        loadBlockedApps()
        startMonitoring()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "START_TASK" -> {
                isTaskActive = true
                updateNotification("Task active - Apps blocked")
            }
            "STOP_TASK" -> {
                isTaskActive = false
                updateNotification("Monitoring apps")
            }
            "STOP_SERVICE" -> {
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                // Force reload blocked apps when service starts normally
                loadBlockedApps()
            }
        }
        
        startForeground(NOTIFICATION_ID, createNotification("Monitoring apps"))
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? = null
    
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "App Blocking Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Monitors and blocks distracting apps"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NeuroPal App Blocking")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
    
    private fun updateNotification(text: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, createNotification(text))
    }
    
    private fun loadBlockedApps() {
        val userId = auth.currentUser?.uid ?: return
        
        serviceScope.launch {
            try {
                val snapshot = db.collection("users").document(userId)
                    .collection("blocked_apps").get().await()
                
                val blocked = mutableMapOf<String, BlockedApp>()
                snapshot.documents.forEach { document ->
                    val app = BlockedApp(
                        packageName = document.getString("packageName") ?: "",
                        appName = document.getString("appName") ?: "",
                        blockMode = BlockMode.valueOf(document.getString("blockMode") ?: "UNBLOCK"),
                        timesBankCost = document.getLong("timesBankCost")?.toInt() ?: 0
                    )
                    blocked[app.packageName] = app
                }
                
                blockedApps = blocked
                
                // Listen for real-time updates
                db.collection("users").document(userId)
                    .collection("blocked_apps")
                    .addSnapshotListener { snapshot, _ ->
                        snapshot?.let { updateBlockedApps(it.documents) }
                    }
                    
            } catch (e: Exception) {
                // Handle error
            }
        }
    }
    
    private fun updateBlockedApps(documents: List<com.google.firebase.firestore.DocumentSnapshot>) {
        val blocked = mutableMapOf<String, BlockedApp>()
        documents.forEach { document ->
            val app = BlockedApp(
                packageName = document.getString("packageName") ?: "",
                appName = document.getString("appName") ?: "",
                blockMode = BlockMode.valueOf(document.getString("blockMode") ?: "UNBLOCK"),
                timesBankCost = document.getLong("timesBankCost")?.toInt() ?: 0
            )
            blocked[app.packageName] = app
        }
        blockedApps = blocked
    }
    
    private fun startMonitoring() {
        monitoringRunnable = object : Runnable {
            override fun run() {
                checkForBlockedApps()
                handler.postDelayed(this, MONITORING_INTERVAL)
            }
        }
        handler.post(monitoringRunnable!!)
    }
    
    private fun checkForBlockedApps() {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return
        
        val currentTime = System.currentTimeMillis()
        val events = usageStatsManager.queryEvents(currentTime - 2000, currentTime)
        
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                val packageName = event.packageName
                val blockedApp = blockedApps[packageName]
                
                if (blockedApp != null && shouldBlockApp(blockedApp)) {
                    // Block the app by showing overlay
                    showBlockingOverlay(blockedApp)
                }
            }
        }
    }
    
    private fun shouldBlockApp(blockedApp: BlockedApp): Boolean {
        return when (blockedApp.blockMode) {
            BlockMode.BLOCK_INDEFINITELY -> true
            BlockMode.BLOCK_DURING_TASKS -> isTaskActive
            BlockMode.UNBLOCK -> false
            BlockMode.PAY_AND_UNBLOCK -> false // This should be handled in UI
        }
    }
    
    private fun showBlockingOverlay(blockedApp: BlockedApp) {
        val intent = Intent(this, AppBlockingOverlayActivity::class.java).apply {
            putExtra("blocked_app_name", blockedApp.appName)
            putExtra("blocked_app_package", blockedApp.packageName)
            putExtra("block_mode", blockedApp.blockMode.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }
    
    override fun onDestroy() {
        super.onDestroy()
        monitoringRunnable?.let { handler.removeCallbacks(it) }
    }
}