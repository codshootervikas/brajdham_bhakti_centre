package com.vikas.brajdhambhakticentre.ui.common

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vikas.brajdhambhakticentre.R

private val BdSaffron = Color(0xFFC75B12)
private val BdGold = Color(0xFFD49A2A)
private val BdGlowGold = Color(0xFFF6D27F)

/**
 * Unique animated Saffron-Gold shimmering progress bar used across the whole app.
 */
@Composable
fun BrajdhamProgressBar(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "bd_progress")
    val fraction by transition.animateFloat(
        initialValue = -0.42f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bd_progress_pos"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(BdGold.copy(alpha = 0.22f))
    ) {
        val barWidth = maxWidth * 0.42f
        val barOffset = maxWidth * fraction
        val barBrush = Brush.horizontalGradient(
            colors = listOf(BdSaffron, BdGlowGold, BdGold, BdSaffron)
        )
        Box(
            modifier = Modifier
                .offset(x = barOffset)
                .width(barWidth)
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(barBrush)
        )
    }
}

/**
 * Clean devotional modal loading overlay with logo, animated Brajdham progress bar, and status message.
 */
@Composable
fun BrajdhamLoadingOverlay(
    message: String = "Please wait...",
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {},
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, BdGold.copy(alpha = 0.65f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val pulseTransition = rememberInfiniteTransition(label = "bd_logo_pulse")
                val logoScale by pulseTransition.animateFloat(
                    initialValue = 0.96f,
                    targetValue = 1.06f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "bd_logo_scale"
                )
                Image(
                    painter = painterResource(id = R.drawable.brajdham_logo),
                    contentDescription = "Brajdham Bhakti Centre",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 140.dp, height = 52.dp)
                        .scale(logoScale)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                BrajdhamProgressBar()
                Text(
                    text = "Hare Krishna • Please wait",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
