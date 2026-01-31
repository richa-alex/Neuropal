package com.example.neuropal

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreenUI2(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onTaskClick: (String, String) -> Unit,
    onPlayGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf(listOf<Map<String, Any>>()) }
    var completions by remember { mutableStateOf(listOf<Map<String, Any>>()) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    val pullToRefreshState = rememberPullToRefreshState()

    // Load tasks and completions
    fun loadData() {
        coroutineScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            Log.d("DashboardScreenUI2", "Fetching data for userId: $userId")
            try {
                currentTime = LocalTime.now()
                Log.d("DashboardScreenUI2", "Updated current time: $currentTime")
                val userDoc = db.collection("users").document(userId).get().await()
                if (userDoc.exists()) {
                    val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                    Log.d("DashboardScreenUI2", "User concepts: $concepts")
                    if (concepts.isEmpty()) {
                        Log.d("DashboardScreenUI2", "No concepts found, returning empty task list")
                        isLoading = false
                        tasks = emptyList()
                        completions = emptyList()
                        return@launch
                    }
                    loadTasksAndCompletions(auth, db, concepts) { taskList, completionList, error ->
                        isLoading = false
                        tasks = taskList
                        completions = completionList
                        Log.d("DashboardScreenUI2", "Tasks loaded: $taskList")
                        Log.d("DashboardScreenUI2", "Completions loaded: $completionList")
                        error?.let {
                            Log.e("DashboardScreenUI2", "Task load error: $it")
                            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                            errorMessage = it
                        }
                    }
                } else {
                    isLoading = false
                    errorMessage = "User data not found"
                    Log.e("DashboardScreenUI2", "User data not found for userId: $userId")
                    Toast.makeText(context, "User data not found", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                isLoading = false
                errorMessage = "Error fetching user data: ${e.message}"
                Log.e("DashboardScreenUI2", "Error fetching user data: ${e.message}")
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Initial data load
    LaunchedEffect(Unit) {
        loadData()
    }

    // Handle pull-to-refresh
    if (pullToRefreshState.isRefreshing) {
        LaunchedEffect(Unit) {
            loadData()
            pullToRefreshState.endRefresh()
        }
    }

    // Determine current task or mode
    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    Log.d("DashboardScreenUI2", "Current time: $currentTime, Today: $today")
    val currentTask = tasks.find { task ->
        val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
        val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isActive = (repetition == "daily" || today in customDates) &&
                startTime != null && endTime != null &&
                currentTime in startTime..endTime &&
                completions.none { it["taskId"] == task["taskId"] && it["status"] == "done" }
        Log.d("DashboardScreenUI2", "Task ${task["taskId"]}: isActive=$isActive, start=$startTime, end=$endTime, repetition=$repetition, customDates=$customDates")
        isActive
    }

    val nextTask = tasks.filter { task ->
        val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isForToday = (repetition == "daily" || today in customDates)
        val isFuture = startTime != null && currentTime < startTime
        val isNotCompleted = completions.none { it["taskId"] == task["taskId"] && it["status"] == "done" }
        Log.d("DashboardScreenUI2", "Task ${task["taskId"]}: isForToday=$isForToday, isFuture=$isFuture, isNotCompleted=$isNotCompleted")
        isForToday && isFuture && isNotCompleted
    }.minByOrNull { it["start_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX }
    val allTasksCompleted = tasks.isNotEmpty() && tasks.all { task ->
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isForToday = repetition == "daily" || today in customDates
        Log.d("DashboardScreenUI2", "Task ${task["taskId"]}: isForToday=$isForToday, hasCompletion=${completions.any { it["taskId"] == task["taskId"] && it["status"] == "done" }}")
        !isForToday || completions.any { it["taskId"] == task["taskId"] && it["status"] == "done" }
    }
    Log.d("DashboardScreenUI2", "CurrentTask: ${currentTask?.let { it["taskId"] }}, NextTask: ${nextTask?.let { it["taskId"] }}, AllTasksCompleted: $allTasksCompleted")

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(pullToRefreshState.nestedScrollConnection),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Daily Tasks",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))
            when {
                isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
                errorMessage != null -> {
                    Text(
                        text = "Error: $errorMessage",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                allTasksCompleted -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "All Tasks Completed",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Great job! You've completed all tasks for today.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { onPlayGame() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Text(text = "Take a Break")
                            }
                        }
                    }
                }
                currentTask != null -> {
                    val isBreak = currentTask["is_break"] == true
                    val endTime = currentTask["end_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX
                    val remainingSeconds = Duration.between(currentTime, endTime).seconds
                    val timerText = formatDuration(remainingSeconds)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clickable { onTaskClick(currentTask["conceptId"] as String, currentTask["taskId"] as String) },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isBreak) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = currentTask["title"] as String,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = currentTask["description"] as String,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Time Remaining: $timerText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    if (!isBreak) {
                        Button(
                            onClick = {
                                val userId = auth.currentUser?.uid ?: return@Button
                                val remainingSeconds = Duration.between(currentTime, endTime).seconds
                                val completionType = when {
                                    remainingSeconds >= 300 -> "fast"
                                    remainingSeconds > 0 -> "ontime"
                                    else -> "late"
                                }
                                Log.d("DashboardScreenUI2", "Completing task ${currentTask["taskId"]} with completion_type: $completionType, remaining: $remainingSeconds seconds")
                                db.collection("concepts")
                                    .document(currentTask["conceptId"] as String)
                                    .collection("tasks")
                                    .document(currentTask["taskId"] as String)
                                    .collection("completions")
                                    .document(userId)
                                    .set(
                                        mapOf(
                                            "status" to "done",
                                            "completed_at" to LocalDateTime.now().toString(),
                                            "completion_type" to completionType
                                        )
                                    )
                                    .addOnCompleteListener { task ->
                                        if (!task.isSuccessful) {
                                            Log.e("DashboardScreenUI2", "Failed to complete task: ${task.exception?.message}")
                                            Toast.makeText(context, "Failed to complete task: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                        } else {
                                            Log.d("DashboardScreenUI2", "Task ${currentTask["taskId"]} marked as done with $completionType")
                                            coroutineScope.launch { loadData() }
                                        }
                                    }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(text = "Mark as Completed")
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Button(
                                onClick = { onPlayGame() },
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary
                                )
                            ) {
                                Text(text = "Take a Break")
                            }
                            Button(
                                onClick = {
                                    if (nextTask != null) {
                                        val userId = auth.currentUser?.uid ?: return@Button
                                        db.collection("concepts")
                                            .document(nextTask["conceptId"] as String)
                                            .collection("tasks")
                                            .document(nextTask["taskId"] as String)
                                            .update("start_time", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
                                            .addOnCompleteListener { task ->
                                                if (!task.isSuccessful) {
                                                    Log.e("DashboardScreenUI2", "Failed to start next task: ${task.exception?.message}")
                                                    Toast.makeText(context, "Failed to start next task: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                                } else {
                                                    Log.d("DashboardScreenUI2", "Started next task: ${nextTask["taskId"]}")
                                                    coroutineScope.launch { loadData() }
                                                }
                                            }
                                    }
                                },
                                shape = MaterialTheme.shapes.medium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary
                                )
                            ) {
                                Text(text = "Start Next Task")
                            }
                        }
                    }
                }
                nextTask != null -> {
                    val startTime = nextTask["start_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX
                    val remainingSeconds = Duration.between(currentTime, startTime).seconds
                    val timerText = formatDuration(remainingSeconds)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Text(
                                text = "Upcoming Task",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Next Task: ${nextTask["title"] as String}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Starts in: $timerText",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Button(
                            onClick = { onPlayGame() },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(text = "Take a Break")
                        }
                        Button(
                            onClick = {
                                val userId = auth.currentUser?.uid ?: return@Button
                                db.collection("concepts")
                                    .document(nextTask["conceptId"] as String)
                                    .collection("tasks")
                                    .document(nextTask["taskId"] as String)
                                    .update("start_time", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
                                    .addOnCompleteListener { task ->
                                        if (!task.isSuccessful) {
                                            Log.e("DashboardScreenUI2", "Failed to start next task: ${task.exception?.message}")
                                            Toast.makeText(context, "Failed to start next task: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                                        } else {
                                            Log.d("DashboardScreenUI2", "Started next task: ${nextTask["taskId"]}")
                                            coroutineScope.launch { loadData() }
                                        }
                                    }
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary
                            )
                        ) {
                            Text(text = "Start Now")
                        }
                    }
                }
                else -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No Tasks Scheduled",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No tasks are scheduled for today.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Display all tasks for today
            if (tasks.isNotEmpty()) {
                Text(
                    text = "Today's Schedule",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn {
                    items(tasks.filter { task ->
                        val repetition = task["repetition"] as? String ?: "none"
                        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
                        repetition == "daily" || today in customDates
                    }) { task ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { onTaskClick(task["conceptId"] as String, task["taskId"] as String) },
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
                                        text = task["title"] as String,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "${task["start_time"]} - ${task["end_time"]}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (completions.any { it["taskId"] == task["taskId"] && it["status"] == "done" }) "Completed" else "Pending",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (completions.any { it["taskId"] == task["taskId"] && it["status"] == "done" }) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
        PullToRefreshContainer(
            state = pullToRefreshState,
            modifier = Modifier,
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    }
}

//@RequiresApi(Build.VERSION_CODES.O)
//fun loadTasksAndCompletions(
//    auth: FirebaseAuth,
//    db: FirebaseFirestore,
//    concepts: List<String>,
//    onDataLoaded: (List<Map<String, Any>>, List<Map<String, Any>>, String?) -> Unit
//) {
//    val userId = auth.currentUser?.uid ?: return onDataLoaded(emptyList(), emptyList(), "User not logged in")
//    Log.d("DashboardScreenUI2", "Loading tasks for userId: $userId, concepts: $concepts")
//    if (concepts.isEmpty()) {
//        Log.d("DashboardScreenUI2", "No concepts found, returning empty task list")
//        onDataLoaded(emptyList(), emptyList(), null)
//        return
//    }
//    val taskList = mutableListOf<Map<String, Any>>()
//    val completionList = mutableListOf<Map<String, Any>>()
//    var remaining = concepts.size
//    var error: String? = null
//
//    for (conceptId in concepts) {
//        db.collection("concepts").document(conceptId).collection("tasks").get()
//            .addOnCompleteListener { taskDocs ->
//                if (taskDocs.isSuccessful) {
//                    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
//                    for (taskDoc in taskDocs.result) {
//                        val repetition = taskDoc.getString("repetition") ?: "none"
//                        val customDates = taskDoc.get("custom_dates") as? List<String> ?: emptyList()
//                        Log.d("DashboardScreenUI2", "Evaluating task ${taskDoc.id}: repetition=$repetition, customDates=$customDates, today=$today")
//                        if (repetition == "daily" || (repetition == "custom" && today in customDates)) {
//                            val taskData = mapOf(
//                                "conceptId" to conceptId,
//                                "taskId" to taskDoc.id,
//                                "title" to (taskDoc.getString("title") ?: ""),
//                                "description" to (taskDoc.getString("description") ?: ""),
//                                "is_break" to (taskDoc.getBoolean("is_break") ?: false),
//                                "start_time" to (taskDoc.getString("start_time") ?: "00:00"),
//                                "end_time" to (taskDoc.getString("end_time") ?: "23:59"),
//                                "repetition" to repetition,
//                                "custom_dates" to customDates
//                            )
//                            taskList.add(taskData)
//                            Log.d("DashboardScreenUI2", "Added task: $taskData")
//                            db.collection("concepts").document(conceptId)
//                                .collection("tasks").document(taskDoc.id)
//                                .collection("completions").document(userId)
//                                .get()
//                                .addOnCompleteListener { completionDoc ->
//                                    if (completionDoc.isSuccessful && completionDoc.result.exists()) {
//                                        val completionData = mapOf(
//                                            "taskId" to taskDoc.id,
//                                            "status" to (completionDoc.result.getString("status") ?: "pending"),
//                                            "completion_type" to (completionDoc.result.getString("completion_type") ?: "unknown")
//                                        )
//                                        completionList.add(completionData)
//                                        Log.d("DashboardScreenUI2", "Added completion: $completionData")
//                                    } else {
//                                        Log.d("DashboardScreenUI2", "No completion found for task ${taskDoc.id}, user $userId")
//                                    }
//                                    if (taskList.size + (if (error != null) 1 else 0) == taskDocs.result.size() * concepts.size) {
//                                        Log.d("DashboardScreenUI2", "Final tasks: $taskList, Final completions: $completionList")
//                                        onDataLoaded(taskList, completionList, error)
//                                    }
//                                }
//                        } else {
//                            Log.d("DashboardScreenUI2", "Task ${taskDoc.id} skipped: not for today")
//                        }
//                    }
//                } else {
//                    error = taskDocs.exception?.message
//                    Log.e("DashboardScreenUI2", "Task fetch error: ${taskDocs.exception?.message}")
//                }
//                remaining--
//                if (remaining == 0) {
//                    Log.d("DashboardScreenUI2", "Final tasks: $taskList, Final completions: $completionList")
//                    onDataLoaded(taskList, completionList, error)
//                }
//            }
//    }
//}

//@RequiresApi(Build.VERSION_CODES.O)
//fun formatDuration(seconds: Long): String {
//    if (seconds <= 0) return "00:00:00"
//    val hours = seconds / 3600
//    val minutes = (seconds % 3600) / 60
//    val secs = seconds % 60
//    return String.format("%02d:%02d:%02d", hours, minutes, secs)
//}