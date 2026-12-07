package com.boundlessnote.app.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object BoundlessColors {
    // Apple iOS 26 Liquid Glass inspired system palette
    val StarSeaBlue = Color(0xFF007AFF)
    val StarSeaBlueSoft = Color(0x22007AFF)
    val AppleIndigo = Color(0xFF5856D6)
    val WarmPaper = Color(0xFFFAF9F5)
    val BookshelfBg = Color(0xFFEEF2F8)
    val SidebarBg = Color(0xCCFFFFFF)
    val CardWhite = Color(0xEBFFFFFF)
    val InkPrimary = Color(0xFF11141A)
    val InkSecondary = Color(0xFF5F6877)
    val GlassLightTop = Color(0xE2FFFFFF)
    val GlassLight = Color(0xCCF7F9FD)
    val GlassLightBottom = Color(0xBCEAF0F9)
    val GlassBorderLight = Color(0xCCFFFFFF)
    val GlassDarkTop = Color(0xDC272C36)
    val GlassDark = Color(0xCC1C2028)
    val GlassDarkBottom = Color(0xC214171E)
    val GlassBorderDark = Color(0x52FFFFFF)
    val DangerRed = Color(0xFFFF3B30)
    val Emerald = Color(0xFF30B06A)
    val Amber = Color(0xFFFF9500)
}

private val LightColorScheme = lightColorScheme(
    primary = BoundlessColors.StarSeaBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EBFF),
    onPrimaryContainer = Color(0xFF003B8E),
    secondary = Color(0xFF5E6B80),
    onSecondary = Color.White,
    background = BoundlessColors.BookshelfBg,
    onBackground = BoundlessColors.InkPrimary,
    surface = Color(0xF5FFFFFF),
    onSurface = BoundlessColors.InkPrimary,
    surfaceVariant = Color(0xFFE6ECF5),
    onSurfaceVariant = BoundlessColors.InkSecondary,
    outline = Color(0x2611141A),
    error = BoundlessColors.DangerRed
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF389BFF),
    onPrimary = Color(0xFF081426),
    primaryContainer = Color(0xFF0F3B75),
    onPrimaryContainer = Color(0xFFD6EBFF),
    secondary = Color(0xFF9AA5B8),
    background = Color(0xFF101217),
    onBackground = Color(0xFFF0F2F5),
    surface = Color(0xFF1B1E26),
    onSurface = Color(0xFFF0F2F5),
    surfaceVariant = Color(0xFF252A34),
    onSurfaceVariant = Color(0xFF9AA3B2),
    outline = Color(0x38FFFFFF),
    error = Color(0xFFFF6961)
)

private val BoundlessTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun BoundlessNoteTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = BoundlessTypography,
        content = content
    )
}

/**
 * Apple iOS 26 Liquid Glass container:
 * - Multi-stop translucent frosted glass fill
 * - Directional specular frosted rim (bright top-left & reflected bottom-right glass bevel)
 * - Subtle upper refraction sheen & delicate inner frosted edge glow
 */
@Composable
fun GlassPillSurface(
    darkSurface: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    shadowElevation: Dp = 10.dp,
    tintBoost: Float = 1f,
    content: @Composable BoxScope.() -> Unit
) {
    val fillBrush = remember(darkSurface, tintBoost) {
        if (darkSurface) {
            Brush.verticalGradient(
                colors = listOf(
                    BoundlessColors.GlassDarkTop.copy(alpha = (0.86f * tintBoost).coerceIn(0.62f, 0.96f)),
                    BoundlessColors.GlassDark.copy(alpha = (0.78f * tintBoost).coerceIn(0.56f, 0.92f)),
                    BoundlessColors.GlassDarkBottom.copy(alpha = (0.82f * tintBoost).coerceIn(0.58f, 0.94f))
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFFFFFFF).copy(alpha = (0.84f * tintBoost).coerceIn(0.62f, 0.96f)),
                    Color(0xFFF3F7FD).copy(alpha = (0.74f * tintBoost).coerceIn(0.52f, 0.92f)),
                    Color(0xFFEBF2FC).copy(alpha = (0.78f * tintBoost).coerceIn(0.56f, 0.94f))
                )
            )
        }
    }

    val specularRimBrush = remember(darkSurface) {
        if (darkSurface) {
            Brush.linearGradient(
                colors = listOf(
                    Color(0x78FFFFFF),
                    Color(0x2293C5FD),
                    Color(0x16FFFFFF),
                    Color(0x4CFFFFFF)
                )
            )
        } else {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFAFFFFFF),
                    Color(0x78DCEBFF),
                    Color(0x2E0F172A),
                    Color(0xCCFFFFFF)
                )
            )
        }
    }

    val topSheenBrush = remember(darkSurface) {
        if (darkSurface) {
            Brush.verticalGradient(
                0f to Color(0x28FFFFFF),
                0.42f to Color(0x06FFFFFF),
                1f to Color.Transparent
            )
        } else {
            Brush.verticalGradient(
                0f to Color(0x8AFFFFFF),
                0.45f to Color(0x18FFFFFF),
                1f to Color.Transparent
            )
        }
    }

    val innerFrostEdge = if (darkSurface) Color(0x22FFFFFF) else Color(0x66FFFFFF)
    val shadowAmbient = if (darkSurface) Color(0x88000000) else Color(0x281B3560)
    val shadowSpot = if (darkSurface) Color(0xAA000000) else Color(0x361B3560)

    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = shadowAmbient,
                spotColor = shadowSpot,
                clip = false
            )
            .clip(shape)
            .background(fillBrush)
            .drawBehind {
                // Soft upper glass refraction highlight
                drawRect(brush = topSheenBrush)
            }
            .drawWithContent {
                drawContent()
                // Crisp inner frosted glass edge highlight (Liquid Glass bevel)
                val outline = shape.createOutline(size, layoutDirection, this)
                drawOutline(
                    outline = outline,
                    color = innerFrostEdge,
                    style = Stroke(width = 2.2f)
                )
            }
            .border(width = 1.25.dp, brush = specularRimBrush, shape = shape),
        content = content
    )
}

/**
 * Apple-style soft luminous ambient mesh backdrop for Bookshelf so Liquid Glass panels refract subtle color.
 */
fun Modifier.liquidGlassAmbientBackdrop(): Modifier = drawBehind {
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFF3F6FC), Color(0xFFEAF0F9), Color(0xFFF4F6FA))
        )
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x3060A5FA), Color(0x0860A5FA), Color.Transparent),
            center = Offset(size.width * 0.16f, size.height * 0.14f),
            radius = size.maxDimension * 0.42f
        ),
        radius = size.maxDimension * 0.42f,
        center = Offset(size.width * 0.16f, size.height * 0.14f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x24A78BFA), Color(0x06A78BFA), Color.Transparent),
            center = Offset(size.width * 0.86f, size.height * 0.20f),
            radius = size.maxDimension * 0.38f
        ),
        radius = size.maxDimension * 0.38f,
        center = Offset(size.width * 0.86f, size.height * 0.20f)
    )
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x1E34D399), Color.Transparent),
            center = Offset(size.width * 0.62f, size.height * 0.88f),
            radius = size.maxDimension * 0.35f
        ),
        radius = size.maxDimension * 0.35f,
        center = Offset(size.width * 0.62f, size.height * 0.88f)
    )
}

/**
 * Tactile Apple spring press micro-interaction for glass buttons, cards, and chips.
 */
fun Modifier.liquidBounceClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "liquidPressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}
