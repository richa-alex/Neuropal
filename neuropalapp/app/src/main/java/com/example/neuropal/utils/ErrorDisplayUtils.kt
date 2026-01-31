package com.example.neuropal.utils

import android.content.Context
import android.widget.Toast
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Utility functions for displaying errors to users
 * Helps show SMS and emergency alert errors in a user-friendly way
 */
object ErrorDisplayUtils {
    
    /**
     * Show a toast message for emergency-related errors
     */
    fun showEmergencyError(context: Context, error: String) {
        val userFriendlyMessage = when {
            error.contains("phone number", ignoreCase = true) -> 
                "No caregiver phone number configured. Please ask your caregiver to add their phone number in settings."
            error.contains("network", ignoreCase = true) || error.contains("connection", ignoreCase = true) -> 
                "Network error. Emergency alert saved but SMS may not have been sent."
            error.contains("permission", ignoreCase = true) -> 
                "Location permission required for emergency alerts."
            error.contains("authentication", ignoreCase = true) -> 
                "Please log in to send emergency alerts."
            error.contains("twilio", ignoreCase = true) || error.contains("sms", ignoreCase = true) -> 
                "Emergency alert saved but SMS notification failed. Alert will still be logged."
            else -> "Emergency alert error: $error"
        }
        
        Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
    }
    
    /**
     * Show a toast message for fall detection errors
     */
    fun showFallDetectionError(context: Context, error: String) {
        val userFriendlyMessage = when {
            error.contains("phone number", ignoreCase = true) -> 
                "Fall detected but no caregiver phone number configured. Please ask your caregiver to add their phone number."
            error.contains("network", ignoreCase = true) || error.contains("connection", ignoreCase = true) -> 
                "Fall detected! Alert saved but SMS may not have been sent due to network issues."
            error.contains("location", ignoreCase = true) -> 
                "Fall detected! Alert sent but location unavailable."
            error.contains("sms", ignoreCase = true) -> 
                "Fall detected! Alert saved but SMS notification failed. Alert will still be logged."
            else -> "Fall detection error: $error"
        }
        
        Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
    }
    
    /**
     * Show success message for emergency alerts
     */
    fun showEmergencySuccess(context: Context, includesSms: Boolean = true) {
        val message = if (includesSms) {
            "Emergency alert sent successfully!"
        } else {
            "Emergency alert logged successfully!"
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
    
    /**
     * Show success message for fall detection
     */
    fun showFallDetectionSuccess(context: Context, includesSms: Boolean = true) {
        val message = if (includesSms) {
            "Fall detected! Alert sent successfully."
        } else {
            "Fall detected! Alert logged successfully."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

/**
 * Composable function to show snackbar for emergency errors
 */
@Composable
fun EmergencyErrorSnackbar(
    error: String?,
    snackbarHostState: SnackbarHostState,
    onErrorShown: () -> Unit
) {
    val context = LocalContext.current
    
    LaunchedEffect(error) {
        error?.let {
            ErrorDisplayUtils.showEmergencyError(context, it)
            onErrorShown()
        }
    }
}