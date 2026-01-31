package com.example.neuropal

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.*
import java.time.format.DateTimeFormatter

@RequiresApi(Build.VERSION_CODES.O)
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EnhancedDashboardScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onTaskClick: (String, String) -> Unit,
    onPlayGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // User data states
    var userName by remember { mutableStateOf("") }
    var userPoints by remember { mutableStateOf(0) }
    var userLevel by remember { mutableStateOf(1) }
    var pointsToNextLevel by remember { mutableStateOf(1000) }
    var userAvatar by remember { mutableStateOf("🧒") }
    
    // Task data states
    var tasks by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var completions by remember { mutableStateOf<List<Map<String, Any>>?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }
    
    // Dialog states for overdue task completion
    var showOverdueDialog by remember { mutableStateOf(false) }
    var selectedOverdueTask by remember { mutableStateOf<Map<String, Any>?>(null) }
    var conceptCode by remember { mutableStateOf("") }
    var isVerifyingCode by remember { mutableStateOf(false) }
    
    // Lottie animations
    val taskComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.task_animation))
    val breakComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.break_animation))
    val completedComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.completed_animation))
    val noTasksComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.no_tasks_animation))
    
    // Load user data and tasks
    fun loadData() {
        coroutineScope.launch {
            val userId = auth.currentUser?.uid ?: return@launch
            try {
                // Load user profile
                val userDoc = db.collection("users").document(userId).get().await()
                if (userDoc.exists()) {
                    userName = userDoc.getString("name") ?: "Child"
                    userPoints = userDoc.getLong("points")?.toInt() ?: 0
                    userLevel = calculateLevel(userPoints)
                    pointsToNextLevel = calculatePointsToNextLevel(userPoints)
                    userAvatar = userDoc.getString("avatar") ?: "child.png"
                    
                    val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                    if (concepts.isNotEmpty()) {
                        loadTasksAndCompletions(auth, db, concepts) { taskList, completionList, error ->
                            tasks = taskList
                            completions = completionList
                            isLoading = false
                            error?.let {
                                Log.e("EnhancedDashboard", "Task load error: $it")
                            }
                        }
                    } else {
                        tasks = emptyList()
                        completions = emptyList()
                        isLoading = false
                    }
                }
            } catch (e: Exception) {
                Log.e("EnhancedDashboard", "Error loading data: ${e.message}")
                isLoading = false
            }
        }
    }
    
    // Update timer every second
    LaunchedEffect(Unit) {
        loadData()
        while (true) {
            kotlinx.coroutines.delay(1000)
            currentTime = LocalTime.now()
        }
    }
    
    // Filter and sort today's tasks
    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
    val todaysTasks = tasks?.filter { task ->
        val repetition = task["repetition"] as? String ?: "none"
        val customDates = task["custom_dates"] as? List<String> ?: emptyList()
        repetition == "daily" || today in customDates
    }?.sortedBy { 
        it["start_time"]?.toString()?.let { LocalTime.parse(it) } ?: LocalTime.MAX 
    } ?: emptyList()
    
    // Find current task index with better logic
    val currentTaskIndex = todaysTasks.indexOfFirst { task ->
        val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
        val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
        val isActive = startTime != null && endTime != null &&
                currentTime in startTime..endTime &&
                (completions?.none { completion ->
                    completion["taskId"] == task["taskId"] && 
                    completion["status"] == "done" &&
                    completion["completed_at"]?.toString()?.startsWith(today) == true
                } ?: true)
        isActive
    }
    
    // If no current task, find next upcoming task
    val nextTaskIndex = if (currentTaskIndex == -1) {
        todaysTasks.indexOfFirst { task ->
            val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
            val isUpcoming = startTime != null && currentTime < startTime &&
                    (completions?.none { completion ->
                        completion["taskId"] == task["taskId"] && 
                        completion["status"] == "done" &&
                        completion["completed_at"]?.toString()?.startsWith(today) == true
                    } ?: true)
            isUpcoming
        }
    } else -1
    
    // If no current or next task, find the last task of the day
    val lastTaskIndex = if (currentTaskIndex == -1 && nextTaskIndex == -1) {
        todaysTasks.size - 1
    } else -1
    
    // Determine which task to show first
    val initialPage = when {
        currentTaskIndex != -1 -> currentTaskIndex
        nextTaskIndex != -1 -> nextTaskIndex
        lastTaskIndex != -1 -> lastTaskIndex
        else -> 0
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFFFF3E0))
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color(0xFF2196F3))
            }
        } else {
            // Header with avatar and greeting
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(Color(0xFF2196F3).copy(alpha = 0.1f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (userAvatar == "child.png" || userAvatar.contains(".png")) {
                        // Use image avatar
                        Image(
                            painter = painterResource(id = R.drawable.child),
                            contentDescription = "Child Avatar",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        // Use emoji avatar (fallback for existing users)
                        Text(
                            text = userAvatar.ifEmpty { "🧒" },
                            fontSize = 32.sp
                        )
                    }
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column {
                    Text(
                        text = "Hello $userName!",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF333333)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🏆",
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Level $userLevel: Champion",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF666666)
                        )
                    }
                }
            }
            
            // Points and Progress Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                )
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
                            text = "🏆",
                            fontSize = 32.sp
                        )
                        Column(
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "Level $userLevel: Champion",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$userPoints Points",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2196F3)
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Progress bar
                    val progress = (userPoints % 1000) / 1000f
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF2196F3),
                        trackColor = Color(0xFF2196F3).copy(alpha = 0.2f)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "$pointsToNextLevel points to go for next level",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF666666)
                    )
                }
            }
            
            // Tasks Section
            if (todaysTasks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "📋 Assigned Tasks (${todaysTasks.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF333333)
                    )
                    
                    // Task status indicator
                    val statusText = when {
                        currentTaskIndex != -1 -> "🔴 Current Task"
                        nextTaskIndex != -1 -> "⏰ Next Task"
                        lastTaskIndex != -1 -> "📝 Last Task"
                        else -> ""
                    }
                    
                    if (statusText.isNotEmpty()) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                currentTaskIndex != -1 -> Color(0xFFF44336)
                                nextTaskIndex != -1 -> Color(0xFF2196F3)
                                else -> Color(0xFF666666)
                            }
                        )
                    }
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Horizontal Pager for tasks
                val pagerState = rememberPagerState(
                    initialPage = initialPage,
                    pageCount = { todaysTasks.size }
                )
                
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxWidth()
                ) { page ->
                    EnhancedTaskCard(
                        task = todaysTasks[page],
                        currentTime = currentTime,
                        today = today,
                        completions = completions,
                        onTaskClick = onTaskClick,
                        onOverdueTaskClick = { task ->
                            selectedOverdueTask = task
                            showOverdueDialog = true
                        },
                        taskComposition = taskComposition,
                        breakComposition = breakComposition,
                        completedComposition = completedComposition
                    )
                }
                
                // Swipe hint with better context
                if (todaysTasks.size > 1) {
                    val hintText = when {
                        currentTaskIndex != -1 -> "← Swipe to see other tasks (showing current) →"
                        nextTaskIndex != -1 -> "← Swipe to see other tasks (showing next) →"
                        lastTaskIndex != -1 -> "← Swipe to see other tasks (showing last) →"
                        else -> "← Swipe to see other tasks →"
                    }
                    
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF666666),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            } else {
                // No tasks today
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color.White
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        LottieAnimation(
                            composition = noTasksComposition,
                            iterations = LottieConstants.IterateForever,
                            modifier = Modifier.size(120.dp)
                        )
                        Text(
                            text = "No tasks today!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF333333)
                        )
                        Text(
                            text = "Enjoy your free time!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF666666)
                        )
                    }
                }
            }
        }
    }
    
    // Overdue Task Dialog
    if (showOverdueDialog && selectedOverdueTask != null) {
        AlertDialog(
            onDismissRequest = { 
                showOverdueDialog = false
                selectedOverdueTask = null
                conceptCode = ""
                isVerifyingCode = false
            },
            title = { 
                Text(
                    "Complete Overdue Task",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                ) 
            },
            text = {
                Column {
                    Text(
                        "This task is overdue. Enter the concept code to mark it as completed:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF666666)
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = conceptCode,
                        onValueChange = { conceptCode = it.uppercase() },
                        label = { Text("Concept Code") },
                        placeholder = { Text("Enter code...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2196F3),
                            focusedLabelColor = Color(0xFF2196F3)
                        )
                    )
                    
                    if (isVerifyingCode) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color(0xFF2196F3)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Verifying code...",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF666666)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (conceptCode.isNotBlank() && selectedOverdueTask != null) {
                            isVerifyingCode = true
                            
                            // Verify concept code
                            db.collection("concepts")
                                .document(selectedOverdueTask!!["conceptId"] as String)
                                .get()
                                .addOnSuccessListener { document ->
                                    val storedCode = document.getString("code")
                                    if (storedCode == conceptCode) {
                                        // Code is correct, mark task as completed
                                        val userId = auth.currentUser?.uid ?: return@addOnSuccessListener
                                        val taskId = selectedOverdueTask!!["taskId"] as String
                                        val conceptId = selectedOverdueTask!!["conceptId"] as String
                                        
                                        val completionData = mapOf(
                                            "userId" to userId,
                                            "status" to "done",
                                            "completed_at" to LocalDateTime.now().toString(),
                                            "completion_type" to "late",
                                            "completed_via" to "concept_code"
                                        )
                                        
                                        db.collection("concepts")
                                            .document(conceptId)
                                            .collection("tasks")
                                            .document(taskId)
                                            .collection("completions")
                                            .document(userId)
                                            .set(completionData)
                                            .addOnSuccessListener {
                                                // Award points for late completion
                                                db.collection("users").document(userId).get()
                                                    .addOnSuccessListener { userDoc ->
                                                        val currentPoints = userDoc.getLong("points")?.toInt() ?: 0
                                                        val newPoints = currentPoints + 10 // 10 points for late completion
                                                        
                                                        db.collection("users").document(userId)
                                                            .update("points", newPoints)
                                                            .addOnSuccessListener {
                                                                isVerifyingCode = false
                                                                android.widget.Toast.makeText(context, "Task completed! +10 points", android.widget.Toast.LENGTH_SHORT).show()
                                                                showOverdueDialog = false
                                                                selectedOverdueTask = null
                                                                conceptCode = ""
                                                                loadData()
                                                            }
                                                    }
                                            }
                                            .addOnFailureListener { e ->
                                                isVerifyingCode = false
                                                android.widget.Toast.makeText(context, "Failed to complete task: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                            }
                                    } else {
                                        isVerifyingCode = false
                                        android.widget.Toast.makeText(context, "Invalid concept code", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .addOnFailureListener { e ->
                                    isVerifyingCode = false
                                    android.widget.Toast.makeText(context, "Error verifying code: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    enabled = conceptCode.isNotBlank() && !isVerifyingCode,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF4CAF50)
                    )
                ) {
                    Text("Complete Task")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { 
                        showOverdueDialog = false
                        selectedOverdueTask = null
                        conceptCode = ""
                        isVerifyingCode = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun EnhancedTaskCard(
    task: Map<String, Any>,
    currentTime: LocalTime,
    today: String,
    completions: List<Map<String, Any>>?,
    onTaskClick: (String, String) -> Unit,
    onOverdueTaskClick: (Map<String, Any>) -> Unit,
    taskComposition: com.airbnb.lottie.LottieComposition?,
    breakComposition: com.airbnb.lottie.LottieComposition?,
    completedComposition: com.airbnb.lottie.LottieComposition?
) {
    val startTime = task["start_time"]?.toString()?.let { LocalTime.parse(it) }
    val endTime = task["end_time"]?.toString()?.let { LocalTime.parse(it) }
    val isBreak = task["is_break"] == true
    
    val isCompleted = completions?.any { completion ->
        completion["taskId"] == task["taskId"] && 
        completion["status"] == "done" &&
        completion["completed_at"]?.toString()?.startsWith(today) == true
    } ?: false
    
    val isActive = !isCompleted && startTime != null && endTime != null && 
                   currentTime in startTime..endTime
    
    val isPending = !isCompleted && !isActive && startTime != null && currentTime < startTime
    val isOverdue = !isCompleted && !isActive && endTime != null && currentTime > endTime
    
    // Calculate remaining time
    val remainingTime = when {
        isCompleted -> "Completed"
        isPending && startTime != null -> {
            val minutesUntilStart = java.time.Duration.between(currentTime, startTime).toMinutes()
            when {
                minutesUntilStart > 60 -> "${minutesUntilStart / 60}h ${minutesUntilStart % 60}m until start"
                minutesUntilStart > 0 -> "${minutesUntilStart}m until start"
                else -> "Starting now"
            }
        }
        isActive && endTime != null -> {
            val minutesRemaining = java.time.Duration.between(currentTime, endTime).toMinutes()
            when {
                minutesRemaining > 60 -> "${minutesRemaining / 60}h ${minutesRemaining % 60}m remaining"
                minutesRemaining > 0 -> "${minutesRemaining}m remaining"
                else -> "Time's up!"
            }
        }
        isOverdue && endTime != null -> {
            val minutesOverdue = java.time.Duration.between(endTime, currentTime).toMinutes()
            when {
                minutesOverdue > 60 -> "${minutesOverdue / 60}h ${minutesOverdue % 60}m overdue"
                minutesOverdue > 0 -> "${minutesOverdue}m overdue"
                else -> "Just ended"
            }
        }
        else -> ""
    }
    
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clickable { 
                when {
                    isActive -> onTaskClick(task["conceptId"] as String, task["taskId"] as String)
                    isOverdue -> onOverdueTaskClick(task)
                    else -> { /* Do nothing for pending/completed tasks */ }
                }
            },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isCompleted -> Color(0xFFE8F5E8)
                isActive && isBreak -> Color(0xFFFFF3E0)
                isActive -> Color(0xFFE3F2FD)
                isOverdue -> Color(0xFFFFEBEE)
                isPending -> Color(0xFFF5F5F5)
                else -> Color.White
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Status and time
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${startTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "??:??"} - ${endTime?.format(DateTimeFormatter.ofPattern("HH:mm")) ?: "??:??"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF666666)
                )
                
                when {
                    isCompleted -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Completed",
                                tint = Color(0xFF1B5E20), // Dark green as requested
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1B5E20), // Dark green as requested
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    isActive -> {
                        Text(
                            text = if (isBreak) "Break Time" else "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF2196F3),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    isOverdue -> {
                        Text(
                            text = "Overdue",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFF44336),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    isPending -> {
                        Text(
                            text = "Upcoming",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF666666),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Animation - different animations for different states
            val animationToUse = when {
                isCompleted -> completedComposition
                isOverdue -> taskComposition // Use task animation with red tint for overdue
                isBreak -> breakComposition
                else -> taskComposition
            }
            
            LottieAnimation(
                composition = animationToUse,
                iterations = if (isCompleted) 1 else LottieConstants.IterateForever,
                modifier = Modifier.size(120.dp)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Task title and description
            Text(
                text = task["title"] as? String ?: "Task",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = Color(0xFF333333)
            )
            
            if (task["description"]?.toString()?.isNotBlank() == true) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = task["description"] as String,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = Color(0xFF666666)
                )
            }
            
            // Remaining time display
            if (remainingTime.isNotBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = remainingTime,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = when {
                        isCompleted -> Color(0xFF1B5E20)
                        isActive -> Color(0xFF2196F3)
                        isOverdue -> Color(0xFFF44336)
                        isPending -> Color(0xFF666666)
                        else -> Color(0xFF666666)
                    }
                )
            }
            
            // Auto-start message for active tasks
            if (isActive && !isCompleted) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (isBreak) "Break time! Relax and recharge" else "Task is now active - tap to view details",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = Color(0xFF666666),
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                )
            }
            
            // Overdue message
            if (isOverdue && !isCompleted) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Task is overdue - tap to enter concept code",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = Color(0xFFF44336),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// Helper functions
fun calculateLevel(points: Int): Int {
    return (points / 1000) + 1
}

fun calculatePointsToNextLevel(points: Int): Int {
    val currentLevelPoints = (points / 1000) * 1000
    val nextLevelPoints = currentLevelPoints + 1000
    return nextLevelPoints - points
}