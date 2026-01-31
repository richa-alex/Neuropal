package com.example.neurowear.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.example.neurowear.R
import com.example.neurowear.data.CurrentTask
import com.example.neurowear.presentation.components.*
import com.example.neurowear.presentation.theme.WarningRed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * Screen for displaying current task details with real-time countdown timer
 */
@Composable
fun CurrentTaskScreen(
    currentTask: CurrentTask?,
    onCompleteTask: suspend (String, String) -> Result<Unit>,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isCompleting by remember { mutableStateOf(false) }
    var completionError by remember { mutableStateOf<String?>(null) }
    
    if (currentTask == null) {
        // No task available
        NoTaskAvailable(onBackClick = onBackClick)
    } else {
        // Display task with timer
        TaskDetails(
            task = currentTask,
            isCompleting = isCompleting,
            completionError = completionError,
            onCompleteTask = {
                // Launch coroutine for suspend function
                CoroutineScope(Dispatchers.Main).launch {
                    isCompleting = true
                    completionError = null
                    
                    val result = onCompleteTask(currentTask.id, currentTask.conceptId)
                    
                    isCompleting = false
                    if (result.isFailure) {
                        completionError = result.exceptionOrNull()?.message ?: "Failed to complete task"
                    } else {
                        // Success - navigation will happen automatically when data refreshes
                    }
                }
            },
            onBackClick = onBackClick,
            modifier = modifier
        )
    }
}

@Composable
private fun NoTaskAvailable(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WearText(
            text = stringResource(R.string.no_active_task),
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colors.onSurfaceVariant
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        WearButton(
            onClick = onBackClick,
            colors = ButtonDefaults.secondaryButtonColors()
        ) {
            WearText(
                text = "←",
                style = MaterialTheme.typography.button
            )
        }
    }
}

@Composable
private fun TaskDetails(
    task: CurrentTask,
    isCompleting: Boolean,
    completionError: String?,
    onCompleteTask: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Real-time countdown timer
    var currentTimeRemaining by remember(task.timeRemaining) { 
        mutableStateOf(task.timeRemaining) 
    }
    
    LaunchedEffect(task.id) {
        while (currentTimeRemaining > 0) {
            delay(1000)
            currentTimeRemaining = maxOf(0, currentTimeRemaining - 1)
        }
    }
    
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
        
        // Back button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                WearCompactButton(
                    onClick = onBackClick
                ) {
                    WearText(
                        text = "←",
                        style = MaterialTheme.typography.button
                    )
                }
            }
        }
        
        // Task title
        item {
            WearText(
                text = task.title,
                style = MaterialTheme.typography.title3,
                textAlign = TextAlign.Center,
                maxLines = 2
            )
        }
        
        // Task description
        item {
            if (task.description.isNotBlank()) {
                WearText(
                    text = task.description,
                    style = MaterialTheme.typography.body2,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colors.onSurfaceVariant,
                    maxLines = 3
                )
            }
        }
        
        // Time information
        item {
            TaskTimeInfo(
                startTime = task.startTime,
                endTime = task.endTime,
                timeRemaining = currentTimeRemaining
            )
        }
        
        item {
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        // Complete task button
        item {
            if (isCompleting) {
                WearLoadingIndicator()
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WearButton(
                        onClick = onCompleteTask,
                        colors = ButtonDefaults.primaryButtonColors()
                    ) {
                        WearText(
                            text = "✓",
                            style = MaterialTheme.typography.button
                        )
                    }
                    
                    WearText(
                        text = stringResource(R.string.complete_task_button),
                        style = MaterialTheme.typography.caption1,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        
        // Error message
        item {
            if (completionError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                WearText(
                    text = completionError,
                    style = MaterialTheme.typography.caption2,
                    color = MaterialTheme.colors.error,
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
private fun TaskTimeInfo(
    startTime: String,
    endTime: String,
    timeRemaining: Long,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Time range
        WearText(
            text = "${formatTime(startTime)} - ${formatTime(endTime)}",
            style = MaterialTheme.typography.caption1,
            color = MaterialTheme.colors.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Countdown timer
        val timerColor = if (timeRemaining < 300) { // Less than 5 minutes
            WarningRed
        } else {
            MaterialTheme.colors.primary
        }
        
        WearText(
            text = formatTimeRemaining(timeRemaining),
            style = MaterialTheme.typography.title2,
            color = timerColor,
            textAlign = TextAlign.Center
        )
        
        WearText(
            text = if (timeRemaining > 0) "remaining" else "time's up!",
            style = MaterialTheme.typography.caption2,
            color = timerColor,
            textAlign = TextAlign.Center
        )
    }
}

private fun formatTime(timeString: String): String {
    return try {
        val inputFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val outputFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val date = inputFormat.parse(timeString)
        outputFormat.format(date ?: Date())
    } catch (e: Exception) {
        timeString
    }
}

private fun formatTimeRemaining(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainingSeconds = seconds % 60
    
    return when {
        hours > 0 -> String.format("%02d:%02d:%02d", hours, minutes, remainingSeconds)
        else -> String.format("%02d:%02d", minutes, remainingSeconds)
    }
}