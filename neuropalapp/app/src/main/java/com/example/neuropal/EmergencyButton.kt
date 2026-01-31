package com.example.neuropal

import android.Manifest
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.neuropal.services.EmergencyNotificationService
import com.example.neuropal.services.EmergencyResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun EmergencyButton(
    auth: FirebaseAuth,
    db: FirebaseFirestore,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isPressed by remember { mutableStateOf(false) }
    var isSendingEmergency by remember { mutableStateOf(false) }
    var emergencyStatus by remember { mutableStateOf("") }
    
    // Location service and emergency notification service
    val locationService = remember { LocationService(context, auth, db) }
    val emergencyService = remember { EmergencyNotificationService(context) }
    
    // Permission launcher
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        Log.d("EmergencyButton", "📋 Permission request result received")
        
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val coarseLocationGranted = permissions[Manifest.permission.ACCESS_COARSE_LOCATION] ?: false
        
        Log.d("EmergencyButton", "📍 Fine location granted: $fineLocationGranted")
        Log.d("EmergencyButton", "📍 Coarse location granted: $coarseLocationGranted")
        
        if (fineLocationGranted || coarseLocationGranted) {
            Log.d("EmergencyButton", "✅ Location permission granted, sending emergency...")
            // Permission granted, send emergency alert with SMS
            coroutineScope.launch {
                isSendingEmergency = true
                emergencyStatus = "Getting location..."
                
                val userId = auth.currentUser?.uid
                if (userId != null) {
                    // Get current location and send emergency alert
                    locationService.getCurrentLocation { latitude, longitude ->
                        Log.d("EmergencyButton", "📍 Location obtained: $latitude, $longitude")
                        emergencyStatus = "Sending alert..."
                        
                        emergencyService.triggerEmergencyAlert(
                            userId = userId,
                            latitude = latitude,
                            longitude = longitude,
                            source = "Emergency Button"
                        ) { result ->
                            isSendingEmergency = false
                            emergencyStatus = ""
                            
                            when (result) {
                                is EmergencyResult.Success -> {
                                    Log.d("EmergencyButton", "✅ Emergency alert with SMS sent successfully!")
                                    Toast.makeText(context, "Emergency alert sent!", Toast.LENGTH_LONG).show()
                                }
                                is EmergencyResult.SmsError -> {
                                    Log.w("EmergencyButton", "⚠️ Emergency saved but SMS failed: ${result.error}")
                                    Toast.makeText(context, "Emergency alert saved. SMS error: ${result.error}", Toast.LENGTH_LONG).show()
                                }
                                is EmergencyResult.Error -> {
                                    Log.e("EmergencyButton", "❌ Emergency alert failed: ${result.error}")
                                    Toast.makeText(context, "Emergency alert failed: ${result.error}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                } else {
                    isSendingEmergency = false
                    emergencyStatus = ""
                    Log.e("EmergencyButton", "❌ User not authenticated")
                    Toast.makeText(context, "User not authenticated", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            Log.w("EmergencyButton", "❌ Location permission denied by user")
            Toast.makeText(context, "Location permission required for emergency alerts", Toast.LENGTH_LONG).show()
        }
    }
    
    // Function to get required permissions based on Android version
    fun getRequiredLocationPermissions(): Array<String> {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            // Android 12+ - Request precise location explicitly
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            // Android 11 and below
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }
    
    // Animation for pulsing effect
    val infiniteTransition = rememberInfiniteTransition(label = "emergency_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = EaseInOut),
            repeatMode = RepeatMode.Reverse
        ),
        label = "emergency_scale"
    )
    
    // Press animation
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = tween(100),
        label = "press_scale"
    )

    Card(
        modifier = modifier
            .size(120.dp)
            .scale(scale * pressScale),
        shape = CircleShape,
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFFF1744), // Bright red for emergency
            contentColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Color(0xFFFF1744),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Button(
                onClick = {
                    if (isSendingEmergency) {
                        Log.d("EmergencyButton", "⚠️ Emergency already in progress, ignoring click")
                        return@Button
                    }
                    
                    Log.d("EmergencyButton", "🚨 EMERGENCY BUTTON CLICKED")
                    
                    // Check if location permission is granted
                    val hasLocationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    
                    Log.d("EmergencyButton", "📍 Location permission granted: $hasLocationPermission")
                    
                    if (hasLocationPermission) {
                        Log.d("EmergencyButton", "✅ Permission granted, sending emergency alert with SMS...")
                        // Permission already granted, send emergency alert with SMS
                        coroutineScope.launch {
                            isSendingEmergency = true
                            emergencyStatus = "Getting location..."
                            
                            val userId = auth.currentUser?.uid
                            if (userId != null) {
                                // Get current location and send emergency alert
                                locationService.getCurrentLocation { latitude, longitude ->
                                    Log.d("EmergencyButton", "📍 Location obtained: $latitude, $longitude")
                                    emergencyStatus = "Sending alert..."
                                    
                                    emergencyService.triggerEmergencyAlert(
                                        userId = userId,
                                        latitude = latitude,
                                        longitude = longitude,
                                        source = "Emergency Button"
                                    ) { result ->
                                        isSendingEmergency = false
                                        emergencyStatus = ""
                                        
                                        when (result) {
                                            is EmergencyResult.Success -> {
                                                Log.d("EmergencyButton", "✅ Emergency alert with SMS sent successfully!")
                                                Toast.makeText(context, "Emergency alert sent!", Toast.LENGTH_LONG).show()
                                            }
                                            is EmergencyResult.SmsError -> {
                                                Log.w("EmergencyButton", "⚠️ Emergency saved but SMS failed: ${result.error}")
                                                Toast.makeText(context, "Emergency alert saved. SMS error: ${result.error}", Toast.LENGTH_LONG).show()
                                            }
                                            is EmergencyResult.Error -> {
                                                Log.e("EmergencyButton", "❌ Emergency alert failed: ${result.error}")
                                                Toast.makeText(context, "Emergency alert failed: ${result.error}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    }
                                }
                            } else {
                                isSendingEmergency = false
                                emergencyStatus = ""
                                Log.e("EmergencyButton", "❌ User not authenticated")
                                Toast.makeText(context, "User not authenticated", Toast.LENGTH_LONG).show()
                            }
                        }
                    } else {
                        Log.d("EmergencyButton", "❌ No location permission, requesting permissions...")
                        // Request location permission with precise location for Android 12+
                        locationPermissionLauncher.launch(getRequiredLocationPermissions())
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Transparent,
                    contentColor = Color.White
                ),
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (isSendingEmergency) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(32.dp),
                            strokeWidth = 3.dp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = emergencyStatus.ifEmpty { "Sending..." },
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = "Emergency",
                            modifier = Modifier.size(32.dp),
                            tint = Color.White
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "SOS",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
    
    // Cleanup when composable is disposed
    DisposableEffect(Unit) {
        onDispose {
            emergencyService.cleanup()
        }
    }
}