package com.auraos.tahir.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sqrt

/**
 * Ultra-Low-Latency Synced Zero-Echo Gemini Live Voice Engine (v4.5).
 * - 20ms PCM streaming chunks (640 bytes @ 16kHz) for instant voice pickup.
 * - AudioTrack PERFORMANCE_MODE_LOW_LATENCY + 1x minimum buffer for instant playback.
 * - Hardware AcousticEchoCanceler + NoiseSuppressor + AutomaticGainControl.
 * - Tightened loudspeaker turnaround (110ms DAC drain + 180ms echo decay) so replies feel live.
 * - Strictly MODE_NORMAL + USAGE_MEDIA (zero phone-call mode).
 */
class LiveAudioEngine(
    private val context: Context,
    private val onPcmInputChunk: (ByteArray) -> Unit,
    private val onInputAmplitude: (Float) -> Unit,
    private val onOutputAmplitude: (Float) -> Unit,
    private val onPlaybackStateChanged: (isSpeakingOutLoud: Boolean) -> Unit,
    private val onUserSpeechPauseDetected: () -> Unit,
    private val onAudioError: (String) -> Unit
) {
    companion object {
        const val INPUT_SAMPLE_RATE = 16000
        const val OUTPUT_SAMPLE_RATE = 24000
        private const val INPUT_CHUNK_BYTES = 1600 // 50ms @ 16kHz 16-bit mono: optimal for 4G LTE & clean Bengali speech recognition
        private const val DAC_DRAIN_MS = 110L
        private const val SPEAKER_ECHO_DECAY_MS = 180L
        private const val USER_SPEECH_RMS_THRESHOLD = 0.022f
        private const val USER_SPEECH_MIN_MS = 60L
        private const val USER_PAUSE_THINKING_MS = 320L
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var recordJob: Job? = null
    private var playJob: Job? = null
    private var drainJob: Job? = null
    private var playbackChannel = Channel<ByteArray>(Channel.UNLIMITED)

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var autoGain: AutomaticGainControl? = null
    private var focusRequest: AudioFocusRequest? = null

    private val pendingAudioChunks = AtomicInteger(0)

    @Volatile
    private var isMuted: Boolean = false

    @Volatile
    private var isRunning: Boolean = false

    @Volatile
    private var isPlayingOutLoud: Boolean = false

    @Volatile
    private var serverTurnCompleted: Boolean = true

    @Volatile
    private var lastPlaybackEndMs: Long = 0L

    fun setMuted(muted: Boolean) {
        isMuted = muted
        if (muted) onInputAmplitude(0f)
    }

    fun isCurrentlySpeaking(): Boolean = isPlayingOutLoud || pendingAudioChunks.get() > 0

    private fun isUsingHeadphones(): Boolean {
        return runCatching {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            outputs.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isRunning) return
        isRunning = true
        isPlayingOutLoud = false
        serverTurnCompleted = true
        pendingAudioChunks.set(0)

        requestMediaAudioFocus()

        val outMinBuf = AudioTrack.getMinBufferSize(
            OUTPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2400)

        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(OUTPUT_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(outMinBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val track = trackBuilder.build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            onAudioError("Audio output failed to initialize.")
            isRunning = false
            return
        }
        track.play()
        audioTrack = track

        playbackChannel = Channel(Channel.UNLIMITED)
        playJob = scope.launch {
            for (pcm in playbackChannel) {
                if (!isActive || !isRunning) break
                try {
                    drainJob?.cancel()
                    if (!isPlayingOutLoud) {
                        isPlayingOutLoud = true
                        onPlaybackStateChanged(true)
                    }
                    onOutputAmplitude(calculateNormalizedRms(pcm))
                    track.write(pcm, 0, pcm.size)
                    lastPlaybackEndMs = System.currentTimeMillis()
                } catch (_: Exception) {
                } finally {
                    val remaining = pendingAudioChunks.decrementAndGet().coerceAtLeast(0)
                    if (remaining == 0 && serverTurnCompleted) {
                        schedulePlaybackFinishedTransition()
                    }
                }
            }
        }

        val inMinBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(INPUT_CHUNK_BYTES * 4)

        val recorder = createCleanMicRecord(inMinBuf * 2)
        if (recorder == null) {
            onAudioError("Microphone failed to initialize. Check mic permission.")
            stop()
            return
        }
        audioRecord = recorder

        val sessionId = recorder.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (AutomaticGainControl.isAvailable()) {
            autoGain = runCatching {
                AutomaticGainControl.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }

        recorder.startRecording()

        recordJob = scope.launch {
            val buffer = ByteArray(INPUT_CHUNK_BYTES)
            var speechStartMs = 0L
            var lastLoudMs = 0L
            var thinkingNotified = false

            while (isActive && isRunning) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0 && !isMuted) {
                    val now = System.currentTimeMillis()
                    val onHeadphones = isUsingHeadphones()
                    val speakerBusy = isPlayingOutLoud ||
                        pendingAudioChunks.get() > 0 ||
                        (now - lastPlaybackEndMs) < SPEAKER_ECHO_DECAY_MS

                    if (!onHeadphones && speakerBusy) {
                        onInputAmplitude(0f)
                        speechStartMs = 0L
                        lastLoudMs = 0L
                        thinkingNotified = false
                    } else {
                        val chunk = buffer.copyOf(read)
                        val rms = calculateNormalizedRms(chunk)
                        onInputAmplitude(rms)
                        onPcmInputChunk(chunk)

                        if (!isPlayingOutLoud) {
                            if (rms >= USER_SPEECH_RMS_THRESHOLD) {
                                if (speechStartMs == 0L) speechStartMs = now
                                lastLoudMs = now
                                thinkingNotified = false
                            } else if (speechStartMs > 0L && !thinkingNotified) {
                                val spokeDuration = lastLoudMs - speechStartMs
                                val silentDuration = now - lastLoudMs
                                if (spokeDuration >= USER_SPEECH_MIN_MS && silentDuration >= USER_PAUSE_THINKING_MS) {
                                    thinkingNotified = true
                                    speechStartMs = 0L
                                    onUserSpeechPauseDetected()
                                }
                            }
                        }
                    }
                } else if (isMuted) {
                    onInputAmplitude(0f)
                    speechStartMs = 0L
                    lastLoudMs = 0L
                    thinkingNotified = false
                }
            }
        }
    }

    private fun schedulePlaybackFinishedTransition() {
        drainJob?.cancel()
        drainJob = scope.launch {
            delay(DAC_DRAIN_MS)
            if (isRunning && pendingAudioChunks.get() == 0 && serverTurnCompleted) {
                lastPlaybackEndMs = System.currentTimeMillis()
                onOutputAmplitude(0f)
                if (isPlayingOutLoud) {
                    isPlayingOutLoud = false
                    onPlaybackStateChanged(false)
                }
            }
        }
    }

    fun markServerTurnComplete() {
        serverTurnCompleted = true
        if (pendingAudioChunks.get() == 0) {
            if (isPlayingOutLoud) {
                schedulePlaybackFinishedTransition()
            } else {
                onOutputAmplitude(0f)
                onPlaybackStateChanged(false)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createCleanMicRecord(bufferSize: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        )
        for (src in sources) {
            val rec = runCatching {
                AudioRecord(
                    src,
                    INPUT_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
            if (rec != null && rec.state == AudioRecord.STATE_INITIALIZED) {
                return rec
            }
            rec?.release()
        }
        return null
    }

    private fun requestMediaAudioFocus() {
        runCatching {
            if (audioManager.mode != AudioManager.MODE_NORMAL) {
                audioManager.mode = AudioManager.MODE_NORMAL
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .build()
                focusRequest = req
                audioManager.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                audioManager.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (!isRunning || pcmBytes.isEmpty()) return
        serverTurnCompleted = false
        drainJob?.cancel()
        if (!isPlayingOutLoud) {
            isPlayingOutLoud = true
            onPlaybackStateChanged(true)
        }
        pendingAudioChunks.incrementAndGet()
        lastPlaybackEndMs = System.currentTimeMillis() + 60L
        playbackChannel.trySend(pcmBytes)
    }

    fun flushPlayback() {
        drainJob?.cancel()
        while (playbackChannel.tryReceive().isSuccess) {
            // Clear queued audio immediately on genuine barge-in
        }
        pendingAudioChunks.set(0)
        serverTurnCompleted = true
        isPlayingOutLoud = false
        lastPlaybackEndMs = 0L
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
            onOutputAmplitude(0f)
        }
        onPlaybackStateChanged(false)
    }

    fun stop() {
        isRunning = false
        isPlayingOutLoud = false
        serverTurnCompleted = true
        pendingAudioChunks.set(0)
        drainJob?.cancel()
        drainJob = null
        recordJob?.cancel()
        recordJob = null
        playJob?.cancel()
        playJob = null
        playbackChannel.close()

        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { autoGain?.release() }
        autoGain = null

        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
            }
        }

        onInputAmplitude(0f)
        onOutputAmplitude(0f)
    }

    private fun calculateNormalizedRms(pcm16Le: ByteArray): Float {
        if (pcm16Le.size < 2) return 0f
        var sumSq = 0.0
        val sampleCount = pcm16Le.size / 2
        var i = 0
        while (i + 1 < pcm16Le.size) {
            val lo = pcm16Le[i].toInt() and 0xFF
            val hi = pcm16Le[i + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample * sample
            i += 2
        }
        val rms = sqrt(sumSq / sampleCount)
        return (rms / 7000.0).toFloat().coerceIn(0f, 1f)
    }
}
