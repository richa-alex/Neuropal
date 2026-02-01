package com.example.neurowear.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import com.example.neurowear.data.*
import com.example.neurowear.presentation.components.WearButton
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun HealthDebugScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val healthManager = remember { WearHealthManager(context) }
    val healthData by healthManager.healthData.collectAsState()
    val collectionStatus by healthManager.collectionStatus.collectAsState()
    val permissions by healthManager.permissions.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    
    // Check permissions on screen load
    LaunchedEffect(Unit) {
        healthManager.checkPermissions()
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Text(
            text = "Health Debug",
            style = MaterialTheme.typography.title2,
            color = MaterialTheme.colors.primary,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Collection Status
        StatusCard(
            title = "Collection Status",
            status = collectionStatus.name,
            color = when (collectionStatus) {
                HealthCollectionStatus.COLLECTING -> Color.Green
                HealthCollectionStatus.ERROR, HealthCollectionStatus.PERMISSION_DENIED -> Color.Red
                HealthCollectionStatus.STARTING -> Color.Yellow
                HealthCollectionStatus.STOPPED -> Color.Gray
            }
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Control Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = {
                    coroutineScope.launch {
                        healthManager.startHealthCollection()
                    }
                },
                enabled = collectionStatus != HealthCollectionStatus.COLLECTING,
                colors = ButtonDefaults.primaryButtonColors()
            ) {
                Text("▶", color = Color.Green)
            }
            
            Button(
                onClick = { healthManager.stopHealthCollection() },
                enabled = collectionStatus == HealthCollectionStatus.COLLECTING,
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Text("⏹", color = Color.Red)
            }
            
            Button(
                onClick = { healthManager.checkPermissions() },
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Text("↻")
            }
            
            Button(
                onClick = {
                    // Manual Firebase sync test
                    coroutineScope.launch {
                        val record = healthManager.getCurrentHealthRecord("test_user")
                        healthManager.updateFirebaseSyncStatus(record, true)
                    }
                },
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Text("🔥", fontSize = 10.sp)
            }
        }
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Permissions Status
        PermissionsCard(permissions = permissions)
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Heart Rate Card
        HealthMetricCard(
            title = "❤️ Heart Rate",
            isActive = healthData.heartRate.isActive,
            content = {
                if (healthData.heartRate.currentBpm > 0) {
                    Text("Current: ${healthData.heartRate.currentBpm.toInt()} BPM", fontSize = 12.sp)
                    Text("Avg: ${healthData.heartRate.averageBpm.toInt()} BPM", fontSize = 10.sp)
                    Text("Range: ${healthData.heartRate.minBpm.toInt()}-${healthData.heartRate.maxBpm.toInt()}", fontSize = 10.sp)
                    healthData.heartRate.lastMeasurement?.let {
                        Text("Last: ${it.format(DateTimeFormatter.ofPattern("HH:mm"))}", fontSize = 10.sp)
                    }
                } else {
                    Text("No data", fontSize = 12.sp, color = Color.Gray)
                }
            }
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Steps Card
        HealthMetricCard(
            title = "🚶 Steps",
            isActive = healthData.steps.isActive,
            content = {
                Text("${healthData.steps.dailySteps} / ${healthData.steps.stepGoal}", fontSize = 12.sp)
                val progress = (healthData.steps.dailySteps.toFloat() / healthData.steps.stepGoal * 100).toInt()
                Text("Progress: $progress%", fontSize = 10.sp)
                healthData.steps.lastUpdate?.let {
                    Text("Updated: ${it.format(DateTimeFormatter.ofPattern("HH:mm"))}", fontSize = 10.sp)
                }
            }
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Sleep Card
        HealthMetricCard(
            title = "😴 Sleep",
            isActive = healthData.sleep.lastUpdate != null,
            content = {
                if (healthData.sleep.totalSleepMinutes > 0) {
                    val hours = healthData.sleep.totalSleepMinutes / 60
                    val minutes = healthData.sleep.totalSleepMinutes % 60
                    Text("${hours}h ${minutes}m", fontSize = 12.sp)
                    Text("Quality: ${healthData.sleep.sleepQuality}", fontSize = 10.sp)
                    Text(
                        text = if (healthData.sleep.isSystemData) "System Data" else "Synthetic",
                        fontSize = 10.sp,
                        color = if (healthData.sleep.isSystemData) Color.Green else Color.Yellow
                    )
                    healthData.sleep.lastUpdate?.let {
                        Text("Updated: ${it.format(DateTimeFormatter.ofPattern("MM/dd HH:mm"))}", fontSize = 10.sp)
                    }
                } else {
                    Text("No data", fontSize = 12.sp, color = Color.Gray)
                }
            }
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Firebase Sync Status Card
        FirebaseSyncCard(
            lastSync = healthData.lastFirebaseSync,
            lastRecord = healthData.lastFirebaseRecord
        )
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Back Button
        Button(
            onClick = onNavigateBack,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.primaryButtonColors()
        ) {
            Text("Back", fontSize = 14.sp)
        }
    }
}

@Composable
private fun StatusCard(
    title: String,
    status: String,
    color: Color
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { }
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = status,
                fontSize = 11.sp,
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun PermissionsCard(permissions: HealthPermissions) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { }
    ) {
        Column(
            modifier = Modifier.padding(8.dp)
        ) {
            Text(
                text = "Permissions",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            PermissionRow("Body Sensors", permissions.bodySensors)
            PermissionRow("Activity Recognition", permissions.activityRecognition)
            
            Text(
                text = if (permissions.allGranted) "✅ All Granted" else "❌ Missing Permissions",
                fontSize = 10.sp,
                color = if (permissions.allGranted) Color.Green else Color.Red,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun PermissionRow(name: String, granted: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = name, fontSize = 10.sp)
        Text(
            text = if (granted) "✓" else "✗",
            fontSize = 10.sp,
            color = if (granted) Color.Green else Color.Red
        )
    }
}

@Composable
private fun HealthMetricCard(
    title: String,
    isActive: Boolean,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { }
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                content()
            }
            
            // Active indicator
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (isActive) Color.Green else Color.Gray)
            )
        }
    }
}

@Composable
private fun FirebaseSyncCard(
    lastSync: LocalDateTime?,
    lastRecord: FirebaseHealthRecord?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = { }
    ) {
        Column(
            modifier = Modifier.padding(8.dp)
        ) {
            Text(
                text = "🔥 Firebase Sync",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            if (lastSync != null && lastRecord != null) {
                // Last sync time
                Text(
                    text = "Last Sync: ${lastSync.format(DateTimeFormatter.ofPattern("MM/dd HH:mm:ss"))}",
                    fontSize = 10.sp,
                    color = Color.Green
                )
                
                // Last record data
                Text("Steps: ${lastRecord.steps}", fontSize = 10.sp)
                Text("HR: ${lastRecord.heartRateAvg.toInt()} BPM", fontSize = 10.sp)
                Text("Sleep: ${lastRecord.sleepTotal}min", fontSize = 10.sp)
                Text("Source: ${lastRecord.source}", fontSize = 10.sp)
                
                // Record timestamp - parse safely
                val recordTimeText = remember(lastRecord.timestamp) {
                    try {
                        val recordTime = LocalDateTime.parse(lastRecord.timestamp)
                        "Record: ${recordTime.format(DateTimeFormatter.ofPattern("MM/dd HH:mm:ss"))}"
                    } catch (e: Exception) {
                        "Record: ${lastRecord.timestamp}"
                    }
                }
                
                Text(
                    text = recordTimeText,
                    fontSize = 9.sp,
                    color = Color.Gray
                )
            } else {
                Text(
                    text = "No sync yet",
                    fontSize = 10.sp,
                    color = Color.Gray,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}