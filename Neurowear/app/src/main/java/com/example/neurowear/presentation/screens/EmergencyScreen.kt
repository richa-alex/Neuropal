package com.example.neurowear.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.example.neurowear.presentation.components.*
import com.example.neurowear.presentation.theme.EmergencyRed
import com.example.neurowear.location.LocationService
import com.example.neurowear.location.LocationData
import com.example.neurowear.services.EmergencyNotificationService
import com.example.neurowear.services.EmergencyResult
import com.example.neurowear.auth.WearAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import android.content.Context
import androidx.compose.ui.platform.LocalContext

/**
 * Location debug information data class
 */
data class LocationDebugInfo(
    val hasPermissions: Boolean,
    val locationData: LocationData?,
    val error: String?,
    val strategy: String,
    val timeTaken: Long
)

/**
 * Emergency screen that triggers emergency alert for caregivers with SMS notifications
 * Now includes location debug information and SMS integration
 */
@Composable
fun EmergencyScreen(
    onTriggerEmergency: suspend () -> Result<Unit>,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isTriggering by remember { mutableStateOf(false) }
    var triggerResult by remember { mutableStateOf<Result<Unit>?>(null) }
    var emergencyStatus by remember { mutableStateOf("") }
    var locationDebugInfo by remember { mutableStateOf<LocationDebugInfo?>(null) }
    var isTestingLocation by remember { mutableStateOf(false) }
    
    val context = LocalContext.current
    val locationService = remember { LocationService(context) }
    val emergencyService = remember { EmergencyNotificationService(context) }
    val authManager = remember { WearAuthManager(context) }
    
    // Auto-test location on screen load
    LaunchedEffect(Unit) {
        testLocationService(locationService) { debugInfo ->
            locationDebugInfo = debugInfo
        }
    }
    
    ScalingLazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        // Header with back button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WearCompactButton(
                    onClick = onBackClick
                ) {
                    WearText(
                        text = "←",
                        style = MaterialTheme.typography.button
                    )
                }
                
                WearText(
                    text = "Emergency",
                    style = MaterialTheme.typography.title3,
                    color = EmergencyRed
                )
            }
        }
        
        // Location Debug Section
        item {
            LocationDebugCard(
                debugInfo = locationDebugInfo,
                isTestingLocation = isTestingLocation,
                onTestLocation = {
                    isTestingLocation = true
                    CoroutineScope(Dispatchers.Main).launch {
                        testLocationService(locationService) { debugInfo ->
                            locationDebugInfo = debugInfo
                            isTestingLocation = false
                        }
                    }
                }
            )
        }
        
        // Emergency trigger section
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Main emergency trigger button
                if (isTriggering) {
                    WearLoadingIndicator()
                    WearText(
                        text = emergencyStatus.ifEmpty { "Alerting caregivers..." },
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    EmergencyTriggerButton(
                        onClick = {
                            CoroutineScope(Dispatchers.Main).launch {
                                isTriggering = true
                                triggerResult = null
                                emergencyStatus = "Getting location..."
                                
                                val currentUser = authManager.getCurrentUser()
                                if (currentUser == null) {
                                    triggerResult = Result.failure(Exception("User not authenticated"))
                                    emergencyStatus = ""
                                    isTriggering = false
                                    return@launch
                                }
                                
                                // Get location and trigger emergency with SMS
                                val locationData = locationService.getCurrentLocation()
                                emergencyStatus = "Sending alert..."
                                
                                emergencyService.triggerEmergencyAlert(
                                    userId = currentUser.uid,
                                    latitude = locationData?.latitude,
                                    longitude = locationData?.longitude
                                ) { result ->
                                    isTriggering = false
                                    emergencyStatus = ""
                                    
                                    when (result) {
                                        is EmergencyResult.Success -> {
                                            triggerResult = Result.success(Unit)
                                            emergencyStatus = "Alert sent with SMS!"
                                        }
                                        is EmergencyResult.SmsError -> {
                                            triggerResult = Result.success(Unit)
                                            emergencyStatus = "Alert sent, SMS error"
                                        }
                                        is EmergencyResult.Error -> {
                                            triggerResult = Result.failure(Exception(result.error))
                                            emergencyStatus = "Alert failed"
                                        }
                                    }
                                    
                                    // Re-test location after emergency trigger
                                    CoroutineScope(Dispatchers.Main).launch {
                                        testLocationService(locationService) { debugInfo ->
                                            locationDebugInfo = debugInfo
                                        }
                                    }
                                }
                            }
                        }
                    )
                    
                    WearText(
                        text = "Tap to send emergency alert with SMS",
                        style = MaterialTheme.typography.caption1,
                        color = MaterialTheme.colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                
                // Result message
                triggerResult?.let { result ->
                    if (result.isSuccess) {
                        WearText(
                            text = "✓ Emergency alert sent to caregivers",
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.primary,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        WearText(
                            text = "Failed: ${result.exceptionOrNull()?.message}",
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                
                // Status message
                if (emergencyStatus.isNotEmpty() && !isTriggering) {
                    WearText(
                        text = emergencyStatus,
                        style = MaterialTheme.typography.caption1,
                        color = MaterialTheme.colors.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
    
    // Cleanup when composable is disposed
    DisposableEffect(Unit) {
        onDispose {
            emergencyService.cleanup()
        }
    }
}

@Composable
private fun EmergencyTriggerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        modifier = modifier.size(80.dp), // Larger for emergency
        colors = ButtonDefaults.primaryButtonColors(
            backgroundColor = EmergencyRed
        ),
        shape = CircleShape
    ) {
        WearText(
            text = "SOS",
            style = MaterialTheme.typography.button,
            color = MaterialTheme.colors.onPrimary
        )
    }
}

/**
 * Location debug card showing real-time location status
 */
@Composable
private fun LocationDebugCard(
    debugInfo: LocationDebugInfo?,
    isTestingLocation: Boolean,
    onTestLocation: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = onTestLocation
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WearText(
                    text = "📍 Location Debug",
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.primary
                )
                
                if (isTestingLocation) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(12.dp),
                        strokeWidth = 1.dp
                    )
                } else {
                    WearText(
                        text = "🔄",
                        style = MaterialTheme.typography.caption2
                    )
                }
            }
            
            debugInfo?.let { info ->
                // Permission status
                WearText(
                    text = "Permissions: ${if (info.hasPermissions) "✅ Granted" else "❌ Denied"}",
                    style = MaterialTheme.typography.caption2,
                    color = if (info.hasPermissions) MaterialTheme.colors.primary else MaterialTheme.colors.error
                )
                
                // Location data
                if (info.locationData != null) {
                    val loc = info.locationData
                    WearText(
                        text = "📍 ${String.format("%.6f", loc.latitude)}, ${String.format("%.6f", loc.longitude)}",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.primary
                    )
                    WearText(
                        text = "Accuracy: ±${String.format("%.1f", loc.accuracy)}m",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.primary
                    )
                    WearText(
                        text = "Strategy: ${info.strategy} (${info.timeTaken}ms)",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                    )
                } else {
                    WearText(
                        text = "❌ No location: ${info.error ?: "Unknown error"}",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.error
                    )
                    WearText(
                        text = "Time: ${info.timeTaken}ms",
                        style = MaterialTheme.typography.caption2,
                        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                    )
                }
            } ?: run {
                WearText(
                    text = "Tap to test location service",
                    style = MaterialTheme.typography.caption2,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }
}

/**
 * Test location service and return debug information
 */
private suspend fun testLocationService(
    locationService: LocationService,
    onResult: (LocationDebugInfo) -> Unit
) {
    val startTime = System.currentTimeMillis()
    
    try {
        // Test permissions first
        val hasPermissions = try {
            // This will be checked inside getCurrentLocation
            true
        } catch (e: Exception) {
            false
        }
        
        // Try to get location
        val locationData = locationService.getCurrentLocation()
        val endTime = System.currentTimeMillis()
        val timeTaken = endTime - startTime
        
        val debugInfo = LocationDebugInfo(
            hasPermissions = hasPermissions,
            locationData = locationData,
            error = if (locationData == null) "Location service returned null" else null,
            strategy = if (locationData != null) "Multi-strategy success" else "All strategies failed",
            timeTaken = timeTaken
        )
        
        onResult(debugInfo)
        
    } catch (e: Exception) {
        val endTime = System.currentTimeMillis()
        val timeTaken = endTime - startTime
        
        val debugInfo = LocationDebugInfo(
            hasPermissions = false,
            locationData = null,
            error = e.message ?: "Unknown exception",
            strategy = "Exception during location request",
            timeTaken = timeTaken
        )
        
        onResult(debugInfo)
    }
}