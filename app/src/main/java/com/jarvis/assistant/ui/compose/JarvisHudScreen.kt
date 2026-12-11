package com.jarvis.assistant.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.R
import com.jarvis.assistant.ui.HudState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* ───────── Stark Industries / Mark-VII palette ───────── */
private val Cyan = Color(0xFF00D9FF)
private val CyanBright = Color(0xFFB8ECFF)
private val CyanCore = Color(0xFFE8FBFF)
private val CyanDim = Color(0xFF007A99)
private val CyanMid = Color(0xFF004466)
private val CyanSoft = Color(0xFF5A8A99)
private val Amber = Color(0xFFFFAA00)
private val AmberDim = Color(0xFFB07000)
private val NavyBlue = Color(0xFF3B6FE0)
private val NavyBlueBright = Color(0xFF8FB4FF)
private val NavyBlueDim = Color(0xFF1E3A8A)
private val Teal = Color(0xFF3BA9A0)
private val TealBright = Color(0xFFA8F0E6)
private val TealDim = Color(0xFF1F6B66)
private val Orange = Color(0xFFFF8C00)
private val OrangeBright = Color(0xFFFFC866)
private val OrangeCore = Color(0xFFFFE8B0)
private val Red = Color(0xFFFF3030)
private val Bg = Color(0xFF03080E)
private val BgDeep = Color(0xFF01040A)
private val Panel = Color(0xFF0A1825)
private val PanelDim = Color(0xFF050E16)

// Liquid glass
private val GlassFillTop = Color(0x990C1A28)
private val GlassFillBot = Color(0x66050810)
private val GlassStroke = Color(0x66FFFFFF)
private val GlassStrokeCyan = Color(0x8800D9FF)
private val GridLine = Color(0xFF1A3040)

/* ───────── State ───────── */

data class JarvisHudUiState(
    val stateLabel: String = "STANDING BY",
    val hudState: HudState = HudState.IDLE,
    val clock: String = "00:00:00",
    val battery: String = "BATT: —%",
    val network: String = "WiFi",
    val ram: String = "RAM: —%",
    val location: String = "—",
    val weather: String = "—",
    val response: String = "Online.",
    val waveformActive: Boolean = false
)

data class JarvisHudActions(
    val onTalk: () -> Unit = {},
    val onReactorTap: () -> Unit = {},
    val onChat: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onBriefing: () -> Unit = {},
    val onSystem: () -> Unit = {},
    val onVision: () -> Unit = {},
    val onSecurity: () -> Unit = {},
    val onStats: () -> Unit = {},
    val onClock: () -> Unit = {},
    val onPassword: () -> Unit = {},
    val onNavHome: () -> Unit = {},
    val onNavChat: () -> Unit = {},
    val onNavMic: () -> Unit = {},
    val onNavVision: () -> Unit = {},
    val onNavMore: () -> Unit = {}
)

/* ───────── Screen root ───────── */

@Composable
private fun LegacyHubScreen(
    ui: JarvisHudUiState,
    actions: JarvisHudActions,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF01040A), Color(0xFF03080E), Color(0xFF061018))
                )
            )
    ) {
        // Soft ambient glow instead of heavy grid
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(NavyBlue.copy(alpha = 0.04f), Color.Transparent),
                        radius = 900f
                    )
                )
        )
        CornerBrackets(modifier = Modifier.fillMaxSize(), active = ui.hudState == HudState.LISTENING)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            // Header
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "J.A.R.V.I.S",
                        color = Cyan,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 3.sp
                    )
                    Text(
                        "Just A Rether Very Intelligent System",
                        color = CyanDim,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF22C55E))
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("ONLINE", color = Color(0xFF22C55E), fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        ui.stateLabel.ifBlank { "Standing by" }.lowercase().replaceFirstChar { it.uppercase() },
                        color = CyanSoft,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val hello = when {
                hour < 12 -> "Good morning"
                hour < 17 -> "Good afternoon"
                else -> "Good evening"
            }
            CompanionCard(
                greeting = "$hello.",
                body = when {
                    ui.response.isNotBlank() && ui.response != "Online." -> ui.response
                    else -> "Privacy-first presence. I can brief you, run commands, and keep systems tight."
                },
                online = true
            )

            Spacer(Modifier.height(10.dp))

            // Reactor hero with side telemetry panels
            Row(
                Modifier.fillMaxWidth().height(200.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SideTelemetryLeft(
                    battery = ui.battery,
                    modifier = Modifier.weight(0.9f)
                )
                Box(Modifier.weight(1.4f), contentAlignment = Alignment.Center) {
                    HubReactor(
                        state = ui.hudState,
                        onClick = actions.onTalk,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                SideTelemetryRight(modifier = Modifier.weight(0.9f))
            }

            Spacer(Modifier.height(12.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModuleTile("TODAY'S BRIEFING", "Summary for today.", onClick = actions.onBriefing, modifier = Modifier.weight(1f))
                ModuleTile("SYSTEM CORE", "Battery, network, status.", onClick = actions.onSystem, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModuleTile("CHAT", "Speak or type.", onClick = actions.onChat, modifier = Modifier.weight(1f))
                ModuleTile("VISION", "Camera intelligence.", onClick = actions.onVision, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModuleTile("SECURITY", "Device posture report.", onClick = actions.onSecurity, modifier = Modifier.weight(1f))
                ModuleTile("STATS", "Usage and health.", onClick = actions.onStats, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ModuleTile("SETTINGS", "Voice, memory", onClick = actions.onSettings, modifier = Modifier.weight(1f), compact = true)
                ModuleTile("CLOCK", "Alarm", onClick = actions.onClock, modifier = Modifier.weight(1f), compact = true)
                ModuleTile("PASSWORD", "Vault", onClick = actions.onPassword, modifier = Modifier.weight(1f), compact = true)
                ModuleTile("LISTEN", "Mic", onClick = actions.onTalk, modifier = Modifier.weight(1f), compact = true)
            }

            Spacer(Modifier.weight(1f))
            Text(
                "Developer Naveen Khatri | J.A.R.V.I.S",
                color = CyanDim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}



/* ───────── JARVIS_HOME_HUB_V2 helpers ───────── */

@Composable
private fun HubHeader(subtitle: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                "J.A.R.V.I.S",
                color = CyanBright,
                fontSize = 20.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            Text(
                "Just A Rether Very Intelligent System",
                color = CyanDim,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E))
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "ONLINE",
                    color = Color(0xFF22C55E),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                subtitle,
                color = Cyan,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}


@Composable
private fun SideTelemetryLeft(battery: String, modifier: Modifier = Modifier) {
    val pct = battery.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassFillTop, GlassFillBot)))
            
            .padding(10.dp)
    ) {
        Text("ARC REACTOR", color = Cyan, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Text("android", color = CyanBright, fontSize = 14.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        TeleBar("POWER", pct.coerceIn(0, 100) / 100f)
        Spacer(Modifier.height(6.dp))
        TeleBar("TEMP", 0.36f)
        Spacer(Modifier.height(6.dp))
        TeleBar("EFFICIENCY", 0.98f)
    }
}

@Composable
private fun SideTelemetryRight(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassFillTop, GlassFillBot)))
            
            .padding(10.dp)
    ) {
        Text("NAVEEN INDUSTRIES", color = Cyan, fontSize = 8.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("ENERGY CORE", color = CyanSoft, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text("STABLE", color = CyanBright, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("AUTO REGULATING", color = CyanSoft, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text("SYSTEMS ONLINE", color = CyanBright, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TeleBar(label: String, value: Float) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = CyanSoft, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
            Text("${(value * 100).toInt()}%", color = CyanBright, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
        }
        Spacer(Modifier.height(3.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0x3300D9FF))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(value.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(Cyan, CyanBright)))
            )
        }
    }
}


@Composable
private fun CompanionCard(
    greeting: String,
    body: String,
    online: Boolean
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xF00C1E30), Color(0xE0071018))
                )
            )
            
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (online) Color(0xFF22C55E) else Color.Gray)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                if (online) "COMPANION ONLINE" else "OFFLINE MODE",
                color = if (online) Color(0xFF22C55E) else CyanDim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            greeting,
            color = CyanBright,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(Modifier.height(6.dp))
        Text(
            body,
            color = CyanSoft,
            fontSize = 13.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun HubReactor(
    state: HudState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spinMs = when (state) {
        HudState.LISTENING -> 2800
        HudState.THINKING, HudState.EXECUTING -> 1500
        HudState.SPEAKING -> 3800
        HudState.ERROR -> 2000
        else -> 12000
    }
    val primary = when (state) {
        HudState.LISTENING -> Cyan
        HudState.THINKING, HudState.EXECUTING -> Amber
        HudState.SPEAKING -> CyanBright
        HudState.ERROR -> Red
        else -> Cyan
    }
    val accent = when (state) {
        HudState.LISTENING -> CyanBright
        HudState.THINKING, HudState.EXECUTING -> Orange
        HudState.SPEAKING -> Color.White
        else -> CyanBright
    }
    val energy = when (state) {
        HudState.IDLE -> 0.75f
        HudState.LISTENING -> 1f
        HudState.SPEAKING -> 1f
        else -> 0.9f
    }

    val infinite = rememberInfiniteTransition(label = "arc_$state")
    val spin by infinite.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(spinMs, easing = LinearEasing)),
        label = "spin"
    )
    val spin2 by infinite.animateFloat(
        360f, 0f,
        infiniteRepeatable(tween(spinMs * 2, easing = LinearEasing)),
        label = "spin2"
    )
    val pulse by infinite.animateFloat(
        0.92f, 1.08f,
        infiniteRepeatable(tween(1200), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier
            .size(180.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f * 0.92f

            // Soft ambient glow (transparent glass feel)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        primary.copy(alpha = 0.35f * energy * pulse),
                        primary.copy(alpha = 0.10f * energy),
                        Color.Transparent
                    ),
                    Offset(cx, cy),
                    r * 1.4f
                ),
                radius = r * 1.2f,
                center = Offset(cx, cy)
            )

            // Outer thin ring
            drawCircle(
                primary.copy(alpha = 0.35f * energy),
                r,
                Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Tick marks
            for (i in 0 until 12) {
                val a = Math.toRadians(i * 30.0 - 90.0 + spin * 0.15)
                val cos = kotlin.math.cos(a).toFloat()
                val sin = kotlin.math.sin(a).toFloat()
                val major = i % 3 == 0
                val inner = if (major) r * 0.88f else r * 0.92f
                drawLine(
                    primary.copy(alpha = if (major) 0.7f * energy else 0.35f * energy),
                    Offset(cx + cos * inner, cy + sin * inner),
                    Offset(cx + cos * r * 0.98f, cy + sin * r * 0.98f),
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Rotating arc segments
            rotate(spin, Offset(cx, cy)) {
                drawArc(
                    color = primary.copy(alpha = 0.9f * energy),
                    startAngle = -25f,
                    sweepAngle = 80f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.78f, cy - r * 0.78f),
                    size = androidx.compose.ui.geometry.Size(r * 1.56f, r * 1.56f),
                    style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = accent.copy(alpha = 0.55f * energy),
                    startAngle = 120f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.78f, cy - r * 0.78f),
                    size = androidx.compose.ui.geometry.Size(r * 1.56f, r * 1.56f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Counter-spin mid ring
            rotate(spin2, Offset(cx, cy)) {
                drawArc(
                    color = primary.copy(alpha = 0.45f * energy),
                    startAngle = 40f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(cx - r * 0.58f, cy - r * 0.58f),
                    size = androidx.compose.ui.geometry.Size(r * 1.16f, r * 1.16f),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Mid ring
            drawCircle(
                primary.copy(alpha = 0.3f * energy),
                r * 0.55f,
                Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Inner bright core
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.95f),
                        accent.copy(alpha = 0.85f),
                        primary.copy(alpha = 0.4f),
                        Color.Transparent
                    ),
                    Offset(cx, cy),
                    r * 0.32f * pulse
                ),
                radius = r * 0.28f * pulse,
                center = Offset(cx, cy)
            )
            drawCircle(
                accent.copy(alpha = 0.9f * energy),
                r * 0.28f * pulse,
                Offset(cx, cy),
                style = Stroke(width = 1.8.dp.toPx())
            )
            drawCircle(Color.White.copy(alpha = 0.95f), r * 0.06f * pulse, Offset(cx, cy))
        }
    }
}


@Composable
private fun ModuleTile(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(if (compact) 16.dp else 18.dp)
    Box(
        modifier
            .heightIn(min = if (compact) 64.dp else 72.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassFillTop, GlassFillBot)))
            
            
            .clickable(onClick = onClick)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(18.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color.Transparent)))
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 10.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = CyanBright,
                    fontSize = if (compact) 10.sp else 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = CyanSoft,
                    fontSize = if (compact) 9.sp else 10.sp,
                    maxLines = 2,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text("›", color = Orange.copy(alpha = 0.9f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}




@Composable
private fun TealClockDial(clock: String, percent: Float, modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "dialSpin")
    val dashSpin by infinite.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(20000, easing = LinearEasing)),
        label = "dialDashSpin"
    )

    // Parse "HH:mm:ss" -> 12h display
    val parts = clock.split(":")
    val h24 = parts.getOrNull(0)?.toIntOrNull() ?: 0
    val min = parts.getOrNull(1) ?: "00"
    val sec = parts.getOrNull(2) ?: "00"
    val ampm = if (h24 >= 12) "PM" else "AM"
    val h12 = (h24 % 12).let { if (it == 0) 12 else it }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Ambient glow behind the dial
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f * 0.94f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Teal.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 1.15f
                ),
                radius = r * 1.15f,
                center = Offset(cx, cy)
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension / 2f * 0.94f

            // outer tick ring
            for (i in 0 until 72) {
                val a = Math.toRadians((i * 5).toDouble())
                val long = i % 6 == 0
                val inner = r * (if (long) 0.90f else 0.94f)
                val outer = r
                drawLine(
                    TealDim.copy(alpha = if (long) 0.8f else 0.4f),
                    Offset(cx + (inner * cos(a)).toFloat(), cy + (inner * sin(a)).toFloat()),
                    Offset(cx + (outer * cos(a)).toFloat(), cy + (outer * sin(a)).toFloat()),
                    strokeWidth = if (long) 1.6.dp.toPx() else 0.8.dp.toPx()
                )
            }

            // fine hairline ring, just inside the dashed ring (extra depth layer)
            drawCircle(TealDim.copy(alpha = 0.4f), r * 0.86f, Offset(cx, cy), style = Stroke(width = 0.7.dp.toPx()))

            // dashed rotating ring
            rotate(dashSpin, Offset(cx, cy)) {
                drawCircle(
                    Cyan.copy(alpha = 0.55f),
                    r * 0.82f,
                    Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                )
            }

            // counter-rotating outer tactical ring (Stark density)
            rotate(-dashSpin * 0.6f, Offset(cx, cy)) {
                drawCircle(
                    CyanDim.copy(alpha = 0.45f),
                    r * 0.92f,
                    Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 10f)))
                )
            }

            // inner core ring glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Cyan.copy(alpha = 0.12f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 0.5f
                ),
                radius = r * 0.48f,
                center = Offset(cx, cy)
            )

            // progress arc (battery %)
            drawArc(
                color = Color(0xFFFF6A00).copy(alpha = 0.85f),
                startAngle = 150f,
                sweepAngle = 240f * (percent.coerceIn(0f, 100f) / 100f),
                useCenter = false,
                topLeft = Offset(cx - r * 0.70f, cy - r * 0.70f),
                size = Size(r * 1.4f, r * 1.4f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = TealDim.copy(alpha = 0.25f),
                startAngle = 150f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = Offset(cx - r * 0.70f, cy - r * 0.70f),
                size = Size(r * 1.4f, r * 1.4f),
                style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
            )

            // horizontal crossing line
            drawLine(
                TealDim.copy(alpha = 0.30f),
                Offset(cx - r * 0.98f, cy),
                Offset(cx + r * 0.98f, cy),
                strokeWidth = 0.6.dp.toPx()
            )

            // faint crosshatch grid inside the inner circle (HUD texture)
            val gridR = r * 0.55f
            val step = gridR * 2 / 7f
            var gx = cx - gridR
            while (gx <= cx + gridR) {
                val dy = kotlin.math.sqrt((gridR * gridR - (gx - cx) * (gx - cx)).coerceAtLeast(0f))
                drawLine(TealDim.copy(alpha = 0.14f), Offset(gx, cy - dy), Offset(gx, cy + dy), strokeWidth = 0.5.dp.toPx())
                gx += step
            }
            var gy = cy - gridR
            while (gy <= cy + gridR) {
                val dx = kotlin.math.sqrt((gridR * gridR - (gy - cy) * (gy - cy)).coerceAtLeast(0f))
                drawLine(TealDim.copy(alpha = 0.14f), Offset(cx - dx, gy), Offset(cx + dx, gy), strokeWidth = 0.5.dp.toPx())
                gy += step
            }

            // inner grid circle boundary
            drawCircle(TealDim.copy(alpha = 0.35f), gridR, Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))

            // top chevron markers
            val chevY = cy - r * 1.02f
            val chevW = r * 0.05f
            // outline up-triangle
            val upPath = Path().apply {
                moveTo(cx, chevY - chevW * 0.8f)
                lineTo(cx - chevW, chevY + chevW * 0.7f)
                lineTo(cx + chevW, chevY + chevW * 0.7f)
                close()
            }
            drawPath(upPath, color = CyanBright.copy(alpha = 0.7f), style = Stroke(width = 1.dp.toPx()))
            // filled down-triangle just below
            val downPath = Path().apply {
                moveTo(cx, chevY + chevW * 1.9f)
                lineTo(cx - chevW * 0.7f, chevY + chevW * 0.9f)
                lineTo(cx + chevW * 0.7f, chevY + chevW * 0.9f)
                close()
            }
            drawPath(downPath, color = TealDim.copy(alpha = 0.85f))
        }

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "$h12:$min",
                color = Color(0xFFEFFFFB),
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.width(6.dp))
            Column(Modifier.padding(bottom = 8.dp)) {
                Text(ampm, color = CyanBright, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(sec, color = TealDim, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

/** 3D "stacked card" effect — offset translucent layers behind the main card,
 *  matching the reference's parallax/holographic depth look. */
@Composable
private fun LayeredCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 5.dp, y = 5.dp)
                .clip(shape)
                .background(Color(0x140A1F1D))
                
        )
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 2.5.dp, y = 2.5.dp)
                .clip(shape)
                .background(Color(0x1D0A1F1D))
                
        )
        Box(
            Modifier
                .clip(shape)
                .background(Color(0x330A1F1D))
                
                .padding(10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun WeatherCard(modifier: Modifier = Modifier, location: String, weather: String) {
    val temp = Regex("-?\\d+").find(weather)?.value ?: "--"
    LayeredCard(modifier = modifier) {
        Column {
            Text(
                location.ifBlank { "—" }.uppercase(),
                color = CyanBright,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(temp, color = Color(0xFFEFFFFB), fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text("°", color = TealDim, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun DateCard(modifier: Modifier = Modifier) {
    val cal = remember { java.util.Calendar.getInstance() }
    val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
    val month = java.text.SimpleDateFormat("MMMM", java.util.Locale.getDefault()).format(cal.time).uppercase()
    val year = cal.get(java.util.Calendar.YEAR)
    LayeredCard(modifier = modifier) {
        Column {
            Row {
                Text(month, color = CyanBright, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Text("$year", color = TealDim, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.height(4.dp))
            Text("$day", color = Color(0xFFEFFFFB), fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun TealPill(modifier: Modifier = Modifier, icon: Int, text: String, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0x1A00D9FF))
            
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), null, tint = CyanBright, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, color = CyanBright, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun IronDock(
    onHome: () -> Unit,
    onChat: () -> Unit,
    onTalk: () -> Unit,
    onVision: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DockIcon(R.drawable.ic_stark_hex, onHome)
        DockIcon(R.drawable.ic_chat, onChat)
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(Color(0x33FF6A00))
                
                .clickable(onClick = onTalk),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(R.drawable.ic_mic), null, tint = Color(0xFFFF6A00), modifier = Modifier.size(22.dp))
        }
        DockIcon(R.drawable.ic_eye, onVision)
        DockIcon(R.drawable.ic_cpu, onMore)
    }
}

@Composable
private fun DockIcon(icon: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(icon), null, tint = CyanBright, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun JarvisAiHeader(onSettings: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = shape, ambientColor = NavyBlue.copy(alpha = 0.25f), spotColor = NavyBlue.copy(alpha = 0.25f))
            .clip(shape)
            .background(
                Brush.verticalGradient(listOf(Color(0x330A1825), Color(0x99160C04), Color(0xB30A0603)))
            )
            
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "JARVIS AI",
                    color = NavyBlue,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    "YOUR AI ASSISTANT",
                    color = AmberDim,
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp
                )
            }
            RoundIconBtn(R.drawable.ic_settings, onSettings, accent = NavyBlue)
        }
    }
}

/** Big glowing radar/orbit visual — radiating spikes + particle scatter + warm core,
 *  matching the reference "sunburst reactor" look. Fully warm-toned (this visual only);
 *  rest of the screen stays navy blue. */
@Composable
private fun JarvisRadarVisual(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "radarSpin")
    val spin by infinite.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "radarSpinVal"
    )
    val spinSlow by infinite.animateFloat(
        0f, -360f,
        infiniteRepeatable(tween(26000, easing = LinearEasing)),
        label = "radarSpinSlow"
    )
    val pulse by infinite.animateFloat(
        0.88f, 1f,
        infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "radarPulse"
    )

    // Deterministic random spikes + particles (stable across recompositions)
    val spikes = remember {
        val rnd = kotlin.random.Random(7)
        List(18) {
            Triple(
                rnd.nextInt(0, 360).toFloat(),          // angle
                0.55f + rnd.nextFloat() * 0.55f,          // length factor
                0.6f + rnd.nextFloat() * 0.4f             // alpha factor
            )
        }
    }
    val particles = remember {
        val rnd = kotlin.random.Random(13)
        List(70) {
            Triple(
                rnd.nextFloat() * 360f,                  // angle
                0.32f + rnd.nextFloat() * 0.66f,          // radius factor
                0.5f + rnd.nextFloat() * 3.5f             // size dp
            )
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = size.minDimension / 2f * 0.92f

        // Ambient warm halo behind everything
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Orange.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(cx, cy),
                radius = r * 1.05f
            ),
            radius = r * 1.05f,
            center = Offset(cx, cy)
        )

        // Concentric rings — warm gold
        listOf(0.98f, 0.74f, 0.5f, 0.3f).forEach { f ->
            drawCircle(Amber.copy(alpha = 0.30f), r * f, Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
        }

        // Radiating spikes (rotating)
        rotate(spin, Offset(cx, cy)) {
            spikes.forEach { (angle, lenF, alphaF) ->
                val a = Math.toRadians(angle.toDouble())
                val outer = r * (0.98f + lenF * 0.5f)
                val dx = cos(a).toFloat()
                val dy = sin(a).toFloat()
                // soft wide glow pass
                drawLine(
                    OrangeBright.copy(alpha = 0.10f * alphaF),
                    Offset(cx, cy),
                    Offset(cx + outer * dx, cy + outer * dy),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                // crisp bright core line
                drawLine(
                    Orange.copy(alpha = 0.75f * alphaF),
                    Offset(cx + r * 0.12f * dx, cy + r * 0.12f * dy),
                    Offset(cx + outer * dx, cy + outer * dy),
                    strokeWidth = 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }

        // Particle scatter ring (slow counter-rotation)
        rotate(spinSlow, Offset(cx, cy)) {
            particles.forEach { (angle, radF, sizeDp) ->
                val a = Math.toRadians(angle.toDouble())
                val rad = r * radF
                drawCircle(
                    OrangeBright.copy(alpha = 0.55f),
                    sizeDp.dp.toPx() / 2f,
                    Offset(cx + (rad * cos(a)).toFloat(), cy + (rad * sin(a)).toFloat())
                )
            }
        }

        // Hot glowing core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFFDE0), OrangeCore, Orange, Orange.copy(alpha = 0f)),
                center = Offset(cx, cy),
                radius = r * 0.4f * pulse
            ),
            radius = r * 0.4f * pulse,
            center = Offset(cx, cy)
        )
        drawCircle(Color.White.copy(alpha = 0.95f), r * 0.07f * pulse, Offset(cx, cy))
    }
}

@Composable
private fun HomeSideMenu(
    modifier: Modifier = Modifier,
    onSystems: () -> Unit,
    onAiAssistant: () -> Unit,
    onSettings: () -> Unit
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SideMenuRow(R.drawable.ic_cpu, "SYSTEMS", "", onSystems)
        SideMenuRow(R.drawable.ic_ai_spark, "AI", "ASSISTANT", onAiAssistant)
        SideMenuRow(R.drawable.ic_settings, "SETTINGS", "", onSettings)
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun SideMenuRow(icon: Int, line1: String, line2: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0x330A1825))
            
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), null, tint = NavyBlue, modifier = Modifier.size(16.dp))
        Spacer(Modifier.height(3.dp))
        Text(line1, color = NavyBlue, fontSize = 7.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1)
        if (line2.isNotEmpty()) {
            Text(line2, color = NavyBlue, fontSize = 7.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun OnlineStatusBar(label: String, detail: String) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0x330A1825))
            
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column {
            Text(
                "JARVIS ONLINE",
                color = NavyBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(
                detail.ifBlank { "All systems operational" },
                color = AmberDim,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactTalkButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0x330A1825))
            
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(R.drawable.ic_mic), null, tint = NavyBlue, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TalkButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0x990A1825), Color(0x88050E16)))
            )
            
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_mic), null, tint = Cyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Talk", color = Cyan, fontSize = 17.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MessageInputRow() {
    var text by remember { mutableStateOf("") }
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("\u00BB", color = CyanSoft, fontSize = 14.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.weight(1f),
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = CyanBright,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(Cyan),
                decorationBox = { inner ->
                    if (text.isEmpty()) {
                        Text(
                            "Type your message...",
                            color = CyanSoft,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    inner()
                }
            )
        }
    }
}

/* ───────── Backgrounds ───────── */

@Composable
private fun HexGridBackground(modifier: Modifier = Modifier) {
    val infinite = rememberInfiniteTransition(label = "hex")
    val t by infinite.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(14000, easing = LinearEasing)),
        label = "hexT"
    )
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val r = 28.dp.toPx()               // hex outer radius
        val dx = r * 1.5f                  // horizontal step
        val dy = r * kotlin.math.sqrt(3f)  // vertical step
        // Faint vertical scan band
        val bandW = w * 0.6f
        val bandX = (w + bandW) * t - bandW
        val band = Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Cyan.copy(alpha = 0.06f), Color.Transparent),
            startX = bandX - bandW * 0.5f,
            endX = bandX + bandW * 0.5f
        )
        drawRect(band)

        var row = 0
        var y = -dy
        while (y < h + dy) {
            val offsetX = if (row % 2 == 0) 0f else dx / 2f
            var x = -dx + offsetX
            while (x < w + dx) {
                drawHex(x, y, r, GridLine.copy(alpha = 0.55f), strokeW = 0.8f)
                x += dx
            }
            row++
            y += dy
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHex(
    cx: Float, cy: Float, r: Float, color: Color, strokeW: Float
) {
    val path = Path()
    for (i in 0..5) {
        val a = Math.toRadians((60.0 * i - 30.0))
        val px = cx + (r * cos(a)).toFloat()
        val py = cy + (r * sin(a)).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color, style = Stroke(strokeW))
}

@Composable
private fun ScanlineOverlay(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val gap = 3.dp.toPx()
        var y = 0f
        while (y < h) {
            drawLine(
                Color(0x1400D9FF),
                Offset(0f, y), Offset(w, y),
                strokeWidth = 0.5f
            )
            y += gap
        }
    }
}

@Composable
private fun CornerBrackets(modifier: Modifier = Modifier, active: Boolean = false) {
    val c = if (active) Cyan.copy(alpha = 0.95f) else NavyBlue.copy(alpha = 0.7f)
    Canvas(modifier) {
        val len = 22.dp.toPx()
        val pad = 10.dp.toPx()
        val w = if (active) 2.5f else 1.5f
        drawLine(c, Offset(pad, pad), Offset(pad + len, pad), w)
        drawLine(c, Offset(pad, pad), Offset(pad, pad + len), w)
        drawLine(c, Offset(size.width - pad - len, pad), Offset(size.width - pad, pad), w)
        drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad, pad + len), w)
        drawLine(c, Offset(pad, size.height - pad), Offset(pad + len, size.height - pad), w)
        drawLine(c, Offset(pad, size.height - pad - len), Offset(pad, size.height - pad), w)
        drawLine(c, Offset(size.width - pad - len, size.height - pad), Offset(size.width - pad, size.height - pad), w)
        drawLine(c, Offset(size.width - pad, size.height - pad - len), Offset(size.width - pad, size.height - pad), w)
    }
}

/** Liquid-glass multi-colour edge — transparent frosted rim, same palette. */
@Composable
private fun SiriActivationBorder(active: Boolean, modifier: Modifier = Modifier) {
    // multicolour rotating border removed
}


/* ───────── Glass helpers ───────── */

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Cyan.copy(alpha = 0.25f),
                spotColor = Cyan.copy(alpha = 0.25f)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0x330A1825),
                        Color(0x99081420),
                        Color(0xB3050E16)
                    )
                )
            )
            
    ) {
        // Glossy top sheen — the "liquid glass" highlight
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.42f)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x33FFFFFF),
                            Color(0x0DFFFFFF),
                            Color.Transparent
                        )
                    ),
                    shape = shape
                )
        )
        // Faint inner edge glow
        Box(
            modifier = Modifier
                .matchParentSize()
                
        )
        content()
    }
}

@Composable
private fun StatusLine(label: String, value: String, fraction: Float) {
    Column(Modifier.padding(vertical = 3.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = CyanSoft, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
            Text(value, color = CyanBright, fontSize = 9.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(2.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF0A1825))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(Cyan.copy(alpha = 0.8f))
            )
        }
    }
}

@Composable
private fun MiniBar(label: String, fraction: Float, color: Color) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = CyanSoft, fontSize = 8.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(18.dp))
        Box(
            Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF0A1825))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(color.copy(alpha = 0.85f))
            )
        }
    }
}

/* ───────── Header ───────── */

@Composable
private fun StarkHeader(
    clock: String,
    mode: String,
    network: String,
    onChat: () -> Unit,
    onSettings: () -> Unit
) {
    val headerShape = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = headerShape, ambientColor = Cyan.copy(alpha = 0.2f), spotColor = Cyan.copy(alpha = 0.2f))
            .clip(headerShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0x330A1825),
                        Color(0x99081420),
                        Color(0xB3050E16)
                    )
                )
            )
            
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x2EFFFFFF), Color(0x0AFFFFFF), Color.Transparent)
                    ),
                    shape = headerShape
                )
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0x3300D9FF))
                    ,
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_stark_hex),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "J.A.R.V.I.S",
                        color = Cyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.2.sp
                    )
                    Spacer(Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(2.dp))
                            .background(Amber.copy(alpha = 0.25f))
                            
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            "MK · VII",
                            color = Amber,
                            fontSize = 7.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    "ONLINE · SYSTEM ACTIVE · ${mode.uppercase()}",
                    color = CyanSoft,
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    clock,
                    color = CyanBright,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    network.uppercase(),
                    color = CyanSoft,
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(Modifier.width(4.dp))
            RoundIconBtn(R.drawable.ic_chat, onChat)
            Spacer(Modifier.width(4.dp))
            RoundIconBtn(R.drawable.ic_settings, onSettings)
        }
    }
}

@Composable
private fun RoundIconBtn(iconRes: Int, onClick: () -> Unit, accent: Color = Cyan) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color(0xCC06121C))
            
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(iconRes), null, tint = accent, modifier = Modifier.size(15.dp))
    }
}

private fun modeFor(state: HudState): String = when (state) {
    HudState.LISTENING -> "LISTENING"
    HudState.THINKING -> "PROCESSING"
    HudState.EXECUTING -> "EXECUTING"
    HudState.SPEAKING -> "RESPONDING"
    HudState.DONE -> "COMPLETE"
    HudState.ERROR -> "ERROR"
    HudState.IDLE -> "STANDBY"
}

/* ───────── Diagnostic chips ───────── */

@Composable
private fun DiagnosticChips(
    battery: String,
    network: String,
    ram: String,
    location: String
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DiagnosticGauge(
            modifier = Modifier.weight(1f),
            icon = R.drawable.ic_battery_bolt,
            label = "BATT",
            valueText = battery.substringAfter("BATT:").trim().ifBlank { "—" },
            percent = parsePercent(battery),
            accent = if (parsePercent(battery) < 20) Red else Cyan
        )
        DiagnosticGauge(
            modifier = Modifier.weight(1f),
            icon = R.drawable.ic_wifi,
            label = "SIG",
            valueText = network,
            percent = signalPercent(network),
            accent = Cyan
        )
        DiagnosticGauge(
            modifier = Modifier.weight(1f),
            icon = R.drawable.ic_ram_chip,
            label = "MEM",
            valueText = ram.substringAfter("RAM:").trim().ifBlank { "—" },
            percent = parsePercent(ram),
            accent = if (parsePercent(ram) > 80) Amber else Cyan
        )
        DiagnosticGauge(
            modifier = Modifier.weight(1f),
            icon = R.drawable.ic_location_pin,
            label = "GPS",
            valueText = location,
            percent = if (location == "—") 0f else 100f,
            accent = Cyan
        )
    }
}

private fun parsePercent(s: String): Float =
    Regex("(\\d+)%?").find(s)?.groupValues?.get(1)?.toFloatOrNull() ?: 0f

private fun signalPercent(s: String): Float = when {
    s.contains("5G", true) -> 100f
    s.contains("4G", true) -> 85f
    s.contains("wifi", true) -> 95f
    s.contains("3G", true) -> 55f
    s.contains("2G", true) -> 25f
    s.equals("none", true) -> 0f
    else -> 70f
}

@Composable
private fun DiagnosticGauge(
    modifier: Modifier,
    icon: Int,
    label: String,
    valueText: String,
    percent: Float,
    accent: Color
) {
    Box(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDim)
            
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
                val infinite = rememberInfiniteTransition(label = label)
                val rot by infinite.animateFloat(
                    0f, 360f,
                    infiniteRepeatable(tween(9000, easing = LinearEasing)),
                    label = "rot"
                )
                Canvas(Modifier.size(38.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val r = min(cx, cy) * 0.92f
                    // outer ring
                    drawCircle(accent.copy(alpha = 0.35f), r, Offset(cx, cy), style = Stroke(r * 0.10f))
                    // progress arc
                    val sweep = (percent.coerceIn(0f, 100f) / 100f) * 360f
                    rotate(-90f, Offset(cx, cy)) {
                        drawArc(
                            color = accent,
                            startAngle = 0f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(cx - r, cy - r),
                            size = Size(r * 2, r * 2),
                            style = Stroke(r * 0.20f, cap = StrokeCap.Round)
                        )
                    }
                    // tick marks
                    rotate(rot, Offset(cx, cy)) {
                        for (i in 0 until 12) {
                            val ang = Math.toRadians((i * 30.0))
                            val rx1 = cx + (r * 0.55f * cos(ang)).toFloat()
                            val ry1 = cy + (r * 0.55f * sin(ang)).toFloat()
                            val rx2 = cx + (r * 0.78f * cos(ang)).toFloat()
                            val ry2 = cy + (r * 0.78f * sin(ang)).toFloat()
                            drawLine(accent.copy(alpha = 0.6f), Offset(rx1, ry1), Offset(rx2, ry2), strokeWidth = 0.8f)
                        }
                    }
                    // core icon dot
                    drawCircle(accent.copy(alpha = 0.3f), r * 0.25f, Offset(cx, cy))
                }
                Icon(
                    painterResource(icon), null, tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(Modifier.width(4.dp))
            Column {
                Text(
                    label,
                    color = accent,
                    fontSize = 7.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    valueText.take(8),
                    color = CyanBright,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/* ───────── Side panels ───────── */

@Composable
private fun SuitDiagnosticsPanel(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(54.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDim)
            
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "SUIT",
                color = Cyan,
                fontSize = 7.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                "DIAG",
                color = CyanDim,
                fontSize = 6.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(6.dp))
            VerticalBarMeter(label = "PWR", percent = 0.78f, accent = Cyan)
            Spacer(Modifier.height(4.dp))
            VerticalBarMeter(label = "ARM", percent = 0.62f, accent = Amber)
            Spacer(Modifier.height(4.dp))
            VerticalBarMeter(label = "FLT", percent = 0.45f, accent = Cyan)
            Spacer(Modifier.height(4.dp))
            VerticalBarMeter(label = "REP", percent = 0.88f, accent = Cyan)
            Spacer(Modifier.weight(1f))
            SuitIcon()
        }
    }
}

@Composable
private fun VerticalBarMeter(label: String, percent: Float, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(14.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF050E16))
                
        ) {
            // ticks
            val infinite = rememberInfiniteTransition(label = label)
            val pulse by infinite.animateFloat(
                0f, 1f,
                infiniteRepeatable(tween(1500), RepeatMode.Reverse),
                label = "p"
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(percent.coerceIn(0f, 1f))
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0.4f * pulse + 0.2f))
                        )
                    )
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(label, color = accent, fontSize = 6.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SuitIcon() {
    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(Color(0x3300D9FF))
            ,
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_ironman_full),
            contentDescription = null,
            tint = Cyan,
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
private fun EnergyMatrixPanel(
    cpu: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(54.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDim)
            
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "ENERGY",
                color = Cyan,
                fontSize = 7.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                "MATRIX",
                color = CyanDim,
                fontSize = 6.sp,
                fontFamily = FontFamily.Monospace
            )
            Spacer(Modifier.height(6.dp))
            CircularEnergyGauge(percent = parsePercent(cpu), accent = Cyan)
            Spacer(Modifier.height(6.dp))
            listOf(
                Triple("01", 0.92f, Cyan),
                Triple("02", 0.74f, Cyan),
                Triple("03", 0.55f, Amber),
                Triple("04", 0.31f, Red)
            ).forEach { (id, p, c) ->
                CompactRow(id, p, c)
                Spacer(Modifier.height(3.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(
                "v3.0.1",
                color = CyanSoft,
                fontSize = 6.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun CircularEnergyGauge(percent: Float, accent: Color) {
    val infinite = rememberInfiniteTransition(label = "energy")
    val rot by infinite.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "erot"
    )
    Box(
        modifier = Modifier.size(46.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = min(cx, cy) * 0.85f
            // outer dashed ring
            rotate(rot, Offset(cx, cy)) {
                drawCircle(
                    accent.copy(alpha = 0.55f),
                    r,
                    Offset(cx, cy),
                    style = Stroke(
                        width = r * 0.06f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(r * 0.25f, r * 0.12f))
                    )
                )
            }
            // progress arc
            val sweep = (percent.coerceIn(0f, 100f) / 100f) * 360f
            rotate(-90f, Offset(cx, cy)) {
                drawArc(
                    color = accent,
                    startAngle = 0f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(r * 0.18f, cap = StrokeCap.Round)
                )
            }
            // inner ring
            drawCircle(Color(0xFF050E16), r * 0.55f, Offset(cx, cy))
            drawCircle(accent.copy(alpha = 0.45f), r * 0.55f, Offset(cx, cy), style = Stroke(r * 0.04f))
        }
        Text(
            "${percent.toInt()}",
            color = accent,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CompactRow(id: String, percent: Float, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        Text(
            id,
            color = accent,
            fontSize = 6.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(14.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF050E16))
                
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(percent.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(accent)
            )
        }
    }
}

/* ───────── Mark VII central reactor ───────── */

@Composable
private fun MarkViiReactor(
    state: HudState,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        val reactorSize = (side * 0.96f).coerceAtLeast(160.dp)
        val infinite = rememberInfiniteTransition(label = "energyCore")
        val slow by infinite.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(32000, easing = LinearEasing)),
            label = "slow"
        )
        val med by infinite.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(16000, easing = LinearEasing)),
            label = "med"
        )
        val fast by infinite.animateFloat(
            0f, 360f,
            infiniteRepeatable(
                tween(
                    when (state) {
                        HudState.LISTENING -> 2800
                        HudState.THINKING, HudState.EXECUTING -> 1800
                        HudState.SPEAKING -> 4200
                        HudState.DONE -> 10000
                        else -> 7000
                    },
                    easing = LinearEasing
                )
            ),
            label = "fast"
        )
        val pulse by infinite.animateFloat(
            0f, 1f,
            infiniteRepeatable(
                tween(if (state == HudState.LISTENING) 500 else 1800),
                RepeatMode.Reverse
            ),
            label = "pulse"
        )
        // Abstract energy core – orange (user requested)
        val accent = when (state) {
            HudState.THINKING, HudState.EXECUTING -> OrangeBright
            HudState.SPEAKING -> Orange
            HudState.ERROR -> Red
            HudState.DONE -> OrangeBright
            else -> Orange
        }
        val coreAccent = OrangeCore

        Canvas(modifier = Modifier.size(reactorSize)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = min(cx, cy) * 0.92f

            // Outer glow
            drawCircle(accent.copy(alpha = 0.05f + 0.05f * pulse), r * 1.35f, Offset(cx, cy))
            drawCircle(accent.copy(alpha = 0.08f), r * 1.18f, Offset(cx, cy))

            // Dense outer particle field (reference style)
            rotate(slow * 0.15f, Offset(cx, cy)) {
                for (i in 0 until 120) {
                    val a = Math.toRadians(i * 3.0 + slow * 0.1)
                    val dist = r * (0.82f + 0.14f * ((i * 17) % 10) / 10f)
                    val len = r * (0.03f + 0.06f * ((i * 13) % 7) / 7f)
                    val x1 = cx + (dist * cos(a)).toFloat()
                    val y1 = cy + (dist * sin(a)).toFloat()
                    val x2 = cx + ((dist + len) * cos(a)).toFloat()
                    val y2 = cy + ((dist + len) * sin(a)).toFloat()
                    drawLine(
                        accent.copy(alpha = 0.15f + 0.45f * ((i % 5) / 4f)),
                        Offset(x1, y1), Offset(x2, y2),
                        strokeWidth = if (i % 5 == 0) 1.8f else 0.8f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Multiple tilted orbital ellipses (simulated by rotated circles + arcs)
            for (orbit in 0 until 5) {
                val orbitR = r * (0.35f + orbit * 0.11f)
                val speed = if (orbit % 2 == 0) med * (0.4f + orbit * 0.15f) else -med * (0.5f + orbit * 0.12f)
                rotate(speed, Offset(cx, cy)) {
                    drawCircle(
                        accent.copy(alpha = 0.25f + orbit * 0.06f),
                        orbitR, Offset(cx, cy),
                        style = Stroke(
                            width = r * (0.006f + orbit * 0.001f),
                            pathEffect = if (orbit % 2 == 1)
                                PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            else null
                        )
                    )
                    // Nodes on orbit
                    val nodes = 4 + orbit
                    for (n in 0 until nodes) {
                        val a = Math.toRadians(n * 360.0 / nodes)
                        drawCircle(
                            accent.copy(alpha = 0.7f),
                            r * 0.012f,
                            Offset(cx + (orbitR * cos(a)).toFloat(), cy + (orbitR * sin(a)).toFloat())
                        )
                    }
                }
            }

            // Chaotic inner energy strands
            rotate(fast * 0.6f, Offset(cx, cy)) {
                for (i in 0 until 24) {
                    val a0 = Math.toRadians(i * 15.0 + fast * 0.2)
                    val a1 = a0 + Math.toRadians(25.0 + (i % 5) * 8.0)
                    val r0 = r * 0.12f
                    val r1 = r * (0.28f + 0.08f * pulse)
                    drawLine(
                        accent.copy(alpha = 0.35f + 0.25f * pulse),
                        Offset(cx + (r0 * cos(a0)).toFloat(), cy + (r0 * sin(a0)).toFloat()),
                        Offset(cx + (r1 * cos(a1)).toFloat(), cy + (r1 * sin(a1)).toFloat()),
                        strokeWidth = 1.2f,
                        cap = StrokeCap.Round
                    )
                }
            }

            // Fast spinning dashed core ring
            rotate(fast * 1.4f, Offset(cx, cy)) {
                drawCircle(
                    accent.copy(alpha = 0.75f),
                    r * 0.22f, Offset(cx, cy),
                    style = Stroke(
                        width = r * 0.014f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
                    )
                )
            }

            // Counter ring
            rotate(-fast * 0.9f, Offset(cx, cy)) {
                drawCircle(
                    accent.copy(alpha = 0.45f),
                    r * 0.30f, Offset(cx, cy),
                    style = Stroke(width = r * 0.008f)
                )
            }

            // Bright core
            val coreR = r * 0.14f
            drawCircle(accent.copy(alpha = 0.22f * pulse), coreR * 2.6f, Offset(cx, cy))
            drawCircle(accent.copy(alpha = 0.40f), coreR * 1.7f, Offset(cx, cy))
            drawCircle(
                Brush.radialGradient(
                    listOf(coreAccent, accent, accent.copy(alpha = 0.2f)),
                    center = Offset(cx, cy),
                    radius = coreR * 1.3f
                ),
                coreR, Offset(cx, cy)
            )
            drawCircle(Color.White.copy(alpha = 0.95f), coreR * 0.28f, Offset(cx, cy))

            // Micro orbiting particles
            rotate(fast * 1.8f, Offset(cx, cy)) {
                for (i in 0 until 10) {
                    val a = Math.toRadians(i * 36.0)
                    val pr = coreR * (2.0f + (i % 3) * 0.4f)
                    drawCircle(
                        accent.copy(alpha = 0.8f),
                        r * 0.010f,
                        Offset(cx + (pr * cos(a)).toFloat(), cy + (pr * sin(a)).toFloat())
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHexFrame(
    cx: Float, cy: Float, r: Float, color: Color, width: Float
) {
    val path = Path()
    for (i in 0..5) {
        val a = Math.toRadians((60.0 * i - 30.0))
        val px = cx + (r * cos(a)).toFloat()
        val py = cy + (r * sin(a)).toFloat()
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(path, color, style = Stroke(width))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCardinalMarkers(
    cx: Float, cy: Float, r: Float, color: Color
) {
    val sides = listOf("MK7", "JARV", "FRID", "EDITH")
    for (i in sides.indices) {
        val ang = Math.toRadians((60.0 * i - 30.0).toDouble())
        val mx = cx + (r * cos(ang)).toFloat()
        val my = cy + (r * sin(ang)).toFloat()
        drawCircle(color, 2.5f, Offset(mx, my))
        // small line to outer ring
        val ex = cx + ((r + 14f) * cos(ang)).toFloat()
        val ey = cy + ((r + 14f) * sin(ang)).toFloat()
        drawLine(color.copy(alpha = 0.6f), Offset(mx, my), Offset(ex, ey), strokeWidth = 1.2f)
    }
}

/* ───────── State + waveform + response ───────── */

@Composable
private fun StateStatusBar(label: String, state: HudState) {
    val color = when (state) {
        HudState.LISTENING -> Cyan
        HudState.THINKING, HudState.EXECUTING -> Amber
        HudState.SPEAKING -> CyanBright
        HudState.ERROR -> Red
        HudState.DONE -> CyanBright
        HudState.IDLE -> CyanSoft
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDim)
            
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulsingDot(color)
        Spacer(Modifier.width(6.dp))
        Text(
            "SYS",
            color = CyanSoft,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "▸ $label",
            color = color,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text(
            "// 0x${(System.currentTimeMillis() and 0xFFFF).toString(16).uppercase()}",
            color = CyanSoft,
            fontSize = 7.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun PulsingDot(color: Color) {
    val a = rememberLoopingFloat(
        label = "status_dot",
        from = 0.4f,
        to = 1f,
        durationMs = 900,
        reverse = true
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = a))
    )
}

@Composable
private fun WaveformBar(active: Boolean) {
    val infinite = rememberInfiniteTransition(label = "wf")
    val phase by infinite.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (active) 500 else 2200, easing = LinearEasing)),
        label = "wfp"
    )
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(22.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF050E16))
            
    ) {
        val n = 56
        val w = size.width / n
        for (i in 0 until n) {
            val mid = n / 2f
            val dist = kotlin.math.abs(i - mid) / mid
            val h = if (active) {
                size.height * (0.10f + 0.85f *
                    (0.5f + 0.5f * sin((i * 0.4f + phase * 6.28f).toDouble()).toFloat()) *
                    (1f - dist * 0.4f))
            } else {
                size.height * (0.10f + 0.06f * sin((i * 0.3f + phase * 6.28f).toDouble()).toFloat())
            }
            val x = i * w + w / 2
            drawLine(
                (if (active) NavyBlue else NavyBlueDim).copy(alpha = 0.5f + 0.5f * (1f - dist)),
                Offset(x, size.height / 2 - h / 2),
                Offset(x, size.height / 2 + h / 2),
                strokeWidth = w * 0.45f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ResponseBar(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(PanelDim)
            
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_robot_face), null, tint = Color.Unspecified, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "▸ JARVIS RESPONSE",
                color = AmberDim,
                fontSize = 6.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Text(
                text,
                color = OrangeBright,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/* ───────── Quick actions + bottom nav ───────── */

@Composable
private fun QuickActions(
    onBriefing: () -> Unit,
    onSystem: () -> Unit,
    onVision: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        ChevronAction(Modifier.weight(1f), "BRIEF", R.drawable.ic_info, onBriefing)
        ChevronAction(Modifier.weight(1f), "SYS", R.drawable.ic_cpu, onSystem)
        ChevronAction(Modifier.weight(1f), "VISN", R.drawable.ic_eye, onVision)
    }
}

@Composable
private fun ChevronAction(
    modifier: Modifier,
    label: String,
    icon: Int,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(PanelDim)
            
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(icon), null, tint = Cyan, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                color = Cyan,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
        }
    }
}

@Composable
private fun BottomNav(
    onHome: () -> Unit,
    onChat: () -> Unit,
    onMic: () -> Unit,
    onVision: () -> Unit,
    onMore: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xF0050E16), Color(0xF003080E)))
            )
            
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NavItem(Modifier.weight(1f), R.drawable.ic_home, "HOME", onHome)
            NavItem(Modifier.weight(1f), R.drawable.ic_chat, "CHAT", onChat)
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color(0x40FFAA00))
                    
                    .clickable(onClick = onMic),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_stark_hex),
                    contentDescription = null,
                    tint = NavyBlue,
                    modifier = Modifier.size(34.dp)
                )
            }
            NavItem(Modifier.weight(1f), R.drawable.ic_person, "VISN", onVision)
            NavItem(Modifier.weight(1f), R.drawable.ic_settings, "MORE", onMore)
        }
    }
}

@Composable
private fun NavItem(modifier: Modifier, icon: Int, label: String, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(icon), null, tint = NavyBlue, modifier = Modifier.size(18.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = AmberDim, fontSize = 7.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

/* ───────── Siri-style home (2026 polish) ───────── */

private data class SiriPalette(
    val a: Color,
    val b: Color,
    val c: Color,
    val glow: Color
)

private fun siriPalette(state: HudState): SiriPalette = when (state) {
    HudState.LISTENING -> SiriPalette(Color(0xFF3AD6FF), Color(0xFF1F7BFF), Color(0xFF8A5CFF), Color(0xFF3AD6FF))
    HudState.THINKING, HudState.EXECUTING -> SiriPalette(Color(0xFF8A5CFF), Color(0xFFFF4FA3), Color(0xFF2E9BFF), Color(0xFF8A5CFF))
    HudState.SPEAKING -> SiriPalette(Color(0xFF3BF0B0), Color(0xFF2E9BFF), Color(0xFF8A5CFF), Color(0xFF3BF0B0))
    HudState.DONE -> SiriPalette(Color(0xFF3BF0B0), Color(0xFF3AD6FF), Color(0xFF8A5CFF), Color(0xFF3BF0B0))
    HudState.ERROR -> SiriPalette(Color(0xFFFF5D6C), Color(0xFFFF9F43), Color(0xFFFF4FA3), Color(0xFFFF5D6C))
    HudState.IDLE -> SiriPalette(Color(0xFF2E9BFF), Color(0xFF8A5CFF), Color(0xFF3AD6FF), Color(0xFF2E9BFF))
}

@Composable
fun JarvisHudScreen(
    ui: JarvisHudUiState,
    actions: JarvisHudActions,
    modifier: Modifier = Modifier
) {
    val palette = siriPalette(ui.hudState)
    var showModules by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF05060B), Color(0xFF0A0B14), Color(0xFF05060B))
                )
            )
    ) {
        SiriAurora(ui.hudState, Modifier.fillMaxSize())

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 18.dp)
        ) {
            val compact = maxHeight < 600.dp
            val orbSize = (maxHeight * 0.26f).coerceIn(136.dp, 216.dp)
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SiriTopBar(ui, palette, actions.onSettings)
                Spacer(Modifier.weight(0.9f))
                SiriGreeting(ui, compact = compact)
                Spacer(Modifier.height(22.dp))
                SiriOrb(ui.hudState, actions.onTalk, Modifier.size(orbSize))
                Spacer(Modifier.height(20.dp))
                SiriResponseText(ui.response)
                Spacer(Modifier.weight(1f))
                SiriPrimaryActions(actions, palette) { showModules = true }
                Spacer(Modifier.height(14.dp))
                SiriAskBar(ui.hudState, palette, actions.onTalk)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Naveen Khatri  ·  J.A.R.V.I.S",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 10.sp,
                    letterSpacing = 1.6.sp,
                    fontFamily = FontFamily.SansSerif
                )
            }
        }

        if (showModules) {
            SiriModulesSheet(
                palette = palette,
                actions = actions,
                onDismiss = { showModules = false }
            )
        }
    }
}

@Composable
private fun SiriTopBar(
    ui: JarvisHudUiState,
    palette: SiriPalette,
    onSettings: () -> Unit
) {
    val busy = ui.hudState != HudState.IDLE && ui.hudState != HudState.DONE
    val label = ui.stateLabel
        .ifBlank { "Standing by" }
        .lowercase()
        .replace("...", "…")
        .replaceFirstChar { it.uppercase() }

    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "JARVIS",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 6.sp,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "${batteryShort(ui.battery)}  ·  ${ui.network}",
                color = Color.White.copy(alpha = 0.52f),
                fontSize = 10.5.sp,
                letterSpacing = 0.8.sp,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            Modifier
                .widthIn(max = 142.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulsingDot(if (busy) palette.a else Color(0xFF3BF0B0))
            Spacer(Modifier.width(7.dp))
            Text(
                label,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        JarvisIconButton(
            iconRes = R.drawable.ic_settings,
            contentDescription = "Open settings",
            onClick = onSettings,
            tint = Color.White.copy(alpha = 0.82f),
            iconSize = 19.dp
        )
    }
}

private fun batteryShort(raw: String): String {
    val pct = Regex("""(\d+)%""").find(raw)?.groupValues?.getOrNull(1) ?: return "—"
    return "$pct%"
}

@Composable
private fun SiriGreeting(ui: JarvisHudUiState, compact: Boolean = false) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val hello = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    val listening = ui.hudState == HudState.LISTENING
    val contextLine = listOf(ui.location, ui.weather)
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "—" }
        .joinToString("  ·  ")
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            hello + ".",
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 33.sp,
            fontWeight = FontWeight.Light,
            letterSpacing = (-0.4).sp,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            if (listening) "I'm listening…" else "What can I do for you?",
            color = Color.White.copy(alpha = 0.66f),
            fontSize = 15.sp,
            fontFamily = FontFamily.SansSerif,
            textAlign = TextAlign.Center
        )
        if (contextLine.isNotEmpty() && !compact) {
            Spacer(Modifier.height(6.dp))
            Text(
                contextLine,
                color = Color.White.copy(alpha = 0.50f),
                fontSize = 11.5.sp,
                letterSpacing = 0.7.sp,
                fontFamily = FontFamily.SansSerif,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SiriAurora(state: HudState, modifier: Modifier = Modifier) {
    val p = siriPalette(state)
    val drift = rememberLoopingFloat(
        label = "siriDrift",
        from = 0f,
        to = 360f,
        durationMs = 30000
    )
    val breathe = rememberLoopingFloat(
        label = "siriBreathe",
        from = 0.7f,
        to = 1f,
        durationMs = 5600,
        reverse = true,
        easing = FastOutSlowInEasing
    )
    Canvas(modifier) {
        val diag = kotlin.math.max(size.width, size.height)
        val ang = Math.toRadians(drift.toDouble())
        val c1 = Offset(
            size.width * (0.5f + 0.30f * cos(ang).toFloat()),
            size.height * (0.34f + 0.10f * sin(ang * 1.3).toFloat())
        )
        val c2 = Offset(
            size.width * (0.5f - 0.32f * cos(ang * 0.8).toFloat()),
            size.height * (0.70f - 0.09f * sin(ang * 1.1).toFloat())
        )
        drawCircle(
            Brush.radialGradient(
                listOf(p.a.copy(alpha = 0.17f * breathe), Color.Transparent),
                c1, diag * 0.55f
            ),
            diag * 0.55f, c1
        )
        drawCircle(
            Brush.radialGradient(
                listOf(p.b.copy(alpha = 0.14f * breathe), Color.Transparent),
                c2, diag * 0.50f
            ),
            diag * 0.50f, c2
        )
        val c3 = Offset(size.width * 0.12f, size.height * 0.12f)
        drawCircle(
            Brush.radialGradient(
                listOf(p.c.copy(alpha = 0.07f), Color.Transparent),
                c3, diag * 0.45f
            ),
            diag * 0.45f, c3
        )
    }
}

@Composable
private fun SiriOrb(state: HudState, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = siriPalette(state)
    val active = state == HudState.LISTENING || state == HudState.SPEAKING
    val thinking = state == HudState.THINKING || state == HudState.EXECUTING
    val spin = rememberLoopingFloat(
        label = "orbSpin",
        from = 0f,
        to = 360f,
        durationMs = if (active) 7000 else 14000
    )
    val wave = rememberLoopingFloat(
        label = "orbWave",
        from = 0f,
        to = 1f,
        durationMs = if (active) 900 else 2400
    )
    val breathe = rememberLoopingFloat(
        label = "orbBreathe",
        from = 0.95f,
        to = 1.05f,
        durationMs = 2400,
        reverse = true,
        easing = FastOutSlowInEasing
    )
    val ripple = rememberLoopingFloat(
        label = "orbRipple",
        from = 0f,
        to = 1f,
        durationMs = 2800
    )

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = tween(120),
        label = "orbPress"
    )

    Box(
        modifier
            .scale(pressScale)
            .clip(CircleShape)
            .semantics { contentDescription = "Talk to JARVIS" }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Start listening",
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f
            val rad = (Math.PI / 180.0).toFloat()

            // Soft halo
            drawCircle(
                Brush.radialGradient(
                    listOf(p.glow.copy(alpha = 0.30f), p.b.copy(alpha = 0.08f), Color.Transparent),
                    c, r * 1.25f
                ),
                r * 1.25f, c
            )

            // Listening / speaking ripples
            if (active) {
                for (i in 0 until 3) {
                    val f = ((ripple + i / 3f) % 1f)
                    drawCircle(
                        p.a.copy(alpha = (1f - f) * 0.22f),
                        r * (0.55f + f * 0.45f),
                        c,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            // Rotating colour blobs make the Siri-like orb
            rotate(spin, c) {
                val spots = listOf(
                    Triple(p.a, 0f, 0.62f),
                    Triple(p.b, 120f, 0.58f),
                    Triple(p.c, 240f, 0.55f)
                )
                spots.forEach { (color, deg, rf) ->
                    val a2 = deg * rad
                    val off = Offset(
                        c.x + cos(a2) * r * 0.17f,
                        c.y + sin(a2) * r * 0.17f
                    )
                    drawCircle(
                        Brush.radialGradient(
                            listOf(
                                color.copy(alpha = 0.92f),
                                color.copy(alpha = 0.40f),
                                Color.Transparent
                            ),
                            off, r * rf * breathe
                        ),
                        r * rf * breathe, off
                    )
                }
            }

            // Bright core
            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.95f),
                        p.a.copy(alpha = 0.5f),
                        Color.Transparent
                    ),
                    c, r * 0.34f
                ),
                r * 0.34f, c
            )

            // Glass rim
            drawCircle(
                Color.White.copy(alpha = 0.12f),
                r * 0.72f, c,
                style = Stroke(width = 1.dp.toPx())
            )

            // Reactive waveform ring
            if (active) {
                val n = 44
                for (i in 0 until n) {
                    val angle = (i.toFloat() / n) * 2f * Math.PI.toFloat() + spin * rad * 0.4f
                    val amp = 0.5f + 0.5f * sin(i * 0.55f + wave * 2f * Math.PI.toFloat())
                    val inner = r * 0.84f
                    val outer = r * (0.86f + 0.16f * amp)
                    drawLine(
                        p.a.copy(alpha = 0.35f + 0.55f * amp),
                        Offset(c.x + cos(angle) * inner, c.y + sin(angle) * inner),
                        Offset(c.x + cos(angle) * outer, c.y + sin(angle) * outer),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Thinking dots orbit
            if (thinking) {
                for (i in 0 until 3) {
                    val angle = spin * 2f * rad + i * (2f * Math.PI.toFloat() / 3f)
                    drawCircle(
                        Color.White.copy(alpha = 0.9f),
                        2.2.dp.toPx(),
                        Offset(c.x + cos(angle) * r * 0.78f, c.y + sin(angle) * r * 0.78f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SiriResponseText(response: String) {
    val text = response.trim().removePrefix("[OFFLINE] ").trim()
    val hasText = text.isNotEmpty() && text != "Online."
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (hasText) text else "Try “brief me”, “open WhatsApp”, or “battery status”.",
            color = if (hasText) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.55f),
            fontSize = if (hasText) 15.sp else 13.sp,
            lineHeight = if (hasText) 21.sp else 18.sp,
            textAlign = TextAlign.Center,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun SiriPrimaryActions(
    actions: JarvisHudActions,
    palette: SiriPalette,
    onMore: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        JarvisQuickAction(
            R.drawable.ic_chat, "Chat", palette.a, actions.onChat, Modifier.weight(1f)
        )
        JarvisQuickAction(
            R.drawable.ic_info, "Briefing", palette.b, actions.onBriefing, Modifier.weight(1f)
        )
        JarvisQuickAction(
            R.drawable.ic_eye, "Vision", palette.c, actions.onVision, Modifier.weight(1f)
        )
        JarvisQuickAction(
            R.drawable.ic_target, "More", palette.a, onMore, Modifier.weight(1f)
        )
    }
}

/**
 * Bottom module sheet. The old strip scrolled nine chips off-screen; this keeps
 * the Siri home calm while making every module reachable in one tap, with
 * proper 48dp+ targets and a back-button dismiss path.
 */
@Composable
private fun SiriModulesSheet(
    palette: SiriPalette,
    actions: JarvisHudActions,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xFF0B0D16).copy(alpha = 0.98f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f))
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Modules",
                        color = Color.White.copy(alpha = 0.94f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.SansSerif
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Everything JARVIS can do",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif
                    )
                }
                SheetCloseButton(onDismiss)
            }
            Spacer(Modifier.height(16.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                JarvisQuickAction(
                    R.drawable.ic_info, "Briefing", palette.b,
                    { onDismiss(); actions.onBriefing() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_chat, "Chat", palette.a,
                    { onDismiss(); actions.onChat() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_eye, "Vision", palette.c,
                    { onDismiss(); actions.onVision() }, Modifier.weight(1f), minHeight = 72.dp
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                JarvisQuickAction(
                    R.drawable.ic_cpu, "System", palette.a,
                    { onDismiss(); actions.onSystem() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_shield, "Security", palette.b,
                    { onDismiss(); actions.onSecurity() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_stats, "Stats", palette.c,
                    { onDismiss(); actions.onStats() }, Modifier.weight(1f), minHeight = 72.dp
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                JarvisQuickAction(
                    R.drawable.ic_clock, "Clock", palette.a,
                    { onDismiss(); actions.onClock() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_lock, "Vault", palette.b,
                    { onDismiss(); actions.onPassword() }, Modifier.weight(1f), minHeight = 72.dp
                )
                JarvisQuickAction(
                    R.drawable.ic_settings, "Settings", palette.c,
                    { onDismiss(); actions.onSettings() }, Modifier.weight(1f), minHeight = 72.dp
                )
            }
        }
    }
}

@Composable
private fun SheetCloseButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
            .clickable(role = Role.Button, onClickLabel = "Close", onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "✕",
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 17.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun SiriAskBar(state: HudState, palette: SiriPalette, onClick: () -> Unit) {
    val active = state == HudState.LISTENING || state == HudState.SPEAKING
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.05f))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
            .clickable(role = Role.Button, onClickLabel = "Ask JARVIS", onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.a, palette.b))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.ic_mic),
                contentDescription = "Talk to Jarvis",
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            when (state) {
                HudState.LISTENING -> "Listening…"
                HudState.THINKING, HudState.EXECUTING -> "Thinking…"
                HudState.SPEAKING -> "Speaking…"
                else -> "Ask JARVIS"
            },
            color = Color.White.copy(alpha = 0.86f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.SansSerif
        )
        Spacer(Modifier.weight(1f))
        SiriMiniWave(active, palette.a, Modifier.padding(end = 6.dp))
    }
}

@Composable
private fun SiriMiniWave(active: Boolean, color: Color, modifier: Modifier = Modifier) {
    val phase = rememberLoopingFloat(
        label = "miniWavePhase",
        from = 0f,
        to = 1f,
        durationMs = if (active) 620 else 1800
    )
    Canvas(modifier.width(46.dp).height(18.dp)) {
        val n = 5
        val w = size.width / n
        for (i in 0 until n) {
            val amp = if (active) {
                0.45f + 0.55f * abs(sin(i * 0.9f + phase * 6.28f))
            } else {
                0.12f + 0.10f * abs(sin(i * 0.7f + phase * 6.28f))
            }
            val h = size.height * amp
            drawLine(
                color.copy(alpha = if (active) 0.9f else 0.35f),
                Offset(i * w + w / 2, size.height / 2 - h / 2),
                Offset(i * w + w / 2, size.height / 2 + h / 2),
                strokeWidth = w * 0.5f,
                cap = StrokeCap.Round
            )
        }
    }
}
