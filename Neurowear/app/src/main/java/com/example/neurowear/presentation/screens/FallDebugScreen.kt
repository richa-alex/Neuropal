package com.example.neurowear.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.*
import com.example.neurowear.sensors.FallDetectionService

/**
 * Fall Detection Debug Screen
 * Shows real-time sensor values and thresholds
 */
@Composable
fun FallDebugScreen(
    fallDetectionService: FallDetectionService?,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sensorData by remember { mutableStateOf(FallSensorData()) }
    
    // Update sensor data every 100ms
    LaunchedEffect(fallDetectionService) {
        while (true) {
            fallDetectionService?.let { service ->
                sensorData = service.getCurrentSensorData()
            }
            kotlinx.coroutines.delay(100)
        }
    }

    ScalingLazyColumn(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        // Title
        item {
            Text(
                text = "Fall Detection Debug",
                style = MaterialTheme.typography.title3,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colors.primary
            )
        }
        
        // Status
        item {
            val isMonitoring = fallDetectionService?.isMonitoringActive() ?: false
            val sensorStatus = fallDetectionService?.getSensorStatus() ?: mapOf()
            val sensorsActive = sensorStatus["sensorsActive"] ?: false
            
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isMonitoring) "🟢 EMERGENCY: ON" else "🔴 EMERGENCY: OFF",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isMonitoring) Color.Green else Color.Red
                )
                Text(
                    text = if (sensorsActive) "📊 SENSORS: ACTIVE" else "📊 SENSORS: INACTIVE",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (sensorsActive) Color.Blue else Color.Red
                )
                Text(
                    text = "🧪 Debug always works when sensors active",
                    fontSize = 8.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
                )
                if (!isMonitoring && sensorsActive) {
                    Text(
                        text = "⚠️ No emergency alerts when OFF",
                        fontSize = 8.sp,
                        color = Color.Yellow
                    )
                }
            }
        }
        
        // Accelerometer Card
        item {
            SensorCard(
                title = "📊 Accelerometer",
                currentValue = sensorData.accelMagnitude,
                threshold = 25.0f, // Show actual threshold being used
                unit = "m/s²",
                thresholdLabel = "Impact Threshold",
                isTriggered = sensorData.debugImpactMet
            )
        }
        
        // Gyroscope Card
        item {
            SensorCard(
                title = "🌀 Gyroscope", 
                currentValue = sensorData.gyroMagnitude,
                threshold = 5.0f, // Show actual threshold being used
                unit = "rad/s",
                thresholdLabel = "Rotation Threshold",
                isTriggered = sensorData.debugRotationMet
            )
        }
        
        // Low Gravity Card
        item {
            SensorCard(
                title = "🪶 Low Gravity",
                currentValue = sensorData.accelMagnitude,
                threshold = 3.0f, // Show actual threshold being used
                unit = "m/s²",
                thresholdLabel = "Free Fall Threshold",
                isTriggered = sensorData.debugLowGravityMet,
                isLowThreshold = true
            )
        }
        
        // Fall Detection Status
        item {
            FallStatusCard(
                impactMet = sensorData.debugImpactMet,
                lowGravityMet = sensorData.debugLowGravityMet,
                rotationMet = sensorData.debugRotationMet,
                inFallSequence = sensorData.inFallSequence
            )
        }
        
        // Raw Values
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colors.surface,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(12.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Raw Values",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colors.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Accel: X:${"%.1f".format(sensorData.accelX)} Y:${"%.1f".format(sensorData.accelY)} Z:${"%.1f".format(sensorData.accelZ)}",
                        fontSize = 8.sp,
                        color = MaterialTheme.colors.onSurface
                    )
                    Text(
                        text = "Gyro: X:${"%.1f".format(sensorData.gyroX)} Y:${"%.1f".format(sensorData.gyroY)} Z:${"%.1f".format(sensorData.gyroZ)}",
                        fontSize = 8.sp,
                        color = MaterialTheme.colors.onSurface
                    )
                }
            }
        }
        
        // Test Fall Button - always available
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(
                    onClick = { 
                        fallDetectionService?.triggerTestFall()
                    },
                    colors = ButtonDefaults.primaryButtonColors()
                ) {
                    Text("🧪 Test Fall", fontSize = 10.sp)
                }
                Text(
                    text = "Always works - triggers emergency if monitoring ON",
                    fontSize = 6.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center
                )
            }
        }
        
        // Back Button
        item {
            Button(
                onClick = onBackClick,
                colors = ButtonDefaults.secondaryButtonColors()
            ) {
                Text("Back", fontSize = 10.sp)
            }
        }
        
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SensorCard(
    title: String,
    currentValue: Float,
    threshold: Float,
    unit: String,
    thresholdLabel: String,
    isTriggered: Boolean,
    isLowThreshold: Boolean = false
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isTriggered) Color.Green.copy(alpha = 0.2f) else MaterialTheme.colors.surface,
                RoundedCornerShape(8.dp)
            )
            .padding(8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colors.primary
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Text(
                text = "${"%.1f".format(currentValue)} $unit",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (isTriggered) Color.Green else MaterialTheme.colors.onSurface
            )
            
            Text(
                text = "${if (isLowThreshold) "<" else ">"} $threshold $unit",
                fontSize = 8.sp,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
            )
            
            if (isTriggered) {
                Text(
                    text = "✅ TRIGGERED",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Green
                )
            }
        }
    }
}

@Composable
private fun FallStatusCard(
    impactMet: Boolean,
    lowGravityMet: Boolean,
    rotationMet: Boolean,
    inFallSequence: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (inFallSequence) Color.Red.copy(alpha = 0.3f) else MaterialTheme.colors.surface,
                RoundedCornerShape(8.dp)
            )
            .padding(8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "🚨 Fall Detection Status",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colors.primary
            )
            
            Spacer(modifier = Modifier.height(4.dp))
            
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.fillMaxWidth()
            ) {
                StatusIndicator("Impact", impactMet)
                StatusIndicator("LowG", lowGravityMet)
                StatusIndicator("Rotate", rotationMet)
            }
            
            if (inFallSequence) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "🚨 FALL SEQUENCE ACTIVE",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.Red
                )
            }
        }
    }
}

@Composable
private fun StatusIndicator(
    label: String,
    isMet: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (isMet) "✅" else "❌",
            fontSize = 12.sp
        )
        Text(
            text = label,
            fontSize = 6.sp,
            color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
        )
    }
}

// Data class for sensor information
data class FallSensorData(
    val accelX: Float = 0f,
    val accelY: Float = 0f,
    val accelZ: Float = 0f,
    val accelMagnitude: Float = 9.8f,
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val gyroZ: Float = 0f,
    val gyroMagnitude: Float = 0f,
    val inFallSequence: Boolean = false,
    // Debug status for threshold checking
    val debugImpactMet: Boolean = false,
    val debugLowGravityMet: Boolean = false,
    val debugRotationMet: Boolean = false
)