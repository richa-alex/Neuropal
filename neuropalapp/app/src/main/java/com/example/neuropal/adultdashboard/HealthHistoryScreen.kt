package com.example.neuropal.adultuser

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.neuropal.FirebaseHealthRecord
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val Purple = Color(0xFF6750A4)
private val Surface = Color(0xFFFFFFFF)
private val OnSurface = Color(0xFF1C1B1F)
private val Error = Color(0xFFB3261E)


@Composable
fun HealthHistoryScreen(
    records: List<FirebaseHealthRecord>,
    isLoading: Boolean,
    onRefresh: () -> Unit,
    onDeleteOldest: () -> Unit
) {
    var showDeleteDialog by remember { mutableStateOf(false) }
    
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Health History",
                style = MaterialTheme.typography.titleMedium,
                color = Purple
            )
            
            Row {
                IconButton(onClick = onRefresh) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = Purple
                    )
                }
                IconButton(
                    onClick = { showDeleteDialog = true },
                    enabled = records.isNotEmpty()
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete Oldest Records",
                        tint = if (records.isNotEmpty()) Error else Color.Gray
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Purple)
            }
        } else if (records.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No health records found.\nEnable sync to start collecting data.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(records) { record ->
                    HealthRecordCard(record)
                }
            }
        }
        
        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("Delete Old Records") },
                text = { Text("This will delete the oldest 10 health records. This action cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteDialog = false
                            onDeleteOldest()
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = Error)
                    ) {
                        Text("Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showDeleteDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
fun HealthRecordCard(record: FirebaseHealthRecord) {
    // Parse the timestamp string to LocalDateTime
    val timestamp = try {
        LocalDateTime.parse(record.timestamp, DateTimeFormatter.ISO_DATE_TIME)
    } catch (e: Exception) {
        // Fallback to current time if parsing fails
        LocalDateTime.now()
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = timestamp.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                    style = MaterialTheme.typography.titleSmall,
                    color = Purple,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = timestamp.format(DateTimeFormatter.ofPattern("h:mm a")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                HealthMetric(
                    label = "Steps",
                    value = String.format("%,d", record.steps),
                    modifier = Modifier.weight(1f)
                )
                HealthMetric(
                    label = "Heart Rate",
                    value = if (record.heartRateAvg > 0) "${record.heartRateAvg.toInt()} bpm" else "N/A",
                    modifier = Modifier.weight(1f)
                )
                HealthMetric(
                    label = "Sleep",
                    value = if (record.sleepTotal > 0) "${record.sleepTotal / 60}h ${record.sleepTotal % 60}m" else "N/A",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun HealthMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = Purple,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}