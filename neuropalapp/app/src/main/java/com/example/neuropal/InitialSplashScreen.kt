package com.example.neuropal

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun InitialSplashScreen(onTimeout: () -> Unit) {
    // Animation states
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.8f) }
    val textOffsetY = remember { Animatable(100f) }
    val textAlpha = remember { Animatable(0f) }
    val backgroundAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Phase 1: Logo fade in with subtle scale animation
        launch {
            logoAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(1200, easing = EaseOutCubic)
            )
        }
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(1200, easing = EaseOutBack)
            )
        }
        
        // Small delay after logo appears
        delay(800)
        
        // Phase 2: Text slides up from bottom with elegant fade in
        launch {
            textOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = tween(1000, easing = EaseOutBack)
            )
        }
        launch {
            textAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(800, easing = EaseOutCubic)
            )
        }
        
        // Hold the complete screen for a moment
        delay(1500)
        
        // Phase 3: Elegant fade out everything
        launch {
            logoAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(800, easing = EaseInCubic)
            )
        }
        launch {
            textAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(800, easing = EaseInCubic)
            )
        }
        launch {
            backgroundAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(800, easing = EaseInCubic)
            )
        }
        
        // Wait for fade out to complete
        delay(800)
        
        // Proceed to next splash screen
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White,
                        Color(0xFFF8F9FA)
                    )
                )
            )
            .alpha(backgroundAlpha.value),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // AISAT Logo with scale and fade animation
            Image(
                painter = painterResource(id = R.drawable.aisatlogo),
                contentDescription = "AISAT Logo",
                modifier = Modifier
                    .size(220.dp)
                    .alpha(logoAlpha.value)
                    .scale(logoScale.value),
                contentScale = ContentScale.Fit
            )
            
            Spacer(modifier = Modifier.height(80.dp))
            
            // "Made In AISAT" text with slide up animation and gradient
            Text(
                text = "Made In AISAT",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1976D2),
                textAlign = TextAlign.Center,
                letterSpacing = 2.sp,
                modifier = Modifier
                    .alpha(textAlpha.value)
                    .offset(y = textOffsetY.value.dp)
            )
            
            // Subtle subtitle
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Excellence in Innovation",
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color(0xFF666666),
                textAlign = TextAlign.Center,
                letterSpacing = 1.sp,
                modifier = Modifier
                    .alpha(textAlpha.value * 0.8f)
                    .offset(y = textOffsetY.value.dp)
            )
        }
    }
}