package com.example.neuropal.utils

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.neuropal.services.TaskMonitoringService

/**
 * Utility functions for task monitoring and app blocking integration
 */
object TaskMonitoringUtils {
    
    private const val TAG = "TaskMonitoringUtils"
    
    /**
     * Trigger a re-check of active tasks
     * Call this when:
     * - A task is completed
     * - A task is created/updated
     * - User switches between task screens
     */
    fun triggerTaskCheck(context: Context) {
        try {
            val intent = Intent(context, TaskMonitoringService::class.java)
            context.startService(intent)
            Log.d(TAG, "Triggered task monitoring check")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to trigger task monitoring: ${e.message}")
        }
    }
    
    /**
     * Start task monitoring service
     * Call this when app blocking is enabled
     */
    fun startTaskMonitoring(context: Context) {
        try {
            val intent = Intent(context, TaskMonitoringService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            Log.d(TAG, "Started task monitoring service")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start task monitoring: ${e.message}")
        }
    }
    
    /**
     * Stop task monitoring service
     * Call this when app blocking is disabled
     */
    fun stopTaskMonitoring(context: Context) {
        try {
            val intent = Intent(context, TaskMonitoringService::class.java)
            context.stopService(intent)
            Log.d(TAG, "Stopped task monitoring service")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop task monitoring: ${e.message}")
        }
    }
}
