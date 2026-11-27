package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.IceWhite
import com.example.ui.theme.ObsidianBg

/**
 * Simple, distinctive pixel-art full owl emblem (two symmetrical eyes, rounded wings, amber beak).
 */
@Composable
fun OwlEyeLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    animateGlow: Boolean = true
) {
    val transition = rememberInfiniteTransition(label = "owl_glow")
    val glowAlpha by if (animateGlow) {
        transition.animateFloat(
            initialValue = 0.22f,
            targetValue = 0.52f,
            animationSpec = infiniteRepeatable(
                animation = tween(2000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "glow_alpha"
        )
    } else {
        remember { mutableFloatStateOf(0.35f) }
    }

    val slateBody = Color(0xFF28364A)
    val slateWing = Color(0xFF1E2A3B)
    val chestCream = Color(0xFFE6DEC8)

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cell = w / 14f

        // Subtle ambient aura behind the owl
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    ElectricCyan.copy(alpha = glowAlpha * 0.65f),
                    EmeraldGlow.copy(alpha = glowAlpha * 0.35f),
                    Color.Transparent
                ),
                center = Offset(w / 2f, h * 0.48f),
                radius = w * 0.58f
            ),
            radius = w * 0.58f,
            center = Offset(w / 2f, h * 0.48f)
        )

        fun px(gx: Int, gy: Int, color: Color, gw: Float = 0.94f, gh: Float = 0.94f) {
            drawRoundRect(
                color = color,
                topLeft = Offset(gx * cell, gy * cell),
                size = Size(cell * gw, cell * gh),
                cornerRadius = CornerRadius(cell * 0.16f, cell * 0.16f)
            )
        }

        // Subtle ear tufts
        px(3, 1, slateBody)
        px(10, 1, slateBody)
        px(3, 2, slateBody)
        px(4, 2, slateBody)
        px(9, 2, slateBody)
        px(10, 2, slateBody)

        // Owl head & rounded silhouette
        for (x in 4..9) px(x, 2, slateBody)
        for (x in 3..10) px(x, 3, slateBody)
        for (y in 4..6) {
            for (x in 2..11) px(x, y, slateBody)
        }

        // Folded wings & torso
        for (y in 7..10) {
            px(2, y, slateWing)
            px(3, y, slateWing)
            px(10, y, slateWing)
            px(11, y, slateWing)
            for (x in 4..9) {
                val chestColor = if (y in 7..9 && x in 5..8) chestCream else slateBody
                px(x, y, chestColor)
            }
        }
        // Tapered bottom & tiny tail
        for (x in 4..9) px(x, 11, slateBody)
        px(6, 12, slateWing)
        px(7, 12, slateWing)

        // Two symmetrical glowing owl eyes (left: x 4..5, right: x 8..9)
        for (ex in listOf(4, 8)) {
            drawRoundRect(
                color = ElectricCyan,
                topLeft = Offset(ex * cell, 4 * cell),
                size = Size(cell * 2.15f, cell * 2.15f),
                cornerRadius = CornerRadius(cell * 0.65f, cell * 0.65f)
            )
            drawRoundRect(
                color = EmeraldGlow,
                topLeft = Offset((ex + 0.25f) * cell, 4.25f * cell),
                size = Size(cell * 1.65f, cell * 1.65f),
                cornerRadius = CornerRadius(cell * 0.5f, cell * 0.5f)
            )
            drawRoundRect(
                color = ObsidianBg,
                topLeft = Offset((ex + 0.58f) * cell, 4.58f * cell),
                size = Size(cell * 0.95f, cell * 0.95f),
                cornerRadius = CornerRadius(cell * 0.3f, cell * 0.3f)
            )
            drawRoundRect(
                color = IceWhite,
                topLeft = Offset((ex + 0.52f) * cell, 4.46f * cell),
                size = Size(cell * 0.42f, cell * 0.42f),
                cornerRadius = CornerRadius(cell * 0.15f, cell * 0.15f)
            )
        }

        // Golden-amber owl beak centered between eyes
        drawRoundRect(
            color = AmberPulse,
            topLeft = Offset(6.55f * cell, 5.45f * cell),
            size = Size(cell * 0.9f, cell * 1.15f),
            cornerRadius = CornerRadius(cell * 0.25f, cell * 0.25f)
        )

        // Tiny amber talons at bottom
        px(5, 11, AmberPulse, 0.85f, 0.85f)
        px(8, 11, AmberPulse, 0.85f, 0.85f)
    }
}
