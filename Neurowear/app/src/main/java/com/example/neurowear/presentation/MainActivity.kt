package com.example.neurowear.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.wear.compose.material.*
import com.example.neurowear.data.FirebaseDataClient
import com.example.neurowear.navigation.WearNavigation
import com.example.neurowear.presentation.theme.NeuroPalTheme
import com.example.neurowear.sensors.FallDetectionService
import com.example.neurowear.utils.ScreenManager

class MainActivity : ComponentActivity() {
    
    private var firebaseDataClient: FirebaseDataClient? = null
    private var fallDetectionService: FallDetectionService? = null
    private lateinit var screenManager: ScreenManager
    
    // Permission launcher for runtime permissions
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.values.all { it }
        if (allGranted) {
            // All permissions granted, start the data client and fall detection
            firebaseDataClient?.startListening()
            initializeFallDetection()
        } else {
            // Handle permission denial - app will work with limited functionality
        }
    }
    
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        
        Log.d("MainActivity", "🚀 MainActivity onCreate started")
        
        // Initialize screen manager
        screenManager = ScreenManager(this)
        
        // Use Firebase directly instead of Data Layer
        firebaseDataClient = FirebaseDataClient(this)
        
        // Clear auth state to force manual user selection
        val authManager = com.example.neurowear.auth.WearAuthManager(this)
        authManager.clearAuthState()
        
        setContent {
            NeuroPalWearApp(
                firebaseDataClient = firebaseDataClient!!,
                fallDetectionService = fallDetectionService,
                screenManager = screenManager,
                activity = this@MainActivity
            )
        }
        
        Log.d("MainActivity", "📱 UI content set, requesting permissions...")
        
        // Request permissions and start listening
        requestPermissionsAndStart()
    }
    
    override fun onDestroy() {
        super.onDestroy()
        fallDetectionService?.stopSensors() // Use stopSensors instead of stopMonitoring
        screenManager.cleanup()
    }
    
    private fun requestPermissionsAndStart() {
        val requiredPermissions = arrayOf(
            Manifest.permission.INTERNET,
            Manifest.permission.WAKE_LOCK,
            Manifest.permission.VIBRATE,
            // Add location permissions for emergency GPS
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            // Add sensor permissions for fall detection
            Manifest.permission.BODY_SENSORS,
            Manifest.permission.ACTIVITY_RECOGNITION,
            Manifest.permission.HIGH_SAMPLING_RATE_SENSORS
        )
        
        val permissionsToRequest = requiredPermissions.filter { permission ->
            ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
        }
        
        if (permissionsToRequest.isEmpty()) {
            // All permissions already granted
            firebaseDataClient?.startListening()
            initializeFallDetection()
        } else {
            // Request missing permissions
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }
    
    private fun initializeFallDetection() {
        Log.d("MainActivity", "🚨 Initializing fall detection service...")
        
        fallDetectionService = FallDetectionService(
            context = this,
            testMode = false, // Use normal thresholds
            debugMode = false // Allow emergency triggers when monitoring is on
        )
        
        // Always start sensors for debug data collection
        Log.d("MainActivity", "▶️ Starting fall detection sensors...")
        fallDetectionService?.startMonitoring() // This will start sensors and enable monitoring
        Log.d("MainActivity", "✅ Fall detection initialization complete")
    }
}

@Composable
fun NeuroPalWearApp(
    firebaseDataClient: FirebaseDataClient,
    fallDetectionService: FallDetectionService?,
    screenManager: ScreenManager,
    activity: MainActivity
) {
    NeuroPalTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colors.background)
        ) {
            // Use Firebase directly
            WearNavigation(
                firebaseDataClient = firebaseDataClient,
                fallDetectionService = fallDetectionService,
                screenManager = screenManager,
                activity = activity
            )
        }
    }
}