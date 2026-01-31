package com.example.neuropal.social

import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.neuropal.models.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.Instant

@Composable
fun CommunityTasksScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var dailyTasks by remember { mutableStateOf<List<CommunityTask>>(emptyList()) }
    var completedTasks by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isLoading by remember { mutableStateOf(true) }
    var totalCommunityXP by remember { mutableStateOf(0) }
    
    val userId = auth.currentUser?.uid ?: return
    val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            // Load today's community tasks
            loadDailyCommunityTasks(db, today) { tasks ->
                dailyTasks = tasks
            }
            
            // Load user's completed tasks for today
            loadCompletedCommunityTasks(db, userId, today) { completed ->
                completedTasks = completed
            }
            
            // Load user's total community XP
            loadUserCommunityXP(db, userId) { xp ->
                totalCommunityXP = xp
            }
            
            isLoading = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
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
                    Column {
                        Text(
                            text = "Community Tasks",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Daily challenges for everyone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                        )
                    }
                    
                    Column(
                        horizontalAlignment = Alignment.End
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Groups,
                                contentDescription = "Community XP",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "$totalCommunityXP XP",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Text(
                            text = "Community earned",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))

        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "Today's Challenges",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Complete these tasks to earn bonus XP and contribute to the community!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                
                items(dailyTasks) { task ->
                    CommunityTaskCard(
                        task = task,
                        isCompleted = completedTasks.contains(task.id),
                        onComplete = { taskToComplete ->
                            coroutineScope.launch {
                                // Check if already completed before attempting
                                if (!completedTasks.contains(taskToComplete.id)) {
                                    completeCommunityTask(
                                        db = db,
                                        userId = userId,
                                        task = taskToComplete
                                    )
                                    
                                    // Update local task completion count
                                    dailyTasks = dailyTasks.map { task ->
                                        if (task.id == taskToComplete.id) {
                                            task.copy(completionCount = task.completionCount + 1)
                                        } else {
                                            task
                                        }
                                    }
                                    
                                    // Reload completed tasks to get fresh state from database
                                    loadCompletedCommunityTasks(db, userId, today) { completed ->
                                        completedTasks = completed
                                    }
                                    
                                    // Reload total XP
                                    loadUserCommunityXP(db, userId) { xp ->
                                        totalCommunityXP = xp
                                    }
                                }
                            }
                        }
                    )
                }
                
                item {
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Info",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "New challenges appear daily!",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Complete community tasks to earn bonus XP and build healthy habits with others.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CommunityTaskCard(
    task: CommunityTask,
    isCompleted: Boolean,
    onComplete: (CommunityTask) -> Unit
) {
    var showCompletionDialog by remember { mutableStateOf(false) }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCompleted) 
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
            else 
                MaterialTheme.colorScheme.surface
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Difficulty indicator
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(getDifficultyColor(task.difficulty))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = task.difficulty.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        
                        Spacer(modifier = Modifier.width(8.dp))
                        
                        Text(
                            text = task.category,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Time",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = task.timeEstimate,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "XP",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "+${task.xpReward} XP",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Icon(
                            imageVector = Icons.Default.People,
                            contentDescription = "Completions",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${task.completionCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
                
                // Complete button
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(32.dp)
                    )
                } else {
                    Button(
                        onClick = { showCompletionDialog = true },
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Complete")
                    }
                }
            }
        }
    }
    
    // Completion confirmation dialog
    if (showCompletionDialog) {
        AlertDialog(
            onDismissRequest = { showCompletionDialog = false },
            title = { Text("Complete Task") },
            text = { 
                Text("Have you completed \"${task.title}\"? You'll earn ${task.xpReward} XP!")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onComplete(task)
                        showCompletionDialog = false
                    }
                ) {
                    Text("Yes, Complete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCompletionDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun getDifficultyColor(difficulty: TaskDifficulty): Color {
    return when (difficulty) {
        TaskDifficulty.EASY -> Color(0xFF4CAF50)
        TaskDifficulty.MEDIUM -> Color(0xFFFF9800)
        TaskDifficulty.HARD -> Color(0xFFF44336)
    }
}

// Data loading and saving functions
private suspend fun loadDailyCommunityTasks(
    db: FirebaseFirestore,
    date: String,
    onResult: (List<CommunityTask>) -> Unit
) {
    try {
        // Check if daily tasks are already selected for today
        val dailyTasksDoc = db.collection("community")
            .document("daily_tasks")
            .collection("dates")
            .document(date)
            .get().await()
        
        val selectedTaskIds = if (dailyTasksDoc.exists()) {
            val dailyTasks = DailyCommunityTasks.fromFirestore(dailyTasksDoc.data ?: emptyMap())
            dailyTasks.selectedTasks
        } else {
            // Select 2 random tasks for today
            val allTasks = CommunityTask.getHardcodedTasks()
            val selectedTasks = allTasks.shuffled().take(2)
            val taskIds = selectedTasks.map { it.id }
            
            // Save the selection
            val dailyTasksData = DailyCommunityTasks(
                date = date,
                selectedTasks = taskIds,
                lastUpdated = System.currentTimeMillis().toString()
            )
            
            db.collection("community")
                .document("daily_tasks")
                .collection("dates")
                .document(date)
                .set(dailyTasksData.toFirestore()).await()
            
            taskIds
        }
        
        // Get the actual task objects
        val allTasks = CommunityTask.getHardcodedTasks()
        val dailyTasks = allTasks.filter { it.id in selectedTaskIds }
        
        onResult(dailyTasks)
    } catch (e: Exception) {
        // Fallback to 2 random tasks
        val allTasks = CommunityTask.getHardcodedTasks()
        onResult(allTasks.shuffled().take(2))
    }
}

private suspend fun loadCompletedCommunityTasks(
    db: FirebaseFirestore,
    userId: String,
    date: String,
    onResult: (Set<String>) -> Unit
) {
    try {
        // Use a simpler approach - get all completions and filter by date locally
        val completionsQuery = db.collection("users").document(userId)
            .collection("community_completions")
            .get().await()
        
        val completedTaskIds = completionsQuery.documents.mapNotNull { doc ->
            val taskId = doc.getString("taskId")
            val completedAt = doc.getString("completedAt")
            
            // Check if completion is from today
            if (taskId != null && completedAt != null && completedAt.startsWith(date)) {
                taskId
            } else {
                null
            }
        }.toSet()
        
        onResult(completedTaskIds)
    } catch (e: Exception) {
        onResult(emptySet())
    }
}

private suspend fun loadUserCommunityXP(
    db: FirebaseFirestore,
    userId: String,
    onResult: (Int) -> Unit
) {
    try {
        val completionsQuery = db.collection("users").document(userId)
            .collection("community_completions")
            .get().await()
        
        val totalXP = completionsQuery.documents.sumOf { doc ->
            (doc.getLong("xpEarned") ?: 0).toInt()
        }
        
        onResult(totalXP)
    } catch (e: Exception) {
        onResult(0)
    }
}

private suspend fun completeCommunityTask(
    db: FirebaseFirestore,
    userId: String,
    task: CommunityTask
) {
    try {
        // Use a simpler approach - get all completions and check locally
        val today = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        
        val existingCompletions = db.collection("users").document(userId)
            .collection("community_completions")
            .get().await()
        
        // Check if task is already completed today
        val alreadyCompleted = existingCompletions.documents.any { doc ->
            val taskId = doc.getString("taskId")
            val completedAt = doc.getString("completedAt")
            taskId == task.id && completedAt != null && completedAt.startsWith(today)
        }
        
        if (alreadyCompleted) {
            // Task already completed today, don't allow duplicate
            return
        }
        
        val completion = CommunityTaskCompletion(
            userId = userId,
            taskId = task.id,
            completedAt = java.time.Instant.now().toString(),
            xpEarned = task.xpReward
        )
        
        // Save completion
        db.collection("users").document(userId)
            .collection("community_completions")
            .add(completion.toFirestore()).await()
        
        // Update user's total XP and progress
        updateUserProgressWithCommunityXP(db, userId, task.xpReward)
        
        // Update task completion count
        db.collection("community")
            .document("tasks")
            .collection("all")
            .document(task.id)
            .update("completionCount", com.google.firebase.firestore.FieldValue.increment(1))
            .await()
        
    } catch (e: Exception) {
        // Handle error
    }
}

private suspend fun updateUserProgressWithCommunityXP(
    db: FirebaseFirestore,
    userId: String,
    xpEarned: Int
) {
    try {
        val progressRef = db.collection("users").document(userId)
            .collection("progress").document("current")
        
        db.runTransaction { transaction ->
            val snapshot = transaction.get(progressRef)
            val currentProgress = if (snapshot.exists()) {
                UserProgress.fromFirestore(userId, snapshot.data ?: emptyMap())
            } else {
                UserProgress(userId = userId)
            }
            
            val newTotalXP = currentProgress.totalXP + xpEarned
            val newLevel = UserProgress.calculateLevel(newTotalXP)
            
            val updatedProgress = currentProgress.copy(
                totalXP = newTotalXP,
                level = newLevel,
                weeklyXP = currentProgress.weeklyXP + xpEarned,
                monthlyXP = currentProgress.monthlyXP + xpEarned
            )
            
            transaction.set(progressRef, updatedProgress.toFirestore())
        }.await()
        
    } catch (e: Exception) {
        // Handle error
    }
}