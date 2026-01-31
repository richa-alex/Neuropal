package com.example.neuropal

import android.content.Context
import android.media.SoundPool
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.airbnb.lottie.compose.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.random.Random

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun GameScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var score by remember { mutableStateOf(0) }
    var highScore by remember { mutableStateOf(0) }
    var timeLeft by remember { mutableStateOf(30) } // 30 seconds
    var gameOver by remember { mutableStateOf(false) }
    var molePosition by remember { mutableStateOf<Int?>(null) } // 0-8 for 3x3 grid
    var tapPosition by remember { mutableStateOf<Offset?>(null) }
    var showStars by remember { mutableStateOf(-1) } // Index of mole hit for stars animation
    val moleComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.stars))
    val userId = auth.currentUser?.uid ?: return
    var soundPool by remember { mutableStateOf<SoundPool?>(null) }
    var hitSoundId by remember { mutableStateOf(0) }
    var timerJob by remember { mutableStateOf<Job?>(null) }
    var moleJob by remember { mutableStateOf<Job?>(null) }

    // Load high score
    LaunchedEffect(Unit) {
        soundPool = SoundPool.Builder().setMaxStreams(1).build()
        hitSoundId = soundPool?.load(context, R.raw.hit_sound, 1) ?: 0
        db.collection("users").document(userId).collection("game_data").document("whack_a_mole")
            .get()
            .addOnSuccessListener { doc ->
                highScore = doc.getLong("high_score")?.toInt() ?: 0
            }
    }

    // Timer logic
    LaunchedEffect(gameOver) {
        if (!gameOver) {
            timerJob?.cancel()
            timerJob = coroutineScope.launch {
                while (timeLeft > 0) {
                    delay(1000)
                    timeLeft--
                }
                gameOver = true
                moleJob?.cancel()
                // Save high score
                if (score > highScore) {
                    db.collection("users").document(userId).collection("game_data")
                        .document("whack_a_mole")
                        .set(mapOf("high_score" to score))
                        .addOnSuccessListener {
                            highScore = score
                        }
                }
            }
            moleJob?.cancel()
            moleJob = coroutineScope.launch {
                while (!gameOver) {
                    molePosition = Random.nextInt(9) // 0-8
                    delay(1000) // Mole appears for 1 second
                    if (!gameOver) {
                        molePosition = null // Hide mole
                        delay(500) // Short pause before next mole
                    }
                }
            }
        }
    }

    // Handle taps
    val gridSize = 3
    val cellSizePx = with(LocalDensity.current) { 100.dp.toPx() } // Each hole is 100dp
    fun handleTap(offset: Offset) {
        if (gameOver) return
        tapPosition = offset
        val cellX = (offset.x / cellSizePx).toInt()
        val cellY = (offset.y / cellSizePx).toInt()
        if (cellX in 0..2 && cellY in 0..2) {
            val tappedIndex = cellY * gridSize + cellX
            if (tappedIndex == molePosition) {
                score++
                showStars = tappedIndex
                soundPool?.play(hitSoundId, 1f, 1f, 0, 0, 1f)
                molePosition = null // Hide mole on hit
                coroutineScope.launch {
                    delay(500) // Show stars briefly
                    showStars = -1
                }
            }
        }
        coroutineScope.launch {
            delay(200) // Show hammer briefly
            tapPosition = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Score display
            Text(
                text = "Score: $score  High Score: $highScore",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Game grid
            Canvas(
                modifier = Modifier
                    .size(300.dp) // 3x3 grid, each cell 100dp
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> handleTap(offset) }
                    }
            ) {
                drawGameGrid(
                    molePosition = molePosition,
                    tapPosition = tapPosition,
                    showStars = showStars,
                    cellSizePx = cellSizePx,
                    context = context
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Timer display
            Text(
                text = "Time Left: $timeLeft",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.secondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Back button
            Button(
                onClick = {
                    timerJob?.cancel()
                    moleJob?.cancel()
                    soundPool?.release()
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Back to Dashboard")
            }
        }

        // Stars animation for each cell
        for (index in 0 until 9) {
            if (showStars == index) {
                val cellX = (index % gridSize) * cellSizePx
                val cellY = (index / gridSize) * cellSizePx
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(LocalDensity.current) { cellX.toDp() + 25.dp },
                            y = with(LocalDensity.current) { (cellY - 50f).toDp() } // Above mole
                        )
                        .size(50.dp)
                ) {
                    LottieAnimation(
                        composition = moleComposition,
                        iterations = 1,
                        modifier = Modifier.size(50.dp)
                    )
                }
            }
        }

        // Game Over dialog
        if (gameOver) {
            AlertDialog(
                onDismissRequest = {
                    timerJob?.cancel()
                    moleJob?.cancel()
                    soundPool?.release()
                    onBack()
                },
                title = { Text("Game Over", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) },
                text = {
                    Text(
                        "Score: $score\nHigh Score: $highScore",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            timerJob?.cancel()
                            moleJob?.cancel()
                            soundPool?.release()
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Back to Dashboard")
                    }
                }
            )
        }
    }
}

private fun DrawScope.drawGameGrid(
    molePosition: Int?,
    tapPosition: Offset?,
    showStars: Int,
    cellSizePx: Float,
    context: Context
) {
    val gridSize = 3
    val holeDrawable = ContextCompat.getDrawable(context, R.drawable.hole)
    val moleDrawable = ContextCompat.getDrawable(context, R.drawable.mole)
    val hammerDrawable = ContextCompat.getDrawable(context, R.drawable.hammer)

    drawIntoCanvas { canvas ->
        // Draw 3x3 grid of holes
        for (row in 0 until gridSize) {
            for (col in 0 until gridSize) {
                val x = col * cellSizePx
                val y = row * cellSizePx
                holeDrawable?.let {
                    it.setBounds(
                        x.toInt(), y.toInt(),
                        (x + cellSizePx).toInt(), (y + cellSizePx).toInt()
                    )
                    it.draw(canvas.nativeCanvas)
                }
                // Draw mole if present
                if (molePosition == row * gridSize + col && showStars != molePosition) {
                    moleDrawable?.let {
                        it.setBounds(
                            x.toInt(), y.toInt(),
                            (x + cellSizePx).toInt(), (y + cellSizePx).toInt()
                        )
                        it.draw(canvas.nativeCanvas)
                    }
                }
            }
        }

        // Draw hammer at tap position
        tapPosition?.let { pos ->
            hammerDrawable?.let {
                it.setBounds(
                    (pos.x - cellSizePx / 2).toInt(), (pos.y - cellSizePx / 2).toInt(),
                    (pos.x + cellSizePx / 2).toInt(), (pos.y + cellSizePx / 2).toInt()
                )
                it.draw(canvas.nativeCanvas)
            }
        }
    }
}