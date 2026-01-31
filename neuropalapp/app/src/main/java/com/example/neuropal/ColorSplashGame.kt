package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ColorSplashGame(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    var score by remember { mutableStateOf(0) }
    var timeLeft by remember { mutableStateOf(30) }
    var gameStarted by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var targetColor by remember { mutableStateOf(Color.Red) }
    var targetColorName by remember { mutableStateOf("Red") }
    var showFeedback by remember { mutableStateOf("") }
    var shuffledColors by remember { mutableStateOf(listOf<Pair<Color, String>>()) }
    
    val baseColors = listOf(
        Color.Red to "Red",
        Color.Blue to "Blue", 
        Color.Green to "Green",
        Color.Yellow to "Yellow",
        Color.Magenta to "Purple",
        Color.Cyan to "Cyan",
        Color(0xFFFF9800) to "Orange",
        Color(0xFF795548) to "Brown"
    )

    fun shuffleColors() {
        shuffledColors = baseColors.shuffled()
    }

    fun generateNewColor() {
        val randomColor = baseColors.random()
        targetColor = randomColor.first
        targetColorName = randomColor.second
    }

    fun startGame() {
        gameStarted = true
        gameOver = false
        score = 0
        timeLeft = 30
        generateNewColor()
        shuffleColors()
    }

    fun handleColorTap(tappedColor: Color, tappedName: String) {
        if (!gameStarted || gameOver) return
        
        if (tappedColor == targetColor) {
            score += 10
            showFeedback = "Correct! +10 ✨"
            generateNewColor()
            shuffleColors() // Shuffle after correct answer
        } else {
            score = maxOf(0, score - 5)
            showFeedback = "Try again! -5 😅"
        }
        
        coroutineScope.launch {
            delay(800)
            showFeedback = ""
        }
    }

    // Game timer
    LaunchedEffect(gameStarted) {
        if (gameStarted && !gameOver) {
            while (timeLeft > 0 && gameStarted && !gameOver) {
                delay(1000)
                timeLeft--
            }
            if (timeLeft <= 0) {
                gameOver = true
                // Save score
                val userId = auth.currentUser?.uid
                if (userId != null) {
                    db.collection("users").document(userId)
                        .collection("game_data").document("color_splash")
                        .set(mapOf(
                            "score" to score,
                            "timestamp" to System.currentTimeMillis()
                        ))
                }
            }
        }
    }

    // Remove the pulsing animation since we're not highlighting the target color anymore

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            
            Text(
                text = "🎨 Color Splash",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            
            if (gameStarted && !gameOver) {
                Text(
                    text = "⏰ $timeLeft",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (timeLeft <= 10) Color.Red else MaterialTheme.colorScheme.primary
                )
            }
        }

        // Score
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Text(
                text = "Score: $score",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        if (!gameStarted || gameOver) {
            // Start/Game Over Screen
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (gameOver) {
                        Text(
                            text = "🎉 Game Over!",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Final Score: $score",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Button(
                            onClick = { startGame() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Play Again")
                        }
                    } else {
                        Text(
                            text = "🎨 Color Splash",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Tap the correct color as fast as you can!\nYou have 30 seconds!",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Button(
                            onClick = { startGame() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start Game")
                        }
                    }
                }
            }
        } else {
            // Game Screen
            // Target color display
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Find this color:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Text(
                        text = targetColorName,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = targetColor
                    )
                }
            }

            // Feedback
            if (showFeedback.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (showFeedback.contains("Correct")) 
                            Color.Green.copy(alpha = 0.2f) 
                        else Color.Red.copy(alpha = 0.2f)
                    )
                ) {
                    Text(
                        text = showFeedback,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Color Grid
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    // First row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        shuffledColors.take(4).forEach { (color, name) ->
                            ColorCircle(
                                color = color,
                                onClick = { handleColorTap(color, name) }
                            )
                        }
                    }
                    
                    // Second row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        shuffledColors.drop(4).forEach { (color, name) ->
                            ColorCircle(
                                color = color,
                                onClick = { handleColorTap(color, name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ColorCircle(
    color: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(60.dp)
            .background(color, CircleShape)
            .clickable { onClick() }
    )
}