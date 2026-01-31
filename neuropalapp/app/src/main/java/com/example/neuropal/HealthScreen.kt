package com.example.neuropal

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.SharedPreferences
import com.example.neuropal.adultuser.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun HealthScreen(
    modifier: Modifier = Modifier
) {
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var healthData by remember { mutableStateOf<ComprehensiveHealthData?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var hasPermissions by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val prefs = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
    var syncEnabled by remember { mutableStateOf(prefs.getBoolean("health_sync_enabled", false)) }
    var lastSyncTime by remember { 
        mutableStateOf(
            prefs.getString("last_health_sync", null)?.let { 
                try { LocalDateTime.parse(it) } catch (e: Exception) { null }
            }
        )
    }
    var healthDataManager by remember { mutableStateOf<HealthDataManager?>(null) }
    var selectedTab by remember { mutableStateOf(0) }

    var firebaseRecords by remember { mutableStateOf<List<FirebaseHealthRecord>>(emptyList()) }
    var isLoadingRecords by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            try {
                val healthDataStore = HealthDataService.getStore(context)
                val manager = HealthDataManager(healthDataStore)
                healthDataManager = manager
                hasPermissions = manager.arePermissionsGranted()
                if (hasPermissions) {
                    isLoading = true
                    healthData = manager.readComprehensiveHealthData()
                    
                    if (syncEnabled && lastSyncTime != null) {
                        val now = LocalDateTime.now()
                        val minutesSinceLastSync = java.time.Duration.between(lastSyncTime, now).toMinutes()
                        if (minutesSinceLastSync >= 10) {
                            syncHealthData(manager, auth, db, prefs) { newSyncTime, dataSynced ->
                                lastSyncTime = newSyncTime
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("HealthScreen", "Error initializing health data: ${e.message}")
                errorMessage = "Samsung Health not available"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(syncEnabled) {
        if (syncEnabled && hasPermissions && healthDataManager != null) {
            while (syncEnabled) {
                syncHealthData(healthDataManager!!, auth, db, prefs) { newSyncTime, dataSynced ->
                    lastSyncTime = newSyncTime
                    if (dataSynced) {
                        coroutineScope.launch {
                            try {
                                healthData = healthDataManager!!.readComprehensiveHealthData()
                            } catch (e: Exception) {
                                Log.e("HealthScreen", "Error updating health data: ${e.message}")
                            }
                        }
                    }
                }
                delay(10 * 60 * 1000)
            }
        }
    }

    LaunchedEffect(Unit) {
        loadFirebaseRecords(auth, db) { records ->
            firebaseRecords = records
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Health Metrics",
            style = MaterialTheme.typography.titleLarge,
            color = Color(0xFF2196F3)
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFE3F2FD))
                .padding(4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("Today", "History").forEachIndexed { index, title ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selectedTab == index) Color.White
                            else Color.Transparent
                        )
                        .padding(vertical = 12.dp)
                        .clickable { selectedTab = index },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selectedTab == index) Color(0xFF2196F3)
                               else Color(0xFF666666),
                        fontWeight = if (selectedTab == index) FontWeight.Bold
                                    else FontWeight.Normal
                    )
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Auto Sync",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (syncEnabled) "Syncing every 10 minutes" else "Sync disabled",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    lastSyncTime?.let {
                        Text(
                            text = "Last sync: ${it.format(DateTimeFormatter.ofPattern("HH:mm"))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Switch(
                    checked = syncEnabled,
                    onCheckedChange = { 
                        val newState = it && hasPermissions
                        syncEnabled = newState
                        prefs.edit().putBoolean("health_sync_enabled", newState).apply()
                    },
                    enabled = hasPermissions
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        when {
            isLoading -> {
                CircularProgressIndicator()
            }
            errorMessage != null -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = errorMessage!!,
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            !hasPermissions -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Health Data Not Connected",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Connect Samsung Health to view your health metrics",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            healthData != null -> {
                if (selectedTab == 0) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            Text(
                                text = LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM d")),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF2196F3)
                            )
                        }
                        
                        item {
                            HealthMetricCard(
                                title = "Steps",
                                value = "${healthData!!.steps.count}",
                                subtitle = "Goal: ${healthData!!.steps.goal}",
                                progress = if (healthData!!.steps.goal > 0) 
                                    (healthData!!.steps.count.toFloat() / healthData!!.steps.goal.toFloat()).coerceAtMost(1f) 
                                else 0f
                            )
                        }
                        
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HealthMetricCard(
                                    title = "Avg HR",
                                    value = "${healthData!!.heartRate.averageHeartRate.toInt()}",
                                    subtitle = "bpm",
                                    modifier = Modifier.weight(1f)
                                )
                                HealthMetricCard(
                                    title = "Max HR",
                                    value = "${healthData!!.heartRate.maxHeartRate.toInt()}",
                                    subtitle = "bpm",
                                    modifier = Modifier.weight(1f)
                                )
                                HealthMetricCard(
                                    title = "Min HR",
                                    value = "${healthData!!.heartRate.minHeartRate.toInt()}",
                                    subtitle = "bpm",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        
                        item {
                            HealthMetricCard(
                                title = "Sleep",
                                value = "${healthData!!.sleep.totalSleepTime / 60}h ${healthData!!.sleep.totalSleepTime % 60}m",
                                subtitle = "Last night"
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Health Records (${firebaseRecords.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFF2196F3)
                                )
                                if (firebaseRecords.size >= 10) {
                                    IconButton(
                                        onClick = { showDeleteDialog = true }
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete last 10 records",
                                            tint = Color(0xFFE57373)
                                        )
                                    }
                                }
                            }
                        }
                        
                        if (isLoadingRecords) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else if (firebaseRecords.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                ) {
                                    Text(
                                        text = "No health records found",
                                        modifier = Modifier.padding(16.dp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            items(firebaseRecords) { record ->
                                HealthRecordCard(record = record)
                            }
                        }
                    }
                }
            }
            else -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = "No health data available",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        
        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                title = { Text("Delete Records") },
                text = { Text("Are you sure you want to delete the last 10 health records? This action cannot be undone.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showDeleteDialog = false
                            deleteLast10Records(auth, db) {
                                loadFirebaseRecords(auth, db) { records ->
                                    firebaseRecords = records
                                }
                            }
                        }
                    ) {
                        Text("Delete", color = Color(0xFFE57373))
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
fun HealthMetricCard(
    title: String,
    value: String,
    subtitle: String,
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFF666666)
                )
                progress?.let {
                    Text(
                        text = "${(it * 100).toInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF2196F3),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp
                ),
                color = Color(0xFF2196F3)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF999999)
            )
            
            progress?.let {
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFE3F2FD))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(it)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFF2196F3),
                                        Color(0xFF1976D2)
                                    )
                                )
                            )
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF999999)
                    )
                    Text(
                        text = subtitle.replace("Goal: ", ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF999999)
                    )
                }
            }
        }
    }
}

@Composable
fun HealthRecordCard(
    record: FirebaseHealthRecord,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = formatTimestamp(record.timestamp),
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF2196F3),
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                HealthMetricItem("Steps", "${record.steps}")
                HealthMetricItem("Avg HR", "${record.heartRateAvg.toInt()} bpm")
                HealthMetricItem("Sleep", "${record.sleepTotal / 60}h ${record.sleepTotal % 60}m")
            }
        }
    }
}

@Composable
fun HealthMetricItem(
    label: String,
    value: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF333333),
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF666666)
        )
    }
}

data class FirebaseHealthRecord(
    val id: String = "",
    val userId: String = "",
    val timestamp: String = "",
    val steps: Long = 0,
    val stepsGoal: Int = 0,
    val heartRateAvg: Double = 0.0,
    val heartRateMax: Double = 0.0,
    val heartRateMin: Double = 0.0,
    val sleepTotal: Long = 0
)

fun loadFirebaseRecords(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onResult: (List<FirebaseHealthRecord>) -> Unit
) {
    val userId = auth.currentUser?.uid ?: "0"
    Log.d("HealthScreen", "Loading records for user $userId")
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .get()
        .addOnSuccessListener { documents ->
            val records = documents.map { doc ->
                FirebaseHealthRecord(
                    id = doc.id,
                    userId = doc.getString("userId") ?: "",
                    timestamp = doc.getString("timestamp") ?: "",
                    steps = doc.getLong("steps") ?: 0,
                    stepsGoal = doc.getLong("stepsGoal")?.toInt() ?: 0,
                    heartRateAvg = doc.getDouble("heartRateAvg") ?: 0.0,
                    heartRateMax = doc.getDouble("heartRateMax") ?: 0.0,
                    heartRateMin = doc.getDouble("heartRateMin") ?: 0.0,
                    sleepTotal = doc.getLong("sleepTotal") ?: 0
                )
            }
            onResult(records)
        }
        .addOnFailureListener { e ->
            Log.e("HealthScreen", "Error loading records: ${e.message}")
            onResult(emptyList())
        }
}

fun deleteLast10Records(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onComplete: () -> Unit
) {
    val userId = auth.currentUser?.uid ?: return
    
    db.collection("health_data")
        .whereEqualTo("userId", userId)
        .orderBy("timestamp", Query.Direction.DESCENDING)
        .limit(10)
        .get()
        .addOnSuccessListener { documents ->
            val batch = db.batch()
            documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit()
                .addOnSuccessListener {
                    Log.d("HealthScreen", "Successfully deleted last 10 records")
                    onComplete()
                }
                .addOnFailureListener { e ->
                    Log.e("HealthScreen", "Error deleting records: ${e.message}")
                }
        }
        .addOnFailureListener { e ->
            Log.e("HealthScreen", "Error fetching records to delete: ${e.message}")
        }
}

fun formatTimestamp(timestamp: String): String {
    return try {
        val dateTime = LocalDateTime.parse(timestamp)
        dateTime.format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
    } catch (e: Exception) {
        timestamp
    }
}