package com.gyan.r2pro.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * R2 PRO design tokens — exact values from the master prompt.
 * Black cinematic atmosphere + iOS-inspired Liquid Glass.
 */
object R2 {
    val Bg = Color(0xFF050609)
    val BgSecondary = Color(0xFF0A0D12)
    val Glass = Color(0x14FFFFFF)          // rgba(255,255,255,0.08)
    val GlassStrong = Color(0x21FFFFFF)    // rgba(255,255,255,0.13)
    val GlassBorder = Color(0x29FFFFFF)    // rgba(255,255,255,0.16)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA7ADB8)
    val TextMuted = Color(0xFF737B88)
    val Accent = Color(0xFFF2F4F8)         // soft silver-white
    val OnAccent = Color(0xFF050609)
}

/** Stage 13 accessibility locals, provided from AppState in MainActivity. */
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalHighContrast = staticCompositionLocalOf { false }
/** Stage 13 data saver: skip remote poster downloads, procedural art only. */
val LocalDataSaver = staticCompositionLocalOf { false }

@Composable
fun R2ProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = R2.Accent,
            onPrimary = R2.OnAccent,
            background = R2.Bg,
            onBackground = R2.TextPrimary,
            surface = R2.BgSecondary,
            onSurface = R2.TextPrimary,
            onSurfaceVariant = R2.TextSecondary,
            outline = R2.GlassBorder
        ),
        content = content
    )
}

/**
 * Full-screen cinematic cloudy/fog background, drawn procedurally.
 * Layered charcoal gradients + slowly drifting fog blobs; very subtle and
 * cheap to render. Visible through every translucent glass panel.
 */
@Composable
fun CinematicBackground(modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val transition = rememberInfiniteTransition(label = "fog")
    val animatedDrift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 42000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fogDrift"
    )
    // Reduced motion: fog stays perfectly still.
    val drift = if (reducedMotion) 0.5f else animatedDrift
    Box(modifier = modifier.fillMaxSize().background(R2.Bg)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Base atmospheric gradient
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF11161F), R2.BgSecondary, R2.Bg),
                    startY = 0f, endY = h
                )
            )
            // Moon-glow high in the sky
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x33DCE6F2), Color(0x00DCE6F2)),
                    center = Offset(w * 0.78f, h * 0.10f),
                    radius = w * 0.55f
                ),
                radius = w * 0.55f,
                center = Offset(w * 0.78f, h * 0.10f)
            )
            // Drifting fog banks
            val fogColor = Color(0xFF9FB2C8)
            val banks = listOf(
                Triple(0.18f, 0.22f, 0.75f),
                Triple(0.85f, 0.38f, 0.85f),
                Triple(0.30f, 0.62f, 0.95f),
                Triple(0.75f, 0.85f, 0.80f)
            )
            banks.forEachIndexed { i, (fx, fy, fr) ->
                val sway = (drift - 0.5f) * w * 0.10f * if (i % 2 == 0) 1f else -1f
                val center = Offset(w * fx + sway, h * fy)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(fogColor.copy(alpha = 0.10f), Color.Transparent),
                        center = center,
                        radius = w * fr
                    ),
                    radius = w * fr,
                    center = center
                )
            }
            // Vignette to deepen the edges
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Transparent, Color(0x66000000)),
                    center = Offset(w / 2f, h / 2f),
                    radius = maxOf(w, h) * 0.75f
                )
            )
        }
    }
}

/** Press-scale modifier used by posters and glass controls. */
@Composable
fun Modifier.pressScale(interactionSource: MutableInteractionSource): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed) 0.96f else 1f
    return this.graphicsLayer(scaleX = scale, scaleY = scale)
}

/** Reusable Liquid Glass surface: translucent fill, thin border, top highlight. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interaction = remember { MutableInteractionSource() }
    val highContrast = LocalHighContrast.current
    var m = modifier
        .shadow(elevation = 18.dp, shape = shape, ambientColor = Color.Black, spotColor = Color.Black)
        .clip(shape)
        .background(
            Brush.verticalGradient(
                colors = listOf(
                    if (strong) R2.GlassStrong else R2.Glass,
                    Color(0x0AFFFFFF)
                )
            )
        )
        .border(
            width = if (highContrast) 1.5.dp else 1.dp,
            brush = Brush.verticalGradient(
                colors = if (highContrast) {
                    listOf(Color(0x8CFFFFFF), Color(0x66FFFFFF), Color(0x40FFFFFF))
                } else {
                    listOf(Color(0x3DFFFFFF), R2.GlassBorder, Color(0x14FFFFFF))
                }
            ),
            shape = shape
        )
    if (onClick != null) {
        m = m.pressScale(interaction)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
    }
    Box(modifier = m, content = content)
}

/** Wide glass button. [filled] = silver-white primary action. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    filled: Boolean = false
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .pressScale(interaction)
            .shadow(elevation = 12.dp, shape = shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(if (filled) R2.Accent else R2.GlassStrong)
            .border(1.dp, if (filled) Color.Transparent else R2.GlassBorder, shape)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (filled) R2.OnAccent else R2.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = if (filled) R2.OnAccent else R2.TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Circular glass icon button (play controls, header actions, player). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    filled: Boolean = false,
    badge: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interaction)
            .shadow(elevation = 10.dp, shape = CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape)
            .background(if (filled) R2.Accent else R2.GlassStrong)
            .border(1.dp, if (filled) Color.Transparent else R2.GlassBorder, CircleShape)
            .clickable(interactionSource = interaction, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (filled) R2.OnAccent else R2.TextPrimary,
            modifier = Modifier.size(iconSize)
        )
        if (badge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 9.dp, end = 10.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF5A5A))
            )
        }
    }
}

/** Glass category/filter chip with animated selected state. */
@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(50)
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .clip(shape)
            .background(if (selected) R2.Accent else R2.Glass)
            .border(1.dp, if (selected) Color.Transparent else R2.GlassBorder, shape)
            .clickable(interactionSource = interaction, indication = null) { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = text,
            color = if (selected) R2.OnAccent else R2.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

/** Section header with optional "See all" action. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onSeeAll: (() -> Unit)? = null) {
    Row(
        modifier = modifier.padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = R2.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (onSeeAll != null) {
            Text(
                text = "See all",
                color = R2.TextSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onSeeAll() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** Small meta line: year • genre • rating etc. */
@Composable
fun MetaText(text: String, modifier: Modifier = Modifier, color: Color = R2.TextSecondary, size: Int = 12) {
    val highContrast = LocalHighContrast.current
    val effective = if (highContrast && (color == R2.TextSecondary || color == R2.TextMuted)) {
        Color(0xFFE8ECF2)
    } else color
    Text(text = text, color = effective, fontSize = size.sp, modifier = modifier)
}

/** Avatar: initials inside a glass circle. */
private val avatarPalettes = listOf(
    listOf(Color(0xFF3A4658), Color(0xFF141A24)),
    listOf(Color(0xFF4A2E4F), Color(0xFF1B1024)),
    listOf(Color(0xFF1E4A44), Color(0xFF0A201C)),
    listOf(Color(0xFF54401F), Color(0xFF241A08)),
    listOf(Color(0xFF2E3A6E), Color(0xFF10142E)),
    listOf(Color(0xFF5C2E35), Color(0xFF260F13))
)

@Composable
fun GlassAvatar(name: String, modifier: Modifier = Modifier, size: Dp = 42.dp, seed: Int = 0) {
    val initials = name.split(" ").filter { it.isNotBlank() }
        .take(2).joinToString("") { it.first().uppercase() }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = avatarPalettes[seed.mod(avatarPalettes.size)]
                )
            )
            .border(1.dp, R2.GlassBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = R2.TextPrimary,
            fontSize = (size.value * 0.36f).sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** Shimmer placeholder block for loading states. */
@Composable
fun ShimmerBlock(modifier: Modifier = Modifier, cornerRadius: Dp = 18.dp) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val animatedT by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse),
        label = "shimmerT"
    )
    val t = if (LocalReducedMotion.current) 0.5f else animatedT
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(Color.White.copy(alpha = 0.04f + 0.05f * t))
            .border(1.dp, R2.GlassBorder.copy(alpha = 0.5f), RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun EmptyState(title: String, message: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier.padding(horizontal = 20.dp), cornerRadius = 24.dp) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(title, color = R2.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(message, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}

/** Glass text input used by sign-in and admin forms. */
@Composable
fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    Column(modifier = modifier) {
        MetaText(label, color = R2.TextMuted, size = 11)
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(R2.Glass)
                .border(1.dp, R2.GlassBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            if (value.isEmpty()) {
                Text(label, color = R2.TextMuted, fontSize = 14.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(color = R2.TextPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(R2.Accent),
                visualTransformation = if (password) PasswordVisualTransformation()
                    else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
