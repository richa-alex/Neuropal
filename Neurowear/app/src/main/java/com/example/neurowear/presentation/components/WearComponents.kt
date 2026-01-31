package com.example.neurowear.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*

/**
 * Reusable components for the NeuroPal Wear OS app
 */

/**
 * Large circular button optimized for watch interaction (minimum 44dp)
 */
@Composable
fun WearButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.primaryButtonColors(),
    content: @Composable BoxScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.size(48.dp), // Exceeds minimum 44dp touch target
        enabled = enabled,
        colors = colors,
        shape = CircleShape,
        content = content
    )
}

/**
 * Compact button for secondary actions
 */
@Composable
fun WearCompactButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.secondaryButtonColors(),
    content: @Composable BoxScope.() -> Unit
) {
    CompactButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        content = content
    )
}

/**
 * Card component for displaying information
 */
@Composable
fun WearCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    backgroundPainter: Painter? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        backgroundPainter = backgroundPainter ?: CardDefaults.cardBackgroundPainter(),
        content = content
    )
}

/**
 * Emergency-styled button with red accent
 */
@Composable
fun EmergencyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        enabled = enabled,
        colors = ButtonDefaults.primaryButtonColors(
            backgroundColor = Color(0xFFFF5252)
        ),
        shape = CircleShape,
        content = content
    )
}

/**
 * Text component with appropriate sizing for watch displays
 */
@Composable
fun WearText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colors.onBackground,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.body1,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = style,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow
    )
}

/**
 * Loading indicator for data fetching states
 */
@Composable
fun WearLoadingIndicator(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            strokeWidth = 2.dp
        )
    }
}

/**
 * Error message display
 */
@Composable
fun WearErrorMessage(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        WearText(
            text = message,
            style = MaterialTheme.typography.body2,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colors.error
        )
        
        if (onRetry != null) {
            Spacer(modifier = Modifier.height(8.dp))
            WearCompactButton(
                onClick = onRetry
            ) {
                WearText("Retry", style = MaterialTheme.typography.button)
            }
        }
    }
}