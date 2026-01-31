package com.example.neurowear.utils

import android.app.Activity
import android.content.Context
import android.os.PowerManager
import android.util.Log
import android.view.WindowManager

/**
 * Screen Manager for controlling screen behavior on Wear OS
 * Prevents motion-based screen timeout and keeps screen on when needed
 */
class ScreenManager(private val context: Context) {
    
    companion object {
        private const val TAG = "ScreenManager"
        private const val WAKE_LOCK_TAG = "NeuroPal:ScreenWakeLock"
    }
    
    private var wakeLock: PowerManager.WakeLock? = null
    private var isScreenKeptOn = false
    
    /**
     * Keep screen on - prevents all forms of screen timeout
     * Use this for critical screens like fall detection
     */
    fun keepScreenOn(activity: Activity, reason: String = "Critical operation") {
        try {
            Log.d(TAG, "🔆 Keeping screen on: $reason")
            
            // Method 1: Window flags (prevents system timeout)
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            
            // Method 2: Wake lock (prevents motion-based timeout)
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKE_LOCK_TAG
            ).apply {
                acquire(10 * 60 * 1000L) // 10 minutes max
            }
            
            isScreenKeptOn = true
            Log.i(TAG, "✅ Screen kept on successfully")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to keep screen on: ${e.message}")
        }
    }
    
    /**
     * Allow screen to turn off normally
     */
    fun allowScreenOff(activity: Activity) {
        try {
            Log.d(TAG, "🌙 Allowing screen to turn off")
            
            // Remove window flags
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            
            // Release wake lock
            wakeLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                }
            }
            wakeLock = null
            
            isScreenKeptOn = false
            Log.i(TAG, "✅ Screen timeout restored")
            
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to restore screen timeout: ${e.message}")
        }
    }
    
    /**
     * Keep screen on for a specific duration
     */
    fun keepScreenOnFor(activity: Activity, durationMs: Long, reason: String = "Temporary operation") {
        keepScreenOn(activity, reason)
        
        // Auto-release after duration
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            allowScreenOff(activity)
        }, durationMs)
    }
    
    /**
     * Check if screen is currently being kept on
     */
    fun isScreenKeptOn(): Boolean = isScreenKeptOn
    
    /**
     * Force screen to stay bright (for critical alerts)
     */
    fun setBrightness(activity: Activity, brightness: Float) {
        try {
            val layoutParams = activity.window.attributes
            layoutParams.screenBrightness = brightness.coerceIn(0f, 1f)
            activity.window.attributes = layoutParams
            Log.d(TAG, "🔆 Screen brightness set to ${(brightness * 100).toInt()}%")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to set brightness: ${e.message}")
        }
    }
    
    /**
     * Reset brightness to system default
     */
    fun resetBrightness(activity: Activity) {
        setBrightness(activity, WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }
    
    /**
     * Clean up resources
     */
    fun cleanup() {
        wakeLock?.let { lock ->
            if (lock.isHeld) {
                lock.release()
            }
        }
        wakeLock = null
        isScreenKeptOn = false
    }
}