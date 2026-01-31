package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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

data class MemoryCard(
    val id: Int,
    val emoji: String,
    val isFlipped: Boolean = false,
    val isMatched: Boolean = false
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun MemoryMatchGame(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    
    fun createMemoryCards(): List<MemoryCard> {
        val emojis = listOf("🐶", "🐱", "🐭", "🐹", "🐰", "🦊", "🐻", "🐼")
        val pairs = (emojis + emojis).shuffled()
        return pairs.mapIndexed { index, emoji ->
            MemoryCard(id = index, emoji = emoji)
        }
    }
    
    var cards by remember { mutableStateOf(createMemoryCards()) }
    var flippedCards by remember { mutableStateOf<List<Int>>(emptyList()) }
    var moves by remember { mutableStateOf(0) }
    var matches by remember { mutableStateOf(0) }
    var gameWon by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    fun resetGame() {
        cards = createMemoryCards()
        flippedCards = emptyList()
        moves = 0
        matches = 0
        gameWon = false
        isProcessing = false
    }

    fun flipCard(index: Int) {
        if (isProcessing || cards[index].isFlipped || cards[index].isMatched) return
        if (flippedCards.size >= 2) return

        cards = cards.mapIndexed { i, card ->
            if (i == index) card.copy(isFlipped = true) else card
        }
        flippedCards = flippedCards + index

        if (flippedCards.size == 2) {
            moves++
            isProcessing = true
            
            coroutineScope.launch {
                delay(1000) // Show cards for 1 second
                
                val firstCard = cards[flippedCards[0]]
                val secondCard = cards[flippedCards[1]]
                
                if (firstCard.emoji == secondCard.emoji) {
                    // Match found
                    cards = cards.mapIndexed { i, card ->
                        if (i in flippedCards) card.copy(isMatched = true) else card
                    }
                    matches++
                    
                    if (matches == 8) { // All pairs matched
                        gameWon = true
                        // Save score
                        val userId = auth.currentUser?.uid
                        if (userId != null) {
                            db.collection("users").document(userId)
                                .collection("game_data").document("memory_match")
                                .set(mapOf(
                                    "moves" to moves,
                                    "timestamp" to System.currentTimeMillis()
                                ))
                        }
                    }
                } else {
                    // No match, flip back
                    cards = cards.mapIndexed { i, card ->
                        if (i in flippedCards) card.copy(isFlipped = false) else card
                    }
                }
                
                flippedCards = emptyList()
                isProcessing = false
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
                text = "🧠 Memory Match",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            
            IconButton(onClick = { resetGame() }) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Reset",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Stats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Text(
                    text = "Moves: $moves",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {
                Text(
                    text = "Matches: $matches/8",
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Game Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            itemsIndexed(
                items = cards,
                key = { _, card -> card.id }
            ) { index, card ->
                MemoryCardItem(
                    card = card,
                    onClick = { flipCard(index) }
                )
            }
        }

        // Instructions
        if (moves == 0) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = "💡 Tap cards to flip them and find matching pairs!",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Win Dialog
    if (gameWon) {
        AlertDialog(
            onDismissRequest = { },
            title = {
                Text(
                    text = "🎉 Congratulations!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "You found all pairs in $moves moves!\nGreat memory skills!",
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                Button(
                    onClick = { resetGame() }
                ) {
                    Text("Play Again")
                }
            },
            dismissButton = {
                TextButton(onClick = onBack) {
                    Text("Back to Games")
                }
            }
        )
    }
}

@Composable
fun MemoryCardItem(
    card: MemoryCard,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (card.isFlipped || card.isMatched) 1f else 0.95f,
        animationSpec = tween(200),
        label = "card_scale"
    )

    Card(
        modifier = Modifier
            .aspectRatio(1f)
            .scale(scale)
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                card.isMatched -> Color(0xFF4CAF50).copy(alpha = 0.3f)
                card.isFlipped -> Color(0xFF2196F3).copy(alpha = 0.3f)
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (card.isFlipped || card.isMatched) 8.dp else 4.dp
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            if (card.isFlipped || card.isMatched) {
                Text(
                    text = card.emoji,
                    fontSize = 32.sp
                )
            } else {
                Text(
                    text = "?",
                    fontSize = 32.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}