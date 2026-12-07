package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FloatingEmojiParticle
import com.example.data.model.WATCH_PARTY_EMOJIS
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.ElevatedGlass
import com.example.ui.theme.IceWhite
import com.example.ui.theme.OledVoid
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 60fps floating scene emoji particle overlay rendered transparently above the Netflix player.
 */
@Composable
fun FloatingEmojiOverlay(
    particles: List<FloatingEmojiParticle>,
    onParticleFinished: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()

        particles.forEach { particle ->
            key(particle.id) {
                val progress = remember { Animatable(0f) }
                val popScale = remember { Animatable(0.3f) }

                LaunchedEffect(particle.id) {
                    launch {
                        popScale.animateTo(
                            targetValue = 1.15f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                        )
                        popScale.animateTo(
                            targetValue = 0.92f,
                            animationSpec = tween(durationMillis = 2000, easing = LinearEasing)
                        )
                    }
                    progress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 2400, easing = LinearEasing)
                    )
                    onParticleFinished(particle.id)
                }

                val p = progress.value
                val startX = widthPx * particle.startXFraction.coerceIn(0.12f, 0.88f)
                val swayPx = with(density) { particle.swayAmplitudeDp.dp.toPx() }
                val xPx = startX + (sin(p * 2.0 * PI) * swayPx).toFloat()
                val yPx = heightPx * (0.82f - 0.68f * p)
                val alphaVal = when {
                    p < 0.12f -> (p / 0.12f).coerceIn(0f, 1f)
                    p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
                    else -> 1f
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                        .alpha(alphaVal)
                        .scale(popScale.value)
                ) {
                    Text(
                        text = particle.emoji,
                        fontSize = 34.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = OledVoid.copy(alpha = 0.65f)
                    ) {
                        Text(
                            text = particle.senderName,
                            style = MaterialTheme.typography.labelSmall,
                            color = IceWhite.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Quick-tap Emoji Reaction bar (😂, 😱, ❤️, 🔥, 😭, 👏) embedded inside the translucent cinema HUD.
 */
@Composable
fun EmojiReactionBar(
    onEmojiTap: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = ElevatedGlass.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, CinemaBorder.copy(alpha = 0.75f)),
        shadowElevation = 8.dp,
        modifier = modifier.testTag("emoji_reaction_bar")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WATCH_PARTY_EMOJIS.forEachIndexed { index, emoji ->
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable { onEmojiTap(emoji) }
                        .testTag("emoji_button_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = 22.sp
                    )
                }
            }
        }
    }
}
