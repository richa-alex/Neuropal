package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class ShapeType {
    CIRCLE, SQUARE, TRIANGLE, STAR, HEART
}

data class GameShape(
    val type: ShapeType,
    val color: Color,
    val id: Int
)

data class ShapeBox(
    val type: ShapeType,
    val color: Color,
    val shapes: MutableList<GameShape> = mutableListOf()
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun ShapeSorterGame(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    
    // Game state
    var gameState by remember { mutableStateOf("playing") } // playing, won, lost
    var score by remember { mutableStateOf(0) }
    var level by remember { mutableStateOf(1) }
    var timeLeft by remember { mutableStateOf(60) }
    var isGameActive by remember { mutableStateOf(true) }
    
    // Shapes and boxes
    var availableShapes by remember { mutableStateOf(generateRandomShapes(2)) } // Start with fewer shapes
    var shapeBoxes by remember { mutableStateOf(generateShapeBoxes()) }
    var selectedShape by remember { mutableStateOf<GameShape?>(null) }
    
    // Animation states
    var celebrationScale by remember { mutableStateOf(1f) }
    val celebrationAnimation = animateFloatAsState(
        targetValue = celebrationScale,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
    )
    
    // Timer
    LaunchedEffect(isGameActive) {
        if (isGameActive && timeLeft > 0) {
            while (timeLeft > 0 && isGameActive) {
                delay(1000)
                timeLeft--
            }
            if (timeLeft <= 0) {
                gameState = "lost"
                isGameActive = false
            }
        }
    }
    
    // Check win condition
    LaunchedEffect(availableShapes) {
        if (availableShapes.isEmpty() && isGameActive) {
            gameState = "won"
            isGameActive = false
            
            // Award points and XP
            val pointsEarned = score * 10
            val xpEarned = level * 15
            
            try {
                val userId = auth.currentUser?.uid
                if (userId != null) {
                    // Award points
                    com.example.neuropal.timebank.TimeBankUtils.awardMinutes(
                        db, userId, pointsEarned, "Shape Sorter Game completion"
                    )
                    
                    // Award XP
                    com.example.neuropal.gamification.GamificationUtils.awardXP(
                        db, userId, xpEarned, "Shape Sorter Game"
                    )
                    
                    android.widget.Toast.makeText(
                        context, 
                        "Great job! +$pointsEarned min, +$xpEarned XP", 
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                // Handle error silently
            }
            
            celebrationScale = 1.2f
            delay(200)
            celebrationScale = 1f
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFF3E0))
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
                    tint = Color(0xFF2196F3)
                )
            }
            
            Text(
                text = "🔷 Shape Sorter",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF2196F3)
            )
            
            Column(
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "⏰ ${timeLeft}s",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (timeLeft <= 10) Color(0xFFF44336) else Color(0xFF666666)
                )
                Text(
                    text = "🏆 $score",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2196F3)
                )
            }
        }
        
        // Game instructions
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Text(
                text = "Drag shapes to matching boxes! Sort by shape type and color.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(12.dp),
                color = Color(0xFF666666)
            )
        }
        
        when (gameState) {
            "playing" -> {
                // Shape boxes (targets)
                Text(
                    text = "Sort into these boxes:",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF333333),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    items(shapeBoxes.size) { index ->
                        val box = shapeBoxes[index]
                        ShapeBoxComponent(
                            box = box,
                            selectedShape = selectedShape,
                            onShapeDropped = { shape ->
                                if (shape.type == box.type && shape.color == box.color) {
                                    // Correct match
                                    box.shapes.add(shape)
                                    availableShapes = availableShapes.filter { it.id != shape.id }
                                    score += 10
                                    selectedShape = null
                                    
                                    // Generate new shapes if needed
                                    if (availableShapes.size < 3) {
                                        availableShapes = availableShapes + generateRandomShapes(1)
                                    }
                                } else {
                                    // Wrong match
                                    selectedShape = null
                                    android.widget.Toast.makeText(context, "Wrong box! Try again.", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
                
                // Scroll hint for boxes
                if (shapeBoxes.size > 4) {
                    Text(
                        text = "← Swipe to see more boxes →",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF666666),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    )
                }
                
                // Available shapes to sort
                Text(
                    text = "Shapes to sort:",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF333333),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(availableShapes.size) { index ->
                        val shape = availableShapes[index]
                        ShapeComponent(
                            shape = shape,
                            isSelected = selectedShape?.id == shape.id,
                            onClick = { selectedShape = if (selectedShape?.id == shape.id) null else shape }
                        )
                    }
                }
            }
            
            "won" -> {
                GameEndScreen(
                    title = "🎉 Excellent!",
                    message = "You sorted all the shapes correctly!",
                    score = score,
                    onPlayAgain = {
                        // Reset game
                        gameState = "playing"
                        score = 0
                        level++
                        timeLeft = 60
                        isGameActive = true
                        availableShapes = generateRandomShapes(2)
                        shapeBoxes = generateShapeBoxes()
                        selectedShape = null
                    },
                    onBack = onBack,
                    celebrationScale = celebrationAnimation.value
                )
            }
            
            "lost" -> {
                GameEndScreen(
                    title = "⏰ Time's Up!",
                    message = "Good try! Practice makes perfect.",
                    score = score,
                    onPlayAgain = {
                        // Reset game
                        gameState = "playing"
                        score = 0
                        timeLeft = 60
                        isGameActive = true
                        availableShapes = generateRandomShapes(2)
                        shapeBoxes = generateShapeBoxes()
                        selectedShape = null
                    },
                    onBack = onBack,
                    celebrationScale = 1f
                )
            }
        }
    }
}

@Composable
fun ShapeBoxComponent(
    box: ShapeBox,
    selectedShape: GameShape?,
    onShapeDropped: (GameShape) -> Unit
) {
    val isValidDrop = selectedShape != null && 
                     selectedShape.type == box.type && 
                     selectedShape.color == box.color
    
    Card(
        modifier = Modifier
            .size(80.dp)
            .clickable(enabled = selectedShape != null) {
                selectedShape?.let { onShapeDropped(it) }
            }
            .border(
                width = if (isValidDrop) 3.dp else 1.dp,
                color = if (isValidDrop) Color(0xFF4CAF50) else Color(0xFFE0E0E0),
                shape = RoundedCornerShape(12.dp)
            ),
        colors = CardDefaults.cardColors(
            containerColor = if (isValidDrop) Color(0xFF4CAF50).copy(alpha = 0.1f) else Color.White
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier.size(40.dp)
            ) {
                drawShape(box.type, box.color.copy(alpha = 0.3f), size)
            }
            
            // Show count of shapes in box
            if (box.shapes.isNotEmpty()) {
                Text(
                    text = "${box.shapes.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2196F3),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                )
            }
        }
    }
}

@Composable
fun ShapeComponent(
    shape: GameShape,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.1f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
    )
    
    Card(
        modifier = Modifier
            .size(60.dp)
            .scale(scale)
            .clickable { onClick() }
            .border(
                width = if (isSelected) 3.dp else 0.dp,
                color = Color(0xFF2196F3),
                shape = RoundedCornerShape(12.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 8.dp else 4.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier.size(40.dp)
            ) {
                drawShape(shape.type, shape.color, size)
            }
        }
    }
}

@Composable
fun GameEndScreen(
    title: String,
    message: String,
    score: Int,
    onPlayAgain: () -> Unit,
    onBack: () -> Unit,
    celebrationScale: Float
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .scale(celebrationScale),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = Color(0xFF2196F3)
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = Color(0xFF666666)
        )
        
        Spacer(modifier = Modifier.height(24.dp))
        
        Text(
            text = "Final Score: $score",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF2196F3)
        )
        
        Spacer(modifier = Modifier.height(32.dp))
        
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = onPlayAgain,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
            ) {
                Text("Play Again", color = Color.White, fontWeight = FontWeight.Bold)
            }
            
            OutlinedButton(
                onClick = onBack,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2196F3))
            ) {
                Text("Back to Games", fontWeight = FontWeight.Bold)
            }
        }
    }
}

fun DrawScope.drawShape(type: ShapeType, color: Color, canvasSize: Size) {
    val center = Offset(canvasSize.width / 2, canvasSize.height / 2)
    val radius = minOf(canvasSize.width, canvasSize.height) / 3
    
    when (type) {
        ShapeType.CIRCLE -> {
            drawCircle(
                color = color,
                radius = radius,
                center = center
            )
        }
        ShapeType.SQUARE -> {
            drawRect(
                color = color,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2)
            )
        }
        ShapeType.TRIANGLE -> {
            val path = Path().apply {
                moveTo(center.x, center.y - radius)
                lineTo(center.x - radius, center.y + radius)
                lineTo(center.x + radius, center.y + radius)
                close()
            }
            drawPath(path, color)
        }
        ShapeType.STAR -> {
            rotate(degrees = 0f, pivot = center) {
                val path = Path().apply {
                    val outerRadius = radius
                    val innerRadius = radius * 0.4f
                    val angleStep = 36f
                    
                    for (i in 0 until 10) {
                        val angle = Math.toRadians((i * angleStep).toDouble())
                        val currentRadius = if (i % 2 == 0) outerRadius else innerRadius
                        val x = center.x + (currentRadius * kotlin.math.cos(angle - Math.PI / 2)).toFloat()
                        val y = center.y + (currentRadius * kotlin.math.sin(angle - Math.PI / 2)).toFloat()
                        
                        if (i == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(path, color)
            }
        }
        ShapeType.HEART -> {
            val path = Path().apply {
                val heartWidth = radius * 1.5f
                val heartHeight = radius * 1.3f
                
                moveTo(center.x, center.y + heartHeight * 0.3f)
                
                // Left curve
                cubicTo(
                    center.x - heartWidth * 0.5f, center.y - heartHeight * 0.5f,
                    center.x - heartWidth, center.y + heartHeight * 0.1f,
                    center.x, center.y + heartHeight * 0.7f
                )
                
                // Right curve
                cubicTo(
                    center.x + heartWidth, center.y + heartHeight * 0.1f,
                    center.x + heartWidth * 0.5f, center.y - heartHeight * 0.5f,
                    center.x, center.y + heartHeight * 0.3f
                )
                
                close()
            }
            drawPath(path, color)
        }
    }
}

fun generateRandomShapes(count: Int): List<GameShape> {
    val colors = listOf(
        Color(0xFFF44336), // Red
        Color(0xFF2196F3), // Blue
        Color(0xFF4CAF50)  // Green
    )
    
    val shapes = ShapeType.values()
    
    return (1..count * 2).map { id -> // Generate 2 shapes per count level
        GameShape(
            type = shapes.random(),
            color = colors.random(),
            id = id
        )
    }
}

fun generateShapeBoxes(): List<ShapeBox> {
    val colors = listOf(
        Color(0xFFF44336), // Red
        Color(0xFF2196F3), // Blue
        Color(0xFF4CAF50)  // Green
    )
    
    val shapes = ShapeType.values() // Use all shape types
    
    return shapes.flatMap { shape ->
        colors.map { color ->
            ShapeBox(type = shape, color = color)
        }
    } // This creates 15 boxes (5 shapes × 3 colors)
}