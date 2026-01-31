package com.example.neuropal

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.RemoveFromQueue

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import androidx.compose.foundation.border

@Composable
fun DoodleScreen(
    modifier: Modifier = Modifier
) {
    var currentPath by remember { mutableStateOf(Path()) }
    var paths by remember { mutableStateOf(listOf<PathWithColor>()) }
    var currentColor by remember { mutableStateOf(Color.Black) }
    var previousColor by remember { mutableStateOf(Color.Black) }
    var strokeWidth by remember { mutableStateOf(4f) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showBrushSizePicker by remember { mutableStateOf(false) }
    var lastOffset by remember { mutableStateOf(Offset.Zero) }
    var isDrawing by remember { mutableStateOf(false) }
    var currentPoints by remember { mutableStateOf(listOf<Offset>()) }


    val colors = listOf(
        Color.Black,
        Color.Red,
        Color.Blue,
        Color.Green,
        Color.Yellow,
        Color.Magenta
    )

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        // Top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .border(
                    width = 2.dp,
                    color = Color(0xFF2196F3),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                )
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Clear button
            IconButton(
                onClick = {
                    paths = emptyList()
                    currentPath = Path()
                    currentPoints = emptyList()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = "Clear",
                    tint = Color(0xFF2196F3)
                )
            }

            // Brush size button
            IconButton(
                onClick = {
                    if (currentColor == Color.White) currentColor = previousColor
                    showBrushSizePicker = !showBrushSizePicker
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Brush,
                    contentDescription = "Brush Size",
                    tint = Color(0xFF2196F3)
                )
            }

            // Eraser button
            IconButton(
                onClick = {
                    if (currentColor != Color.White) previousColor = currentColor
                    currentColor = Color.White
                }
            ) {
                Icon(
                    imageVector = Icons.Default.RemoveFromQueue,
                    contentDescription = "Eraser",
                    tint = Color(0xFF2196F3)
                )
            }

            // Color picker button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(currentColor)
                    .clickable { showColorPicker = !showColorPicker }
            )
        }

        // Color picker
        if (showColorPicker) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Choose Color",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        colors.forEach { color ->
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .clickable {
                                        previousColor = currentColor
                                        currentColor = color
                                        showColorPicker = false
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Brush size picker
        if (showBrushSizePicker) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Brush Size",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..20f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Drawing canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(2.dp, Color.Gray)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                currentPath = Path()
                                currentPath.moveTo(offset.x, offset.y)
                                lastOffset = offset
                                isDrawing = true
                                currentPoints = listOf(offset)
                            },
                            onDrag = { _, dragAmount ->
                                val newOffset = lastOffset + dragAmount
                                currentPath.lineTo(newOffset.x, newOffset.y)
                                currentPoints = currentPoints + newOffset
                                lastOffset = newOffset
                            },
                            onDragEnd = {
                                paths = paths + PathWithColor(
                                    path = currentPath,
                                    color = currentColor,
                                    strokeWidth = strokeWidth,
                                    points = currentPoints
                                )
                                currentPath = Path()
                                isDrawing = false
                                currentPoints = emptyList()
                            }
                        )
                    }
            ) {
                // Draw all saved paths
                paths.forEach { pathWithColor ->
                    drawPath(
                        path = pathWithColor.path,
                        color = pathWithColor.color,
                        style = Stroke(
                            width = pathWithColor.strokeWidth,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
                
                // Draw current path in real-time
                if (isDrawing && currentPoints.isNotEmpty()) {
                    // Draw circles for each point to show real-time drawing
                    currentPoints.forEach { point ->
                        drawCircle(
                            color = currentColor,
                            radius = strokeWidth / 2,
                            center = point
                        )
                    }
                    
                    // Also draw the path for smooth lines
                    if (currentPoints.size > 1) {
                        drawPath(
                            path = currentPath,
                            color = currentColor,
                            style = Stroke(
                                width = strokeWidth,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
    }
}

data class PathWithColor(
    val path: Path,
    val color: Color,
    val strokeWidth: Float,
    val points: List<Offset> = emptyList()
)


