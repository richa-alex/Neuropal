package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import kotlin.random.Random

data class Bubble(
    val id: Int,
    val x: Float,
    val y: Float,
    val radius: Float,
    val color: Color,
    val speedY: Float = Random.nextFloat() * 2f + 1f,
    val isPopped: Boolean = false,
    val movingUp: Boolean = false // New property to track direction
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun BubblePopGame(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    
    var score by remember { mutableStateOf(0) }
    var timeLeft by remember { mutableStateOf(60) }
    var gameStarted by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var bubbles by remember { mutableStateOf<List<Bubble>>(emptyList()) }
    var nextBubbleId by remember { mutableStateOf(0) }
    var poppedBubbles by remember { mutableStateOf<List<Bubble>>(emptyList()) }

    val bubbleColors = listOf(
        Color(0xFF2196F3),
        Color(0xFF4CAF50),
        Color(0xFFFF9800),
        Color(0xFFE91E63),
        Color(0xFF9C27B0),
        Color(0xFF00BCD4),
        Color(0xFFFFEB3B),
        Color(0xFF795548)
    )

    fun createBubble(canvasWidth: Float, canvasHeight: Float): Bubble {
        val movingUp = Random.nextBoolean() // 50% chance to move up
        return Bubble(
            id = nextBubbleId++,
            x = Random.nextFloat() * (canvasWidth - 100f) + 50f,
            y = if (movingUp) canvasHeight + 50f else -50f, // Start from bottom if moving up
            radius = Random.nextFloat() * 30f + 20f,
            color = bubbleColors.random(),
            speedY = Random.nextFloat() * 4f + 3f, // Faster speed (was 3f + 2f)
            movingUp = movingUp
        )
    }

    fun startGame() {
        gameStarted = true
        gameOver = false
        score = 0
        timeLeft = 60
        bubbles = emptyList()
        poppedBubbles = emptyList()
        nextBubbleId = 0
    }

    fun popBubble(bubble: Bubble) {
        bubbles = bubbles.filter { it.id != bubble.id }
        poppedBubbles = poppedBubbles + bubble.copy(isPopped = true)
        score += (bubble.radius / 10).toInt() // Bigger bubbles = more points
        
        // Remove popped bubble after animation
        coroutineScope.launch {
            delay(300)
            poppedBubbles = poppedBubbles.filter { it.id != bubble.id }
        }
    }

    fun handleTap(offset: Offset) {
        if (!gameStarted || gameOver) return
        
        bubbles.forEach { bubble ->
            val distance = sqrt(
                (offset.x - bubble.x) * (offset.x - bubble.x) +
                (offset.y - bubble.y) * (offset.y - bubble.y)
            )
            if (distance <= bubble.radius) {
                popBubble(bubble)
                return@forEach
            }
        }
    }

    // Game loop
    LaunchedEffect(gameStarted) {
        if (gameStarted && !gameOver) {
            // Timer
            coroutineScope.launch {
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
                            .collection("game_data").document("bubble_pop")
                            .set(mapOf(
                                "score" to score,
                                "timestamp" to System.currentTimeMillis()
                            ))
                    }
                }
            }
            
            // Bubble spawner
            coroutineScope.launch {
                while (gameStarted && !gameOver) {
                    delay(1200) // Spawn bubble every 1.2 seconds (faster spawning)
                    with(density) {
                        val canvasWidth = 300.dp.toPx() // Approximate canvas width
                        val canvasHeight = 400.dp.toPx() // Approximate canvas height
                        bubbles = bubbles + createBubble(canvasWidth, canvasHeight)
                    }
                }
            }
            
            // Bubble movement
            coroutineScope.launch {
                while (gameStarted && !gameOver) {
                    delay(40) // 25 FPS (faster animation, was 50ms/20fps)
                    bubbles = bubbles.map { bubble ->
                        if (bubble.movingUp) {
                            // Move upward (negative Y direction)
                            bubble.copy(y = bubble.y - bubble.speedY)
                        } else {
                            // Move downward (positive Y direction)
                            bubble.copy(y = bubble.y + bubble.speedY)
                        }
                    }.filter { 
                        // Remove bubbles that went off screen (top or bottom)
                        if (it.movingUp) {
                            it.y > -100f // Remove if too far above screen
                        } else {
                            it.y < 900f // Remove if too far below screen
                        }
                    }
                }
            }
        }
    }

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
                text = "🫧 Bubble Pop",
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
                            text = "🫧 Bubble Pop",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        Text(
                            text = "Pop the bubbles before they float away!\nBigger bubbles = more points!",
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        
                        Spacer(modifier = Modifier.height(32.dp))
                        
                        Button(
                            onClick = { startGame() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start Popping!")
                        }
                    }
                }
            }
        } else {
            // Game Canvas
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF87CEEB),
                                    Color(0xFFE0F6FF)
                                )
                            )
                        )
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                handleTap(offset)
                            }
                        }
                ) {
                    drawBubbles(bubbles + poppedBubbles)
                }
            }
        }
    }
}

private fun DrawScope.drawBubbles(bubbles: List<Bubble>) {
    bubbles.forEach { bubble ->
        if (bubble.isPopped) {
            // Draw popping animation (smaller, more transparent)
            drawCircle(
                color = bubble.color.copy(alpha = 0.3f),
                radius = bubble.radius * 1.5f,
                center = Offset(bubble.x, bubble.y)
            )
        } else {
            // Draw normal bubble with gradient
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        bubble.color.copy(alpha = 0.8f),
                        bubble.color.copy(alpha = 0.4f)
                    ),
                    center = Offset(bubble.x - bubble.radius * 0.3f, bubble.y - bubble.radius * 0.3f),
                    radius = bubble.radius
                ),
                radius = bubble.radius,
                center = Offset(bubble.x, bubble.y)
            )
            
            // Draw highlight
            drawCircle(
                color = Color.White.copy(alpha = 0.6f),
                radius = bubble.radius * 0.3f,
                center = Offset(bubble.x - bubble.radius * 0.3f, bubble.y - bubble.radius * 0.3f)
            )
        }
    }
}