package com.example.neuropal

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.FamilyRestroom
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onLoginSuccess: (String) -> Unit,
    onNavigateToSignup: () -> Unit,
    auth: FirebaseAuth,
    db: FirebaseFirestore
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("Child") }
    var isLoading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var isAnimationComplete by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    
    // Focus management
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    
    // Bubble animation states
    val numBubbles = 8
    val randomXs = remember {
        (0 until numBubbles).map { (Random.nextFloat() * 300f - 150f).dp }
    }
    val randomSizes = remember {
        (0 until numBubbles).map { (8f + Random.nextFloat() * 6f).dp }
    }
    val bubbleYs = remember { List(numBubbles) { Animatable(600f) } }
    
    // Start continuous bubble animation
    LaunchedEffect(Unit) {
        bubbleYs.forEachIndexed { index, bubble ->
            launch {
                while (true) {
                    delay(index * 800L + Random.nextLong(0, 1000))
                    bubble.snapTo(600f)
                    bubble.animateTo(
                        targetValue = -100f,
                        animationSpec = tween(4000 + Random.nextInt(2000), easing = LinearEasing)
                    )
                }
            }
        }
    }

    // SharedPreferences for storing login info
    val sharedPrefs = context.getSharedPreferences("neuropal_login_prefs", Context.MODE_PRIVATE)

    // Function to attempt login (used for both manual and auto-login)
    fun attemptLogin(email: String, password: String, userType: String) {
        // Clear focus to prevent key event issues
        focusManager.clearFocus()
        
        isLoading = true
        coroutineScope.launch {
            try {
                val user = auth.signInWithEmailAndPassword(email, password).await()
                val userId = user.user?.uid ?: throw Exception("User not found")
                val doc = db.collection("users").document(userId).get().await()
                if (!doc.exists()) {
                    error = "User data not found"
                    isLoading = false
                    sharedPrefs.edit().clear().apply()
                    return@launch
                }
                val storedUserType = doc.getString("type") ?: throw Exception("User type not found")
                val isAdult = userType == "Adult"
                if (isAdult && storedUserType != "adult" || !isAdult && storedUserType != "child") {
                    error = "Invalid user type for selected mode"
                    isLoading = false
                    sharedPrefs.edit().clear().apply()
                    return@launch
                }
                if (storedUserType in listOf("child", "adult") && (doc.getString("name") == null || doc.getLong("age") == null || doc.getString("gender") == null)) {
                    error = "Please complete your profile setup"
                    isLoading = false
                    return@launch
                }
                isLoading = false
                Toast.makeText(context, "Login successful!", Toast.LENGTH_SHORT).show()
                onLoginSuccess(storedUserType)
            } catch (e: Exception) {
                error = "Login failed: ${e.message}"
                isLoading = false
                sharedPrefs.edit().clear().apply()
            }
        }
    }

    // Just handle animation completion, no auto-filling
    LaunchedEffect(Unit) {
        isAnimationComplete = false
        kotlinx.coroutines.delay(1200)
        isAnimationComplete = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A2E))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                // Clear focus when tapping outside
                focusManager.clearFocus()
            },
        contentAlignment = Alignment.Center
    ) {
        // Background bubbles
        bubbleYs.forEachIndexed { i, y ->
            Box(
                modifier = Modifier
                    .offset(x = randomXs[i], y = y.value.dp)
                    .size(randomSizes[i])
                    .background(
                        color = if (selectedType == "Adult") Color(0xFF9C27B0).copy(alpha = 0.1f) else Color(0xFF2196F3).copy(alpha = 0.1f),
                        shape = RoundedCornerShape(2.dp)
                    )
            )
        }
        
        Box {
            Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .animateContentSize(animationSpec = tween(1200, easing = EaseOutBack)),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (selectedType == "Adult") Color(0xFFF3E5F5) else Color.White
            )
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Logo placeholder
                Image(
                    painter = painterResource(id = R.drawable.brain),
                    contentDescription = "App Logo",
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(12.dp))
                )

                Text(
                    text = "Welcome Back",
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (selectedType == "Adult") Color(0xFF9C27B0) else Color(0xFF2196F3),
                    textAlign = TextAlign.Center
                )
                
                Text(
                    text = selectedType,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (selectedType == "Adult") Color(0xFF9C27B0) else Color(0xFF2196F3),
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        emailError = if (it.isEmpty()) "Email is required" else null
                    },
                    label = { Text("Email") },
                    modifier = Modifier
                        .fillMaxWidth(),
                    enabled = isAnimationComplete && !isLoading,
                    isError = emailError != null,
                    supportingText = emailError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        passwordError = if (it.isEmpty()) "Password is required" else null
                    },
                    label = { Text("Password") },
                    modifier = Modifier
                        .fillMaxWidth(),
                    enabled = isAnimationComplete && !isLoading,
                    isError = passwordError != null,
                    supportingText = passwordError?.let { { Text(it) } },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            enabled = isAnimationComplete && !isLoading
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (passwordVisible) "Hide password" else "Show password"
                            )
                        }
                    }
                )

                error?.let {
                    Text(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }

                Button(
                    onClick = {
                        // Clear focus first to prevent key event issues
                        focusManager.clearFocus()
                        
                        emailError = if (email.isEmpty()) "Email is required" else null
                        passwordError = if (password.isEmpty()) "Password is required" else null
                        if (emailError == null && passwordError == null) {
                            sharedPrefs.edit()
                                .putString("email", email)
                                .putString("password", password)
                                .putString("userType", selectedType)
                                .apply()
                            attemptLogin(email, password, selectedType)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    enabled = !isLoading && isAnimationComplete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedType == "Adult") Color(0xFF9C27B0) else Color(0xFF2196F3)
                    )
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White
                        )
                    } else {
                        Text(
                            "Login",
                            color = Color.White
                        )
                    }
                }

                TextButton(
                    onClick = onNavigateToSignup,
                    enabled = !isLoading && isAnimationComplete
                ) {
                    Text(
                        "Don't have an account? Sign up",
                        textDecoration = TextDecoration.Underline,
                        color = if (selectedType == "Adult") Color(0xFF9C27B0) else Color(0xFF2196F3)
                    )
                }
            }
        }
        
        // Toggle button positioned relative to card
        IconButton(
            onClick = { 
                selectedType = if (selectedType == "Child") "Adult" else "Child"
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 8.dp, y = (-10).dp)
                .size(50.dp)
                .background(
                    color = if (selectedType == "Adult") Color(0xFF9C27B0) else Color(0xFF2196F3),
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = if (selectedType == "Adult") Icons.Default.Person else Icons.Default.FamilyRestroom,
                contentDescription = "Toggle user type",
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        }
    }
}