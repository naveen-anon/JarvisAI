package com.jarvis.assistant.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jarvis.assistant.accessibility.JarvisAccessibilityService

/**
 * Starts activities from a background service without being silently blocked.
 *
 * Android 10+ can drop `Context.startActivity()` calls made from a background
 * service: the call returns normally, but nothing appears. Apps with the
 * "Display over other apps" permission and system-bound AccessibilityServices are
 * exempt from that restriction, so we prefer the accessibility service and use the
 * overlay permission as a secondary signal.
 *
 * When neither exemption is available the launch may still work (vendor ROMs vary),
 * but we also post a tap-to-open notification so the requested app is never lost.
 */
object SafeLauncher {

    private const val TAG = "SafeLauncher"
    private const val CHANNEL_ID = "jarvis_launch"
    private const val NOTIFICATION_ID = 7401

    fun start(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

        val accessibility = try {
            JarvisAccessibilityService.instance
        } catch (_: Exception) {
            null
        }
        if (accessibility?.launchIntent(intent) == true) return true

        val reliable = isLaunchReliable(context)
        val started = try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "startActivity failed: ${e.message}")
            false
        }

        // If the launch can be blocked by Android we do not know whether it actually
        // appeared, so offer a one-tap fallback notification. If startActivity clearly
        // failed, the notification is the only way to complete the action.
        if (!reliable || !started) {
            postOpenNotification(context, intent)
        }
        return started
    }

    fun canResolve(context: Context, intent: Intent): Boolean = try {
        intent.resolveActivity(context.packageManager) != null
    } catch (_: Exception) {
        false
    }

    /**
     * True when a background activity start is likely to be honoured: either the
     * accessibility service is connected, the app is visibly on screen, or it holds
     * the "Display over other apps" grant.
     */
    fun isLaunchReliable(context: Context): Boolean {
        if (isAccessibilityConnected()) return true
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        if (Settings.canDrawOverlays(context)) return true
        return try {
            com.jarvis.assistant.ui.SiriWakeOverlay.isAppVisible()
        } catch (_: Exception) {
            false
        }
    }

    fun isAccessibilityConnected(): Boolean = try {
        JarvisAccessibilityService.instance != null
    } catch (_: Exception) {
        false
    }

    private fun postOpenNotification(context: Context, intent: Intent) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java)
                if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                    mgr.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "Jarvis app shortcuts",
                            NotificationManager.IMPORTANCE_DEFAULT
                        )
                    )
                }
            }
            val requestCode = (intent.toUri(0) ?: "").hashCode()
            val pending = PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val label = try {
                context.packageManager.resolveActivity(intent, 0)
                    ?.loadLabel(context.packageManager)
                    ?.toString()
            } catch (_: Exception) {
                null
            } ?: "the requested app"
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(com.jarvis.assistant.R.drawable.ic_mic)
                .setContentTitle("Tap to open $label")
                .setContentText("Android blocked the background launch. Tap to continue.")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Could not post launch notification: ${e.message}")
        }
    }
}
