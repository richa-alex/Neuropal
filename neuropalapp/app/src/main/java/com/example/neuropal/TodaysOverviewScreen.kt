package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.time.*
import java.time.format.DateTimeFormatter

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun TodaysOverviewScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // User data states
    var userName by remember { mutableStateOf("") }
    var userPoints by remember { mutableStateOf(0) }
    var userLevel by remember { mutableStateOf(1) }
    var isLoading by remember { mutableStateOf(true) }
    
    // Today's performance data
    var todaysScore by remember { mutableStateOf(0) }
    var completedTasks by remember { mutableStateOf(0) }
    var totalTasks by remember { mutableStateOf(0) }
    var fastCompletions by remember { mutableStateOf(0) }
    var onTimeCompletions by remember { mutableStateOf(0) }
    var lateCompletions by remember { mutableStateOf(0) }
    var unlockedTrophy by remember { mutableStateOf<String?>(null) }
    var classRanking by remember { mutableStateOf(0) }
    var totalClassmates by remember { mutableStateOf(0) }
    var pointsEarnedToday by remember { mutableStateOf(0) }
    
    // Load data
    LaunchedEffect(Unit) {
        val userId = auth.currentUser?.uid ?: return@LaunchedEffect
        coroutineScope.launch {
            try {
                // Load user data
                val userDoc = db.collection("users").document(userId).get().await()
                if (userDoc.exists()) {
                    userName = userDoc.getString("name") ?: "Child"
                    userPoints = userDoc.getLong("points")?.toInt() ?: 0
                    userLevel = calculateLevel(userPoints)
                    
                    val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                    
                    if (concepts.isNotEmpty()) {
                        // Load today's performance
                        loadTodaysPerformance(auth, db, concepts) { performance ->
                            todaysScore = performance.score
                            completedTasks = performance.completedTasks
                            totalTasks = performance.totalTasks
                            fastCompletions = performance.fastCompletions
                            onTimeCompletions = performance.onTimeCompletions
                            lateCompletions = performance.lateCompletions
                            pointsEarnedToday = performance.pointsEarnedToday
                            unlockedTrophy = performance.unlockedTrophy
                            
                            // Load class ranking
                            coroutineScope.launch {
                                loadClassRanking(db, concepts, userId) { ranking ->
                                    classRanking = ranking.position
                                    totalClassmates = ranking.total
                                    isLoading = false
                                }
                            }
                        }
                    } else {
                        isLoading = false
                    }
                }
            } catch (e: Exception) {
                isLoading = false
            }
        }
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
            // Header
            Text(
                text = "📊 Today's Overview",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF333333),
                modifier = Modifier.padding(bottom = 24.dp)
            )
            
            // Score Card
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
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "🎯",
                        fontSize = 48.sp
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = "Today's Score",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFF666666)
                    )
                    
                    Text(
                        text = "$todaysScore",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2196F3),
                        fontSize = 48.sp
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "+$pointsEarnedToday points earned today",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF4CAF50),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            // Task Completion Stats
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
                    Text(
                        text = "📋 Task Completion",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF333333),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    // Progress circle
                    val completionRate = if (totalTasks > 0) completedTasks.toFloat() / totalTasks else 0f
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "$completedTasks / $totalTasks",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF2196F3)
                            )
                            Text(
                                text = "Tasks Completed",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF666666)
                            )
                        }
                        
                        // Circular progress indicator
                        Box(
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = completionRate,
                                modifier = Modifier.size(80.dp),
                                color = Color(0xFF4CAF50),
                                strokeWidth = 8.dp,
                                trackColor = Color(0xFF4CAF50).copy(alpha = 0.2f)
                            )
                            Text(
                                text = "${(completionRate * 100).toInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF4CAF50)
                            )
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Completion breakdown
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CompletionStat(
                            icon = "⚡",
                            count = fastCompletions,
                            label = "Fast",
                            color = Color(0xFF4CAF50)
                        )
                        CompletionStat(
                            icon = "⏰",
                            count = onTimeCompletions,
                            label = "On Time",
                            color = Color(0xFF2196F3)
                        )
                        CompletionStat(
                            icon = "⏳",
                            count = lateCompletions,
                            label = "Late",
                            color = Color(0xFFF44336)
                        )
                    }
                }
            }
            
            // Trophy Section
            if (unlockedTrophy != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFFFD700).copy(alpha = 0.1f)
                    ),
                    border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFFD700))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "🏆",
                            fontSize = 48.sp
                        )
                        
                        Spacer(modifier = Modifier.height(8.dp))
                        
                        Text(
                            text = "Trophy Unlocked!",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF333333)
                        )
                        
                        Text(
                            text = unlockedTrophy!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF666666),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            
            // Class Ranking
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
                    Text(
                        text = "🏅 Class Ranking",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF333333),
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "#$classRanking",
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    classRanking == 1 -> Color(0xFFFFD700)
                                    classRanking <= 3 -> Color(0xFF2196F3)
                                    else -> Color(0xFF666666)
                                }
                            )
                            Text(
                                text = "out of $totalClassmates",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF666666)
                            )
                        }
                        
                        Text(
                            text = when {
                                classRanking == 1 -> "🥇"
                                classRanking == 2 -> "🥈"
                                classRanking == 3 -> "🥉"
                                classRanking <= totalClassmates / 2 -> "⭐"
                                else -> "💪"
                            },
                            fontSize = 48.sp
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = when {
                            classRanking == 1 -> "Amazing! You're #1 in your class! 🎉"
                            classRanking <= 3 -> "Great job! You're in the top 3! 🌟"
                            classRanking <= totalClassmates / 2 -> "Good work! You're in the top half! 👍"
                            else -> "Keep going! You can climb higher! 💪"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF666666),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            
            // Motivational Message
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF2196F3).copy(alpha = 0.1f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "🌟",
                        fontSize = 32.sp
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    val completionRate = if (totalTasks > 0) completedTasks.toFloat() / totalTasks else 0f
                    Text(
                        text = getMotivationalMessage(completionRate, classRanking, totalClassmates),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFF333333),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun CompletionStat(
    icon: String,
    count: Int,
    label: String,
    color: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = icon,
            fontSize = 24.sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF666666)
        )
    }
}

data class TodaysPerformance(
    val score: Int,
    val completedTasks: Int,
    val totalTasks: Int,
    val fastCompletions: Int,
    val onTimeCompletions: Int,
    val lateCompletions: Int,
    val pointsEarnedToday: Int,
    val unlockedTrophy: String?
)

data class ClassRanking(
    val position: Int,
    val total: Int
)

@RequiresApi(Build.VERSION_CODES.O)
suspend fun loadTodaysPerformance(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    concepts: List<String>,
    onResult: (TodaysPerformance) -> Unit
) {
    try {
        val userId = auth.currentUser?.uid ?: return
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        
        var totalTasks = 0
        var completedTasks = 0
        var fastCompletions = 0
        var onTimeCompletions = 0
        var lateCompletions = 0
        
        for (conceptId in concepts) {
            val tasksSnapshot = db.collection("concepts")
                .document(conceptId)
                .collection("tasks")
                .get()
                .await()
            
            for (taskDoc in tasksSnapshot.documents) {
                val repetition = taskDoc.getString("repetition") ?: "none"
                val customDates = taskDoc.get("custom_dates") as? List<String> ?: emptyList()
                
                if (repetition == "daily" || today in customDates) {
                    totalTasks++
                    
                    // Check completions - get ALL completions for this task and user
                    val completionsSnapshot = db.collection("concepts")
                        .document(conceptId)
                        .collection("tasks")
                        .document(taskDoc.id)
                        .collection("completions")
                        .whereEqualTo("userId", userId)
                        .get()
                        .await()
                    
                    // Filter completions to only today's completions
                    var taskCompletedToday = false
                    for (completionDoc in completionsSnapshot.documents) {
                        val completionData = completionDoc.data
                        val completedAt = completionData?.get("completed_at")?.toString()
                        val status = completionData?.get("status")?.toString()
                        
                        // More robust date filtering
                        val isCompletedToday = completedAt?.let { dateStr ->
                            try {
                                // Handle different date formats
                                when {
                                    dateStr.startsWith(today) -> true
                                    dateStr.contains("T") -> {
                                        // ISO format: 2024-01-15T10:30:00
                                        val datePart = dateStr.split("T")[0]
                                        datePart == today
                                    }
                                    else -> false
                                }
                            } catch (e: Exception) {
                                false
                            }
                        } ?: false
                        
                        if (status == "done" && isCompletedToday && !taskCompletedToday) {
                            taskCompletedToday = true
                            completedTasks++
                            when (completionData["completion_type"]) {
                                "fast" -> fastCompletions++
                                "ontime" -> onTimeCompletions++
                                "late" -> lateCompletions++
                                else -> onTimeCompletions++ // Default to ontime if not specified
                            }
                            break // Only count one completion per task per day
                        }
                    }
                }
            }
        }
        
        // Calculate score
        val score = (fastCompletions * 100) + (onTimeCompletions * 75) + (lateCompletions * 50)
        val pointsEarnedToday = (fastCompletions * 50) + (onTimeCompletions * 30) + (lateCompletions * 10)
        
        // Check for trophy unlock
        val unlockedTrophy = when {
            completedTasks == totalTasks && totalTasks > 0 -> "Perfect Day Champion!"
            fastCompletions >= 5 -> "Speed Master!"
            completedTasks >= 10 -> "Task Warrior!"
            else -> null
        }
        
        onResult(
            TodaysPerformance(
                score = score,
                completedTasks = completedTasks,
                totalTasks = totalTasks,
                fastCompletions = fastCompletions,
                onTimeCompletions = onTimeCompletions,
                lateCompletions = lateCompletions,
                pointsEarnedToday = pointsEarnedToday,
                unlockedTrophy = unlockedTrophy
            )
        )
    } catch (e: Exception) {
        onResult(
            TodaysPerformance(0, 0, 0, 0, 0, 0, 0, null)
        )
    }
}

suspend fun loadClassRanking(
    db: FirebaseFirestore,
    concepts: List<String>,
    userId: String,
    onResult: (ClassRanking) -> Unit
) {
    try {
        // Get all users in the same concepts
        val usersSnapshot = db.collection("users")
            .whereEqualTo("type", "child")
            .whereArrayContainsAny("concepts", concepts)
            .get()
            .await()
        
        val userScores = mutableListOf<Pair<String, Int>>()
        
        for (userDoc in usersSnapshot.documents) {
            val userPoints = userDoc.getLong("points")?.toInt() ?: 0
            userScores.add(userDoc.id to userPoints)
        }
        
        // Sort by points descending
        userScores.sortByDescending { it.second }
        
        // Find user's position
        val position = userScores.indexOfFirst { it.first == userId } + 1
        val total = userScores.size
        
        onResult(ClassRanking(position, total))
    } catch (e: Exception) {
        onResult(ClassRanking(1, 1))
    }
}

fun getMotivationalMessage(completionRate: Float, ranking: Int, total: Int): String {
    return when {
        completionRate >= 1.0f -> "Perfect day! You completed all your tasks! 🎉"
        completionRate >= 0.8f -> "Excellent work! You're almost there! 🌟"
        completionRate >= 0.6f -> "Good job! Keep up the great work! 👍"
        completionRate >= 0.4f -> "You're making progress! Don't give up! 💪"
        ranking == 1 -> "You're #1! Amazing achievement! 🏆"
        ranking <= 3 -> "Top 3! You're doing fantastic! 🥇"
        else -> "Every task completed is a step forward! 🚀"
    }
}