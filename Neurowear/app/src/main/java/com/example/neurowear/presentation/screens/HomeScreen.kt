package com.example.neurowear.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.example.neurowear.R
import com.example.neurowear.data.ConnectionState
import com.example.neurowear.data.WearAppData
import com.example.neurowear.presentation.MainActivity
import com.example.neurowear.presentation.components.*
import com.example.neurowear.presentation.theme.EmergencyRed
import com.example.neurowear.utils.ScreenManager
import java.text.SimpleDateFormat
import java.util.*

/**
 * Home screen for the NeuroPal Wear OS companion app
 */
@Composable
fun HomeScreen(
    wearData: WearAppData?,
    connectionState: ConnectionState,
    currentUser: PredefinedUser?,
    showEmergencyFeatures: Boolean,
    fallDetectionEnabled: Boolean,
    fallDetectionMonitoring: Boolean,
    sensorStatus: Map<String, Boolean>,
    healthSyncEnabled: Boolean,
    healthData: com.example.neurowear.data.WearHealthData,
    onCurrentTaskClick: () -> Unit,
    onEmergencyClick: () -> Unit,
    onFallDetectionToggle: (Boolean) -> Unit,
    onHealthSyncToggle: (Boolean) -> Unit,
    onFallDebugClick: () -> Unit,
    onTestFallClick: () -> Unit,
    onHealthDebugClick: () -> Unit,
    onTaskDebugClick: () -> Unit,
    onRefreshClick: () -> Unit,
    screenManager: ScreenManager? = null,
    activity: MainActivity? = null,
    modifier: Modifier = Modifier
) {
    var screenAlwaysOn by remember { mutableStateOf(false) }
    
    ScalingLazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        // App title with user info
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(R.string.home_screen_title),
                    style = MaterialTheme.typography.title3,
                    textAlign = TextAlign.Center
                )
                
                // Show current user
                currentUser?.let { user ->
                    Text(
                        text = "👋 ${user.displayName}",
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.primary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        
        // Connection status indicator
        item {
            ConnectionStatusIndicator(connectionState = connectionState)
        }
        
        // Screen Control Card - Show for all users
        item {
            ScreenControlCard(
                screenAlwaysOn = screenAlwaysOn,
                onToggleScreenAlwaysOn = { enabled ->
                    screenAlwaysOn = enabled
                    if (enabled && screenManager != null && activity != null) {
                        screenManager.keepScreenOn(activity, "User enabled always-on")
                    } else if (!enabled && screenManager != null && activity != null) {
                        screenManager.allowScreenOff(activity)
                    }
                }
            )
        }
        
        // Health Sync Card - Show for all users
        item {
            HealthSyncCard(
                healthSyncEnabled = healthSyncEnabled,
                lastSyncTime = healthData.lastFirebaseSync,
                onToggleHealthSync = onHealthSyncToggle
            )
        }
        
        // Fall detection status - Only for users with emergency features
        if (showEmergencyFeatures) {
            item {
                FallDetectionStatusIndicator(
                    isEnabled = fallDetectionEnabled,
                    isMonitoring = fallDetectionMonitoring
                )
            }
            
            // Fall detection settings
            item {
                FallDetectionSettingsCard(
                    isEnabled = fallDetectionEnabled,
                    onToggleEnabled = onFallDetectionToggle,
                    sensorStatus = sensorStatus
                )
            }
        }
        
        // Current task preview or no task message
        item {
            CurrentTaskPreview(
                currentTask = wearData?.currentTask,
                onCurrentTaskClick = onCurrentTaskClick
            )
        }
        
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        // Action buttons - Conditional based on user type
        item {
            if (showEmergencyFeatures) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Emergency button
                    EmergencyButton(
                        onClick = onEmergencyClick
                    ) {
                        Text(
                            text = "SOS",
                            style = MaterialTheme.typography.button
                        )
                    }
                    
                    // Refresh button
                    Button(
                        onClick = onRefreshClick,
                        colors = ButtonDefaults.secondaryButtonColors()
                    ) {
                        Text(
                            text = "↻",
                            style = MaterialTheme.typography.button
                        )
                    }
                }
            } else {
                // Only refresh button for ADULT_1
                Button(
                    onClick = onRefreshClick,
                    colors = ButtonDefaults.secondaryButtonColors()
                ) {
                    Text(
                        text = "↻ Refresh",
                        style = MaterialTheme.typography.button
                    )
                }
            }
        }
        
        // Fall Debug buttons - Only for users with emergency features
        if (showEmergencyFeatures) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onFallDebugClick,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = MaterialTheme.colors.secondary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "🔍 Debug",
                            style = MaterialTheme.typography.button
                        )
                    }
                    
                    Button(
                        onClick = onTestFallClick,
                        colors = ButtonDefaults.buttonColors(
                            backgroundColor = MaterialTheme.colors.error
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "🚨 Test Fall",
                            style = MaterialTheme.typography.button
                        )
                    }
                }
            }
        }
        
        // Health Debug button - Available for all users
        item {
            Button(
                onClick = onHealthDebugClick,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.primary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "❤️ Health Debug",
                    style = MaterialTheme.typography.button
                )
            }
        }
        
        // Task Debug button - Available for all users
        item {
            Button(
                onClick = onTaskDebugClick,
                colors = ButtonDefaults.buttonColors(
                    backgroundColor = MaterialTheme.colors.secondary
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "📋 Task Debug",
                    style = MaterialTheme.typography.button
                )
            }
        }
        
        // Last updated timestamp
        item {
            if (wearData?.lastUpdated != null) {
                Spacer(modifier = Modifier.height(4.dp))
                WearText(
                    text = "Updated: ${formatTimestamp(wearData.lastUpdated)}",
                    style = MaterialTheme.typography.caption2,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConnectionStatusIndicator(
    connectionState: ConnectionState,
    modifier: Modifier = Modifier
) {
    val (text, color) = when (connectionState) {
        is ConnectionState.Connected -> "Connected" to MaterialTheme.colors.secondary
        is ConnectionState.Connecting -> "Connecting..." to MaterialTheme.colors.onSurfaceVariant
        is ConnectionState.Disconnected -> "Offline" to MaterialTheme.colors.onSurfaceVariant
        is ConnectionState.Error -> "Error" to MaterialTheme.colors.error
    }
    
    WearText(
        text = text,
        style = MaterialTheme.typography.caption1,
        color = color,
        textAlign = TextAlign.Center,
        modifier = modifier
    )
}

@Composable
private fun CurrentTaskPreview(
    currentTask: com.example.neurowear.data.CurrentTask?,
    onCurrentTaskClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentTask != null) {
        WearCard(
            onClick = onCurrentTaskClick,
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                WearText(
                    text = stringResource(R.string.current_task_button),
                    style = MaterialTheme.typography.caption1,
                    color = MaterialTheme.colors.primary
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                WearText(
                    text = currentTask.title,
                    style = MaterialTheme.typography.body2,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
                
                if (currentTask.timeRemaining > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val timeColor = if (currentTask.timeRemaining < 300) { // Less than 5 minutes
                        EmergencyRed
                    } else {
                        MaterialTheme.colors.onSurfaceVariant
                    }
                    
                    WearText(
                        text = formatTimeRemaining(currentTask.timeRemaining),
                        style = MaterialTheme.typography.caption2,
                        color = timeColor,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        WearCard(
            onClick = { /* No action when no task */ },
            enabled = false
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                WearText(
                    text = stringResource(R.string.no_active_task),
                    style = MaterialTheme.typography.body2,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun formatTimeRemaining(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainingSeconds = seconds % 60
    
    return when {
        hours > 0 -> "${hours}h ${minutes}m"
        minutes > 0 -> "${minutes}m ${remainingSeconds}s"
        else -> "${remainingSeconds}s"
    }
}

private fun formatTimestamp(timestamp: Long): String {
    val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
    return formatter.format(Date(timestamp))
}

/**
 * Screen Control Card - Override motion-based screen timeout
 */
@Composable
private fun ScreenControlCard(
    screenAlwaysOn: Boolean,
    onToggleScreenAlwaysOn: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = { onToggleScreenAlwaysOn(!screenAlwaysOn) }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Keep Screen On",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                
                Switch(
                    checked = screenAlwaysOn,
                    onCheckedChange = onToggleScreenAlwaysOn,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = if (screenAlwaysOn) "Overrides motion timeout" else "Normal screen behavior",
                fontSize = 8.sp,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

/**
 * Health Sync Card - Toggle health data collection and show sync status
 */
@Composable
private fun HealthSyncCard(
    healthSyncEnabled: Boolean,
    lastSyncTime: java.time.LocalDateTime?,
    onToggleHealthSync: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = { onToggleHealthSync(!healthSyncEnabled) }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Health Sync",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                
                Switch(
                    checked = healthSyncEnabled,
                    onCheckedChange = onToggleHealthSync,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Last sync time or status
            val statusText = if (healthSyncEnabled) {
                if (lastSyncTime != null) {
                    "Last updated: ${lastSyncTime.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))}"
                } else {
                    "Collecting health data..."
                }
            } else {
                "Health data collection disabled"
            }
            
            Text(
                text = statusText,
                fontSize = 8.sp,
                color = if (healthSyncEnabled) MaterialTheme.colors.primary else MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}