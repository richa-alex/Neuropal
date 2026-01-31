package com.example.neuropal

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

data class GameItem(
    val id: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val color: Color,
    val isAvailable: Boolean = true
)

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun GamesHubScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onBack: () -> Unit,
    onGameSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val games = listOf(
        GameItem(
            id = "whack_a_mole",
            title = "Whack-a-Mole",
            description = "Hit the moles as fast as you can!",
            icon = Icons.Default.Pets,
            color = Color(0xFF4CAF50) // Green
        ),
        GameItem(
            id = "dance_party",
            title = "Dance Party",
            description = "Dance to the music and have fun!",
            icon = Icons.Default.MusicNote,
            color = Color(0xFFE91E63) // Pink
        ),
        GameItem(
            id = "memory_match",
            title = "Memory Match",
            description = "Match the cards and test your memory!",
            icon = Icons.Default.Psychology,
            color = Color(0xFF2196F3) // Blue
        ),
        GameItem(
            id = "color_splash",
            title = "Color Splash",
            description = "Tap the right colors as fast as you can!",
            icon = Icons.Default.Palette,
            color = Color(0xFFFF9800) // Orange
        ),
        GameItem(
            id = "bubble_pop",
            title = "Bubble Pop",
            description = "Pop all the bubbles before they float away!",
            icon = Icons.Default.Circle,
            color = Color(0xFF9C27B0) // Purple
        ),
        GameItem(
            id = "shape_sorter",
            title = "Shape Sorter",
            description = "Sort shapes into the right boxes!",
            icon = Icons.Default.Category,
            color = Color(0xFF00BCD4) // Teal
        )
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "🎮 Fun Games",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Games Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(games) { game ->
                GameCard(
                    game = game,
                    onClick = { onGameSelected(game.id) }
                )
            }
        }
    }
}

@Composable
fun GameCard(
    game: GameItem,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .let { if (game.isAvailable) it.clickable { onClick() } else it },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = game.color,
            contentColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = game.icon,
                contentDescription = game.title,
                modifier = Modifier.size(48.dp),
                tint = Color.White
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            Text(
                text = game.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = game.description,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f),
                textAlign = TextAlign.Center,
                fontSize = 11.sp
            )
            
            if (!game.isAvailable) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Coming Soon!",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}