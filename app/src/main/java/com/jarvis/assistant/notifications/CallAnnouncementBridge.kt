package com.jarvis.assistant.notifications

import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Simple bridge: NotificationListener posts call events, foreground service consumes them
 * and speaks via JARVIS TTS. Keeps NotificationListener decoupled from service binding.
 */
object CallAnnouncementBridge {
    interface Listener {
        fun onIncomingCall(message: String)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()

    @Volatile var lastMessage: String? = null
        private set

    fun addListener(l: Listener) {
        listeners.add(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    fun announce(message: String) {
        lastMessage = message
        Log.i("CallAnnounceBridge", message)
        for (l in listeners) {
            try {
                l.onIncomingCall(message)
            } catch (_: Exception) {
            }
        }
    }
}
