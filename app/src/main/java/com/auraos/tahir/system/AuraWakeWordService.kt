package com.auraos.tahir.system

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.auraos.tahir.AuraApplication
import com.auraos.tahir.MainActivity
import com.auraos.tahir.R
import com.auraos.tahir.config.AuraConfigStore
import com.auraos.tahir.live.AuraLiveForegroundService
import com.auraos.tahir.live.AuraRuntimeHub
import com.auraos.tahir.live.LiveConnectionState

/**
 * Hands-Free Background Wake-Word Engine ("Hey AURA") for AURA OS v5.0.
 * Uses native Android SpeechRecognizer in a lightweight loop (zero paid SDK required).
 * Automatically yields the microphone whenever Gemini Live is active, and resumes when offline.
 */
class AuraWakeWordService : Service() {

    companion object {
        private const val NOTIFICATION_ID = 4109
        private val WAKE_PHRASES = listOf(
            "hey aura", "hi aura", "hello aura", "ok aura", "aura",
            "hey ora", "ora", "অরা", "ওরা", "হেই অরা", "হ্যালো অরা", "হে অরা"
        )

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, AuraWakeWordService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AuraWakeWordService::class.java))
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningNow = false
    private var destroyed = false

    private val restartRunnable = Runnable {
        if (!destroyed) {
            beginListeningCycle()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        promoteToForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val settings = AuraConfigStore(applicationContext).load()
        if (!settings.wakeWordEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, 500L)
        return START_STICKY
    }

    private fun beginListeningCycle() {
        if (destroyed) return
        val settings = AuraConfigStore(applicationContext).load()
        if (!settings.wakeWordEnabled) {
            stopSelf()
            return
        }

        // Yield mic cleanly whenever Gemini Live is connected or connecting
        val liveState = AuraRuntimeHub.connectionState.value
        if (liveState != LiveConnectionState.OFFLINE && liveState != LiveConnectionState.ERROR) {
            releaseRecognizer()
            scheduleNextCycle(2200L)
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(applicationContext)) {
            scheduleNextCycle(5000L)
            return
        }

        if (isListeningNow) return

        try {
            releaseRecognizer()
            val sr = SpeechRecognizer.createSpeechRecognizer(applicationContext)
            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListeningNow = true
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListeningNow = false
                }

                override fun onError(error: Int) {
                    isListeningNow = false
                    val delayMs = when (error) {
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1800L
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> 6000L
                        else -> 900L
                    }
                    scheduleNextCycle(delayMs)
                }

                override fun onResults(results: Bundle?) {
                    isListeningNow = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (checkWakeMatches(matches)) {
                        triggerAuraLive()
                    } else {
                        scheduleNextCycle(600L)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                    if (checkWakeMatches(partial)) {
                        isListeningNow = false
                        triggerAuraLive()
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            speechRecognizer = sr
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
            }
            sr.startListening(intent)
        } catch (_: Exception) {
            isListeningNow = false
            scheduleNextCycle(2500L)
        }
    }

    private fun checkWakeMatches(candidates: List<String>): Boolean {
        return candidates.any { raw ->
            val clean = raw.lowercase().trim()
            WAKE_PHRASES.any { phrase -> clean.contains(phrase) }
        }
    }

    private fun triggerAuraLive() {
        releaseRecognizer()
        val settings = AuraConfigStore(applicationContext).load()
        if (settings.apiKey.isNotBlank()) {
            AuraLiveForegroundService.startLive(applicationContext)
        }
        // Check again later after live session ends
        scheduleNextCycle(3500L)
    }

    private fun scheduleNextCycle(delayMs: Long) {
        if (destroyed) return
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun releaseRecognizer() {
        isListeningNow = false
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    private fun promoteToForeground() {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, AuraApplication.CHANNEL_LIVE_BRAIN)
            .setContentTitle("AURA Wake-Word Ready")
            .setContentText("Say \"Hey AURA\" anytime to wake up hands-free")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onDestroy() {
        destroyed = true
        isRunning = false
        mainHandler.removeCallbacks(restartRunnable)
        releaseRecognizer()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
