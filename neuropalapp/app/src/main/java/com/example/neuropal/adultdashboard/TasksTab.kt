package com.example.neuropal.adultuser

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.neuropal.adultuser.Task
import com.example.neuropal.adultuser.isValidDate
import com.example.neuropal.adultuser.isValidTime
import com.example.neuropal.adultuser.parseDateTimeSafely
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.launch
import splitTaskWithAPI
import java.time.format.DateTimeParseException
import io.github.boguszpawlowski.composecalendar.Calendar
import io.github.boguszpawlowski.composecalendar.rememberCalendarState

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
// 10-level priority color gradient: Green -> Yellow -> Orange -> Red
private val LowPriorityColor = Color(0xFF4CAF50)
private val PriorityColors = listOf(
    Color(0xFF2E7D32), // Priority 1 - Dark Green
    Color(0xFF388E3C), // Priority 2 - Green
    Color(0xFF66BB6A), // Priority 3 - Light Green
    Color(0xFF9CCC65), // Priority 4 - Yellow Green
    Color(0xFFFFEB3B), // Priority 5 - Yellow
    Color(0xFFFFCA28), // Priority 6 - Amber
    Color(0xFFFFB300), // Priority 7 - Orange
    Color(0xFFFF9800), // Priority 8 - Deep Orange
    Color(0xFFFF5722), // Priority 9 - Red Orange
    Color(0xFFD32F2F)  // Priority 10 - Red
)

fun getPriorityColor(priority: Int): Color {
    return when {
        priority < 1 -> PriorityColors[0]
        priority > 10 -> PriorityColors[9]
        else -> PriorityColors[priority - 1]
    }
}

// Custom typography
private val CustomTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    labelSmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium)
)

// Moshi-annotated SubTask class
@JsonClass(generateAdapter = true)
data class SubTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val startTime: String, // ISO 8601 or HH:mm for daily
    val endTime: String, // ISO 8601 or HH:mm for daily
    val priority: Int,
    val completed: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksTab(
    tasks: List<Task>,
    currentTime: LocalTime,
    selectedDate: LocalDate,
    onAddTask: () -> Unit,
    onSplitTask: (String, String) -> Unit,
    onCompleteTask: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onEditTask: ((Task) -> Unit)? = null,
    priorityColor: (Int) -> Color
) {
    val context = LocalContext.current
    val moshi = remember {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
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
                LazyColumn {
                    items(tasks) { task ->
                        TaskCard(
                            task = task,
                            selectedDate = selectedDate,
                            currentTime = currentTime,
                            onComplete = { onCompleteTask(task.id) },
                            onDelete = { onDeleteTask(task.id) },
                            onEdit = onEditTask,
                            context = context,
                            moshi = moshi,
                            priorityColor = priorityColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskCard(
    task: Task,
    selectedDate: LocalDate,
    currentTime: LocalTime,
    onComplete: () -> Unit,
    onDelete: () -> Unit,
    onEdit: ((Task) -> Unit)? = null,
    context: Context,
    moshi: Moshi,
    priorityColor: (Int) -> Color
) {
    var expanded by remember { mutableStateOf(false) }
    val sharedPrefs = context.getSharedPreferences("neuropal_prefs", Context.MODE_PRIVATE)
    var subTasks by remember { mutableStateOf<List<SubTask>>(emptyList()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope() // Added for coroutine handling
    var showSplitDialog by remember { mutableStateOf(false) }
    var isSplitting by remember { mutableStateOf(false) }
    var showEditMenu by remember { mutableStateOf(false) }

    // Load subtasks from SharedPreferences
    LaunchedEffect(task.id) {
        val subTasksJson = sharedPrefs.getString("split_tasks_${task.id}", null)
        subTasks = subTasksJson?.let {
            try {
                val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                val adapter = moshi.adapter<List<SubTask>>(listType)
                adapter.fromJson(it) ?: emptyList()
            } catch (e: Exception) {
                Log.e("TaskCard", "Failed to deserialize subtasks for task ${task.id}: ${e.message}", e)
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(
                        message = "Failed to load subtasks: ${e.message}",
                        duration = SnackbarDuration.Long
                    )
                }
                emptyList()
            }
        } ?: emptyList()
    }

    val isCurrentTask = if (task.startTime != null && task.endTime != null) {
        val taskStart = if (task.isDaily) LocalTime.parse(task.startTime) else parseDateTimeSafely(task.startTime)?.toLocalTime()
        val taskEnd = if (task.isDaily) LocalTime.parse(task.endTime) else parseDateTimeSafely(task.endTime)?.toLocalTime()
        Log.d("TaskCard", "Task ${task.title}: start=$taskStart, end=$taskEnd, currentTime=$currentTime, isWithin=${taskStart != null && taskEnd != null && currentTime.isAfter(taskStart) && currentTime.isBefore(taskEnd)}")
        taskStart != null && taskEnd != null && currentTime.isAfter(taskStart) && currentTime.isBefore(taskEnd)
    } else {
        false
    }

    val isCompleted = task.isCompletedForDate(selectedDate)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isCurrentTask) Modifier.border(
                    BorderStroke(2.dp, LowPriorityColor),
                    shape = MaterialTheme.shapes.medium
                ) else Modifier
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = Surface,
            contentColor = OnSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        SnackbarHost(hostState = snackbarHostState)
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                if (onEdit != null) {
                                    showEditMenu = true
                                }
                            }
                        )
                    }
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.weight(1f)
                ) {
                    // Priority badge
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = priorityColor(task.priority),
                        modifier = Modifier.size(12.dp).padding(top = 4.dp)
                    ) {}
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                task.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isCompleted) OnSurface.copy(alpha = 0.5f) else OnSurface,
                                maxLines = 2
                            )
                            if (isCompleted) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = LowPriorityColor,
                                    modifier = Modifier
                                        .padding(start = 4.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                        if (task.description.isNotBlank()) {
                            Text(
                                task.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCompleted) OnSurface.copy(alpha = 0.5f) else OnSurface,
                                maxLines = 2
                            )
                        }
                        Text(
                            buildString {
                                append(if (task.isDaily) "Daily" else "Instant")
                                append(" • ")
                                append(if (task.isDaily) {
                                    "${task.startTime}-${task.endTime}"
                                } else {
                                    val start = task.startTime?.let { parseDateTimeSafely(it)?.format(DateTimeFormatter.ofPattern("HH:mm")) }
                                    val end = task.endTime?.let { parseDateTimeSafely(it)?.format(DateTimeFormatter.ofPattern("HH:mm")) }
                                    "$start - $end"
                                })
                                if (isCompleted) append(" • Completed")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(start = 4.dp)
                ) {
                    if (!isCompleted) {
                        Log.d("here2", "completed = ${task.title}")

                        IconButton(onClick = { showSplitDialog = true }) {
                            Icon(Icons.Default.CallSplit, contentDescription = "Split Task", tint = Purple)
                        }
                        IconButton(onClick = onComplete) {
                            Icon(Icons.Default.Check, contentDescription = "Complete Task", tint = Purple)
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Task", tint = Error)
                    }
                }
            }
            AnimatedVisibility(
                visible = expanded && subTasks.isNotEmpty(),
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    subTasks.forEach { subTask ->
                        SubTaskCard(
                            subTask = subTask,
                            isDaily = task.isDaily,
                            onComplete = { completed ->
                                val updatedSubTasks = subTasks.map {
                                    if (it.id == subTask.id) it.copy(completed = completed) else it
                                }
                                try {
                                    subTasks = updatedSubTasks // Update state
                                    val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                                    val adapter = moshi.adapter<List<SubTask>>(listType)
                                    sharedPrefs.edit().putString(
                                        "split_tasks_${task.id}",
                                        adapter.toJson(updatedSubTasks)
                                    ).apply()
                                    if (updatedSubTasks.all { it.completed }) {
                                        onComplete()
                                        sharedPrefs.edit().remove("split_tasks_${task.id}").apply()
                                    }
                                    coroutineScope.launch { // Use coroutine for showSnackbar
                                        snackbarHostState.showSnackbar(
                                            message = "Subtask updated successfully",
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                } catch (e: Exception) {
                                    Log.e("TaskCard", "Failed to serialize subtasks for task ${task.id}: ${e.message}", e)
                                    coroutineScope.launch { // Use coroutine for showSnackbar
                                        snackbarHostState.showSnackbar(
                                            message = "Failed to update subtasks: ${e.message}",
                                            duration = SnackbarDuration.Long
                                        )
                                    }
                                    // No need to reassign subTasks = subTasks (redundant)
                                }
                            }
                        )
                    }
                }
            }
            if (isSplitting) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = Purple
                )
            }
        }
    }

    if (showSplitDialog) {
        SplitTaskDialog(
            task = task,
            onDismiss = { showSplitDialog = false },
            onSplitSelected = { splitType ->
                showSplitDialog = false
                isSplitting = true
                coroutineScope.launch {
                    try {
                        val newSubTasks = splitTaskLocal(task, splitType)
                        val listType = Types.newParameterizedType(List::class.java, SubTask::class.java)
                        val adapter = moshi.adapter<List<SubTask>>(listType)
                        sharedPrefs.edit().putString(
                            "split_tasks_${task.id}",
                            adapter.toJson(newSubTasks)
                        ).apply()
                        subTasks = newSubTasks
                    } catch (e: Exception) {
                        Log.e("TaskCard", "Failed to split task: ${e.message}", e)
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                "Failed to split task: ${e.message}",
                                duration = SnackbarDuration.Long
                            )
                        }
                    } finally {
                        isSplitting = false
                        expanded = true
                    }
                }
            }
        )
    }

    // Edit Menu Dialog
    if (showEditMenu && onEdit != null) {
        AlertDialog(
            onDismissRequest = { showEditMenu = false },
            title = { Text("Edit Task", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                showEditMenu = false
                                onEdit(task)
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit Task",
                            tint = Purple
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Edit Task", style = MaterialTheme.typography.bodyLarge)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { 
                                showEditMenu = false
                                onDelete()
                            }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = "Delete Task",
                            tint = Error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Task", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showEditMenu = false },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = OnSurface.copy(alpha = 0.6f)
                    )
                ) {
                    Text("Cancel", style = MaterialTheme.typography.bodyMedium)
                }
            },
            containerColor = Surface,
            titleContentColor = OnSurface,
            textContentColor = OnSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubTaskCard(
    subTask: SubTask,
    isDaily: Boolean = false,
    onComplete: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left side: priority dot + text column
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = getPriorityColor(subTask.priority),
                    modifier = Modifier.size(8.dp)
                ) {}

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subTask.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (subTask.completed)
                                OnSurface.copy(alpha = 0.5f)
                            else OnSurface
                        )
                        if (subTask.completed) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Completed",
                                tint = LowPriorityColor,
                                modifier = Modifier
                                    .padding(start = 4.dp)
                                    .size(16.dp)
                            )
                        }
                    }

                    if (subTask.description.isNotBlank()) {
                        Text(
                            text = subTask.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (subTask.completed)
                                OnSurface.copy(alpha = 0.5f)
                            else OnSurface
                        )
                    }

                    val displayTime = try {
                        if (isDaily) {
                            "${subTask.startTime}-${subTask.endTime}"
                        } else {
                            val start = LocalDateTime.parse(
                                subTask.startTime,
                                DateTimeFormatter.ISO_LOCAL_DATE_TIME
                            ).toLocalTime()
                            val end = LocalDateTime.parse(
                                subTask.endTime,
                                DateTimeFormatter.ISO_LOCAL_DATE_TIME
                            ).toLocalTime()
                            "${start.format(DateTimeFormatter.ofPattern("HH:mm"))} - " +
                                    end.format(DateTimeFormatter.ofPattern("HH:mm"))
                        }
                    } catch (e: Exception) {
                        Log.e(
                            "SubTaskCard",
                            "Failed to format subtask times: ${subTask.startTime}-${subTask.endTime}, Error: ${e.message}"
                        )
                        "${subTask.startTime}-${subTask.endTime}"
                    }

                    Text(
                        text = displayTime,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Right side: checkbox
            Checkbox(
                checked = subTask.completed,
                onCheckedChange = { onComplete(it) },
                enabled = !subTask.completed,
                colors = CheckboxDefaults.colors(
                    checkedColor = Purple,
                    uncheckedColor = OnSurface.copy(alpha = 0.6f)
                )
            )
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitTaskDialog(
    task: Task,
    onDismiss: () -> Unit,
    onSplitSelected: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split Task", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSplitSelected("easy") }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CallSplit,
                        contentDescription = "Easy Split",
                        tint = Purple
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Easy Split (2-3 subtasks)", style = MaterialTheme.typography.bodyLarge)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSplitSelected("medium") }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CallSplit,
                        contentDescription = "Medium Split",
                        tint = Secondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Medium Split (4-5 subtasks)", style = MaterialTheme.typography.bodyLarge)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSplitSelected("hard") }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.CallSplit,
                        contentDescription = "Hard Split",
                        tint = Error
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Hard Split (5-6 subtasks)", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = OnSurface.copy(alpha = 0.6f)
                )
            ) {
                Text("Cancel", style = MaterialTheme.typography.bodyMedium)
            }
        },
        containerColor = Surface,
        titleContentColor = OnSurface,
        textContentColor = OnSurface
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDialog(
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (Task) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isDaily by remember { mutableStateOf(false) }
    var priority by remember { mutableStateOf(1) }
    var startTime by remember { mutableStateOf(LocalTime.of(8, 0)) }
    var endTime by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var date by remember { mutableStateOf(defaultDate) }
    var dateInput by remember { mutableStateOf(defaultDate.format(DateTimeFormatter.ISO_LOCAL_DATE)) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = defaultDate.atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
    )

    LaunchedEffect(showDatePicker) {
        Log.d("TaskDialog", "showDatePicker changed to: $showDatePicker")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Task", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface,
                        focusedLabelColor = Purple,
                        unfocusedLabelColor = OnSurface.copy(alpha = 0.6f)
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface,
                        focusedLabelColor = Purple,
                        unfocusedLabelColor = OnSurface.copy(alpha = 0.6f)
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isDaily,
                        onCheckedChange = { isDaily = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = Purple,
                            uncheckedColor = OnSurface.copy(alpha = 0.6f)
                        )
                    )
                    Text("Daily Task", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (!isDaily) {
                    TextField(
                        value = date.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                        onValueChange = { newValue ->
                            try {
                                val parsedDate = LocalDate.parse(newValue, DateTimeFormatter.ofPattern("MMM dd, yyyy"))
                                dateInput = parsedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                                if (parsedDate >= LocalDate.now()) {
                                    date = parsedDate
                                    error = null
                                } else {
                                    error = "Cannot select past dates"
                                }
                            } catch (e: DateTimeParseException) {
                                error = "Invalid date format (use MMM dd, yyyy, e.g., Oct 06, 2025)"
                                dateInput = newValue
                            }
                        },
                        label = { Text("Date (MMM dd, yyyy)", style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(Unit) {
                                detectTapGestures {
                                    Log.d("TaskDialog", "Date TextField clicked")
                                    showDatePicker = true
                                }
                            },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    Log.d("TaskDialog", "Calendar icon clicked")
                                    showDatePicker = true
                                }
                            ) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    contentDescription = "Select Date",
                                    tint = Purple
                                )
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Surface,
                            unfocusedContainerColor = Surface,
                            focusedTextColor = OnSurface,
                            unfocusedTextColor = OnSurface,
                            focusedLabelColor = Purple,
                            unfocusedLabelColor = OnSurface.copy(alpha = 0.6f)
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                TextField(
                    value = startTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    onValueChange = { /* Read-only, handled by picker */ },
                    label = { Text("Start Time", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStartTimePicker = true },
                    enabled = false,
                    trailingIcon = {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = "Select Start Time",
                            tint = Purple
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        disabledContainerColor = Surface,
                        disabledTextColor = OnSurface,
                        disabledLabelColor = OnSurface.copy(alpha = 0.6f),
                        disabledTrailingIconColor = Purple
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = endTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    onValueChange = { /* Read-only, handled by picker */ },
                    label = { Text("End Time", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEndTimePicker = true },
                    enabled = false,
                    trailingIcon = {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = "Select End Time",
                            tint = Purple
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        disabledContainerColor = Surface,
                        disabledTextColor = OnSurface,
                        disabledLabelColor = OnSurface.copy(alpha = 0.6f),
                        disabledTrailingIconColor = Purple
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Priority: $priority",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurface
                )
                Slider(
                    value = priority.toFloat(),
                    onValueChange = { priority = it.toInt() },
                    valueRange = 1f..10f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isDaily,
                    colors = SliderDefaults.colors(
                        thumbColor = getPriorityColor(priority),
                        activeTrackColor = getPriorityColor(priority),
                        inactiveTrackColor = OnSurface.copy(alpha = 0.3f)
                    )
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Title is required",
                                duration = SnackbarDuration.Short
                            )
                        }
                        return@Button
                    }
                    if (endTime.isBefore(startTime)) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "End time must be after start time",
                                duration = SnackbarDuration.Short
                            )
                        }
                        return@Button
                    }
                    if (!isDaily && date < LocalDate.now()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Cannot select past dates",
                                duration = SnackbarDuration.Short
                            )
                        }
                        return@Button
                    }
                    val start = if (isDaily) {
                        startTime.format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else {
                        date.atTime(startTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    }
                    val end = if (isDaily) {
                        endTime.format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else {
                        date.atTime(endTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    }
                    onSave(
                        Task(
                            title = title,
                            description = description,
                            isDaily = isDaily,
                            priority = if (isDaily) 1 else priority,
                            startTime = start,
                            endTime = end,
                            completed = false,
                            completedDates = emptyList()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Purple,
                    contentColor = Color.White
                )
            ) {
                Text("Save", style = MaterialTheme.typography.bodyMedium)
            }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OnSurface.copy(alpha = 0.1f),
                    contentColor = OnSurface
                )
            ) {
                Text("Cancel", style = MaterialTheme.typography.bodyMedium)
            }
        },
        containerColor = Surface,
        titleContentColor = OnSurface,
        textContentColor = OnSurface
    )

    if (showDatePicker) {
        TaskDatePickerDialog(
            onDismiss = {
                Log.d("TaskDialog", "DatePickerDialog dismissed")
                showDatePicker = false
            },
            onDateSelected = { selectedDate ->
                Log.d("TaskDialog", "Date selected: $selectedDate")
                if (selectedDate >= LocalDate.now()) {
                    date = selectedDate
                    dateInput = selectedDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
                    showDatePicker = false
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = "Cannot select past dates",
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            }
        )
    }

    if (showStartTimePicker) {
        TimePickerDialog(
            initialTime = startTime,
            onDismiss = { showStartTimePicker = false },
            onConfirm = { selectedTime ->
                startTime = selectedTime
                showStartTimePicker = false
            }
        )
    }

    if (showEndTimePicker) {
        TimePickerDialog(
            initialTime = endTime,
            onDismiss = { showEndTimePicker = false },
            onConfirm = { selectedTime ->
                endTime = selectedTime
                showEndTimePicker = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Time", style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = Surface,
                        selectorColor = Purple,
                        containerColor = Surface,
                        periodSelectorBorderColor = Purple,
                        clockDialSelectedContentColor = Color.White,
                        clockDialUnselectedContentColor = OnSurface,
                        timeSelectorSelectedContainerColor = Purple,
                        timeSelectorUnselectedContainerColor = OnSurface.copy(alpha = 0.1f),
                        timeSelectorSelectedContentColor = Color.White,
                        timeSelectorUnselectedContentColor = OnSurface
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(LocalTime.of(timePickerState.hour, timePickerState.minute))
                }
            ) {
                Text("SELECT", style = MaterialTheme.typography.labelLarge, color = Purple)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", style = MaterialTheme.typography.labelLarge, color = OnSurface)
            }
        },
        containerColor = Surface,
        titleContentColor = OnSurface,
        textContentColor = OnSurface
    )
}

@Composable
fun NumberPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        IconButton(
            onClick = { if (value < range.last) onValueChange(value + 1) },
            enabled = value < range.last
        ) {
            Icon(Icons.Default.ArrowDropUp, contentDescription = "Increase", tint = Purple)
        }
        Text(
            text = value.toString().padStart(2, '0'),
            style = MaterialTheme.typography.bodyLarge,
            color = OnSurface
        )
        IconButton(
            onClick = { if (value > range.first) onValueChange(value - 1) },
            enabled = value > range.first
        ) {
            Icon(Icons.Default.ArrowDropDown, contentDescription = "Decrease", tint = Purple)
        }
    }
}

suspend fun splitTaskLocal(
    task: Task,
    splitType: String
): List<SubTask> {
    val numSubTasks = when (splitType) {
        "easy" -> (2..3).random()
        "medium" -> (4..5).random()
        "hard" -> (5..6).random()
        else -> 2
    }
    val result = splitTaskWithAPI(task, splitType, numSubTasks)
    Log.d("Ai result", result.toString())
    return result.getOrElse { exception ->
        Log.e("API Fallback", "API call failed, using local split: ${exception.message}")
        val startDateTime = if (task.isDaily) LocalDateTime.of(LocalDate.now(), LocalTime.parse(task.startTime))
        else parseDateTimeSafely(task.startTime.toString()) ?: LocalDateTime.now()
        val endDateTime = if (task.isDaily) LocalDateTime.of(LocalDate.now(), LocalTime.parse(task.endTime))
        else parseDateTimeSafely(task.endTime.toString()) ?: startDateTime.plusHours(1)
        val durationMinutes = java.time.Duration.between(startDateTime, endDateTime).toMinutes()
        val subTaskDuration = durationMinutes / numSubTasks

        List(numSubTasks) { index ->
            val subStart = startDateTime.plusMinutes((index * subTaskDuration))
            val subEnd = subStart.plusMinutes(subTaskDuration)
            SubTask(
                title = "${task.title} (Part ${index + 1})",
                description = if (task.description.isNotBlank()) "${task.description} (Part ${index + 1})" else "",
                startTime = if (task.isDaily) subStart.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) else subStart.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                endTime = if (task.isDaily) subEnd.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")) else subEnd.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME),
                priority = task.priority
            )
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTaskDialog(
    task: Task,
    onDismiss: () -> Unit,
    onSave: (Task) -> Unit
) {
    var title by remember { mutableStateOf(task.title) }
    var description by remember { mutableStateOf(task.description) }
    var isDaily by remember { mutableStateOf(task.isDaily) }
    var priority by remember { mutableStateOf(task.priority) }
    var startTime by remember { 
        mutableStateOf(
            if (task.isDaily) LocalTime.parse(task.startTime) 
            else parseDateTimeSafely(task.startTime ?: "")?.toLocalTime() ?: LocalTime.of(8, 0)
        ) 
    }
    var endTime by remember { 
        mutableStateOf(
            if (task.isDaily) LocalTime.parse(task.endTime) 
            else parseDateTimeSafely(task.endTime ?: "")?.toLocalTime() ?: LocalTime.of(9, 0)
        ) 
    }
    var date by remember { 
        mutableStateOf(
            if (task.isDaily) LocalDate.now() 
            else parseDateTimeSafely(task.startTime ?: "")?.toLocalDate() ?: LocalDate.now()
        ) 
    }
    var error by remember { mutableStateOf<String?>(null) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Task", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                SnackbarHost(hostState = snackbarHostState)
                TextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface,
                        focusedLabelColor = Purple,
                        unfocusedLabelColor = OnSurface.copy(alpha = 0.6f)
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Surface,
                        unfocusedContainerColor = Surface,
                        focusedTextColor = OnSurface,
                        unfocusedTextColor = OnSurface,
                        focusedLabelColor = Purple,
                        unfocusedLabelColor = OnSurface.copy(alpha = 0.6f)
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Checkbox(
                        checked = isDaily,
                        onCheckedChange = { isDaily = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = Purple,
                            uncheckedColor = OnSurface.copy(alpha = 0.6f)
                        )
                    )
                    Text("Daily Task", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (!isDaily) {
                    TextField(
                        value = date.format(DateTimeFormatter.ofPattern("MMM dd, yyyy")),
                        onValueChange = { },
                        label = { Text("Date", style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker = true },
                        enabled = false,
                        trailingIcon = {
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(
                                    Icons.Default.CalendarToday,
                                    contentDescription = "Select Date",
                                    tint = Purple
                                )
                            }
                        },
                        colors = TextFieldDefaults.colors(
                            disabledContainerColor = Surface,
                            disabledTextColor = OnSurface,
                            disabledLabelColor = OnSurface.copy(alpha = 0.6f),
                            disabledTrailingIconColor = Purple
                        ),
                        textStyle = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                TextField(
                    value = startTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    onValueChange = { },
                    label = { Text("Start Time", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showStartTimePicker = true },
                    enabled = false,
                    trailingIcon = {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = "Select Start Time",
                            tint = Purple
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        disabledContainerColor = Surface,
                        disabledTextColor = OnSurface,
                        disabledLabelColor = OnSurface.copy(alpha = 0.6f),
                        disabledTrailingIconColor = Purple
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                TextField(
                    value = endTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                    onValueChange = { },
                    label = { Text("End Time", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEndTimePicker = true },
                    enabled = false,
                    trailingIcon = {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = "Select End Time",
                            tint = Purple
                        )
                    },
                    colors = TextFieldDefaults.colors(
                        disabledContainerColor = Surface,
                        disabledTextColor = OnSurface,
                        disabledLabelColor = OnSurface.copy(alpha = 0.6f),
                        disabledTrailingIconColor = Purple
                    ),
                    textStyle = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Priority: $priority",
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnSurface
                )
                Slider(
                    value = priority.toFloat(),
                    onValueChange = { priority = it.toInt() },
                    valueRange = 1f..10f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = getPriorityColor(priority),
                        activeTrackColor = getPriorityColor(priority),
                        inactiveTrackColor = OnSurface.copy(alpha = 0.3f)
                    )
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "Title is required",
                                duration = SnackbarDuration.Short
                            )
                        }
                        return@Button
                    }
                    if (endTime.isBefore(startTime)) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = "End time must be after start time",
                                duration = SnackbarDuration.Short
                            )
                        }
                        return@Button
                    }
                    val start = if (isDaily) {
                        startTime.format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else {
                        date.atTime(startTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    }
                    val end = if (isDaily) {
                        endTime.format(DateTimeFormatter.ofPattern("HH:mm"))
                    } else {
                        date.atTime(endTime).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    }
                    onSave(
                        task.copy(
                            title = title,
                            description = description,
                            isDaily = isDaily,
                            priority = if (isDaily) 1 else priority,
                            startTime = start,
                            endTime = end
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Purple,
                    contentColor = Color.White
                )
            ) {
                Text("Save", style = MaterialTheme.typography.bodyMedium)
            }
        },
        dismissButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = OnSurface.copy(alpha = 0.1f),
                    contentColor = OnSurface
                )
            ) {
                Text("Cancel", style = MaterialTheme.typography.bodyMedium)
            }
        },
        containerColor = Surface,
        titleContentColor = OnSurface,
        textContentColor = OnSurface
    )

    if (showDatePicker) {
        TaskDatePickerDialog(
            onDismiss = { showDatePicker = false },
            onDateSelected = { selectedDate ->
                if (selectedDate >= LocalDate.now()) {
                    date = selectedDate
                    showDatePicker = false
                } else {
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(
                            message = "Cannot select past dates",
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            }
        )
    }

    if (showStartTimePicker) {
        TimePickerDialog(
            initialTime = startTime,
            onDismiss = { showStartTimePicker = false },
            onConfirm = { selectedTime ->
                startTime = selectedTime
                showStartTimePicker = false
            }
        )
    }

    if (showEndTimePicker) {
        TimePickerDialog(
            initialTime = endTime,
            onDismiss = { showEndTimePicker = false },
            onConfirm = { selectedTime ->
                endTime = selectedTime
                showEndTimePicker = false
            }
        )
    }
}

@Composable
fun TaskDatePickerDialog(
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit
) {
    val calendarState = rememberCalendarState()
    var lastClickTime by remember { mutableStateOf(0L) }
    var lastClickedDate by remember { mutableStateOf<LocalDate?>(null) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { 
            Text(
                "Select Date (Double-click to select)", 
                style = MaterialTheme.typography.titleMedium
            ) 
        },
        text = {
            Column {
                Calendar(
                    calendarState = calendarState,
                    monthHeader = { monthState ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { 
                                monthState.currentMonth = monthState.currentMonth.minusMonths(1) 
                            }) {
                                Icon(
                                    Icons.Default.ArrowBack,
                                    contentDescription = "Previous Month",
                                    tint = Purple
                                )
                            }
                            Text(
                                text = monthState.currentMonth.month.getDisplayName(
                                    java.time.format.TextStyle.FULL,
                                    java.util.Locale.getDefault()
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                            IconButton(onClick = { 
                                monthState.currentMonth = monthState.currentMonth.plusMonths(1) 
                            }) {
                                Icon(
                                    Icons.Default.ArrowForward,
                                    contentDescription = "Next Month",
                                    tint = Purple
                                )
                            }
                        }
                    },
                    dayContent = { day ->
                        val isPastDate = day.date < LocalDate.now()
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .padding(2.dp)
                                .clickable(enabled = !isPastDate) {
                                    val currentTime = System.currentTimeMillis()
                                    if (lastClickedDate == day.date && 
                                        currentTime - lastClickTime < 500) {
                                        // Double click detected
                                        onDateSelected(day.date)
                                    } else {
                                        // Single click
                                        lastClickedDate = day.date
                                        lastClickTime = currentTime
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day.date.dayOfMonth.toString(),
                                color = if (isPastDate) 
                                    OnSurface.copy(alpha = 0.3f) 
                                else if (day.date == LocalDate.now())
                                    Purple
                                else 
                                    OnSurface
                            )
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { 
                Text("CLOSE", style = MaterialTheme.typography.labelLarge, color = OnSurface) 
            }
        }
    )
}
