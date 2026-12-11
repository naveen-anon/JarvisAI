package com.jarvis.assistant.ui.calls

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.jarvis.assistant.ui.compose.IncomingCallsScreen
import com.jarvis.assistant.voice.TextToSpeechHelper

class IncomingCallsActivity : ComponentActivity() {

    private var tts: TextToSpeechHelper? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Screen re-checks permissions every tick. */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tts = TextToSpeechHelper(this)

        setContent {
            IncomingCallsScreen(
                onBack = { finish() },
                onRequestPhonePermission = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_CONTACTS
                        )
                    )
                },
                onRequestContactsPermission = {
                    permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS))
                },
                onOpenNotificationAccess = { openNotificationAccess() },
                onSpeak = { text -> tts?.speak(text) }
            )
        }
    }

    private fun openNotificationAccess() {
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try { tts?.shutdown() } catch (_: Exception) {}
    }
}
