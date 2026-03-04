package com.example.neuropal.services

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts

class AppBlockingManager(private val activity: ComponentActivity) {
    
    private var usageStatsLauncher: ActivityResultLauncher<Intent>? = null
    private var overlayLauncher: ActivityResultLauncher<Intent>? = null
    
    init {
        // Try to register activity result launchers during construction
        try {
            usageStatsLauncher = activity.registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                // Check if permission was granted after returning from settings
                if (hasUsageStatsPermission()) {
                    startAppBlockingService()
                    // Show success message
                    android.widget.Toast.makeText(
                        activity,
                        "App blocking is now active!",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            
            overlayLauncher = activity.registerForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                // Check if permission was granted after returning from settings
                if (hasOverlayPermission()) {
                    if (hasUsageStatsPermission()) {
                        startAppBlockingService()
                        android.widget.Toast.makeText(
                            activity,
                            "App blocking is now active!",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        requestUsageStatsPermission()
                    }
                }
            }
        } catch (e: Exception) {
            // If registration fails, we'll use direct intent approach
            android.util.Log.w("AppBlockingManager", "Failed to register activity result launchers: ${e.message}")
            usageStatsLauncher = null
            overlayLauncher = null
        }
    }
    
    fun initialize() {
        // This method is now empty but kept for compatibility
    }
    
    fun startAppBlocking(): Boolean {
        return when {
            !hasOverlayPermission() -> {
                requestOverlayPermissionDirect()
                false // Permission request initiated, not active yet
            }
            !hasUsageStatsPermission() -> {
                requestUsageStatsPermissionDirect()
                false // Permission request initiated, not active yet
            }
            else -> {
                // Stop any existing service first to ensure clean restart
                stopAppBlocking()
                // Small delay to ensure service is fully stopped
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    startAppBlockingService()
                }, 100)
                true // Service started successfully
            }
        }
    }
    
    fun stopAppBlocking() {
        // Stop app blocking service
        val blockingIntent = Intent(activity, AppBlockingService::class.java).apply {
            action = "STOP_SERVICE"
        }
        activity.stopService(blockingIntent)
        
        // Stop task monitoring service
        com.example.neuropal.utils.TaskMonitoringUtils.stopTaskMonitoring(activity)
    }
    
    fun setTaskActive(isActive: Boolean) {
        val intent = Intent(activity, AppBlockingService::class.java).apply {
            action = if (isActive) "START_TASK" else "STOP_TASK"
        }
        activity.startService(intent)
    }
    
    fun hasOverlayPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(activity)
        } else {
            true
        }
    }
    
    fun hasUsageStatsPermission(): Boolean {
        val appOpsManager = activity.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOpsManager.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                activity.packageName
            )
        } else {
            appOpsManager.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                activity.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
    
    private fun requestOverlayPermission() {
        overlayLauncher?.let { launcher ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${activity.packageName}")
                )
                launcher.launch(intent)
            }
        } ?: requestOverlayPermissionDirect()
    }
    
    private fun requestUsageStatsPermission() {
        usageStatsLauncher?.let { launcher ->
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            launcher.launch(intent)
        } ?: requestUsageStatsPermissionDirect()
    }
    
    fun requestOverlayPermissionDirect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${activity.packageName}")
            )
            try {
                activity.startActivity(intent)
                android.widget.Toast.makeText(
                    activity,
                    "Please enable 'Display over other apps' permission for NeuroPal",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                android.widget.Toast.makeText(
                    activity,
                    "Unable to open overlay permission settings",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
    
    fun requestUsageStatsPermissionDirect() {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        try {
            activity.startActivity(intent)
            android.widget.Toast.makeText(
                activity,
                "Please enable 'Usage Access' permission for NeuroPal",
                android.widget.Toast.LENGTH_LONG
            ).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                activity,
                "Unable to open usage access settings",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
    
    private fun startAppBlockingService() {
        // Start app blocking service
        val blockingIntent = Intent(activity, AppBlockingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity.startForegroundService(blockingIntent)
        } else {
            activity.startService(blockingIntent)
        }
        
        // Start task monitoring service to track active tasks
        com.example.neuropal.utils.TaskMonitoringUtils.startTaskMonitoring(activity)
    }
    
    fun isAppBlockingActive(): Boolean {
        return hasOverlayPermission() && hasUsageStatsPermission()
    }
}