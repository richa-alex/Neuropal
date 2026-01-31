package com.example.neuropal

import android.os.Build
import android.util.Log
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.*
import com.airbnb.lottie.LottieComposition
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.CoroutineScope
import java.time.*
import java.time.format.DateTimeFormatter
import com.example.neuropal.adultuser.SubTask
import com.example.neuropal.adultuser.splitTaskLocal
import com.example.neuropal.wear.PhoneDataService
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import android.content.Context

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DashboardScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onTaskClick: (String, String) -> Unit,
    onPlayGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Single unified dashboard content - no more separate tabs
    DashboardContent(
        auth = auth,
        db = db,
        onTaskClick = onTaskClick,
        onPlayGame = onPlayGame,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DashboardContent(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onTaskClick: (String, String) -> Unit,
    onPlayGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var tasks by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var completions by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var subTasks by remember { mutableStateOf<List<SubTask>>(emptyList()) }
    var isSplitting by remember { mutableStateOf(false) }
    var isCompletingTask by remember { mutableStateOf(false) }
    val taskComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.task_animation))
    val breakComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.break_animation))
    val noTasksComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.no_tasks_animation))
    val completedComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.completed_animation))
    val pullToRefreshState = rememberPullToRefreshState()
    
    // Initialize Wear OS data service
    val phoneDataService = remember { PhoneDataService(context) }

    // Load tasks and completions
    fun loadData() {
        coroutineScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            Log.d("DashboardScreen", "Fetching data for userId: $userId")
            try {
                currentTime = LocalTime.now() // Update time on refresh
                Log.d("DashboardScreen", "Updated current time: $currentTime")
                val userDoc = db.collection("users").document(userId).get().await()
                if (userDoc.exists()) {
                    val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                    Log.d("DashboardScreen", "User concepts: $concepts")
                    if (concepts.isEmpty()) {
                        Log.d("DashboardScreen", "No concepts found, returning empty task list")
                        tasks = emptyList()
                        completions = emptyList()
                        isLoading = false
                        return@launch
                    }
                    loadTasksAndCompletions(auth, db, concepts) { taskList, completionList, error ->
                        tasks = taskList
                        completions = completionList
                        isLoading = false
                        Log.d("DashboardScreen", "Tasks loaded: $taskList")
                        Log.d("DashboardScreen", "Completions loaded: $completionList")
                        
                        // Sync data to Wear OS after loading tasks
                        phoneDataService.syncDataToWear()
                        
                        error?.let {
                            Log.e("DashboardScreen", "Task load error: $it")
                            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
                            errorMessage = it
                        }
                    }
                } else {
                    errorMessage = "User data not found"
                    tasks = emptyList()
                    completions = emptyList()
                    isLoading = false
                    Log.e("DashboardScreen", "User data not found for userId: $userId")
                    Toast.makeText(context, "User data not found", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                errorMessage = "Error fetching user data: ${e.message}"
                tasks = emptyList()
                completions = emptyList()
                isLoading = false
                Log.e("DashboardScreen", "Error fetching user data: ${e.message}")
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    // Initial data load and timer update
    LaunchedEffect(Unit) {
        loadData()
    }
    
    // Update timer every second
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            currentTime = LocalTime.now()
        }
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
    Log.d("DashboardScreen", "Current time: $currentTime, Today: $today")
    
    // Filter tasks for today and sort by time
    val todaysTasks = tasks?.filter { task ->
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isForToday = repetition == "daily" || today in customDates
        Log.d("DashboardScreen", "Filtering task ${task["taskId"]}: repetition=$repetition, customDates=$customDates, today=$today, isForToday=$isForToday")
        isForToday
    }?.sortedBy { 
        it["start_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX 
    } ?: emptyList()
    
    Log.d("DashboardScreen", "Total tasks: ${tasks?.size}, Today's tasks: ${todaysTasks.size}")
    
    // Find current task index
    val currentTaskIndex = todaysTasks.indexOfFirst { task ->
        val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
        val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        val isActive = (repetition == "daily" || today in customDates) &&
                startTime != null && endTime != null &&
                currentTime in startTime..endTime &&
                (completions?.none { completion ->
                    completion["taskId"] == task["taskId"] && 
                    completion["status"] == "done" &&
                    completion["completed_at"]?.toString()?.startsWith(today) == true
                } ?: true)
        Log.d("DashboardScreen", "Task ${task["taskId"]}: isActive=$isActive, start=$startTime, end=$endTime, repetition=$repetition, customDates=$customDates")
        isActive
    }
    
    // If no current task, find next upcoming task
    val nextTaskIndex = if (currentTaskIndex == -1) {
        todaysTasks.indexOfFirst { task ->
            val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
            val isNotCompleted = completions?.none { completion ->
                completion["taskId"] == task["taskId"] && 
                completion["status"] == "done" &&
                completion["completed_at"]?.toString()?.startsWith(today) == true
            } ?: true
            startTime != null && currentTime < startTime && isNotCompleted
        }
    } else -1
    
    // Determine initial page (current task, next task, or first task)
    val initialPage = when {
        currentTaskIndex != -1 -> currentTaskIndex
        nextTaskIndex != -1 -> nextTaskIndex
        todaysTasks.isNotEmpty() -> 0
        else -> 0
    }
    
    // Show reflection board when all tasks have passed their end time
    val allTasksPassed = todaysTasks.isNotEmpty() && todaysTasks.all { task ->
        val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX
        currentTime > endTime
    }
    
    // Count completed vs total tasks for reflection board
    val completedTasksCount = todaysTasks.count { task ->
        completions?.any { completion ->
            completion["taskId"] == task["taskId"] && 
            completion["status"] == "done" &&
            completion["completed_at"]?.toString()?.startsWith(today) == true
        } ?: false
    }
    
    Log.d("DashboardScreen", "Today's tasks: ${todaysTasks.size}, Completed: $completedTasksCount, All passed: $allTasksPassed")
    Log.d("DashboardScreen", "CurrentTaskIndex: $currentTaskIndex, NextTaskIndex: $nextTaskIndex, InitialPage: $initialPage")

    Box(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(pullToRefreshState.nestedScrollConnection),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Digital Timer Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val currentTask = if (currentTaskIndex != -1) todaysTasks[currentTaskIndex] else null
                    val nextTask = if (nextTaskIndex != -1) todaysTasks[nextTaskIndex] else null
                    
                    val timerInfo = when {
                        currentTask != null -> {
                            val endTime = currentTask["end_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX
                            val remainingSeconds = Duration.between(currentTime, endTime).seconds
                            val timerText = formatDuration(remainingSeconds)
                            val isBreak = currentTask["is_break"] == true
                            Triple(
                                timerText,
                                if (isBreak) "Break Time" else "Task Time",
                                if (isBreak) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                            )
                        }
                        nextTask != null -> {
                            val startTime = nextTask["start_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX
                            val remainingSeconds = Duration.between(currentTime, startTime).seconds
                            val timerText = formatDuration(remainingSeconds)
                            Triple(
                                timerText,
                                "Next Task In",
                                MaterialTheme.colorScheme.secondary
                            )
                        }
                        else -> {
                            Triple(
                                currentTime.format(DateTimeFormatter.ofPattern("HH:mm:ss")),
                                "Current Time",
                                MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    
                    Text(
                        text = timerInfo.second,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                    Text(
                        text = timerInfo.first,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp
                        ),
                        color = timerInfo.third
                    )
                }
            }
            
            when {
                isLoading || tasks == null || completions == null -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
                errorMessage != null -> {
                    Text(
                        text = "Error: $errorMessage",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                allTasksPassed -> {
                    // Completed Mode with Reflection Board
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LottieAnimation(
                            composition = completedComposition,
                            iterations = LottieConstants.IterateForever,
                            modifier = Modifier.size(250.dp)
                        )
                        
                        // Show different message based on completion
                        if (completedTasksCount == todaysTasks.size) {
                            Text(
                                text = "Perfect Day!",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 32.sp),
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        } else {
                            Text(
                                text = "Day Complete!",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 32.sp),
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Calculate stars (1-5 based on completion percentage, 0 if none)
                        val stars = if (completedTasksCount == 0) {
                            0
                        } else {
                            val percentage = completedTasksCount.toFloat() / todaysTasks.size.toFloat()
                            when {
                                percentage >= 1.0f -> 5
                                percentage >= 0.8f -> 4
                                percentage >= 0.6f -> 3
                                percentage >= 0.4f -> 2
                                else -> 1
                            }
                        }
                        
                        // Show only filled stars, centered
                        if (stars > 0) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            ) {
                                repeat(stars) {
                                    Text(
                                        text = "⭐",
                                        style = MaterialTheme.typography.headlineLarge,
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                        
                        // Show motivational quote based on stars
                        val quote = when (stars) {
                            5 -> "Amazing! You crushed every task today! 🎉"
                            4 -> "Awesome work! You did great today! 💪"
                            3 -> "Good job! You're making progress! 👍"
                            2 -> "Nice effort! Keep it up! 🌟"
                            1 -> "You got started! Tomorrow will be better! 💫"
                            else -> "Every day is a new chance! 🌅"
                        }
                        
                        Text(
                            text = quote,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        // Show score
                        Text(
                            text = "$completedTasksCount of ${todaysTasks.size} tasks completed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                        
                        Spacer(modifier = Modifier.height(24.dp))
                        
                        Button(
                            onClick = { onPlayGame() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(text = "Play a Game", fontSize = 18.sp)
                        }
                    }
                }
                todaysTasks.isNotEmpty() -> {
                    // Swipeable Task Cards
                    val pagerState = rememberPagerState(
                        initialPage = initialPage,
                        pageCount = { todaysTasks.size }
                    )
                    
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Swipeable task cards
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            TaskCard(
                                task = todaysTasks[page],
                                currentTime = currentTime,
                                today = today,
                                completions = completions,
                                auth = auth,
                                db = db,
                                context = context,
                                coroutineScope = coroutineScope,
                                onTaskClick = onTaskClick,
                                onPlayGame = onPlayGame,
                                loadData = { loadData() },
                                phoneDataService = phoneDataService,
                                taskComposition = taskComposition,
                                breakComposition = breakComposition,
                                noTasksComposition = noTasksComposition,
                                subTasks = subTasks,
                                setSubTasks = { subTasks = it },
                                showSplitDialog = showSplitDialog,
                                setShowSplitDialog = { showSplitDialog = it },
                                isSplitting = isSplitting,
                                setIsSplitting = { isSplitting = it },
                                isCompletingTask = isCompletingTask,
                                setIsCompletingTask = { isCompletingTask = it }
                            )
                        }
                        
                        // Swipe hint text
                        if (todaysTasks.size > 1) {
                            Text(
                                text = "← Swipe to see other tasks →",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 16.dp)
                            )
                        }
                    }
                }
                else -> {
                    // No tasks for today
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LottieAnimation(
                            composition = noTasksComposition,
                            iterations = LottieConstants.IterateForever,
                            modifier = Modifier.size(200.dp)
                        )
                        Text(
                            text = "No tasks today!",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onPlayGame() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(text = "Play a Game", fontSize = 18.sp)
                        }
                    }
                }
            }
        }
        if (pullToRefreshState.isRefreshing || pullToRefreshState.progress > 0) {
            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    }
    
    // Split Task Dialog
    if (showSplitDialog && todaysTasks.isNotEmpty()) {
        val currentTask = if (currentTaskIndex != -1) todaysTasks[currentTaskIndex] else null
        if (currentTask != null) {
            AlertDialog(
                onDismissRequest = { showSplitDialog = false },
                title = { Text("Split Task") },
                text = {
                    Column {
                        Text("Choose split level:")
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        OutlinedButton(
                            onClick = {
                                showSplitDialog = false
                                isSplitting = true
                                coroutineScope.launch {
                                    try {
                                        val task = com.example.neuropal.adultuser.Task(
                                            id = currentTask["taskId"] as String,
                                            title = currentTask["title"] as String,
                                            description = currentTask["description"] as String,
                                            isDaily = true,
                                            priority = 1,
                                            startTime = currentTask["start_time"] as String,
                                            endTime = currentTask["end_time"] as String
                                        )
                                        val newSubTasks = splitTaskLocal(task, "easy")
                                        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                                        val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                                        val adapter = moshi.adapter<List<SubTask>>(listType)
                                        context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("split_tasks_${currentTask["taskId"]}", adapter.toJson(newSubTasks))
                                            .apply()
                                        subTasks = newSubTasks
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Failed to split task: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isSplitting = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Easy Split (2-3 subtasks)")
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        OutlinedButton(
                            onClick = {
                                showSplitDialog = false
                                isSplitting = true
                                coroutineScope.launch {
                                    try {
                                        val task = com.example.neuropal.adultuser.Task(
                                            id = currentTask["taskId"] as String,
                                            title = currentTask["title"] as String,
                                            description = currentTask["description"] as String,
                                            isDaily = true,
                                            priority = 1,
                                            startTime = currentTask["start_time"] as String,
                                            endTime = currentTask["end_time"] as String
                                        )
                                        val newSubTasks = splitTaskLocal(task, "medium")
                                        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                                        val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                                        val adapter = moshi.adapter<List<SubTask>>(listType)
                                        context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("split_tasks_${currentTask["taskId"]}", adapter.toJson(newSubTasks))
                                            .apply()
                                        subTasks = newSubTasks
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Failed to split task: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isSplitting = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Medium Split (4-5 subtasks)")
                        }
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        OutlinedButton(
                            onClick = {
                                showSplitDialog = false
                                isSplitting = true
                                coroutineScope.launch {
                                    try {
                                        val task = com.example.neuropal.adultuser.Task(
                                            id = currentTask["taskId"] as String,
                                            title = currentTask["title"] as String,
                                            description = currentTask["description"] as String,
                                            isDaily = true,
                                            priority = 1,
                                            startTime = currentTask["start_time"] as String,
                                            endTime = currentTask["end_time"] as String
                                        )
                                        val newSubTasks = splitTaskLocal(task, "hard")
                                        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                                        val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                                        val adapter = moshi.adapter<List<SubTask>>(listType)
                                        context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                            .edit()
                                            .putString("split_tasks_${currentTask["taskId"]}", adapter.toJson(newSubTasks))
                                            .apply()
                                        subTasks = newSubTasks
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Failed to split task: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isSplitting = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Hard Split (5-6 subtasks)")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showSplitDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskCard(
    task: Map<String, Any>,
    currentTime: LocalTime,
    today: String,
    completions: List<Map<String, Any>>?,
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    context: Context,
    coroutineScope: CoroutineScope,
    onTaskClick: (String, String) -> Unit,
    onPlayGame: () -> Unit,
    loadData: () -> Unit,
    phoneDataService: PhoneDataService,
    taskComposition: LottieComposition?,
    breakComposition: LottieComposition?,
    noTasksComposition: LottieComposition?,
    subTasks: List<SubTask>,
    setSubTasks: (List<SubTask>) -> Unit,
    showSplitDialog: Boolean,
    setShowSplitDialog: (Boolean) -> Unit,
    isSplitting: Boolean,
    setIsSplitting: (Boolean) -> Unit,
    isCompletingTask: Boolean,
    setIsCompletingTask: (Boolean) -> Unit
) {
    val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
    val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
    val isBreak = task["is_break"] == true
    
    // Dialog states for overdue task completion
    var showOverdueDialog by remember { mutableStateOf(false) }
    var conceptCode by remember { mutableStateOf("") }
    var isVerifyingCode by remember { mutableStateOf(false) }
    
    // Determine task status
    val isCompleted = completions?.any { completion ->
        completion["taskId"] == task["taskId"] && 
        completion["status"] == "done" &&
        completion["completed_at"]?.toString()?.startsWith(today) == true
    } ?: false
    
    val isActive = !isCompleted && startTime != null && endTime != null && 
                   currentTime in startTime..endTime
    
    val isPending = !isCompleted && !isActive && startTime != null && currentTime < startTime
    val isOverdue = !isCompleted && !isActive && endTime != null && currentTime > endTime
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Main task card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .clickable { 
                    if (!isCompleted) {
                        onTaskClick(task["conceptId"] as String, task["taskId"] as String)
                    }
                }
                .let { modifier ->
                    if (isOverdue && !isCompleted) {
                        modifier.combinedClickable(
                            onClick = { 
                                onTaskClick(task["conceptId"] as String, task["taskId"] as String)
                            },
                            onLongClick = {
                                showOverdueDialog = true
                            }
                        )
                    } else {
                        modifier
                    }
                },
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = when {
                    isCompleted -> MaterialTheme.colorScheme.primaryContainer
                    isActive && isBreak -> MaterialTheme.colorScheme.tertiary
                    isActive -> MaterialTheme.colorScheme.primary
                    isOverdue -> MaterialTheme.colorScheme.errorContainer
                    isPending -> MaterialTheme.colorScheme.surfaceVariant
                    else -> MaterialTheme.colorScheme.surface
                },
                contentColor = when {
                    isCompleted -> MaterialTheme.colorScheme.onPrimaryContainer
                    isActive -> MaterialTheme.colorScheme.onPrimary
                    isOverdue -> MaterialTheme.colorScheme.onErrorContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            ),
            border = if (isActive) androidx.compose.foundation.BorderStroke(
                2.dp, 
                if (isBreak) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
            ) else null
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Time display
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = "Time",
                            modifier = Modifier.size(16.dp),
                            tint = when {
                                isCompleted -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                isActive -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                isOverdue -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${startTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "??:??"} - ${endTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "??:??"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                isCompleted -> MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                                isActive -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f)
                                isOverdue -> MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                            }
                        )
                    }
                    
                    // Status badge
                    when {
                        isCompleted -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = androidx.compose.ui.graphics.Color(0xFF1B5E20), // Dark green
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "COMPLETED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = androidx.compose.ui.graphics.Color(0xFF1B5E20), // Dark green
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        isActive -> {
                            Text(
                                text = if (isBreak) "BREAK TIME" else "ACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        isOverdue -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "OVERDUE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "(Long press to complete)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f),
                                    fontSize = 10.sp
                                )
                            }
                        }
                        isPending -> {
                            Text(
                                text = "UPCOMING",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                // Animation
                LottieAnimation(
                    composition = when {
                        isBreak -> breakComposition
                        isActive -> taskComposition
                        else -> noTasksComposition
                    },
                    iterations = LottieConstants.IterateForever,
                    modifier = Modifier.size(200.dp)
                )
                
                // Task title and description
                Text(
                    text = task["title"] as? String ?: "Task",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
                
                if (task["description"]?.toString()?.isNotBlank() == true) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = task["description"] as String,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        
        // Action buttons for active tasks
        if (isActive && !isCompleted) {
            Spacer(modifier = Modifier.height(16.dp))
            
            if (!isBreak) {
                // Work Mode buttons
                if (subTasks.isEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { setShowSplitDialog(true) },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                        ) {
                            Text(text = "Split Task")
                        }
                        Button(
                            onClick = {
                                val userId = auth.currentUser?.uid ?: return@Button
                                val remainingSeconds = Duration.between(currentTime, endTime ?: LocalTime.MAX).seconds
                                val completionType = when {
                                    remainingSeconds >= 300 -> "fast" // 5 minutes or more
                                    remainingSeconds > 0 -> "ontime" // Up to 5 minutes
                                    else -> "late" // Should not happen due to auto-submission
                                }
                                Log.d("DashboardScreen", "Completing task ${task["taskId"]} with completion_type: $completionType, remaining: $remainingSeconds seconds")
                                val completionId = "${userId}_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}"
                                db.collection("concepts")
                                    .document(task["conceptId"] as String)
                                    .collection("tasks")
                                    .document(task["taskId"] as String)
                                    .collection("completions")
                                    .document(completionId)
                                    .set(
                                        mapOf(
                                            "userId" to userId,
                                            "status" to "done",
                                            "completed_at" to LocalDateTime.now().toString(),
                                            "completion_type" to completionType
                                        )
                                    )
                                    .addOnCompleteListener { completionTask ->
                                        if (!completionTask.isSuccessful) {
                                            Log.e("DashboardScreen", "Failed to complete task: ${completionTask.exception?.message}")
                                            Toast.makeText(context, "Failed to complete task: ${completionTask.exception?.message}", Toast.LENGTH_LONG).show()
                                        } else {
                                            Log.d("DashboardScreen", "Task ${task["taskId"]} marked as done with $completionType")
                                            coroutineScope.launch { 
                                                loadData() // Refresh after completion
                                                phoneDataService.syncDataToWear() // Sync to Wear OS
                                            }
                                        }
                                    }
                            },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                        ) {
                            Text(text = "Complete")
                        }
                    }
                } else {
                    Button(
                        onClick = { setShowSplitDialog(true) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                    ) {
                        Text(text = "Split Task")
                    }
                }
                
                // Show subtasks if available
                LaunchedEffect(task) {
                    val taskId = task["taskId"] as? String ?: return@LaunchedEffect
                    val subTasksJson = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                        .getString("split_tasks_$taskId", null)
                    val loadedSubTasks = subTasksJson?.let {
                        try {
                            val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                            val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                            val adapter = moshi.adapter<List<SubTask>>(listType)
                            adapter.fromJson(it) ?: emptyList()
                        } catch (e: Exception) {
                            emptyList()
                        }
                    } ?: emptyList()
                    setSubTasks(loadedSubTasks)
                }
                
                if (subTasks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Subtasks:",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    subTasks.forEach { subTask ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (subTask.completed) 
                                    MaterialTheme.colorScheme.surfaceVariant 
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = subTask.title,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = if (subTask.completed) 
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (subTask.description.isNotBlank()) {
                                        Text(
                                            text = subTask.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (subTask.completed) 
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!subTask.completed) {
                                    Button(
                                        onClick = {
                                            val updatedSubTasks = subTasks.map {
                                                if (it.id == subTask.id) it.copy(completed = true) else it
                                            }
                                            setSubTasks(updatedSubTasks)
                                            val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                                            val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                                            val adapter = moshi.adapter<List<SubTask>>(listType)
                                            context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                                .edit()
                                                .putString("split_tasks_${task["taskId"]}", adapter.toJson(updatedSubTasks))
                                                .apply()
                                            
                                            // Check if all subtasks are completed
                                            if (updatedSubTasks.all { it.completed }) {
                                                setIsCompletingTask(true)
                                                val userId = auth.currentUser?.uid ?: return@Button
                                                val remainingSeconds = Duration.between(currentTime, endTime ?: LocalTime.MAX).seconds
                                                val completionType = when {
                                                    remainingSeconds >= 300 -> "fast"
                                                    remainingSeconds > 0 -> "ontime"
                                                    else -> "late"
                                                }
                                                val completionId = "${userId}_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}"
                                                db.collection("concepts")
                                                    .document(task["conceptId"] as String)
                                                    .collection("tasks")
                                                    .document(task["taskId"] as String)
                                                    .collection("completions")
                                                    .document(completionId)
                                                    .set(
                                                        mapOf(
                                                            "userId" to userId,
                                                            "status" to "done",
                                                            "completed_at" to LocalDateTime.now().toString(),
                                                            "completion_type" to completionType
                                                        )
                                                    )
                                                    .addOnCompleteListener { completionTask ->
                                                        setIsCompletingTask(false)
                                                        if (completionTask.isSuccessful) {
                                                            context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                                                .edit()
                                                                .remove("split_tasks_${task["taskId"]}")
                                                                .apply()
                                                            coroutineScope.launch { loadData() }
                                                        }
                                                    }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.primary
                                        )
                                    ) {
                                        Text("Complete")
                                    }
                                } else {
                                    Text(
                                        text = "✓ Done",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }
                    }
                }
                
                if (isSplitting) {
                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                
                if (isCompletingTask) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Completing task...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                // Break Mode buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(
                        onClick = { onPlayGame() },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(text = "Play a Game")
                    }
                    Button(
                        onClick = {
                            // Find next task and start it early
                            val userId = auth.currentUser?.uid ?: return@Button
                            // This would need access to the next task - for now just show message
                            Toast.makeText(context, "Starting next task early", Toast.LENGTH_SHORT).show()
                        },
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Text(text = "Next Task")
                    }
                }
            }
        }
        
        // Show action buttons for pending tasks
        if (isPending && !isCompleted) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = { onPlayGame() },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(text = "Play a Game")
                }
                Button(
                    onClick = {
                        val userId = auth.currentUser?.uid ?: return@Button
                        db.collection("concepts")
                            .document(task["conceptId"] as String)
                            .collection("tasks")
                            .document(task["taskId"] as String)
                            .update("start_time", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")))
                            .addOnCompleteListener { updateTask ->
                                if (!updateTask.isSuccessful) {
                                    Log.e("DashboardScreen", "Failed to start task early: ${updateTask.exception?.message}")
                                    Toast.makeText(context, "Failed to start task early: ${updateTask.exception?.message}", Toast.LENGTH_LONG).show()
                                } else {
                                    Log.d("DashboardScreen", "Started task early: ${task["taskId"]}")
                                    coroutineScope.launch { loadData() } // Refresh after starting task early
                                }
                            }
                    },
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Text(text = "Start Early")
                }
            }
        }
    }
    
    // Overdue Task Completion Dialog
    if (showOverdueDialog) {
        AlertDialog(
            onDismissRequest = { 
                showOverdueDialog = false
                conceptCode = ""
            },
            title = { Text("Complete Overdue Task") },
            text = {
                Column {
                    Text("This task is overdue. Enter the concept code to mark it as completed:")
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = conceptCode,
                        onValueChange = { conceptCode = it.uppercase() },
                        label = { Text("Concept Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (conceptCode.isNotBlank()) {
                            isVerifyingCode = true
                            // Verify concept code
                            db.collection("concepts")
                                .document(task["conceptId"] as String)
                                .get()
                                .addOnSuccessListener { document ->
                                    val storedCode = document.getString("code")
                                    if (storedCode == conceptCode) {
                                        // Code is correct, mark task as completed
                                        val userId = auth.currentUser?.uid ?: return@addOnSuccessListener
                                        val completionId = "${userId}_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))}"
                                        
                                        db.collection("concepts")
                                            .document(task["conceptId"] as String)
                                            .collection("tasks")
                                            .document(task["taskId"] as String)
                                            .collection("completions")
                                            .document(completionId)
                                            .set(
                                                mapOf(
                                                    "userId" to userId,
                                                    "status" to "done",
                                                    "completed_at" to LocalDateTime.now().toString(),
                                                    "completion_type" to "caregiver_assisted"
                                                )
                                            )
                                            .addOnCompleteListener { completionTask ->
                                                isVerifyingCode = false
                                                if (completionTask.isSuccessful) {
                                                    Toast.makeText(context, "Task marked as completed", Toast.LENGTH_SHORT).show()
                                                    showOverdueDialog = false
                                                    conceptCode = ""
                                                    loadData()
                                                } else {
                                                    Toast.makeText(context, "Failed to complete task: ${completionTask.exception?.message}", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                    } else {
                                        isVerifyingCode = false
                                        Toast.makeText(context, "Invalid concept code", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .addOnFailureListener {
                                    isVerifyingCode = false
                                    Toast.makeText(context, "Error verifying code: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    enabled = conceptCode.isNotBlank() && !isVerifyingCode
                ) {
                    if (isVerifyingCode) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Complete Task")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { 
                        showOverdueDialog = false
                        conceptCode = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@RequiresApi(Build.VERSION_CODES.O)
fun loadTasksAndCompletions(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    concepts: List<String>,
    onDataLoaded: (List<Map<String, Any>>, List<Map<String, Any>>, String?) -> Unit
) {
    val userId = auth.currentUser?.uid ?: return onDataLoaded(emptyList(), emptyList(), "User not logged in")
    Log.d("DashboardScreen", "Loading tasks for userId: $userId, concepts: $concepts")
    if (concepts.isEmpty()) {
        Log.d("DashboardScreen", "No concepts found, returning empty task list")
        onDataLoaded(emptyList(), emptyList(), null)
        return
    }
    val taskList = mutableListOf<Map<String, Any>>()
    val completionList = mutableListOf<Map<String, Any>>()
    var remaining = concepts.size
    var error: String? = null

    for (conceptId in concepts) {
        db.collection("concepts").document(conceptId).collection("tasks").get()
            .addOnCompleteListener { taskDocs ->
                if (taskDocs.isSuccessful) {
                    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
                    for (taskDoc in taskDocs.result) {
                        val repetition = taskDoc.getString("repetition") ?: "none"
                        val customDates = taskDoc.get("custom_dates") as? List<String> ?: emptyList()
                        Log.d("DashboardScreen", "Evaluating task ${taskDoc.id}: repetition=$repetition, customDates=$customDates, today=$today")
                        if (repetition == "daily" || (repetition == "custom" && today in customDates)) {
                            val taskData = mapOf(
                                "conceptId" to conceptId,
                                "taskId" to taskDoc.id,
                                "title" to (taskDoc.getString("title") ?: ""),
                                "description" to (taskDoc.getString("description") ?: ""),
                                "is_break" to (taskDoc.getBoolean("is_break") ?: false),
                                "start_time" to (taskDoc.getString("start_time") ?: "00:00"),
                                "end_time" to (taskDoc.getString("end_time") ?: "23:59"),
                                "repetition" to repetition,
                                "custom_dates" to customDates
                            )
                            taskList.add(taskData)
                            Log.d("DashboardScreen", "Added task: $taskData")
                            // Fetch completions for this task and user
                            db.collection("concepts").document(conceptId)
                                .collection("tasks").document(taskDoc.id)
                                .collection("completions")
                                .whereEqualTo("userId", userId)
                                .get()
                                .addOnCompleteListener { completionDocs ->
                                    if (completionDocs.isSuccessful) {
                                        for (completionDoc in completionDocs.result) {
                                            val completionData = mapOf(
                                                "taskId" to taskDoc.id,
                                                "status" to (completionDoc.getString("status") ?: "pending"),
                                                "completion_type" to (completionDoc.getString("completion_type") ?: "unknown"),
                                                "completed_at" to (completionDoc.getString("completed_at") ?: "")
                                            )
                                            completionList.add(completionData)
                                            Log.d("DashboardScreen", "Added completion: $completionData")
                                        }
                                        if (completionDocs.result.isEmpty) {
                                            Log.d("DashboardScreen", "No completions found for task ${taskDoc.id}, user $userId")
                                        }
                                    } else {
                                        Log.d("DashboardScreen", "Failed to fetch completions for task ${taskDoc.id}, user $userId")
                                    }
                                    // Check if all tasks are processed
                                    if (taskList.size + (if (error != null) 1 else 0) == taskDocs.result.size() * concepts.size) {
                                        Log.d("DashboardScreen", "Final tasks: $taskList, Final completions: $completionList")
                                        onDataLoaded(taskList, completionList, error)
                                    }
                                }
                        } else {
                            Log.d("DashboardScreen", "Task ${taskDoc.id} skipped: not for today")
                        }
                    }
                } else {
                    error = taskDocs.exception?.message
                    Log.e("DashboardScreen", "Task fetch error: ${taskDocs.exception?.message}")
                }
                remaining--
                if (remaining == 0) {
                    Log.d("DashboardScreen", "Final tasks: $taskList, Final completions: $completionList")
                    onDataLoaded(taskList, completionList, error)
                }
            }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
fun formatDuration(seconds: Long): String {
    if (seconds <= 0) return "00:00:00"
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hours, minutes, secs)
}