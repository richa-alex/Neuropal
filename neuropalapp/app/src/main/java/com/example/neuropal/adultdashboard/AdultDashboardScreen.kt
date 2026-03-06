package com.example.neuropal.adultuser

import android.content.Context
import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.neuropal.adultdashboard.CalendarDialog
import com.example.neuropal.adultdashboard.EditLoginDialog
import com.example.neuropal.adultdashboard.EditProfileDialog
import com.example.neuropal.adultdashboard.HealthTab
import com.example.neuropal.adultdashboard.LoginDetailsTab
import com.example.neuropal.adultdashboard.ProfileTab
import com.example.neuropal.adultdashboard.SupaTab
import com.example.neuropal.config.ApiConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

// Define Material3 color scheme
private val Purple = Color(0xFF6750A4)
private val OnPurple = Color(0xFFFFFFFF)
private val Secondary = Color(0xFF625B71)
private val OnSecondary = Color(0xFFFFFFFF)
private val Background = Color(0xFFF6F0FF)
private val OnBackground = Color(0xFF1C1B1F)
private val Surface = Color(0xFFFFFFFF)
private val OnSurface = Color(0xFF1C1B1F)
private val Error = Color(0xFFB3261E)
private val OnError = Color(0xFFFFFFFF)

// Define priority colors
private val HighPriorityColor = Color(0xFFFF6B6B)
private val MediumPriorityColor = Color(0xFFFFB400)
private val LowPriorityColor = Color(0xFF4CAF50)

// Custom typography
private val CustomTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

@JsonClass(generateAdapter = true)
data class Task(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val isDaily: Boolean,
    val priority: Int,
    val startTime: String?,
    val endTime: String?,
    val completed: Boolean = false,
    val completedDates: List<String> = emptyList()
) {
    companion object {
        fun fromFirestore(doc: com.google.firebase.firestore.DocumentSnapshot): Task? {
            return try {
                // Support both formats during migration: snake_case (new) and camelCase (old)
                val rawStartTime = doc.getString("start_time") ?: doc.getString("startTime")
                val rawEndTime = doc.getString("end_time") ?: doc.getString("endTime")
                val isDaily = doc.getBoolean("isDaily") ?: false
                val startTime = if (rawStartTime != null && !isDaily) {
                    val normalizedStartTime = rawStartTime.replace("(\\d{4}-\\d{2}-\\d{2})(\\d{2}:\\d{2}:\\d{2}Z)".toRegex(), "$1T$2")
                    parseDateTimeSafely(normalizedStartTime)?.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) ?: rawStartTime
                } else {
                    rawStartTime
                }
                val endTime = if (rawEndTime != null && !isDaily) {
                    val normalizedEndTime = rawEndTime.replace("(\\d{4}-\\d{2}-\\d{2})(\\d{2}:\\d{2}:\\d{2}Z)".toRegex(), "$1T$2")
                    parseDateTimeSafely(normalizedEndTime)?.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) ?: rawEndTime
                } else {
                    rawEndTime
                }
                if (rawStartTime != startTime || rawEndTime != endTime) {
                    Log.w("TaskParsing", "Fixed malformed date-time for task ${doc.id}: startTime=$rawStartTime -> $startTime, endTime=$rawEndTime -> $endTime")
                }
                Task(
                    id = doc.id,
                    title = doc.getString("title") ?: return null,
                    description = doc.getString("description") ?: "",
                    isDaily = isDaily,
                    priority = doc.getLong("priority")?.toInt() ?: 1,
                    startTime = startTime,
                    endTime = endTime,
                    completed = doc.getBoolean("completed") ?: false,
                    completedDates = doc.get("completedDates") as? List<String> ?: emptyList()
                ).also {
                    Log.d("TaskParsing", "Parsed task: $it")
                }
            } catch (e: Exception) {
                Log.e("TaskParsing", "Failed to parse task ${doc.id}: ${e.message}", e)
                null
            }
        }
    }

    fun toFirestore(): Map<String, Any?> {
        return mapOf(
            "title" to title,
            "description" to description,
            "isDaily" to isDaily,
            "priority" to priority,
            "start_time" to startTime,
            "end_time" to endTime,
            "completed" to completed,
            "completedDates" to completedDates
        )
    }

    fun isCompletedForDate(date: LocalDate): Boolean {
        return if (isDaily) {
            completedDates.contains(date.format(DateTimeFormatter.ISO_LOCAL_DATE))
        } else {
            Log.d("here", "completed = $completed")
            completed
        }
    }
}

fun doTasksOverlap(task1: Task, task2: Task, selectedDate: LocalDate): Boolean {
    if (task1.isDaily != task2.isDaily) return false
    if (task1.isDaily) {
        val start1 = LocalTime.parse(task1.startTime, DateTimeFormatter.ofPattern("HH:mm"))
        val end1 = LocalTime.parse(task1.endTime, DateTimeFormatter.ofPattern("HH:mm"))
        val start2 = LocalTime.parse(task2.startTime, DateTimeFormatter.ofPattern("HH:mm"))
        val end2 = LocalTime.parse(task2.endTime, DateTimeFormatter.ofPattern("HH:mm"))
        return !(end1 <= start2 || end2 <= start1)
    } else {
        val start1 = parseDateTimeSafely(task1.startTime ?: return false)?.toLocalTime()
        val end1 = parseDateTimeSafely(task1.endTime ?: return false)?.toLocalTime()
        val start2 = parseDateTimeSafely(task2.startTime ?: return false)?.toLocalTime()
        val end2 = parseDateTimeSafely(task2.endTime ?: return false)?.toLocalTime()
        if (start1 == null || end1 == null || start2 == null || end2 == null) return false
        return !(end1 <= start2 || end2 <= start1)
    }
}

fun getTaskStartTime(task: Task, selectedDate: LocalDate): LocalDateTime? {
    return if (task.isDaily) {
        task.startTime?.let { LocalDateTime.of(selectedDate, LocalTime.parse(it, DateTimeFormatter.ofPattern("HH:mm"))) }
    } else {
        task.startTime?.let { parseDateTimeSafely(it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdultDashboardScreen(
    auth: FirebaseAuth,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val db = FirebaseFirestore.getInstance()
    val moshi = remember {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }
    var selectedTab by remember { mutableStateOf(0) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var tasks by remember { mutableStateOf(listOf<Task>()) }
    var userData by remember { mutableStateOf<Map<String, Any>?>(null) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showEditLoginDialog by remember { mutableStateOf(false) }
    var showCalendar by remember { mutableStateOf(false) }
    var showSplitTaskDialog by remember { mutableStateOf<Task?>(null) }
    var showEditTaskDialog by remember { mutableStateOf<Task?>(null) }
    var isNavigationExpanded by remember { mutableStateOf(false) }
    val currentTime = LocalTime.now()
    val snackbarHostState = remember { SnackbarHostState() }

    // Apply custom theme
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Purple,
            onPrimary = OnPurple,
            secondary = Secondary,
            onSecondary = OnSecondary,
            background = Background,
            onBackground = OnBackground,
            surface = Surface,
            onSurface = OnSurface,
            error = Error,
            onError = OnError
        ),
        typography = CustomTypography
    ) {
        // Fetch user data and tasks
        LaunchedEffect(selectedDate) {
            val userId = auth.currentUser?.uid ?: return@LaunchedEffect
            db.collection("users").document(userId).get().addOnSuccessListener { doc ->
                userData = doc.data
                Log.d("AdultDashboard", "Fetched user data: $userData")
            }.addOnFailureListener { e ->
                Log.e("AdultDashboard", "Failed to fetch user data: ${e.message}", e)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        message = "Failed to fetch user data: ${e.message}",
                        duration = SnackbarDuration.Long
                    )
                }
            }
            db.collection("users").document(userId).collection("tasks").get()
                .addOnSuccessListener { snapshot ->
                    Log.d("AdultDashboard", "Raw Firestore snapshot: ${snapshot.documents.map { it.data }}")
                    tasks = snapshot.documents.mapNotNull { doc ->
                        Task.fromFirestore(doc)
                    }
                    Log.d("AdultDashboard", "Parsed tasks: $tasks")
                    val filteredTasks = mutableListOf<Task>()
                    val dailyTasks = tasks.filter { it.isDaily }
                    filteredTasks.addAll(dailyTasks)
                    val nonDailyTasks = tasks.filter {
                        !it.isDaily && it.startTime?.let { parseDateTimeSafely(it)?.toLocalDate() == selectedDate } == true
                    }
                    val groupedTasks = mutableListOf<List<Task>>()
                    nonDailyTasks.forEach { task ->
                        var added = false
                        for (group in groupedTasks) {
                            if (group.any { other -> doTasksOverlap(task, other, selectedDate) }) {
                                groupedTasks[groupedTasks.indexOf(group)] = group + task
                                added = true
                                break
                            }
                        }
                        if (!added) {
                            groupedTasks.add(listOf(task))
                        }
                    }
                    groupedTasks.forEach { group ->
                        val highestPriorityTask = group.maxByOrNull { it.priority }
                        highestPriorityTask?.let { filteredTasks.add(it) }
                        Log.d("AdultDashboard", "Group: $group, Selected: $highestPriorityTask")
                    }
                    tasks = filteredTasks.sortedBy { getTaskStartTime(it, selectedDate) }
                    Log.d("AdultDashboard", "Filtered and sorted tasks for $selectedDate: $tasks")
                    if (tasks.isEmpty()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "No tasks for ${selectedDate.format(DateTimeFormatter.ofPattern("MMM dd"))}",
                                duration = SnackbarDuration.Short
                            )
                        }
                    }
                }.addOnFailureListener { e ->
                    Log.e("AdultDashboard", "Failed to fetch tasks: ${e.message}", e)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = "Failed to fetch tasks: ${e.message}",
                            duration = SnackbarDuration.Long
                        )
                    }
                }
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "Adult Dashboard",
                            style = MaterialTheme.typography.titleLarge,
                            color = OnPurple
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Purple,
                        titleContentColor = OnPurple
                    )
                )
            },
            bottomBar = {
                ExpandableNavigationBar(
                    selectedTab = selectedTab,
                    onTabSelected = { newTab -> 
                        selectedTab = newTab
                        isNavigationExpanded = false // Collapse when tab is selected
                    },
                    isExpanded = isNavigationExpanded,
                    onExpandToggle = { isNavigationExpanded = !isNavigationExpanded }
                )
            },
            floatingActionButton = {
                if (selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showTaskDialog = true },
                        containerColor = Purple,
                        contentColor = OnPurple
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Task")
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = Background,
            contentColor = OnBackground
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                when (selectedTab) {
                    0 -> {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { selectedDate = selectedDate.minusDays(1) }) {
                                    Icon(
                                        Icons.Default.ArrowBack,
                                        contentDescription = "Previous Day",
                                        tint = Purple
                                    )
                                }
                                Text(
                                    selectedDate.format(DateTimeFormatter.ofPattern("MMM dd")),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = OnBackground,
                                    modifier = Modifier
                                        .clickable { showCalendar = true }
                                        .padding(horizontal = 8.dp)
                                )
                                IconButton(onClick = { selectedDate = selectedDate.plusDays(1) }) {
                                    Icon(
                                        Icons.Default.ArrowForward,
                                        contentDescription = "Next Day",
                                        tint = Purple
                                    )
                                }
                            }
                            if (tasks.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = "No tasks for this day",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = OnBackground.copy(alpha = 0.6f)
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Tap the + button to add a new task",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = OnBackground.copy(alpha = 0.6f)
                                    )
                                }
                            } else {
                                TasksTab(
                                    tasks = tasks,
                                    currentTime = currentTime,
                                    selectedDate = selectedDate,
                                    onAddTask = { showTaskDialog = true },
                                    onCompleteTask = { taskId ->
                                        coroutineScope.launch {
                                            val userId = auth.currentUser?.uid ?: return@launch
                                            val task = tasks.find { it.id == taskId } ?: return@launch
                                            Log.d("AdultDashboard", "Completing task: $task")
                                            try {
                                                if (task.isDaily) {
                                                    val updatedDates = task.completedDates + selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                                    db.collection("users").document(userId).collection("tasks")
                                                        .document(taskId)
                                                        .update("completedDates", updatedDates).await()
                                                    tasks = tasks.map {
                                                        if (it.id == taskId) it.copy(completedDates = updatedDates) else it
                                                    }.sortedBy { getTaskStartTime(it, selectedDate) }
                                                } else {
                                                    db.collection("users").document(userId).collection("tasks")
                                                        .document(taskId)
                                                        .update("completed", true).await()
                                                    tasks = tasks.map {
                                                        if (it.id == taskId) it.copy(completed = true) else it
                                                    }.sortedBy { getTaskStartTime(it, selectedDate) }
                                                }
                                                
                                                // Award time bank minutes for task completion
                                                val earnedMinutes = com.example.neuropal.timebank.TimeBankUtils.calculateEarnedMinutes(
                                                    task.startTime, task.endTime, task.isDaily
                                                )
                                                com.example.neuropal.timebank.TimeBankUtils.awardMinutes(
                                                    db, userId, earnedMinutes, "Task completion: ${task.title}"
                                                )
                                                
                                                // Award XP for gamification
                                                val xpReward = if (task.isDaily) 15 else 10
                                                com.example.neuropal.gamification.GamificationUtils.awardXP(
                                                    db, userId, xpReward, "Task completion"
                                                )
                                                
                                                context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                                    .edit().remove("split_tasks_$taskId").apply()
                                                snackbarHostState.showSnackbar(
                                                    message = "Task completed! +$earnedMinutes min, +$xpReward XP",
                                                    duration = SnackbarDuration.Short
                                                )
                                            } catch (e: Exception) {
                                                Log.e("AdultDashboard", "Failed to complete task: ${e.message}", e)
                                                snackbarHostState.showSnackbar(
                                                    message = "Failed to complete task: ${e.message}",
                                                    duration = SnackbarDuration.Long
                                                )
                                            }
                                        }
                                    },
                                    onDeleteTask = { taskId ->
                                        coroutineScope.launch {
                                            val userId = auth.currentUser?.uid ?: return@launch
                                            Log.d("AdultDashboard", "Deleting task ID: $taskId")
                                            try {
                                                db.collection("users").document(userId).collection("tasks")
                                                    .document(taskId).delete().await()
                                                tasks = tasks.filter { it.id != taskId }
                                                    .sortedBy { getTaskStartTime(it, selectedDate) }
                                                context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                                    .edit().remove("split_tasks_$taskId").apply()
                                                snackbarHostState.showSnackbar(
                                                    message = "Task deleted successfully",
                                                    duration = SnackbarDuration.Short
                                                )
                                            } catch (e: Exception) {
                                                Log.e("AdultDashboard", "Failed to delete task: ${e.message}", e)
                                                snackbarHostState.showSnackbar(
                                                    message = "Failed to delete task: ${e.message}",
                                                    duration = SnackbarDuration.Long
                                                )
                                            }
                                        }
                                    },
                                    onSplitTask = { taskId, splitType ->
                                        val task = tasks.find { it.id == taskId } ?: return@TasksTab
                                        Log.d("AdultDashboard", "Splitting task: $task, splitType: $splitType")
                                        if (splitType == "show_dialog") {
                                            showSplitTaskDialog = task
                                        } else {
                                            coroutineScope.launch {
                                                try {
                                                    val subTasks = splitTaskLocal(task, splitType)
                                                    val listType = Types.newParameterizedType(
                                                        List::class.java,
                                                        SubTask::class.java
                                                    )
                                                    val adapter = moshi.adapter<List<SubTask>>(listType)
                                                    context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                                        .edit()
                                                        .putString("split_tasks_$taskId", adapter.toJson(subTasks))
                                                        .apply()
                                                    Log.d("AdultDashboard", "Task split into subtasks: $subTasks")
                                                } catch (e: Exception) {
                                                    Log.e("TasksTab", "Failed to split task ${task.id}: ${e.message}", e)
                                                    snackbarHostState.showSnackbar(
                                                        message = "Failed to split task: ${e.message}",
                                                        duration = SnackbarDuration.Long
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    onEditTask = { task ->
                                        showEditTaskDialog = task
                                    },
                                    // Pass priority color lambda to TasksTab
                                    priorityColor = { priority ->
                                        when {
                                            priority < 3 -> LowPriorityColor
                                            priority < 6 -> MediumPriorityColor
                                            priority < 10 -> HighPriorityColor
                                            else -> HighPriorityColor
                                        }
                                    }

                                )
                            }
                        }
                    }
                    1 -> ProfileTab(
                        userData = userData,
                        onEditProfile = { showEditProfileDialog = true }
                    )
                    2 -> HealthTab()
                    3 -> SupaTab(
                        auth = auth,
                        tasks = tasks,
                        onTasksUpdated = {
                            // Refresh tasks
                            val userId = auth.currentUser?.uid ?: return@SupaTab
                            db.collection("users").document(userId).collection("tasks").get()
                                .addOnSuccessListener { snapshot ->
                                    tasks = snapshot.documents.mapNotNull { doc ->
                                        Task.fromFirestore(doc)
                                    }.sortedBy { getTaskStartTime(it, selectedDate) }
                                }
                        }
                    )
                    4 -> com.example.neuropal.notes.NotesScreen(
                        auth = auth,
                        db = db,
                        modifier = Modifier.fillMaxSize()
                    )
                    5 -> com.example.neuropal.appblocking.AppBlockingScreen(
                        auth = auth,
                        db = db,
                        isChildUser = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    6 -> com.example.neuropal.gamification.GamificationScreen(
                        auth = auth,
                        db = db,
                        isChildUser = false,
                        modifier = Modifier.fillMaxSize()
                    )
                    7 -> com.example.neuropal.social.CommunityTasksScreen(
                        auth = auth,
                        db = db,
                        modifier = Modifier.fillMaxSize()
                    )
                    8 -> LoginDetailsTab(
                        auth = auth,
                        context = context,
                        onEditLogin = { showEditLoginDialog = true },
                        onLogout = onLogout
                    )
                }
            }
        }

        if (showTaskDialog) {
            TaskDialog(
                defaultDate = selectedDate,
                onDismiss = { showTaskDialog = false },
                onSave = { task ->
                    coroutineScope.launch {
                        val userId = auth.currentUser?.uid ?: return@launch
                        Log.d("AdultDashboard", "Saving task: $task")
                        try {
                            db.collection("users").document(userId).collection("tasks")
                                .document(task.id).set(task.toFirestore()).await()
                            tasks = (tasks + task).sortedBy { getTaskStartTime(it, selectedDate) }
                            showTaskDialog = false
                            snackbarHostState.showSnackbar(
                                message = "Task saved successfully",
                                duration = SnackbarDuration.Short
                            )
                        } catch (e: Exception) {
                            Log.e("AdultDashboard", "Failed to save task: ${e.message}", e)
                            snackbarHostState.showSnackbar(
                                message = "Failed to save task: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            )
        }

        if (showEditProfileDialog && userData != null) {
            EditProfileDialog(
                userData = userData!!,
                onDismiss = { showEditProfileDialog = false },
                onSave = { updatedData ->
                    coroutineScope.launch {
                        val userId = auth.currentUser?.uid ?: return@launch
                        Log.d("AdultDashboard", "Updating profile: $updatedData")
                        try {
                            db.collection("users").document(userId).update(updatedData).await()
                            userData = updatedData
                            showEditProfileDialog = false
                            snackbarHostState.showSnackbar(
                                message = "Profile updated successfully",
                                duration = SnackbarDuration.Short
                            )
                        } catch (e: Exception) {
                            Log.e("AdultDashboard", "Failed to update profile: ${e.message}", e)
                            snackbarHostState.showSnackbar(
                                message = "Failed to update profile: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            )
        }

        if (showEditLoginDialog) {
            EditLoginDialog(
                auth = auth,
                onDismiss = { showEditLoginDialog = false },
                onSave = { newEmail, newPassword ->
                    coroutineScope.launch {
                        try {
                            val user = auth.currentUser ?: return@launch
                            Log.d("AdultDashboard", "Updating login: newEmail=$newEmail")
                            if (newEmail.isNotBlank()) user.updateEmail(newEmail).await()
                            if (newPassword.isNotBlank()) user.updatePassword(newPassword).await()
                            if (newEmail.isNotBlank()) {
                                db.collection("users").document(user.uid).update("email", newEmail).await()
                            }
                            snackbarHostState.showSnackbar(
                                message = "Login details updated",
                                duration = SnackbarDuration.Short
                            )
                            showEditLoginDialog = false
                        } catch (e: Exception) {
                            Log.e("AdultDashboard", "Failed to update login: ${e.message}", e)
                            snackbarHostState.showSnackbar(
                                message = "Update failed: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            )
        }

        if (showCalendar) {
            CalendarDialog(
                onDismiss = { showCalendar = false },
                onDateSelected = { date ->
                    selectedDate = date
                    showCalendar = false
                }
            )
        }

        if (showSplitTaskDialog != null) {
            SplitTaskDialog(
                task = showSplitTaskDialog!!,
                onDismiss = { showSplitTaskDialog = null },
                onSplitSelected = { splitType ->
                    val task = showSplitTaskDialog!!
                    val taskId = task.id
                    showSplitTaskDialog = null
                    coroutineScope.launch {
                        try {
                            val subTasks = splitTaskLocal(task, splitType)
                            val listType = Types.newParameterizedType(
                                List::class.java,
                                SubTask::class.java
                            )
                            val adapter = moshi.adapter<List<SubTask>>(listType)
                            context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
                                .edit()
                                .putString("split_tasks_$taskId", adapter.toJson(subTasks))
                                .apply()
                            Log.d("AdultDashboard", "Task split into subtasks: $subTasks")
                        } catch (e: Exception) {
                            Log.e("AdultDashboard", "Failed to split task ${task.id}: ${e.message}", e)
                            snackbarHostState.showSnackbar(
                                message = "Failed to split task: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            )
        }

        if (showEditTaskDialog != null) {
            EditTaskDialog(
                task = showEditTaskDialog!!,
                onDismiss = { showEditTaskDialog = null },
                onSave = { updatedTask ->
                    coroutineScope.launch {
                        val userId = auth.currentUser?.uid ?: return@launch
                        Log.d("AdultDashboard", "Updating task: $updatedTask")
                        try {
                            db.collection("users").document(userId).collection("tasks")
                                .document(updatedTask.id).set(updatedTask.toFirestore()).await()
                            tasks = tasks.map { 
                                if (it.id == updatedTask.id) updatedTask else it 
                            }.sortedBy { getTaskStartTime(it, selectedDate) }
                            showEditTaskDialog = null
                            snackbarHostState.showSnackbar(
                                message = "Task updated successfully",
                                duration = SnackbarDuration.Short
                            )
                        } catch (e: Exception) {
                            Log.e("AdultDashboard", "Failed to update task: ${e.message}", e)
                            snackbarHostState.showSnackbar(
                                message = "Failed to update task: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun ExpandableNavigationBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    isExpanded: Boolean,
    onExpandToggle: () -> Unit
) {
    // Define navigation items
    val navigationItems = listOf(
        NavigationItem(0, Icons.Default.List, "Tasks"),
        NavigationItem(1, Icons.Default.Person, "Profile"),
        NavigationItem(2, Icons.Default.Favorite, "Health"),
        NavigationItem(3, Icons.Default.SmartToy, "Supa AI"),
        NavigationItem(4, Icons.Default.StickyNote2, "Notes"),
        NavigationItem(5, Icons.Default.Block, "App Block"),
        NavigationItem(6, Icons.Default.EmojiEvents, "Progress"),
        NavigationItem(7, Icons.Default.Groups, "Community"),
        NavigationItem(8, Icons.Default.Lock, "Login")
    )

    Surface(
        color = Purple,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (isExpanded) {
                // Two-row layout when expanded
                Column(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                ) {
                    // First row (5 items)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        navigationItems.take(5).forEach { item ->
                            NavigationTabItem(
                                item = item,
                                isSelected = selectedTab == item.index,
                                onSelected = onTabSelected,
                                modifier = Modifier.weight(1f),
                                showLabel = true
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(4.dp))
                    
                    // Second row (4 items + collapse button)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        navigationItems.drop(5).forEach { item ->
                            NavigationTabItem(
                                item = item,
                                isSelected = selectedTab == item.index,
                                onSelected = onTabSelected,
                                modifier = Modifier.weight(1f),
                                showLabel = true
                            )
                        }
                        // Collapse button
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onExpandToggle() }
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "Collapse",
                                tint = OnPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Less",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = OnPurple,
                                maxLines = 1
                            )
                        }
                    }
                }
            } else {
                // Single row layout when collapsed (4 main items + expand button)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Show first 4 most important tabs
                    navigationItems.take(4).forEach { item ->
                        NavigationTabItem(
                            item = item,
                            isSelected = selectedTab == item.index,
                            onSelected = onTabSelected,
                            modifier = Modifier.weight(1f),
                            showLabel = false
                        )
                    }
                    
                    // Expand button
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onExpandToggle() }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = "Expand",
                            tint = OnPurple,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "More",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = OnPurple,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NavigationTabItem(
    item: NavigationItem,
    isSelected: Boolean,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true
) {
    Column(
        modifier = modifier
            .clickable { onSelected(item.index) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            item.icon,
            contentDescription = item.label,
            tint = if (isSelected) OnPurple else OnPurple.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
        if (showLabel) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = if (isSelected) OnPurple else OnPurple.copy(alpha = 0.6f),
                maxLines = 1
            )
        }
    }
}

data class NavigationItem(
    val index: Int,
    val icon: ImageVector,
    val label: String
)

fun isValidTime(time: String): Boolean {
    return try {
        LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm"))
        true
    } catch (e: Exception) {
        Log.e("AdultDashboard", "Invalid time format: $time", e)
        false
    }
}

fun isValidDate(date: String): Boolean {
    return try {
        LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE)
        true
    } catch (e: Exception) {
        Log.e("AdultDashboard", "Invalid date format: $date", e)
        false
    }
}

fun parseDateTimeSafely(dateTimeString: String): LocalDateTime? {
    return try {
        LocalDateTime.parse(dateTimeString, DateTimeFormatter.ISO_DATE_TIME).also {
            Log.d("AdultDashboard", "Successfully parsed date-time: $dateTimeString -> $it")
        }
    } catch (e: Exception) {
        try {
            val fixedString = dateTimeString.replace("(\\d{4}-\\d{2}-\\d{2})(\\d{2}:\\d{2}:\\d{2}Z)".toRegex(), "$1T$2")
            LocalDateTime.parse(fixedString, DateTimeFormatter.ISO_DATE_TIME).also {
                Log.d("AdultDashboard", "Successfully parsed fixed date-time: $dateTimeString -> $fixedString -> $it")
            }
        } catch (e2: Exception) {
            Log.e("AdultDashboard", "Failed to parse date-time: $dateTimeString, fixed attempt:", e2)
            null
        }
    }
}
