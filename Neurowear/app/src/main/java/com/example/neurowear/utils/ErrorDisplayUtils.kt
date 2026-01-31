package com.example.neurowear.utils

import android.content.Context
import android.widget.Toast

/**
 * Utility functions for displaying errors to users on WearOS
 * Helps show SMS and emergency alert errors in a user-friendly way
 */
object ErrorDisplayUtils {
    
    /**
     * Show a toast message for emergency-related errors on watch
     */
    fun showEmergencyError(context: Context, error: String) {
        val userFriendlyMessage = when {
            error.contains("phone number", ignoreCase = true) -> 
                "No caregiver phone configured"
            error.contains("network", ignoreCase = true) || error.contains("connection", ignoreCase = true) -> 
                "Network error - alert saved"
            error.contains("permission", ignoreCase = true) -> 
                "Location permission required"
            error.contains("authentication", ignoreCase = true) -> 
                "Please log in first"
            error.contains("twilio", ignoreCase = true) || error.contains("sms", ignoreCase = true) -> 
                "Alert saved, SMS failed"
            else -> "Emergency error"
        }
        
        Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_SHORT).show()
    }
    
    /**
     * Show a toast message for fall detection errors on watch
     */
    fun showFallDetectionError(context: Context, error: String) {
        val userFriendlyMessage = when {
            error.contains("phone number", ignoreCase = true) -> 
                "Fall detected - no caregiver phone"
            error.contains("network", ignoreCase = true) || error.contains("connection", ignoreCase = true) -> 
                "Fall detected - network error"
            error.contains("location", ignoreCase = true) -> 
                "Fall detected - no location"
            error.contains("sms", ignoreCase = true) -> 
                "Fall detected - SMS failed"
            else -> "Fall detection error"
        }
        
        Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_SHORT).show()
    }
    
    /**
     * Show success message for emergency alerts on watch
     */
    fun showEmergencySuccess(context: Context, includesSms: Boolean = true) {
        val message = if (includesSms) {
            "Emergency alert sent!"
        } else {
            "Emergency alert saved!"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
    
    /**
     * Show success message for fall detection on watch
     */
    fun showFallDetectionSuccess(context: Context, includesSms: Boolean = true) {
        val message = if (includesSms) {
            "Fall alert sent!"
        } else {
            "Fall alert saved!"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
}