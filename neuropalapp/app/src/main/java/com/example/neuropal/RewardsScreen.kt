package com.example.neuropal

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RewardsScreen(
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
    
    // Concept code dialog states
    var showConceptCodeDialog by remember { mutableStateOf(false) }
    var selectedReward by remember { mutableStateOf<RewardItem?>(null) }
    var conceptCode by remember { mutableStateOf("") }
    var isVerifyingCode by remember { mutableStateOf(false) }
    
    // Rewards data
    val rewards = listOf(
        RewardItem(
            id = "coloring_book",
            name = "Coloring Book",
            emoji = "🎨",
            description = "Digital coloring pages",
            pointsCost = 100,
            category = "Creative"
        ),
        RewardItem(
            id = "crayons",
            name = "Crayons",
            emoji = "🖍️",
            description = "Virtual crayon set",
            pointsCost = 150,
            category = "Creative"
        ),
        RewardItem(
            id = "story_book",
            name = "Story Book",
            emoji = "📚",
            description = "Interactive story",
            pointsCost = 200,
            category = "Learning"
        ),
        RewardItem(
            id = "puzzle_game",
            name = "Puzzle Game",
            emoji = "🧩",
            description = "Fun puzzle challenges",
            pointsCost = 250,
            category = "Games"
        ),
        RewardItem(
            id = "music_box",
            name = "Music Box",
            emoji = "🎵",
            description = "Relaxing melodies",
            pointsCost = 300,
            category = "Entertainment"
        )
    )
    
    // Load user data
    LaunchedEffect(Unit) {
        val userId = auth.currentUser?.uid ?: return@LaunchedEffect
        try {
            val userDoc = db.collection("users").document(userId).get().await()
            if (userDoc.exists()) {
                userName = userDoc.getString("name") ?: "Child"
                userPoints = userDoc.getLong("points")?.toInt() ?: 0
                userLevel = calculateLevel(userPoints)
            }
        } catch (e: Exception) {
            // Handle error
        } finally {
            isLoading = false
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🎁",
                    fontSize = 32.sp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Top Rewards",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF333333)
                    )
                    Text(
                        text = "You have $userPoints points",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF666666)
                    )
                }
            }
            
            // Upcoming Rewards Section
            Text(
                text = "☀️ Upcoming Rewards",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF333333),
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            // Featured reward card (like Disney Land Trip from inspiration)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color.White
                ),
                border = androidx.compose.foundation.BorderStroke(2.dp, Color(0xFFFFD700))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🏰",
                                fontSize = 48.sp
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column {
                                Text(
                                    text = "Special Adventure",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF333333)
                                )
                                Text(
                                    text = "Complete 50 tasks to unlock!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color(0xFF666666)
                                )
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Progress bar
                    val progress = 0.8f // Example: 40/50 tasks completed
                    LinearProgressIndicator(
                        progress = progress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF4CAF50),
                        trackColor = Color(0xFF4CAF50).copy(alpha = 0.2f)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "40 tasks completed                                                    50",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF666666)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = "10 Tasks more to go to collect the reward!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFF44336),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            
            // Available Rewards Section
            Text(
                text = "🎁 Available Rewards",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF333333),
                modifier = Modifier.padding(bottom = 16.dp)
            )
            
            // Horizontal Pager for rewards
            val pagerState = rememberPagerState(pageCount = { rewards.size })
            
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp),
                pageSpacing = 16.dp
            ) { page ->
                RewardCard(
                    reward = rewards[page],
                    userPoints = userPoints,
                    onClaimReward = { reward ->
                        // Show concept code dialog instead of directly claiming
                        selectedReward = reward
                        showConceptCodeDialog = true
                    }
                )
            }
            
            // Page indicators
            if (rewards.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    repeat(rewards.size) { index ->
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    if (index == pagerState.currentPage) 
                                        Color(0xFF2196F3) 
                                    else 
                                        Color(0xFF2196F3).copy(alpha = 0.3f),
                                    shape = CircleShape
                                )
                        )
                        if (index < rewards.size - 1) {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }
            }
        }
    }
    
    // Concept Code Dialog
    if (showConceptCodeDialog && selectedReward != null) {
        AlertDialog(
            onDismissRequest = { 
                showConceptCodeDialog = false
                selectedReward = null
                conceptCode = ""
                isVerifyingCode = false
            },
            title = { 
                Text(
                    "Claim Reward",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                ) 
            },
            text = {
                Column {
                    Text(
                        "To claim this reward, ask your caregiver for the concept code:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF666666)
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        "🎁 ${selectedReward!!.name} (${selectedReward!!.pointsCost} points)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF2196F3)
                    )
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    OutlinedTextField(
                        value = conceptCode,
                        onValueChange = { conceptCode = it.uppercase() },
                        label = { Text("Concept Code") },
                        placeholder = { Text("Enter code from caregiver...") },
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
                                "Verifying code and processing reward...",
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
                        if (conceptCode.isNotBlank() && selectedReward != null) {
                            isVerifyingCode = true
                            
                            // Get user's concepts to verify code
                            val userId = auth.currentUser?.uid ?: return@Button
                            db.collection("users").document(userId).get()
                                .addOnSuccessListener { userDoc ->
                                    val userConcepts = userDoc.get("concepts") as? List<String> ?: emptyList()
                                    
                                    if (userConcepts.isEmpty()) {
                                        isVerifyingCode = false
                                        android.widget.Toast.makeText(context, "No concepts found for verification", android.widget.Toast.LENGTH_SHORT).show()
                                        return@addOnSuccessListener
                                    }
                                    
                                    // Check if any of the user's concepts has this code
                                    var codeFound = false
                                    var conceptsChecked = 0
                                    
                                    userConcepts.forEach { conceptId ->
                                        db.collection("concepts").document(conceptId).get()
                                            .addOnSuccessListener { conceptDoc ->
                                                conceptsChecked++
                                                val storedCode = conceptDoc.getString("code")
                                                
                                                if (storedCode == conceptCode && !codeFound) {
                                                    codeFound = true
                                                    
                                                    // Code is correct, claim the reward
                                                    coroutineScope.launch {
                                                        claimReward(auth, db, selectedReward!!, userPoints) { success ->
                                                            isVerifyingCode = false
                                                            if (success) {
                                                                android.widget.Toast.makeText(context, "Reward claimed successfully! 🎉", android.widget.Toast.LENGTH_LONG).show()
                                                                showConceptCodeDialog = false
                                                                selectedReward = null
                                                                conceptCode = ""
                                                                
                                                                // Refresh user points
                                                                coroutineScope.launch {
                                                                    try {
                                                                        val updatedUserDoc = db.collection("users").document(userId).get().await()
                                                                        userPoints = updatedUserDoc.getLong("points")?.toInt() ?: 0
                                                                    } catch (e: Exception) {
                                                                        // Handle error silently
                                                                    }
                                                                }
                                                            } else {
                                                                android.widget.Toast.makeText(context, "Failed to claim reward. Please try again.", android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                } else if (conceptsChecked == userConcepts.size && !codeFound) {
                                                    isVerifyingCode = false
                                                    android.widget.Toast.makeText(context, "Invalid concept code. Please check with your caregiver.", android.widget.Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            .addOnFailureListener { e ->
                                                conceptsChecked++
                                                if (conceptsChecked == userConcepts.size && !codeFound) {
                                                    isVerifyingCode = false
                                                    android.widget.Toast.makeText(context, "Error verifying code: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                                }
                                            }
                                    }
                                }
                                .addOnFailureListener { e ->
                                    isVerifyingCode = false
                                    android.widget.Toast.makeText(context, "Error loading user data: ${e.message}", android.widget.Toast.LENGTH_LONG).show()
                                }
                        }
                    },
                    enabled = conceptCode.isNotBlank() && !isVerifyingCode,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFFD700),
                        contentColor = Color(0xFF333333)
                    )
                ) {
                    Text("Claim Reward", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { 
                        showConceptCodeDialog = false
                        selectedReward = null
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
fun RewardCard(
    reward: RewardItem,
    userPoints: Int,
    onClaimReward: (RewardItem) -> Unit
) {
    val canAfford = userPoints >= reward.pointsCost
    
    Card(
        modifier = Modifier
            .width(280.dp)
            .height(320.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (canAfford) Color.White else Color(0xFFF5F5F5)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Reward emoji/icon
            Text(
                text = reward.emoji,
                fontSize = 64.sp,
                modifier = Modifier.padding(vertical = 16.dp)
            )
            
            // Reward name
            Text(
                text = reward.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = if (canAfford) Color(0xFF333333) else Color(0xFF999999)
            )
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Description
            Text(
                text = reward.description,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = if (canAfford) Color(0xFF666666) else Color(0xFF999999)
            )
            
            Spacer(modifier = Modifier.height(16.dp))
            
            // Category badge
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF2196F3).copy(alpha = 0.1f)
            ) {
                Text(
                    text = reward.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF2196F3),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
            
            Spacer(modifier = Modifier.weight(1f))
            
            // Points cost and claim button
            Text(
                text = "${reward.pointsCost} Points",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (canAfford) Color(0xFF2196F3) else Color(0xFF999999)
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Button(
                onClick = { onClaimReward(reward) },
                enabled = canAfford,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFD700),
                    contentColor = Color(0xFF333333),
                    disabledContainerColor = Color(0xFFE0E0E0),
                    disabledContentColor = Color(0xFF999999)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (canAfford) "Claim Reward" else "Need More Points",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

data class RewardItem(
    val id: String,
    val name: String,
    val emoji: String,
    val description: String,
    val pointsCost: Int,
    val category: String
)

suspend fun claimReward(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    reward: RewardItem,
    userPoints: Int,
    onResult: (Boolean) -> Unit
) {
    try {
        val userId = auth.currentUser?.uid ?: return onResult(false)
        
        if (userPoints >= reward.pointsCost) {
            // Deduct points and add reward to user's collection
            val newPoints = userPoints - reward.pointsCost
            
            db.collection("users").document(userId)
                .update(
                    mapOf(
                        "points" to newPoints,
                        "rewards.${reward.id}" to mapOf(
                            "name" to reward.name,
                            "claimedAt" to System.currentTimeMillis(),
                            "pointsCost" to reward.pointsCost
                        )
                    )
                ).await()
            
            onResult(true)
        } else {
            onResult(false)
        }
    } catch (e: Exception) {
        onResult(false)
    }
}