package com.example.neuropal

import android.content.Context
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// Define Material3 color scheme for child dashboard
private val ChildPrimary = Color(0xFF6750A4)
private val ChildOnPrimary = Color(0xFFFFFFFF)
private val ChildSecondary = Color(0xFF625B71)
private val ChildBackground = Color(0xFFF6F0FF)
private val ChildOnBackground = Color(0xFF1C1B1F)
private val ChildSurface = Color(0xFFFFFFFF)
private val ChildOnSurface = Color(0xFF1C1B1F)
private val ChildError = Color(0xFFB3261E)

// Priority colors for child tasks
private val ChildLowPriorityColor = Color(0xFF4CAF50)
private val ChildMediumPriorityColor = Color(0xFFFFB400)
private val ChildHighPriorityColor = Color(0xFFFF6B6B)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildTasksTab(
    auth: FirebaseAuth,
    db: FirebaseFirestore
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var completions by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val currentTime = LocalTime.now()

    // Load tasks and completions
    fun loadData() {
        coroutineScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            Log.d("ChildTasksTab", "Fetching data for userId: $userId")
            try {
                val userDoc = db.collection("users").document(userId).get().await()
                if (userDoc.exists()) {
                    val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                    Log.d("ChildTasksTab", "User concepts: $concepts")
                    if (concepts.isEmpty()) {
                        Log.d("ChildTasksTab", "No concepts found, returning empty task list")
                        tasks = emptyList()
                        completions = emptyList()
                        isLoading = false
                        return@launch
                    }
                    loadTasksAndCompletions(auth, db, concepts) { taskList, completionList, error ->
                        tasks = taskList
                        completions = completionList
                        isLoading = false
                        Log.d("ChildTasksTab", "Tasks loaded: $taskList")
                        Log.d("ChildTasksTab", "Completions loaded: $completionList")
                        error?.let {
                            Log.e("ChildTasksTab", "Task load error: $it")
                            errorMessage = it
                        }
                    }
                } else {
                    errorMessage = "User data not found"
                    tasks = emptyList()
                    completions = emptyList()
                    isLoading = false
                    Log.e("ChildTasksTab", "User data not found for userId: $userId")
                }
            } catch (e: Exception) {
                errorMessage = "Error fetching user data: ${e.message}"
                tasks = emptyList()
                completions = emptyList()
                isLoading = false
                Log.e("ChildTasksTab", "Error fetching user data: ${e.message}")
            }
        }
    }

    // Initial data load
    LaunchedEffect(selectedDate) {
        loadData()
    }

    // Filter tasks for selected date
    val today = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val todaysTasks = tasks?.filter { task ->
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isForSelectedDate = repetition == "daily" || today in customDates
        Log.d("ChildTasksTab", "Filtering task ${task["taskId"]}: repetition=$repetition, customDates=$customDates, selectedDate=$today, isForSelectedDate=$isForSelectedDate")
        isForSelectedDate
    } ?: emptyList()

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = ChildPrimary,
            onPrimary = ChildOnPrimary,
            secondary = ChildSecondary,
            background = ChildBackground,
            onBackground = ChildOnBackground,
            surface = ChildSurface,
            onSurface = ChildOnSurface,
            error = ChildError
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Date selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectedDate = selectedDate.minusDays(1) }) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Previous Day",
                        tint = ChildPrimary
                    )
                }
                Text(
                    selectedDate.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                    style = MaterialTheme.typography.titleMedium,
                    color = ChildOnBackground,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = { selectedDate = selectedDate.plusDays(1) }) {
                    Icon(
                        Icons.Default.ArrowForward,
                        contentDescription = "Next Day",
                        tint = ChildPrimary
                    )
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ChildPrimary)
                    }
                }
                errorMessage != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Error: $errorMessage",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChildError,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { loadData() },
                            colors = ButtonDefaults.buttonColors(containerColor = ChildPrimary)
                        ) {
                            Text("Retry")
                        }
                    }
                }
                todaysTasks.isEmpty() -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "No tasks for ${selectedDate.format(DateTimeFormatter.ofPattern("MMM dd"))}",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChildOnBackground.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Enjoy your free time! 🎉",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ChildOnBackground.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(todaysTasks) { task ->
                            ChildTaskCard(
                                task = task,
                                completions = completions ?: emptyList(),
                                selectedDate = selectedDate,
                                currentTime = currentTime
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildTaskCard(
    task: Map<String, Any>,
    completions: List<Map<String, Any>>,
    selectedDate: LocalDate,
    currentTime: LocalTime
) {
    val today = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val isCompleted = completions.any { completion ->
        completion["taskId"] == task["taskId"] && 
        completion["status"] == "done" &&
        completion["completed_at"]?.toString()?.startsWith(today) == true
    }

    val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
    val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
    val isCurrentTask = startTime != null && endTime != null && 
                       currentTime.isAfter(startTime) && currentTime.isBefore(endTime) &&
                       selectedDate == LocalDate.now()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrentTask && !isCompleted) Modifier.border(
                    BorderStroke(2.dp, ChildLowPriorityColor),
                    shape = RoundedCornerShape(12.dp)
                ) else Modifier
            ),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCompleted) 
                ChildPrimary.copy(alpha = 0.1f) 
            else ChildSurface,
            contentColor = if (isCompleted) 
                ChildOnSurface.copy(alpha = 0.6f) 
            else ChildOnSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = task["title"] as? String ?: "Task",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isCompleted) 
                            ChildOnSurface.copy(alpha = 0.6f) 
                        else ChildOnSurface
                    )
                    if (isCompleted) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Completed",
                            tint = ChildLowPriorityColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                
                val description = task["description"] as? String
                if (!description.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isCompleted) 
                            ChildOnSurface.copy(alpha = 0.5f) 
                        else ChildOnSurface.copy(alpha = 0.8f)
                    )
                }
                
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (startTime != null && endTime != null) {
                            append("${startTime.format(DateTimeFormatter.ofPattern("HH:mm"))} - ")
                            append(endTime.format(DateTimeFormatter.ofPattern("HH:mm")))
                        }
                        if (isCurrentTask && !isCompleted) {
                            append(" • Active Now")
                        } else if (isCompleted) {
                            append(" • Completed")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isCurrentTask && !isCompleted) 
                        ChildLowPriorityColor 
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            
            // Status indicator
            if (isCurrentTask && !isCompleted) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ChildLowPriorityColor,
                    modifier = Modifier.size(12.dp)
                ) {}
            } else if (isCompleted) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Completed",
                    tint = ChildLowPriorityColor,
                    modifier = Modifier.size(24.dp)
                )
            } else {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = ChildOnSurface.copy(alpha = 0.3f),
                    modifier = Modifier.size(12.dp)
                ) {}
            }
        }
    }
}