package com.example.neurowear.presentation.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import com.example.neurowear.auth.WearAuthManager
import com.example.neurowear.data.ConnectionState

/**
 * User data for predefined login options
 */
data class PredefinedUser(
    val id: String,
    val displayName: String,
    val email: String,
    val password: String,
    val userType: UserType
)

enum class UserType {
    CHILD,    // Shows SOS and fall detection
    ADULT_1,  // No SOS or fall detection (supervisor)
    ADULT_2   // Shows SOS and fall detection
}

/**
 * Login screen for Wear OS with predefined user buttons
 */
@Composable
fun LoginScreen(
    connectionState: ConnectionState,
    onLoginClick: (String, String) -> Unit,
    onAnonymousLoginClick: () -> Unit,
    onUserSelected: (PredefinedUser) -> Unit = { },
    modifier: Modifier = Modifier
) {
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    val context = LocalContext.current
    val wearAuthManager = remember { WearAuthManager(context) }
    
    // Predefined users
    val predefinedUsers = listOf(
        PredefinedUser(
            id = "child1",
            displayName = "Child 1",
            email = "child1@example.com",
            password = "child1",
            userType = UserType.CHILD
        ),
        PredefinedUser(
            id = "adult1",
            displayName = "Adult 1",
            email = "adult1@example.com",
            password = "adult1",
            userType = UserType.ADULT_1
        ),
        PredefinedUser(
            id = "adult2",
            displayName = "Adult 2",
            email = "adult2@example.com",
            password = "adult2",
            userType = UserType.ADULT_2
        )
    )
    
    // Update loading state based on connection state
    LaunchedEffect(connectionState) {
        isLoading = connectionState is ConnectionState.Connecting
        errorMessage = if (connectionState is ConnectionState.Error) {
            connectionState.message
        } else null
    }
    
    ScalingLazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        // Title
        item {
            Text(
                text = "NeuroPal Login",
                style = MaterialTheme.typography.title3,
                textAlign = TextAlign.Center
            )
        }
        
        // Connection status
        item {
            when (connectionState) {
                is ConnectionState.Connecting -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Signing in...",
                            style = MaterialTheme.typography.body2,
                            color = MaterialTheme.colors.secondary
                        )
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
                is ConnectionState.Error -> {
                    Text(
                        text = connectionState.message,
                        style = MaterialTheme.typography.body2,
                        color = MaterialTheme.colors.error,
                        textAlign = TextAlign.Center
                    )
                }
                else -> {
                    Text(
                        text = "Select User:",
                        style = MaterialTheme.typography.body2,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        
        // User selection buttons
        items(predefinedUsers.size) { index ->
            val user = predefinedUsers[index]
            UserSelectionCard(
                user = user,
                isLoading = isLoading,
                onUserClick = { selectedUser ->
                    isLoading = true
                    errorMessage = null
                    
                    // Store selected user for navigation logic
                    onUserSelected(selectedUser)
                    
                    wearAuthManager.signInWithEmailAndPassword(
                        email = selectedUser.email,
                        password = selectedUser.password,
                        onSuccess = onAnonymousLoginClick, // Navigate to home
                        onError = { error ->
                            isLoading = false
                            errorMessage = "Login failed: $error"
                        }
                    )
                }
            )
        }
        
        // Error message
        item {
            errorMessage?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colors.error,
                    style = MaterialTheme.typography.body2,
                    textAlign = TextAlign.Center
                )
            }
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * User selection card component
 */
@Composable
private fun UserSelectionCard(
    user: PredefinedUser,
    isLoading: Boolean,
    onUserClick: (PredefinedUser) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = { onUserClick(user) },
        enabled = !isLoading,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // User name
            Text(
                text = user.displayName,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            
            // Email
            Text(
                text = user.email,
                fontSize = 10.sp,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                textAlign = TextAlign.Center
            )
        }
    }
}