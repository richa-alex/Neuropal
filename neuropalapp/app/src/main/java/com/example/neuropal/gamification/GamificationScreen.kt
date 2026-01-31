package com.example.neuropal.gamification

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.neuropal.models.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

@Composable
fun GamificationScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    isChildUser: Boolean = false,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var userProgress by remember { mutableStateOf<UserProgress?>(null) }
    var leaderboards by remember { mutableStateOf<List<Leaderboard>>(emptyList()) }
    var achievements by remember { mutableStateOf<List<Achievement>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    
    val userId = auth.currentUser?.uid ?: return

    LaunchedEffect(Unit) {
        coroutineScope.launch {
            loadUserProgress(db, userId) { progress ->
                userProgress = progress
            }
            
            loadLeaderboards(db, userId, isChildUser) { boards ->
                leaderboards = boards
            }
            
            loadAchievements(db, userId) { achievementList ->
                achievements = achievementList
            }
            
            isLoading = false
        }
    }

    if (isLoading) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
    } else {
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                userProgress?.let { progress ->
                    UserProgressCard(progress = progress)
                }
            }
            
            item {
                userProgress?.let { progress ->
                    StreakCard(progress = progress)
                }
            }
            
            item {
                Text(
                    text = "Leaderboards",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(leaderboards) { leaderboard ->
                        LeaderboardCard(
                            leaderboard = leaderboard,
                            currentUserId = userId
                        )
                    }
                }
            }
            
            item {
                Text(
                    text = "Achievements",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                
                AchievementsGrid(
                    achievements = achievements,
                    unlockedAchievements = userProgress?.achievements ?: emptyList()
                )
            }
        }
    }
}

@Composable
fun UserProgressCard(progress: UserProgress) {
    val currentLevelXP = UserProgress.getXPProgressInCurrentLevel(progress.totalXP, progress.level)
    val nextLevelXP = UserProgress.getXPForNextLevel(progress.level)
    val progressPercentage = currentLevelXP.toFloat() / nextLevelXP.toFloat()
    
    val animatedProgress by animateFloatAsState(
        targetValue = progressPercentage,
        animationSpec = tween(durationMillis = 1000, easing = EaseOutCubic)
    )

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
                        text = "Level ${progress.level}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${progress.totalXP} XP",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                
                // Circular progress indicator
                Box(
                    modifier = Modifier.size(80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        progress = animatedProgress,
                        modifier = Modifier.size(80.dp),
                        strokeWidth = 8.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(16.dp))
            
            LinearProgressIndicator(
                progress = animatedProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = "$currentLevelXP / $nextLevelXP XP to next level",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
fun StreakCard(progress: UserProgress) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalFireDepartment,
                        contentDescription = "Streak",
                        tint = Color(0xFFFF6B35),
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Current Streak",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Text(
                    text = "${progress.currentStreak} days",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary
                )
                
                Text(
                    text = "Best: ${progress.longestStreak} days",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f)
                )
            }
            
            // Streak visualization
            StreakVisualization(
                currentStreak = progress.currentStreak,
                modifier = Modifier.size(60.dp)
            )
        }
    }
}

@Composable
fun StreakVisualization(
    currentStreak: Int,
    modifier: Modifier = Modifier
) {
    val animatedStreak by animateIntAsState(
        targetValue = currentStreak,
        animationSpec = tween(durationMillis = 1000)
    )
    
    Canvas(modifier = modifier) {
        val center = Offset(size.width / 2, size.height / 2)
        val radius = size.minDimension / 2 * 0.8f
        
        // Draw flame-like visualization
        val flameHeight = (animatedStreak.coerceAtMost(30) / 30f) * radius
        
        drawCircle(
            color = Color(0xFFFF6B35).copy(alpha = 0.3f),
            radius = radius,
            center = center
        )
        
        drawCircle(
            color = Color(0xFFFF6B35),
            radius = flameHeight,
            center = center
        )
    }
}

@Composable
fun LeaderboardCard(
    leaderboard: Leaderboard,
    currentUserId: String
) {
    Card(
        modifier = Modifier.width(280.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = leaderboard.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            leaderboard.entries.take(5).forEach { entry ->
                LeaderboardEntry(
                    entry = entry,
                    isCurrentUser = entry.userId == currentUserId
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
fun LeaderboardEntry(
    entry: LeaderboardEntry,
    isCurrentUser: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrentUser) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .padding(8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rank badge
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        when (entry.rank) {
                            1 -> Color(0xFFFFD700) // Gold
                            2 -> Color(0xFFC0C0C0) // Silver
                            3 -> Color(0xFFCD7F32) // Bronze
                            else -> MaterialTheme.colorScheme.outline
                        },
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = entry.rank.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            
            Spacer(modifier = Modifier.width(8.dp))
            
            Text(
                text = entry.username,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrentUser) FontWeight.Bold else FontWeight.Normal
            )
        }
        
        Text(
            text = "${entry.score} XP",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun AchievementsGrid(
    achievements: List<Achievement>,
    unlockedAchievements: List<String>
) {
    Column {
        achievements.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { achievement ->
                    AchievementBadge(
                        achievement = achievement,
                        isUnlocked = unlockedAchievements.contains(achievement.id),
                        modifier = Modifier.weight(1f)
                    )
                }
                
                // Fill remaining space if row is not complete
                repeat(3 - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun AchievementBadge(
    achievement: Achievement,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (isUnlocked) 
                MaterialTheme.colorScheme.primaryContainer 
            else 
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = getAchievementIcon(achievement.icon),
                contentDescription = achievement.title,
                modifier = Modifier.size(32.dp),
                tint = if (isUnlocked) 
                    MaterialTheme.colorScheme.primary 
                else 
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            Text(
                text = achievement.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) 
                    MaterialTheme.colorScheme.onPrimaryContainer 
                else 
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            
            if (isUnlocked) {
                Text(
                    text = "+${achievement.xpReward} XP",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private fun getAchievementIcon(iconName: String): androidx.compose.ui.graphics.vector.ImageVector {
    return when (iconName) {
        "star" -> Icons.Default.Star
        "trophy" -> Icons.Default.EmojiEvents
        "fire" -> Icons.Default.LocalFireDepartment
        "target" -> Icons.Default.GpsFixed
        "crown" -> Icons.Default.WorkspacePremium
        else -> Icons.Default.EmojiEvents
    }
}

// Data loading functions
private suspend fun loadUserProgress(
    db: FirebaseFirestore,
    userId: String,
    onResult: (UserProgress) -> Unit
) {
    try {
        val doc = db.collection("users").document(userId)
            .collection("progress").document("current").get().await()
        
        val progress = if (doc.exists()) {
            UserProgress.fromFirestore(userId, doc.data ?: emptyMap())
        } else {
            UserProgress(userId = userId)
        }
        
        onResult(progress)
    } catch (e: Exception) {
        onResult(UserProgress(userId = userId))
    }
}

private suspend fun loadLeaderboards(
    db: FirebaseFirestore,
    userId: String,
    isChildUser: Boolean,
    onResult: (List<Leaderboard>) -> Unit
) {
    try {
        val leaderboards = mutableListOf<Leaderboard>()
        
        // Load global leaderboards for adults or concept-based for children
        if (isChildUser) {
            // Load concept-based leaderboard
            val userDoc = db.collection("users").document(userId).get().await()
            val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
            
            concepts.firstOrNull()?.let { conceptId ->
                val conceptLeaderboard = loadConceptLeaderboard(db, conceptId)
                conceptLeaderboard?.let { leaderboards.add(it) }
            }
        } else {
            // Load global leaderboards
            val globalLeaderboards = loadGlobalLeaderboards(db)
            leaderboards.addAll(globalLeaderboards)
        }
        
        onResult(leaderboards)
    } catch (e: Exception) {
        onResult(emptyList())
    }
}

private suspend fun loadConceptLeaderboard(
    db: FirebaseFirestore,
    conceptId: String
): Leaderboard? {
    return try {
        val conceptDoc = db.collection("concepts").document(conceptId).get().await()
        val conceptName = conceptDoc.getString("name") ?: "Class"
        
        // Get all users in this concept and their progress
        val usersQuery = db.collection("users")
            .whereArrayContains("concepts", conceptId)
            .get().await()
        
        val entries = mutableListOf<LeaderboardEntry>()
        
        for (userDoc in usersQuery.documents) {
            val progressDoc = db.collection("users").document(userDoc.id)
                .collection("progress").document("current").get().await()
            
            if (progressDoc.exists()) {
                val progress = UserProgress.fromFirestore(userDoc.id, progressDoc.data ?: emptyMap())
                entries.add(
                    LeaderboardEntry(
                        userId = userDoc.id,
                        username = userDoc.getString("name") ?: "Unknown",
                        score = progress.weeklyXP,
                        rank = 0 // Will be set after sorting
                    )
                )
            }
        }
        
        // Sort and assign ranks
        val sortedEntries = entries.sortedByDescending { it.score }
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        
        Leaderboard(
            id = "concept_$conceptId",
            name = "$conceptName Weekly",
            type = LeaderboardType.CONCEPT_CLASS,
            entries = sortedEntries,
            lastUpdated = System.currentTimeMillis().toString()
        )
    } catch (e: Exception) {
        null
    }
}

private suspend fun loadGlobalLeaderboards(
    db: FirebaseFirestore
): List<Leaderboard> {
    return try {
        val leaderboards = mutableListOf<Leaderboard>()
        
        // Weekly XP leaderboard
        val weeklyLeaderboard = createGlobalLeaderboard(
            db = db,
            id = "global_weekly",
            name = "Weekly XP",
            type = LeaderboardType.WEEKLY_XP,
            scoreField = "weeklyXP"
        )
        weeklyLeaderboard?.let { leaderboards.add(it) }
        
        // Current streak leaderboard
        val streakLeaderboard = createGlobalLeaderboard(
            db = db,
            id = "global_streak",
            name = "Current Streak",
            type = LeaderboardType.CURRENT_STREAK,
            scoreField = "currentStreak"
        )
        streakLeaderboard?.let { leaderboards.add(it) }
        
        leaderboards
    } catch (e: Exception) {
        emptyList()
    }
}

private suspend fun createGlobalLeaderboard(
    db: FirebaseFirestore,
    id: String,
    name: String,
    type: LeaderboardType,
    scoreField: String
): Leaderboard? {
    return try {
        val progressQuery = db.collectionGroup("progress")
            .whereEqualTo("__name__", "current")
            .get().await()
        
        val entries = mutableListOf<LeaderboardEntry>()
        
        for (progressDoc in progressQuery.documents) {
            val userId = progressDoc.reference.parent.parent?.id ?: continue
            val userDoc = db.collection("users").document(userId).get().await()
            
            if (userDoc.exists() && userDoc.getString("type") == "adult") {
                val score = (progressDoc.getLong(scoreField) ?: 0).toInt()
                entries.add(
                    LeaderboardEntry(
                        userId = userId,
                        username = userDoc.getString("name") ?: "Unknown",
                        score = score,
                        rank = 0
                    )
                )
            }
        }
        
        val sortedEntries = entries.sortedByDescending { it.score }
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        
        Leaderboard(
            id = id,
            name = name,
            type = type,
            entries = sortedEntries,
            lastUpdated = System.currentTimeMillis().toString()
        )
    } catch (e: Exception) {
        null
    }
}

private suspend fun loadAchievements(
    db: FirebaseFirestore,
    userId: String,
    onResult: (List<Achievement>) -> Unit
) {
    // Hardcoded achievements for now
    val achievements = listOf(
        Achievement(
            id = "first_task",
            title = "First Steps",
            description = "Complete your first task",
            icon = "star",
            xpReward = 10,
            requirement = AchievementRequirement("tasks_completed", 1)
        ),
        Achievement(
            id = "streak_7",
            title = "Week Warrior",
            description = "Maintain a 7-day streak",
            icon = "fire",
            xpReward = 50,
            requirement = AchievementRequirement("streak", 7)
        ),
        Achievement(
            id = "level_5",
            title = "Rising Star",
            description = "Reach level 5",
            icon = "trophy",
            xpReward = 100,
            requirement = AchievementRequirement("level", 5)
        ),
        Achievement(
            id = "perfect_week",
            title = "Perfect Week",
            description = "Complete all tasks for 7 days",
            icon = "crown",
            xpReward = 200,
            requirement = AchievementRequirement("perfect_days", 7, "weekly")
        )
    )
    
    onResult(achievements)
}