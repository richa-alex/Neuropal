package com.example.neuropal

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.*
import kotlinx.coroutines.delay

@Composable
fun AnimatedSplashScreen(onTimeout: () -> Unit) {
    val textAlpha = remember { Animatable(0f) }
    val splashComposition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.splashscreen))
    
    // Run animation on infinite loop for the entire splash duration
    val progress by animateLottieCompositionAsState(
        composition = splashComposition,
        iterations = LottieConstants.IterateForever, // Loop infinitely
        speed = 1f
    )

    LaunchedEffect(Unit) {
        // Wait a bit for the Lottie animation to start
        delay(500)
        
        // Fade in app name
        textAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(1000, easing = EaseOutCubic)
        )
        
        // Keep text visible for a while (longer duration to enjoy the looping animation)
        delay(3000)
        
        // Fade out app name
        textAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(800, easing = EaseInCubic)
        )
        
        // Wait for fade out to complete
        delay(800)
        
        onTimeout()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1A1A2E)), // Dark background
        contentAlignment = Alignment.Center
    ) {
        // Lottie animation - scaled up by 2.5x using graphicsLayer
        LottieAnimation(
            composition = splashComposition,
            progress = { progress },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 2.5f
                    scaleY = 2.5f
                }
        )

        // App name with fade animation
        Text(
            text = "NEUROPAL",
            color = Color.White,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 100.dp)
                .alpha(textAlpha.value)
        )
        
        // Subtitle
        Text(
            text = "Your Daily Companion",
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 70.dp)
                .alpha(textAlpha.value * 0.8f)
        )
    }
}