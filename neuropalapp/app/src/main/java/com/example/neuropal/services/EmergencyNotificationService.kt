package com.example.neuropal.services

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.*

/**
 * Service for handling emergency notifications including SMS alerts
 * Integrates with Firebase and Twilio SMS service
 */
class EmergencyNotificationService(private val context: Context) {
    
    companion object {
        private const val TAG = "EmergencyNotificationService"
    }
    
    private val firestore = FirebaseFirestore.getInstance()
    private val twilioSmsService = TwilioSmsService()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    
    /**
     * Trigger emergency alert with SMS notification
     */
    fun triggerEmergencyAlert(
        userId: String,
        latitude: Double?,
        longitude: Double?,
        source: String = "Emergency Button",
        onResult: (EmergencyResult) -> Unit
    ) {
        serviceScope.launch {
            try {
                Log.d(TAG, "Triggering emergency alert for user: $userId")
                
                // Get current timestamp
                val timestamp = System.currentTimeMillis()
                val formattedTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
                
                // Save emergency location to Firebase
                val locationData = hashMapOf(
                    "userId" to userId,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "emergency" to true,
                    "timestamp" to timestamp,
                    "source" to source,
                    "accuracy" to 10.0 // Default accuracy
                )
                
                firestore.collection("locations")
                    .document(userId)
                    .set(locationData)
                    .addOnSuccessListener {
                        Log.d(TAG, "Emergency location saved to Firebase")
                        
                        // Get caregiver information and send SMS
                        getCaregiverAndSendSms(
                            userId = userId,
                            latitude = latitude,
                            longitude = longitude,
                            timestamp = formattedTime,
                            source = source,
                            onResult = onResult
                        )
                    }
                    .addOnFailureListener { exception ->
                        Log.e(TAG, "Failed to save emergency location", exception)
                        onResult(EmergencyResult.Error("Failed to save emergency location: ${exception.message}"))
                    }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error triggering emergency alert", e)
                onResult(EmergencyResult.Error("Emergency alert failed: ${e.message}"))
            }
        }
    }
    
    /**
     * Trigger fall detection alert with SMS notification
     */
    fun triggerFallDetectionAlert(
        userId: String,
        latitude: Double?,
        longitude: Double?,
        confidence: String = "High",
        onResult: (EmergencyResult) -> Unit
    ) {
        serviceScope.launch {
            try {
                Log.d(TAG, "Triggering fall detection alert for user: $userId")
                
                // Get current timestamp
                val timestamp = System.currentTimeMillis()
                val formattedTime = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
                
                // Save fall detection data to Firebase
                val fallData = hashMapOf(
                    "userId" to userId,
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "emergency" to true,
                    "timestamp" to timestamp,
                    "source" to "Fall Detection",
                    "confidence" to confidence,
                    "accuracy" to 10.0
                )
                
                firestore.collection("locations")
                    .document(userId)
                    .set(fallData)
                    .addOnSuccessListener {
                        Log.d(TAG, "Fall detection data saved to Firebase")
                        
                        // Get caregiver information and send SMS
                        getCaregiverAndSendFallSms(
                            userId = userId,
                            latitude = latitude,
                            longitude = longitude,
                            timestamp = formattedTime,
                            confidence = confidence,
                            onResult = onResult
                        )
                    }
                    .addOnFailureListener { exception ->
                        Log.e(TAG, "Failed to save fall detection data", exception)
                        onResult(EmergencyResult.Error("Failed to save fall detection data: ${exception.message}"))
                    }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error triggering fall detection alert", e)
                onResult(EmergencyResult.Error("Fall detection alert failed: ${e.message}"))
            }
        }
    }
    
    /**
     * Get caregiver information and send emergency SMS
     */
    private fun getCaregiverAndSendSms(
        userId: String,
        latitude: Double?,
        longitude: Double?,
        timestamp: String,
        source: String,
        onResult: (EmergencyResult) -> Unit
    ) {
        serviceScope.launch {
            try {
                // Get user information
                val userDoc = firestore.collection("users").document(userId).get().await()
                val userName = userDoc.getString("name") ?: "Unknown Child"
                val userConcepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                
                if (userConcepts.isEmpty()) {
                    Log.w(TAG, "User has no assigned concepts, cannot find caregiver")
                    onResult(EmergencyResult.Error("No caregiver found for this user"))
                    return@launch
                }
                
                // Find caregiver from concepts
                var caregiverFound = false
                for (conceptId in userConcepts) {
                    try {
                        val conceptDoc = firestore.collection("concepts").document(conceptId).get().await()
                        val caregiverId = conceptDoc.getString("caregiver_id")
                        
                        if (caregiverId != null) {
                            val caregiverDoc = firestore.collection("users").document(caregiverId).get().await()
                            val caregiverPhone = caregiverDoc.getString("phone_number")
                            
                            if (caregiverPhone != null && caregiverPhone.isNotBlank()) {
                                // Send SMS to caregiver
                                val formattedPhone = twilioSmsService.formatPhoneNumber(caregiverPhone)
                                val smsResult = twilioSmsService.sendEmergencySms(
                                    caregiverPhoneNumber = formattedPhone,
                                    childName = userName,
                                    latitude = latitude,
                                    longitude = longitude,
                                    timestamp = timestamp,
                                    source = source
                                )
                                
                                when (smsResult) {
                                    is SmsResult.Success -> {
                                        Log.d(TAG, "Emergency SMS sent successfully to caregiver")
                                        onResult(EmergencyResult.Success("Emergency alert sent successfully"))
                                        caregiverFound = true
                                        break
                                    }
                                    is SmsResult.Error -> {
                                        Log.e(TAG, "Failed to send emergency SMS: ${smsResult.error}")
                                        onResult(EmergencyResult.SmsError("SMS failed: ${smsResult.error}"))
                                        caregiverFound = true
                                        break
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing concept $conceptId", e)
                        continue
                    }
                }
                
                if (!caregiverFound) {
                    Log.w(TAG, "No caregiver with phone number found")
                    onResult(EmergencyResult.Error("No caregiver phone number configured"))
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error getting caregiver information", e)
                onResult(EmergencyResult.Error("Failed to get caregiver information: ${e.message}"))
            }
        }
    }
    
    /**
     * Get caregiver information and send fall detection SMS
     */
    private fun getCaregiverAndSendFallSms(
        userId: String,
        latitude: Double?,
        longitude: Double?,
        timestamp: String,
        confidence: String,
        onResult: (EmergencyResult) -> Unit
    ) {
        serviceScope.launch {
            try {
                // Get user information
                val userDoc = firestore.collection("users").document(userId).get().await()
                val userName = userDoc.getString("name") ?: "Unknown Child"
                val userConcepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                
                if (userConcepts.isEmpty()) {
                    Log.w(TAG, "User has no assigned concepts, cannot find caregiver")
                    onResult(EmergencyResult.Error("No caregiver found for this user"))
                    return@launch
                }
                
                // Find caregiver from concepts
                var caregiverFound = false
                for (conceptId in userConcepts) {
                    try {
                        val conceptDoc = firestore.collection("concepts").document(conceptId).get().await()
                        val caregiverId = conceptDoc.getString("caregiver_id")
                        
                        if (caregiverId != null) {
                            val caregiverDoc = firestore.collection("users").document(caregiverId).get().await()
                            val caregiverPhone = caregiverDoc.getString("phone_number")
                            
                            if (caregiverPhone != null && caregiverPhone.isNotBlank()) {
                                // Send SMS to caregiver
                                val formattedPhone = twilioSmsService.formatPhoneNumber(caregiverPhone)
                                val smsResult = twilioSmsService.sendFallDetectionSms(
                                    caregiverPhoneNumber = formattedPhone,
                                    childName = userName,
                                    latitude = latitude,
                                    longitude = longitude,
                                    timestamp = timestamp,
                                    confidence = confidence
                                )
                                
                                when (smsResult) {
                                    is SmsResult.Success -> {
                                        Log.d(TAG, "Fall detection SMS sent successfully to caregiver")
                                        onResult(EmergencyResult.Success("Fall detection alert sent successfully"))
                                        caregiverFound = true
                                        break
                                    }
                                    is SmsResult.Error -> {
                                        Log.e(TAG, "Failed to send fall detection SMS: ${smsResult.error}")
                                        onResult(EmergencyResult.SmsError("SMS failed: ${smsResult.error}"))
                                        caregiverFound = true
                                        break
                                    }
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e(TAG, "Error processing concept $conceptId", e)
                        continue
                    }
                }
                
                if (!caregiverFound) {
                    Log.w(TAG, "No caregiver with phone number found")
                    onResult(EmergencyResult.Error("No caregiver phone number configured"))
                }
                
            } catch (e: Exception) {
                Log.e(TAG, "Error getting caregiver information", e)
                onResult(EmergencyResult.Error("Failed to get caregiver information: ${e.message}"))
            }
        }
    }
    
    /**
     * Clean up resources
     */
    fun cleanup() {
        serviceScope.cancel()
    }
}

/**
 * Result class for emergency operations
 */
sealed class EmergencyResult {
    data class Success(val message: String) : EmergencyResult()
    data class Error(val error: String) : EmergencyResult()
    data class SmsError(val error: String) : EmergencyResult()
}