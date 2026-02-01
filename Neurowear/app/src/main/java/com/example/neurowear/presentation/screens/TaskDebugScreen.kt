package com.example.neurowear.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.*
import com.example.neurowear.data.CurrentTask
import com.example.neurowear.data.FirebaseDataClient
import com.example.neurowear.data.WearAppData
import com.example.neurowear.presentation.components.WearText
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Debug screen for troubleshooting task fetching issues
 */
@Composable
fun TaskDebugScreen(
    wearData: WearAppData?,
    firebaseDataClient: FirebaseDataClient,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var debugInfo by remember { mutableStateOf("Loading...") }
    var isLoading by remember { mutableStateOf(false) }
    
    // Load debug info on screen open
    LaunchedEffect(Unit) {
        debugInfo = buildDebugInfo(wearData)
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
        
        // Back button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                Button(
                    onClick = onBackClick,
                    colors = ButtonDefaults.secondaryButtonColors()
                ) {
                    Text("←", fontSize = 14.sp)
                }
            }
        }
        
        // Title
        item {
            Text(
                text = "Task Debug",
                style = MaterialTheme.typography.title3,
                color = MaterialTheme.colors.primary,
                textAlign = TextAlign.Center
            )
        }
        
        // Current time info
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { }
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Current Time",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                        fontSize = 14.sp,
                        color = MaterialTheme.colors.primary
                    )
                    Text(
                        text = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE),
                        fontSize = 10.sp,
                        color = MaterialTheme.colors.onSurfaceVariant
                    )
                }
            }
        }
        
        // Debug info
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                onClick = { }
            ) {
                Column(
                    modifier = Modifier.padding(8.dp)
                ) {
                    Text(
                        text = "Debug Info",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = debugInfo,
                        fontSize = 10.sp,
                        color = MaterialTheme.colors.onSurface
                    )
                }
            }
        }
        
        // Manual refresh button
        item {
            Button(
                onClick = {
                    coroutineScope.launch {
                        isLoading = true
                        try {
                            firebaseDataClient.requestDataFromPhone()
                            // Wait a bit for data to update
                            kotlinx.coroutines.delay(2000)
                            debugInfo = "Manual refresh completed at ${LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))}"
                        } catch (e: Exception) {
                            debugInfo = "Refresh failed: ${e.message}"
                        }
                        isLoading = false
                    }
                },
                enabled = !isLoading,
                colors = ButtonDefaults.primaryButtonColors()
            ) {
                if (isLoading) {
                    Text("Refreshing...", fontSize = 12.sp)
                } else {
                    Text("🔄 Manual Refresh", fontSize = 12.sp)
                }
            }
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun buildDebugInfo(wearData: WearAppData?): String {
    val sb = StringBuilder()
    
    sb.appendLine("=== WEAR DATA ===")
    if (wearData == null) {
        sb.appendLine("❌ WearData is NULL")
        return sb.toString()
    }
    
    sb.appendLine("✅ WearData exists")
    sb.appendLine("User ID: ${wearData.userId}")
    sb.appendLine("Last Updated: ${wearData.lastUpdated}")
    sb.appendLine("")
    
    sb.appendLine("=== USER TYPE CHECK ===")
    sb.appendLine("ℹ️ Check logs for user type detection")
    sb.appendLine("Adult users: tasks in users/{userId}/tasks")
    sb.appendLine("Child users: tasks in concepts/{conceptId}/tasks")
    sb.appendLine("")
    
    sb.appendLine("=== CURRENT TASK ===")
    val currentTask = wearData.currentTask
    if (currentTask == null) {
        sb.appendLine("❌ No current task")
        sb.appendLine("Possible reasons:")
        sb.appendLine("  • No task active at current time")
        sb.appendLine("  • Task already completed")
        sb.appendLine("  • Wrong user type detection")
        sb.appendLine("  • Task time format issue")
    } else {
        sb.appendLine("✅ Current task found:")
        sb.appendLine("  ID: ${currentTask.id}")
        sb.appendLine("  Title: ${currentTask.title}")
        sb.appendLine("  Start: ${currentTask.startTime}")
        sb.appendLine("  End: ${currentTask.endTime}")
        sb.appendLine("  Remaining: ${currentTask.timeRemaining}s")
        sb.appendLine("  Concept: ${currentTask.conceptId}")
    }
    sb.appendLine("")
    
    sb.appendLine("=== NEXT TASK ===")
    val nextTask = wearData.nextTask
    if (nextTask == null) {
        sb.appendLine("❌ No next task")
    } else {
        sb.appendLine("✅ Next task found:")
        sb.appendLine("  ID: ${nextTask.id}")
        sb.appendLine("  Title: ${nextTask.title}")
        sb.appendLine("  Start: ${nextTask.startTime}")
        sb.appendLine("  Until start: ${nextTask.timeUntilStart}s")
    }
    sb.appendLine("")
    
    sb.appendLine("=== EMERGENCY CONTACTS ===")
    sb.appendLine("Count: ${wearData.emergencyContacts.size}")
    sb.appendLine("")
    
    sb.appendLine("=== DEBUGGING TIPS ===")
    sb.appendLine("1. Check Android Logcat for detailed logs")
    sb.appendLine("2. Look for 'FirebaseService' tag logs")
    sb.appendLine("3. Verify user type (adult/child)")
    sb.appendLine("4. Check task time format in Firebase")
    sb.appendLine("5. Ensure you're logged in as same user")
    
    return sb.toString()
}