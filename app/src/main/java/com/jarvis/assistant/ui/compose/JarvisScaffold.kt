package com.jarvis.assistant.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Shared screen chrome so every page (Chat, Security, Stats, Briefing, Clock,
 * System Core, Vault, Settings, Feedback) uses the exact same backdrop and
 * header language as the home HUD.
 */
@Composable
fun JarvisScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF05060B), Color(0xFF0A0B14), Color(0xFF05060B))
                )
            )
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val diag = kotlin.math.max(size.width, size.height)

            val top = Offset(size.width * 0.84f, size.height * 0.10f)
            drawCircle(
                Brush.radialGradient(
                    listOf(JColors.Cyan.copy(alpha = 0.10f), Color.Transparent),
                    top, diag * 0.55f
                ),
                diag * 0.55f, top
            )

            val bottom = Offset(size.width * 0.10f, size.height * 0.88f)
            drawCircle(
                Brush.radialGradient(
                    listOf(Color(0xFF8A5CFF).copy(alpha = 0.09f), Color.Transparent),
                    bottom, diag * 0.50f
                ),
                diag * 0.50f, bottom
            )
        }
        content()
    }
}

@Composable
fun JarvisScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                    .semantics { contentDescription = "Back" }
                    .clickable(role = Role.Button, onClickLabel = "Back", onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "\u2039",
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 24.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
            Spacer(Modifier.width(13.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 21.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
                fontFamily = FontFamily.SansSerif
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun JarvisStatusPill(
    label: String,
    color: Color = JColors.Green,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif
        )
    }
}
