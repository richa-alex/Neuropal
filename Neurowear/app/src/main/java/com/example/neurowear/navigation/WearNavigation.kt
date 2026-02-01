package com.example.neurowear.navigation

import android.util.Log
import androidx.compose.runtime.*
import androidx.navigation.NavHostController
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.example.neurowear.data.FirebaseDataClient
import com.example.neurowear.data.WearHealthManager
import com.example.neurowear.presentation.MainActivity
import com.example.neurowear.presentation.screens.*
import com.example.neurowear.sensors.FallDetectionService
import com.example.neurowear.utils.ScreenManager
import kotlinx.coroutines.launch

/**
 * Navigation destinations for the Wear OS companion app
 */
object WearDestinations {
    const val LOGIN = "login"
    const val HOME = "home"
    const val CURRENT_TASK = "current_task"
    const val EMERGENCY = "emergency"
    const val FALL_DETECTION = "fall_detection"
    const val FALL_DEBUG = "fall_debug"
    const val HEALTH_DEBUG = "health_debug"
    const val TASK_DEBUG = "task_debug"
}

/**
 * Main navigation composable for the Wear OS app using Firebase
 */
@Composable
fun WearNavigation(
    firebaseDataClient: FirebaseDataClient,
    fallDetectionService: FallDetectionService?,
    screenManager: ScreenManager,
    activity: MainActivity,
    navController: NavHostController = rememberSwipeDismissableNavController()
) {
    val wearData by firebaseDataClient.wearData.collectAsState()
    val connectionState by firebaseDataClient.connectionState.collectAsState()
    val scope = rememberCoroutineScope()
    
    // User state management
    var currentUser by remember { mutableStateOf<PredefinedUser?>(null) }
    
    // Health collection state - app-wide like fall detection
    val healthManager = remember { WearHealthManager(activity) }
    val healthData by healthManager.healthData.collectAsState()
    var healthSyncEnabled by remember { mutableStateOf(false) }
    
    // Fall detection state - only for non-ADULT_1 users
    var fallDetectionEnabled by remember { mutableStateOf(true) }
    var currentFallEvent by remember { mutableStateOf<FallDetectionService.FallEvent?>(null) }
    var sensorStatus by remember { mutableStateOf(mapOf<String, Boolean>()) }
    
    // Check if current user should have SOS/fall detection features
    val showEmergencyFeatures = currentUser?.userType != UserType.ADULT_1
    
    // Update sensor status periodically
    LaunchedEffect(fallDetectionService) {
        fallDetectionService?.let { service ->
            sensorStatus = service.getSensorStatus()
        }
    }
    
    // Set up fall detection callback - only if emergency features are enabled
    LaunchedEffect(fallDetectionService, showEmergencyFeatures) {
        if (showEmergencyFeatures) {
            fallDetectionService?.setFallDetectionCallback { fallEvent ->
                Log.w("WearNavigation", "🚨 Fall detected in navigation - showing UI")
                currentFallEvent = fallEvent
            }
        } else {
            // Disable fall detection for ADULT_1 users
            fallDetectionService?.stopMonitoring()
        }
    }
    
    // Health collection management - app-wide like fall detection
    LaunchedEffect(currentUser, healthSyncEnabled) {
        if (currentUser != null && healthSyncEnabled) {
            // Start health collection when user is logged in and toggle is enabled
            Log.d("WearNavigation", "Starting health collection for user: ${currentUser?.displayName}")
            val started = healthManager.startHealthCollection()
            if (started) {
                // Start 5-minute sync cycle
                healthManager.startPeriodicFirebaseSync(firebaseDataClient, currentUser?.id ?: "unknown")
            }
        } else {
            // Stop health collection when user logs out or toggle is disabled
            Log.d("WearNavigation", "Stopping health collection")
            healthManager.stopHealthCollection()
        }
    }
    
    // Load health sync preference when user changes
    LaunchedEffect(currentUser) {
        currentUser?.let { user ->
            // Load user's health sync preference from SharedPreferences
            val prefs = activity.getSharedPreferences("wear_health_prefs", android.content.Context.MODE_PRIVATE)
            healthSyncEnabled = prefs.getBoolean("health_sync_${user.id}", false)
            Log.d("WearNavigation", "Loaded health sync preference for ${user.displayName}: $healthSyncEnabled")
        }
    }
    
    // Handle back button for fall detection screen
    LaunchedEffect(currentFallEvent) {
        if (currentFallEvent != null) {
            // Override back button behavior when fall screen is showing
        }
    }
    
    // Show fall detection screen if fall is detected - only for users with emergency features
    if (showEmergencyFeatures) {
        currentFallEvent?.let { fallEvent ->
            // Keep screen on during fall detection
            LaunchedEffect(Unit) {
                screenManager.keepScreenOn(activity, "Fall detection emergency")
                screenManager.setBrightness(activity, 1.0f) // Full brightness
            }
            
            FallDetectionScreen(
                fallConfidence = fallEvent.confidence,
                impactMagnitude = fallEvent.impactMagnitude,
                onCancelFall = {
                    fallDetectionService?.cancelFallDetection()
                    currentFallEvent = null
                    // Restore normal screen behavior
                    screenManager.allowScreenOff(activity)
                    screenManager.resetBrightness(activity)
                },
                onConfirmEmergency = {
                    // Trigger emergency immediately - don't navigate to emergency screen
                    scope.launch {
                        Log.e("WearNavigation", "🚨 FALL EMERGENCY - Sending SOS automatically!")
                        firebaseDataClient.triggerEmergencyOnPhone()
                    }
                    currentFallEvent = null
                    // Restore normal screen behavior and return to home
                    screenManager.allowScreenOff(activity)
                    screenManager.resetBrightness(activity)
                    // Navigate back to home instead of emergency screen
                    navController.navigate(WearDestinations.HOME) {
                        popUpTo(WearDestinations.HOME) { inclusive = true }
                    }
                }
            )
            return
        }
    }
    
    SwipeDismissableNavHost(
        navController = navController,
        startDestination = WearDestinations.LOGIN
    ) {
        composable(WearDestinations.LOGIN) {
            LoginScreen(
                connectionState = connectionState,
                onLoginClick = { email, password ->
                    // This will be handled by the LoginScreen itself
                },
                onAnonymousLoginClick = {
                    scope.launch {
                        firebaseDataClient.loginAnonymously()
                        navController.navigate(WearDestinations.HOME) {
                            popUpTo(WearDestinations.LOGIN) { inclusive = true }
                        }
                    }
                },
                onUserSelected = { user ->
                    // Store the selected user for feature control
                    currentUser = user
                    Log.d("WearNavigation", "User selected: ${user.displayName} (${user.userType})")
                }
            )
        }
        
        composable(WearDestinations.HOME) {
            HomeScreen(
                wearData = wearData,
                connectionState = connectionState,
                currentUser = currentUser,
                showEmergencyFeatures = showEmergencyFeatures,
                fallDetectionEnabled = fallDetectionEnabled,
                fallDetectionMonitoring = if (showEmergencyFeatures) fallDetectionService?.isMonitoringActive() ?: false else false,
                healthSyncEnabled = healthSyncEnabled,
                healthData = healthData,
                onCurrentTaskClick = {
                    if (wearData?.currentTask != null) {
                        navController.navigate(WearDestinations.CURRENT_TASK)
                    }
                },
                onEmergencyClick = {
                    if (showEmergencyFeatures) {
                        navController.navigate(WearDestinations.EMERGENCY)
                    }
                },
                onFallDetectionToggle = { enabled ->
                    if (showEmergencyFeatures) {
                        fallDetectionEnabled = enabled
                        if (enabled) {
                            fallDetectionService?.startMonitoring()
                        } else {
                            fallDetectionService?.stopMonitoring() // This now only stops emergency monitoring, keeps sensors active
                        }
                        sensorStatus = fallDetectionService?.getSensorStatus() ?: mapOf()
                    }
                },
                onHealthSyncToggle = { enabled ->
                    // Save preference and update state
                    currentUser?.let { user ->
                        val prefs = activity.getSharedPreferences("wear_health_prefs", android.content.Context.MODE_PRIVATE)
                        prefs.edit().putBoolean("health_sync_${user.id}", enabled).apply()
                        healthSyncEnabled = enabled
                        Log.d("WearNavigation", "Health sync toggled for ${user.displayName}: $enabled")
                    }
                },
                onFallDebugClick = {
                    if (showEmergencyFeatures) {
                        navController.navigate(WearDestinations.FALL_DEBUG)
                    }
                },
                onTestFallClick = {
                    if (showEmergencyFeatures) {
                        // Simulate a fall detection for testing the UI
                        currentFallEvent = FallDetectionService.FallEvent(
                            timestamp = System.currentTimeMillis(),
                            confidence = 85.0f,
                            impactMagnitude = 18.5f,
                            location = "Test Fall"
                        )
                    }
                },
                onHealthDebugClick = {
                    navController.navigate(WearDestinations.HEALTH_DEBUG)
                },
                onTaskDebugClick = {
                    navController.navigate(WearDestinations.TASK_DEBUG)
                },
                sensorStatus = sensorStatus,
                onRefreshClick = {
                    scope.launch {
                        firebaseDataClient.requestDataFromPhone()
                    }
                },
                screenManager = screenManager,
                activity = activity
            )
        }
        
        composable(WearDestinations.CURRENT_TASK) {
            CurrentTaskScreen(
                currentTask = wearData?.currentTask,
                onCompleteTask = { taskId, conceptId ->
                    firebaseDataClient.completeTask(taskId, conceptId)
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable(WearDestinations.EMERGENCY) {
            EmergencyScreen(
                onTriggerEmergency = {
                    firebaseDataClient.triggerEmergencyOnPhone()
                },
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable(WearDestinations.FALL_DEBUG) {
            FallDebugScreen(
                fallDetectionService = fallDetectionService,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
        
        composable(WearDestinations.HEALTH_DEBUG) {
            HealthDebugScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        composable(WearDestinations.TASK_DEBUG) {
            TaskDebugScreen(
                wearData = wearData,
                firebaseDataClient = firebaseDataClient,
                onBackClick = {
                    navController.popBackStack()
                }
            )
        }
    }
}