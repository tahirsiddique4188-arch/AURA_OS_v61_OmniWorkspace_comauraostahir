package com.auraos.tahir

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build

class AuraApplication : Application() {

    companion object {
        const val CHANNEL_LIVE_BRAIN = "aura_live_brain_channel"
        const val CHANNEL_SWARM_AGENT = "aura_swarm_agent_channel"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return

            val liveChannel = NotificationChannel(
                CHANNEL_LIVE_BRAIN,
                "AURA OS Live Voice Core",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent session for Gemini Live bidirectional audio and background Swarm orchestration."
                setShowBadge(false)
            }

            val swarmChannel = NotificationChannel(
                CHANNEL_SWARM_AGENT,
                "AURA OS Swarm Agents",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Real-time progress and completion updates from autonomous background Swarm agents."
            }

            manager.createNotificationChannel(liveChannel)
            manager.createNotificationChannel(swarmChannel)
        }
    }
}
