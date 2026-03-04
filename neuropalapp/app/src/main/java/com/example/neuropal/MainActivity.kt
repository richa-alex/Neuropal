package com.example.neuropal

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.StickyNote2
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Warning
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.input.pointer.pointerInput
import com.example.neuropal.services.EmergencyNotificationService
import com.example.neuropal.services.EmergencyResult
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.shadow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.neuropal.adultuser.AdultDashboardScreen
import com.example.neuropal.services.AppBlockingManager
import com.example.neuropal.wear.PhoneDataService
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class MainActivity : ComponentActivity() {
    private lateinit var phoneDataService: PhoneDataService
    private lateinit var appBlockingManager: AppBlockingManager

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Initialize services
        phoneDataService = PhoneDataService(this)
        appBlockingManager = AppBlockingManager(this)
        
        // Start task monitoring service if app blocking is active
        if (appBlockingManager.isAppBlockingActive()) {
            try {
                val intent = Intent(this, com.example.neuropal.services.TaskMonitoringService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
                Log.d("MainActivity", "Started TaskMonitoringService")
            } catch (e: Exception) {
                Log.e("MainActivity", "Failed to start TaskMonitoringService", e)
            }
        }
        
        // Pre-warm GPS for faster emergency response
        try {
            val locationService = LocationService(this, FirebaseAuth.getInstance(), FirebaseFirestore.getInstance())
            locationService.preWarmGPS()
            Log.d("MainActivity", "GPS pre-warming initiated")
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to pre-warm GPS", e)
        }
        
        // Ensure WearDataListenerService is running
        try {
            val intent = Intent(this, com.example.neuropal.wear.WearDataListenerService::class.java)
            startService(intent)
            Log.d("MainActivity", "Started WearDataListenerService")
        } catch (e: Exception) {
            Log.e("MainActivity", "Failed to start WearDataListenerService", e)
        }
        
        // Trigger initial Wear OS data sync
        phoneDataService.syncDataToWear()
        
        setContent {
            NeuropalTheme {
                var showInitialSplash by remember { mutableStateOf(true) }
                var showAnimatedSplash by remember { mutableStateOf(false) }
                var isCheckingAuth by remember { mutableStateOf(true) }
                val navController = rememberNavController()
                val auth = FirebaseAuth.getInstance()
                val db = FirebaseFirestore.getInstance()
                var showTabs by remember { mutableStateOf(false) }
                val coroutineScope = rememberCoroutineScope()

                // Check authentication status after both splash screens
                LaunchedEffect(showInitialSplash, showAnimatedSplash) {
                    if (!showInitialSplash && !showAnimatedSplash && isCheckingAuth) {
                        try {
                            val currentUser = auth.currentUser
                            if (currentUser != null) {
                                // User is already authenticated with Firebase, get their type and navigate
                                val doc = db.collection("users").document(currentUser.uid).get().await()
                                val userType = doc.getString("type") ?: "profile_setup"
                                showTabs = userType == "child"
                                
                                // Set the start destination instead of navigating immediately
                                when (userType) {
                                    "child" -> {
                                        // Will start at "main" 
                                    }
                                    "adult" -> {
                                        // Will start at "adult_dashboard"
                                    }
                                    else -> {
                                        // Will start at "profile_setup"
                                    }
                                }
                                isCheckingAuth = false
                                return@LaunchedEffect
                            }
                            
                            // No Firebase user, try auto-login with stored credentials
                            val sharedPrefs = getSharedPreferences("neuropal_login_prefs", Context.MODE_PRIVATE)
                            val storedEmail = sharedPrefs.getString("email", null)
                            val storedPassword = sharedPrefs.getString("password", null)
                            val storedType = sharedPrefs.getString("userType", null)
                            
                            if (storedEmail != null && storedPassword != null && storedType != null) {
                                // Attempt auto-login silently
                                try {
                                    val user = auth.signInWithEmailAndPassword(storedEmail, storedPassword).await()
                                    val userId = user.user?.uid ?: throw Exception("User not found")
                                    val doc = db.collection("users").document(userId).get().await()
                                    
                                    if (!doc.exists()) {
                                        throw Exception("User data not found")
                                    }
                                    
                                    val storedUserType = doc.getString("type") ?: throw Exception("User type not found")
                                    val isAdult = storedType == "Adult"
                                    
                                    if (isAdult && storedUserType != "adult" || 
                                        !isAdult && storedUserType != "child") {
                                        throw Exception("Invalid user type for selected mode")
                                    }
                                    
                                    if (storedUserType in listOf("child", "adult") && 
                                        (doc.getString("name") == null || doc.getLong("age") == null || doc.getString("gender") == null)) {
                                        throw Exception("Please complete your profile setup")
                                    }
                                    
                                    // Auto-login successful, set flags for navigation
                                    showTabs = storedUserType == "child"
                                    isCheckingAuth = false
                                    return@LaunchedEffect
                                } catch (e: Exception) {
                                    // Auto-login failed, clear stored credentials and show login screen
                                    android.util.Log.e("MainActivity", "Auto-login failed: ${e.message}")
                                    sharedPrefs.edit().clear().apply()
                                }
                            }
                        } catch (e: Exception) {
                            // If there's an error, user will see login screen
                            android.util.Log.e("MainActivity", "Auth check failed: ${e.message}")
                        } finally {
                            isCheckingAuth = false
                        }
                    }
                }

                // Determine start destination based on auth state
                val startDestination = remember(isCheckingAuth) {
                    if (isCheckingAuth) {
                        "login" // Default while checking
                    } else {
                        val currentUser = auth.currentUser
                        if (currentUser != null) {
                            // User is authenticated, determine destination
                            "auth_redirect" // Special route to handle authenticated users
                        } else {
                            "login"
                        }
                    }
                }

                when {
                    showInitialSplash -> {
                        InitialSplashScreen {
                            showInitialSplash = false
                            showAnimatedSplash = true
                        }
                    }
                    showAnimatedSplash -> {
                        AnimatedSplashScreen {
                            showAnimatedSplash = false
                        }
                    }
                    isCheckingAuth -> {
                        // Show a simple loading screen while checking auth
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFFFFF3E0)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFF2196F3)
                            )
                        }
                    }
                    else -> {
                        NavHost(navController = navController, startDestination = startDestination) {
                            composable("auth_redirect") {
                                // Handle authenticated user redirection
                                LaunchedEffect(Unit) {
                                    try {
                                        val userId = auth.currentUser?.uid ?: throw Exception("User not found")
                                        val doc = db.collection("users").document(userId).get().await()
                                        val userType = doc.getString("type") ?: "profile_setup"
                                        showTabs = userType == "child"
                                        when (userType) {
                                            "child" -> navController.navigate("main") { 
                                                popUpTo("auth_redirect") { inclusive = true } 
                                            }
                                            "adult" -> navController.navigate("adult_dashboard") { 
                                                popUpTo("auth_redirect") { inclusive = true } 
                                            }
                                            else -> navController.navigate("profile_setup") { 
                                                popUpTo("auth_redirect") { inclusive = true } 
                                            }
                                        }
                                    } catch (e: Exception) {
                                        android.widget.Toast.makeText(
                                            this@MainActivity,
                                            "Navigation error: ${e.message}",
                                            android.widget.Toast.LENGTH_LONG
                                        ).show()
                                        navController.navigate("login") { 
                                            popUpTo("auth_redirect") { inclusive = true } 
                                        }
                                    }
                                }
                                
                                // Show loading while redirecting
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFFFFF3E0)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF2196F3)
                                    )
                                }
                            }
                        composable("login") {
                            LoginScreen(
                                onLoginSuccess = {
                                    coroutineScope.launch {
                                        try {
                                            val userId = auth.currentUser?.uid ?: throw Exception("User not found")
                                            val doc = db.collection("users").document(userId).get().await()
                                            val userType = doc.getString("type") ?: "profile_setup"
                                            showTabs = userType == "child"
                                            when (userType) {
                                                "child" -> navController.navigate("main") { popUpTo("login") { inclusive = true } }
                                                "adult" -> navController.navigate("adult_dashboard") { popUpTo("login") { inclusive = true } }
                                                else -> navController.navigate("profile_setup") { popUpTo("login") { inclusive = true } }
                                            }
                                        } catch (e: Exception) {
                                            android.widget.Toast.makeText(
                                                this@MainActivity,
                                                "Navigation error: ${e.message}",
                                                android.widget.Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                onNavigateToSignup = { navController.navigate("signup") },
                                auth = auth,
                                db = db
                            )
                        }
                        composable("signup") {
                            SignupScreen(
                                onSignupSuccess = { navController.navigate("profile_setup") },
                                auth = auth,
                                db = db
                            )
                        }
                        composable("profile_setup") {
                            ProfileSetupScreen(
                                auth = auth,
                                db = db,
                                onProfileSetupComplete = { userType ->
                                    showTabs = userType == "child"
                                    when (userType) {
                                        "child" -> navController.navigate("main") { popUpTo("profile_setup") { inclusive = true } }
                                        "adult" -> navController.navigate("adult_dashboard") { popUpTo("profile_setup") { inclusive = true } }
                                    }
                                }
                            )
                        }
                        composable("main") {
                            MainScreen(
                                auth = auth,
                                db = db,
                                navController = navController,
                                showTabs = showTabs,
                                context = this@MainActivity
                            )
                        }
                        composable("task_detail/{conceptId}/{taskId}") { backStackEntry ->
                            val conceptId = backStackEntry.arguments?.getString("conceptId") ?: ""
                            val taskId = backStackEntry.arguments?.getString("taskId") ?: ""
                            TaskDetailScreen(
                                conceptId = conceptId,
                                taskId = taskId,
                                auth = auth,
                                db = db,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("games_hub") {
                            GamesHubScreen(
                                auth = auth,
                                db = db,
                                onBack = { navController.popBackStack() },
                                onGameSelected = { gameId ->
                                    navController.navigate("game/$gameId")
                                }
                            )
                        }
                        composable("game/{gameId}") { backStackEntry ->
                            val gameId = backStackEntry.arguments?.getString("gameId") ?: "whack_a_mole"
                            when (gameId) {
                                "whack_a_mole" -> GameScreen(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                "dance_party" -> DanceGameScreen(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                "memory_match" -> MemoryMatchGame(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                "color_splash" -> ColorSplashGame(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                "bubble_pop" -> BubblePopGame(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                "shape_sorter" -> ShapeSorterGame(
                                    auth = auth,
                                    db = db,
                                    onBack = { navController.popBackStack() }
                                )
                                else -> {
                                    // Coming soon screen for other games
                                    ComingSoonGameScreen(
                                        gameName = gameId,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                        composable("adult_dashboard") {
                            AdultDashboardScreen(
                                auth = auth,
                                onLogout = {
                                    logout(this@MainActivity, auth)
                                    navController.navigate("login") { popUpTo("adult_dashboard") { inclusive = true } }
                                }
                            )
                        }
                    }
                }
            }
        }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::phoneDataService.isInitialized) {
            phoneDataService.cleanup()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.O)
@Composable
fun MainScreen(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    navController: NavController,
    showTabs: Boolean,
    context: Context
) {
    var selectedTab by remember { mutableStateOf(0) }
    var uiType by remember { mutableStateOf("child") }
    var userType by remember { mutableStateOf("child") }
    var isSidebarOpen by rememberSaveable { mutableStateOf(false) }
    var selectedSidebarItem by remember { mutableStateOf("tasks") } // tasks, health, supa_ai, settings
    var isCurrentTaskCompleted by remember { mutableStateOf(false) }
    val bottomTabs = listOf("Home", "Rewards", "Overview", "Games")
    val bottomTabIcons = listOf(
        Icons.Default.Home,
        Icons.Default.StickyNote2,
        Icons.Default.Assignment,
        Icons.Default.SmartToy
    )

    // Fetch type and ui_type from Firestore
    LaunchedEffect(Unit) {
        try {
            val userId = auth.currentUser?.uid ?: return@LaunchedEffect
            val doc = db.collection("users").document(userId).get().await()
            uiType = doc.getString("ui_type") ?: "child"
            userType = doc.getString("type") ?: "child"
            if (userType == "adult") {
                navController.navigate("adult_dashboard") { popUpTo("main") { inclusive = true } }
            }
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context,
                "Failed to load user preferences: ${e.message}",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    // Separate LaunchedEffect for periodic task checking
    LaunchedEffect(userType) {
        if (userType == "child") {
            try {
                while (true) {
                    checkCurrentTaskCompletion(auth, db) { isCompleted ->
                        isCurrentTaskCompleted = isCompleted
                    }
                    kotlinx.coroutines.delay(30000) // Check every 30 seconds
                }
            } catch (e: Exception) {
                // Silently handle cancellation when composition is disposed
                if (e !is kotlinx.coroutines.CancellationException) {
                    // Only show toast for actual errors, not cancellation
                    android.widget.Toast.makeText(
                        context,
                        "Task checking stopped: ${e.message}",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    if (userType == "child") {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFFFF3E0))
        ) {
            // Main content area (full screen)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFF3E0))
                    .padding(
                        top = if (showTabs) 80.dp else 0.dp, 
                        bottom = if (showTabs) 100.dp else 0.dp
                    )
            ) {
                when (selectedSidebarItem) {
                    "tasks" -> {
                        when (selectedTab) {
                            0 -> {
                                // Enhanced Home screen with points and level system
                                EnhancedDashboardScreen(
                                    auth = auth,
                                    db = db,
                                    onTaskClick = { conceptId, taskId ->
                                        navController.navigate("task_detail/$conceptId/$taskId")
                                    },
                                    onPlayGame = { navController.navigate("games_hub") },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            1 -> {
                                // Rewards screen with horizontal slider
                                RewardsScreen(
                                    auth = auth,
                                    db = db,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            2 -> {
                                // Today's Overview with scoring and ranking
                                TodaysOverviewScreen(
                                    auth = auth,
                                    db = db,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            3 -> {
                                // Games hub
                                GamesHubScreen(
                                    auth = auth,
                                    db = db,
                                    onBack = { /* No back needed in tab */ },
                                    onGameSelected = { gameId ->
                                        navController.navigate("game/$gameId")
                                    }
                                )
                            }
                        }
                    }
                    "health" -> {
                        HealthScreen(
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    "supa_ai" -> {
                        SupaAIScreen(
                            auth = auth,
                            db = db,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    "settings" -> {
                        SettingsScreen(
                            auth = auth,
                            db = db,
                            onLogout = { navController.navigate("login") { popUpTo("main") { inclusive = true } } },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Top bar with menu button and emergency button
            if (showTabs) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Menu button (left side)
                    IconButton(
                        onClick = { isSidebarOpen = !isSidebarOpen },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "Menu",
                            modifier = Modifier.size(24.dp),
                            tint = Color(0xFF333333)
                        )
                    }
                    
                    // Emergency button (right side)
                    IconButton(
                        onClick = {
                            // Handle emergency action with SMS
                            val context = context
                            val locationService = LocationService(context, auth, db)
                            val emergencyService = EmergencyNotificationService(context)
                            
                            if (locationService.hasLocationPermission()) {
                                // Send emergency alert with SMS
                                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                                    val userId = auth.currentUser?.uid
                                    if (userId != null) {
                                        // Get location and send emergency with SMS
                                        locationService.getCurrentLocation { latitude, longitude ->
                                            emergencyService.triggerEmergencyAlert(
                                                userId = userId,
                                                latitude = latitude,
                                                longitude = longitude,
                                                source = "MainActivity Emergency Button"
                                            ) { result ->
                                                when (result) {
                                                    is EmergencyResult.Success -> {
                                                        android.widget.Toast.makeText(context, "Emergency alert sent!", android.widget.Toast.LENGTH_LONG).show()
                                                    }
                                                    is EmergencyResult.SmsError -> {
                                                        android.widget.Toast.makeText(context, "Emergency alert saved. SMS error: ${result.error}", android.widget.Toast.LENGTH_LONG).show()
                                                    }
                                                    is EmergencyResult.Error -> {
                                                        android.widget.Toast.makeText(context, "Emergency alert failed: ${result.error}", android.widget.Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
                                        }
                                    } else {
                                        android.widget.Toast.makeText(context, "User not authenticated", android.widget.Toast.LENGTH_LONG).show()
                                    }
                                }
                            } else {
                                android.widget.Toast.makeText(context, "Location permission required for emergency alerts", android.widget.Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                Color.Red,
                                shape = androidx.compose.foundation.shape.CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Emergency",
                            modifier = Modifier.size(24.dp),
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom Mac-style taskbar (only show for tasks)
            if (showTabs && selectedSidebarItem == "tasks") {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 40.dp, vertical = 16.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Color.White.copy(alpha = 0.95f)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    bottomTabs.forEachIndexed { index, title ->
                        val isGamesTab = index == 3
                        val isEnabled = !isGamesTab || isCurrentTaskCompleted
                        
                        IconButton(
                            onClick = { 
                                if (isEnabled) {
                                    selectedTab = index
                                } else {
                                    // Show message that current task needs to be completed
                                    android.widget.Toast.makeText(
                                        context,
                                        "Complete your current task to unlock games!",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selectedTab == index) Color(0xFF2196F3).copy(alpha = 0.15f)
                                    else Color.Transparent
                                )
                        ) {
                            Icon(
                                bottomTabIcons[index],
                                contentDescription = title,
                                modifier = Modifier.size(22.dp),
                                tint = when {
                                    selectedTab == index -> Color(0xFF2196F3)
                                    !isEnabled -> Color(0xFF999999) // Disabled state
                                    else -> Color(0xFF666666)
                                }
                            )
                        }
                    }
                }
            }

            // Sidebar overlay background (scrim)
            androidx.compose.animation.AnimatedVisibility(
                visible = isSidebarOpen,
                enter = androidx.compose.animation.fadeIn(
                    animationSpec = tween(300)
                ),
                exit = androidx.compose.animation.fadeOut(
                    animationSpec = tween(300)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { isSidebarOpen = false }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { _, dragAmount ->
                                if (dragAmount < -50) {
                                    isSidebarOpen = false
                                }
                            }
                        }
                )
            }

            // Sidebar overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = isSidebarOpen,
                enter = androidx.compose.animation.slideInHorizontally(
                    initialOffsetX = { -it },
                    animationSpec = tween(300)
                ),
                exit = androidx.compose.animation.slideOutHorizontally(
                    targetOffsetX = { -it },
                    animationSpec = tween(300)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(320.dp)
                        .background(
                            Color.White,
                            shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
                        )
                        .shadow(
                            elevation = 8.dp,
                            shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
                        )
                ) {
                    SidebarContent(
                        selectedItem = selectedSidebarItem,
                        onItemSelected = { item ->
                            selectedSidebarItem = item
                            isSidebarOpen = false
                        },
                        onClose = { isSidebarOpen = false }
                    )
                }
            }
        }
    }
}


@Composable
fun SidebarContent(
    selectedItem: String,
    onItemSelected: (String) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .padding(0.dp)
    ) {
        // Header with gradient background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF2196F3),
                            Color(0xFF1976D2)
                        )
                    )
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Neuropal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "Your daily companion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        Icons.Default.Block,
                        contentDescription = "Close",
                        modifier = Modifier.size(24.dp),
                        tint = Color.White
                    )
                }
            }
        }
        
        // Menu Items with padding
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            
            SidebarMenuItem(
                icon = "📋",
                title = "Tasks",
                subtitle = "Manage your daily tasks",
                isSelected = selectedItem == "tasks",
                onClick = { onItemSelected("tasks") }
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            SidebarMenuItem(
                icon = "❤️",
                title = "Health",
                subtitle = "Track your wellness",
                isSelected = selectedItem == "health",
                onClick = { onItemSelected("health") }
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            SidebarMenuItem(
                icon = "🤖",
                title = "Supa AI",
                subtitle = "Chat with your AI assistant",
                isSelected = selectedItem == "supa_ai",
                onClick = { onItemSelected("supa_ai") }
            )
            
            Spacer(modifier = Modifier.height(12.dp))
            
            SidebarMenuItem(
                icon = "⚙️",
                title = "Settings",
                subtitle = "App preferences and account",
                isSelected = selectedItem == "settings",
                onClick = { onItemSelected("settings") }
            )
        }
        
        Spacer(modifier = Modifier.weight(1f))
        
        // Footer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = "Version 1.0",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF999999),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

@Composable
fun SidebarMenuItem(
    icon: String,
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF2196F3).copy(alpha = 0.1f) else Color.Transparent
        ),
        border = if (isSelected) androidx.compose.foundation.BorderStroke(2.dp, Color(0xFF2196F3)) else null,
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (isSelected) 4.dp else 0.dp
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon background
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        if (isSelected) Color(0xFF2196F3).copy(alpha = 0.1f) else Color(0xFFF5F5F5),
                        shape = RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = icon,
                    fontSize = 24.sp
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) Color(0xFF2196F3) else Color(0xFF333333)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF666666)
                )
            }
            
            // Selection indicator
            if (isSelected) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = "Selected",
                    modifier = Modifier.size(20.dp),
                    tint = Color(0xFF2196F3)
                )
            }
        }
    }
}


suspend fun checkCurrentTaskCompletion(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    onResult: (Boolean) -> Unit
) {
    try {
        val userId = auth.currentUser?.uid ?: return onResult(true) // Default to true if no user
        val userDoc = db.collection("users").document(userId).get().await()
        val concepts = userDoc.get("concepts") as? List<String> ?: emptyList()
        
        if (concepts.isEmpty()) {
            onResult(true) // No tasks, games are available
            return
        }
        
        val today = java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)
        val currentTime = java.time.LocalTime.now()
        
        // Find current active task
        for (conceptId in concepts) {
            val tasksSnapshot = db.collection("concepts")
                .document(conceptId)
                .collection("tasks")
                .get()
                .await()
            
            for (taskDoc in tasksSnapshot.documents) {
                val repetition = taskDoc.getString("repetition") ?: "none"
                val customDates = taskDoc.get("custom_dates") as? List<String> ?: emptyList()
                val startTime = taskDoc.getString("start_time")?.let { java.time.LocalTime.parse(it) }
                val endTime = taskDoc.getString("end_time")?.let { java.time.LocalTime.parse(it) }
                
                // Check if this task is for today and currently active
                val isForToday = repetition == "daily" || today in customDates
                val isActive = startTime != null && endTime != null && 
                              currentTime in startTime..endTime
                
                if (isForToday && isActive) {
                    // Check if this active task is completed
                    val completionsSnapshot = db.collection("concepts")
                        .document(conceptId)
                        .collection("tasks")
                        .document(taskDoc.id)
                        .collection("completions")
                        .whereEqualTo("userId", userId)
                        .get()
                        .await()
                    
                    val isCompleted = completionsSnapshot.documents.any { completion ->
                        completion.getString("status") == "done" &&
                        completion.getString("completed_at")?.startsWith(today) == true
                    }
                    
                    onResult(isCompleted) // Return completion status of active task
                    return
                }
            }
        }
        
        // No active task found, games are available
        onResult(true)
    } catch (e: Exception) {
        // On error, default to allowing games
        onResult(true)
    }
}


@Composable
fun NeuropalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF2196F3),
            secondary = Color(0xFF4CAF50),
            tertiary = Color(0xFFF06292),
            background = Color(0xFFFFF3E0),
            surface = Color.White,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onTertiary = Color.White,
            onBackground = Color.Black,
            onSurface = Color.Black,
            error = Color(0xFFF44336)
        ),
        shapes = Shapes(
            small = RoundedCornerShape(16.dp),
            medium = RoundedCornerShape(24.dp),
            large = RoundedCornerShape(32.dp)
        ),
        typography = Typography(
            titleLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Medium),
            bodyMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium)
        ),
        content = content
    )
}