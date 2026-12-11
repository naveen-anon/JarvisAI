package com.jarvis.assistant.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object JColors {
    val Cyan = Color(0xFF38D6FF)
    val CyanBright = Color(0xFFEAF8FF)
    val CyanDim = Color(0xFF2B7F9E)
    val CyanSoft = Color(0xFF9BB3BF)
    val Amber = Color(0xFFFFB01F)
    val Orange = Color(0xFFFF8C00)
    val Red = Color(0xFFFF5D6C)
    val Green = Color(0xFF3BF0B0)
    val Bg = Color(0xFF05060B)
    val BgDeep = Color(0xFF030409)
    val Panel = Color(0xFF0E1018)
    val Text = Color(0xFFF2FBFF)
    val TextDim = Color(0xFFA9BCC6)
    val Muted = Color(0xFF6B6D73)
    // Frosted glass: light white veil over the dark backdrop (Siri-style).
    val GlassTop = Color(0x1FFFFFFF)
    val GlassBot = Color(0x0AFFFFFF)
}

fun glassBrush() = Brush.verticalGradient(listOf(JColors.GlassTop, JColors.GlassBot))
fun bgBrush() = Brush.verticalGradient(listOf(JColors.BgDeep, JColors.Bg, Color(0xFF090A12)))

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
    borderColor: Color = Color.White.copy(alpha = 0.12f),
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(glassBrush())
            .border(1.dp, borderColor, shape)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)
                    )
                )
        )
        content()
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .height(48.dp)
            .clip(shape)
            .background(
                if (filled) Brush.horizontalGradient(listOf(JColors.Cyan, Color(0xFF7C5CFF)))
                else glassBrush()
            )
            .border(1.dp, Color.White.copy(alpha = if (filled) 0.18f else 0.14f), shape)
            .clickable(role = Role.Button, onClickLabel = text, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (filled) Color.White else JColors.Text.copy(alpha = 0.9f),
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif,
            letterSpacing = 0.2.sp
        )
    }
}

@Composable
fun HudTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        color = JColors.Text,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        fontFamily = FontFamily.SansSerif,
        letterSpacing = 0.2.sp
    )
}
