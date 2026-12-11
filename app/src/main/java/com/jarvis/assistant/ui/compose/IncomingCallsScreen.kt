package com.jarvis.assistant.ui.compose

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.jarvis.assistant.util.CallHistoryStore
import com.jarvis.assistant.util.SettingsManager
import kotlinx.coroutines.delay

/**
 * Incoming Calls — phone + WhatsApp voice/video announcement control room.
 *
 * Lets the user see/repair the permissions JARVIS needs, toggle each call type,
 * preview the announcement voice, and review recent call alerts.
 */
@Composable
fun IncomingCallsScreen(
    onBack: () -> Unit,
    onRequestPhonePermission: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onSpeak: (String) -> Unit
) {
    val context = LocalContext.current
    val settings = remember { SettingsManager(context) }

    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1500)
            tick++
        }
    }

    val phoneGranted = remember(tick) { isGranted(context, Manifest.permission.READ_PHONE_STATE) }
    val contactsGranted = remember(tick) { isGranted(context, Manifest.permission.READ_CONTACTS) }
    val notifAccess = remember(tick) { hasNotificationAccess(context) }

    var announcePhone by remember { mutableStateOf(settings.getAnnouncePhoneCalls()) }
    var announceWaVoice by remember { mutableStateOf(settings.getAnnounceWhatsAppVoiceCalls()) }
    var announceWaVideo by remember { mutableStateOf(settings.getAnnounceWhatsAppVideoCalls()) }

    val history = remember(tick) { CallHistoryStore(context).recent() }
    val engineArmed = announcePhone || announceWaVoice || announceWaVideo
    val fullyReady = phoneGranted && notifAccess

    JarvisScreenBackground {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            JarvisScreenHeader(
                title = "Incoming Calls",
                subtitle = "J.A.R.V.I.S · phone & WhatsApp alerts",
                onBack = onBack,
                trailing = {
                    JarvisStatusPill(
                        if (engineArmed) "ARMED" else "OFF",
                        if (engineArmed) JColors.Green else JColors.Muted
                    )
                }
            )

            Spacer(Modifier.height(14.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(66.dp)
                            .clip(RoundedCornerShape(33.dp))
                            .background(JColors.Cyan.copy(alpha = 0.10f))
                            .border(2.dp, JColors.Cyan.copy(alpha = 0.55f), RoundedCornerShape(33.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("📞", fontSize = 28.sp)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "CALL ANNOUNCER",
                            color = JColors.CyanSoft,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.SansSerif
                        )
                        Text(
                            when {
                                !engineArmed -> "Disabled"
                                fullyReady -> "Standing by"
                                else -> "Needs setup"
                            },
                            color = if (engineArmed) JColors.Text else JColors.TextDim,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                        Text(
                            "Speaks incoming call alerts through the Jarvis voice without opening the command mic.",
                            color = JColors.TextDim,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "ANNOUNCE",
                        color = JColors.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif
                    )
                    Spacer(Modifier.height(6.dp))
                    ToggleRow(
                        title = "Phone calls",
                        subtitle = "Incoming calls on your SIM.",
                        checked = announcePhone,
                        onCheckedChange = {
                            announcePhone = it
                            settings.setAnnouncePhoneCalls(it)
                        }
                    )
                    Hairline()
                    ToggleRow(
                        title = "WhatsApp voice calls",
                        subtitle = "Incoming WhatsApp / Business voice calls.",
                        checked = announceWaVoice,
                        onCheckedChange = {
                            announceWaVoice = it
                            settings.setAnnounceWhatsAppVoiceCalls(it)
                        }
                    )
                    Hairline()
                    ToggleRow(
                        title = "WhatsApp video calls",
                        subtitle = "Incoming WhatsApp / Business video calls.",
                        checked = announceWaVideo,
                        onCheckedChange = {
                            announceWaVideo = it
                            settings.setAnnounceWhatsAppVideoCalls(it)
                        }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "PERMISSIONS & ACCESS",
                            color = JColors.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                        Text(
                            if (fullyReady) "READY" else "ACTION NEEDED",
                            color = if (fullyReady) JColors.Green else JColors.Amber,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    AccessRow(
                        label = "Phone state",
                        detail = "Detect incoming SIM calls.",
                        granted = phoneGranted,
                        actionLabel = if (phoneGranted) null else "GRANT",
                        onAction = onRequestPhonePermission
                    )
                    AccessRow(
                        label = "Contacts",
                        detail = "Resolve caller names instead of numbers.",
                        granted = contactsGranted,
                        actionLabel = if (contactsGranted) null else "GRANT",
                        onAction = onRequestContactsPermission
                    )
                    AccessRow(
                        label = "Notification access",
                        detail = "Required for WhatsApp voice / video call alerts.",
                        granted = notifAccess,
                        actionLabel = if (notifAccess) null else "OPEN",
                        onAction = onOpenNotificationAccess
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            "RECENT ANNOUNCEMENTS",
                            color = JColors.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.SansSerif
                        )
                        Text(
                            "${history.size} LOGGED",
                            color = JColors.CyanSoft,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                    Spacer(Modifier.height(8.dp))

                    if (history.isEmpty()) {
                        Text(
                            "No calls announced yet. When a call comes in, it will appear here.",
                            color = JColors.CyanSoft,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.SansSerif
                        )
                    } else {
                        history.forEach { entry ->
                            CallLogRow(entry)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            CompactButton("CLEAR LOG", JColors.CyanSoft) {
                                CallHistoryStore(context).clear()
                                tick++
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(
                    "TEST ANNOUNCE",
                    onClick = { onSpeak("Incoming WhatsApp video call from Test Caller.") },
                    modifier = Modifier.weight(1f),
                    filled = false
                )
                GlassButton(
                    "REFRESH",
                    onClick = { tick++ },
                    modifier = Modifier.weight(1f),
                    filled = true
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "—  J.A.R.V.I.S  ·  STAY AWARE OF EVERY CALL  —",
                color = JColors.Muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.SansSerif,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = JColors.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                subtitle,
                color = JColors.TextDim,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = JColors.Bg,
                checkedTrackColor = JColors.Cyan,
                checkedBorderColor = JColors.Cyan.copy(alpha = 0.4f),
                uncheckedThumbColor = JColors.CyanSoft,
                uncheckedTrackColor = Color.White.copy(alpha = 0.10f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.14f)
            )
        )
    }
}

@Composable
private fun AccessRow(
    label: String,
    detail: String,
    granted: Boolean,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (granted) JColors.Green else JColors.Amber)
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = JColors.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                detail,
                color = JColors.TextDim,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
        Spacer(Modifier.width(8.dp))
        if (actionLabel != null) {
            CompactButton(actionLabel, JColors.Cyan, onAction)
        } else {
            Text(
                "READY",
                color = JColors.Green,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif
            )
        }
    }
}

@Composable
private fun CompactButton(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .height(32.dp)
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.38f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun CallLogRow(entry: CallHistoryStore.Entry) {
    val (emoji, color) = when (entry.type) {
        "WhatsApp Video" -> "🎥" to Color(0xFFA78BFA)
        "WhatsApp Voice" -> "🎙" to JColors.Green
        else -> "📞" to JColors.Cyan
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(color.copy(alpha = 0.12f))
                .border(1.dp, color.copy(alpha = 0.32f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 16.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.caller,
                color = JColors.Text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                "${entry.type} · ${relativeTime(entry.timestamp)}",
                color = JColors.TextDim,
                fontSize = 11.sp,
                fontFamily = FontFamily.SansSerif
            )
        }
        Text(
            entry.type.uppercase(),
            color = color,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif
        )
    }
}

@Composable
private fun Hairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.06f))
    )
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun hasNotificationAccess(context: Context): Boolean = try {
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
} catch (_: Exception) {
    false
}

private fun relativeTime(ts: Long): String {
    val diff = (System.currentTimeMillis() - ts).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "just now"
        diff < 3_600_000L -> "${diff / 60_000L}m ago"
        diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
        else -> "${diff / 86_400_000L}d ago"
    }
}
