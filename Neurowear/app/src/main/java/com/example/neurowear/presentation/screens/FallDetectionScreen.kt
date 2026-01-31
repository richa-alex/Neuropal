package com.example.neurowear.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.*
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.delay

/**
 * Fall Detection Confirmation Screen
 * Shows when a fall is detected and gives user option to cancel emergency
 */
@Composable
fun FallDetectionScreen(
    fallConfidence: Float,
    impactMagnitude: Float,
    onCancelFall: () -> Unit,
    onConfirmEmergency: () -> Unit,
    modifier: Modifier = Modifier
) {
    var countdown by remember { mutableStateOf(10) }
    var isActive by remember { mutableStateOf(true) }
    var emergencySent by remember { mutableStateOf(false) }

    // Countdown timer
    LaunchedEffect(isActive) {
        if (isActive && !emergencySent) {
            while (countdown > 0) {
                delay(1000)
                countdown--
            }
            if (countdown == 0) {
                emergencySent = true
                onConfirmEmergency()
            }
        }
    }
    
    // Auto-return to home after showing confirmation
    LaunchedEffect(emergencySent) {
        if (emergencySent) {
            delay(3000) // Show confirmation for 3 seconds
            onCancelFall() // This will clean up and return to home
        }
    }

    // Handle back button press to cancel fall
    BackHandler {
        if (!emergencySent) {
            isActive = false
            onCancelFall()
        }
    }

    if (emergencySent) {
        // Show SOS sent confirmation
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Green.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "✅",
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                
                Spacer(modifier = Modifier.height(8.dp))
                
                Text(
                    text = "SOS SENT!",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Text(
                    text = "Emergency alert sent\nto caregivers",
                    color = Color.White,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        // Show fall detection countdown screen
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Red.copy(alpha = 0.9f)),
            contentAlignment = Alignment.Center
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            // Warning Icon and Title - Compact
            Text(
                text = "⚠️ FALL DETECTED",
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Countdown Circle - Larger and more prominent
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.3f))
            ) {
                Text(
                    text = countdown.toString(),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Emergency in ${countdown}s",
                color = Color.White,
                fontSize = 10.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons - Larger and more accessible
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Cancel Button - Larger and more prominent
                Button(
                    onClick = {
                        isActive = false
                        onCancelFall()
                    },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = Color.White,
                        contentColor = Color.Red
                    ),
                    modifier = Modifier.size(width = 100.dp, height = 36.dp)
                ) {
                    Text(
                        text = "I'm OK",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Emergency Button - Larger and more prominent
                Button(
                    onClick = {
                        isActive = false
                        emergencySent = true
                        onConfirmEmergency()
                    },
                    colors = ButtonDefaults.buttonColors(
                        backgroundColor = Color.Red.copy(alpha = 0.8f),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.size(width = 100.dp, height = 36.dp)
                ) {
                    Text(
                        text = "HELP",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Debug info - Smaller and at bottom
            Text(
                text = "${fallConfidence.toInt()}% • ${impactMagnitude.toInt()}m/s²",
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 8.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
}

/**
 * Fall Detection Status Indicator
 * Shows current fall detection status on main screen
 */
@Composable
fun FallDetectionStatusIndicator(
    isEnabled: Boolean,
    isMonitoring: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        // Status indicator dot
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !isEnabled -> Color.Gray
                        isMonitoring -> Color.Green
                        else -> Color.Yellow
                    }
                )
        )

        // Status text
        Text(
            text = when {
                !isEnabled -> "Fall Detection Off"
                isMonitoring -> "Fall Detection Active"
                else -> "Fall Detection Starting..."
            },
            color = MaterialTheme.colors.onSurface,
            fontSize = 10.sp
        )
    }
}

/**
 * Fall Detection Settings Card
 */
@Composable
fun FallDetectionSettingsCard(
    isEnabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    sensorStatus: Map<String, Boolean>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        onClick = { onToggleEnabled(!isEnabled) }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fall Detection",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                
                Switch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.size(24.dp)
                )
            }

            // Sensor status
            if (isEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SensorStatusRow("Accelerometer", sensorStatus["accelerometer"] ?: false)
                    SensorStatusRow("Gyroscope", sensorStatus["gyroscope"] ?: false)
                    SensorStatusRow("Monitoring", sensorStatus["monitoring"] ?: false)
                }
            }
        }
    }
}

@Composable
private fun SensorStatusRow(
    sensorName: String,
    isAvailable: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (isAvailable) Color.Green else Color.Red)
        )
        
        Text(
            text = sensorName,
            fontSize = 8.sp,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
        )
    }
}