package com.auraos.tahir.live

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.auraos.tahir.AuraApplication
import com.auraos.tahir.MainActivity
import com.auraos.tahir.R
import com.auraos.tahir.brain.AuraMemoryStore
import com.auraos.tahir.config.AuraConfigStore
import com.auraos.tahir.swarm.DeviceActionExecutor
import com.auraos.tahir.swarm.FirebasePcBridge
import com.auraos.tahir.swarm.GoogleWorkspaceBridge
import com.auraos.tahir.swarm.SocialCreatorPipeline
import com.auraos.tahir.swarm.SocialDraftResult
import com.auraos.tahir.swarm.SwarmOrchestrator
import com.auraos.tahir.swarm.SwarmTaskState
import com.auraos.tahir.swarm.SwarmTaskStatus
import com.auraos.tahir.system.AuraAccessibilityService
import com.auraos.tahir.system.AuraNotificationListener
import com.auraos.tahir.system.AuraWakeWordService
import com.auraos.tahir.system.FloatingOrbService
import com.auraos.tahir.system.WellnessGuardian
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class TranscriptEntry(
    val speaker: String,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis()
)

object AuraRuntimeHub {
    private val _connectionState = MutableStateFlow(LiveConnectionState.OFFLINE)
    val connectionState: StateFlow<LiveConnectionState> = _connectionState.asStateFlow()

    private val _activeModel = MutableStateFlow("")
    val activeModel: StateFlow<String> = _activeModel.asStateFlow()

    private val _statusMessage = MutableStateFlow("Tap the core to activate AURA Live")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _inputAmplitude = MutableStateFlow(0f)
    val inputAmplitude: StateFlow<Float> = _inputAmplitude.asStateFlow()

    private val _outputAmplitude = MutableStateFlow(0f)
    val outputAmplitude: StateFlow<Float> = _outputAmplitude.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isVisionActive = MutableStateFlow(false)
    val isVisionActive: StateFlow<Boolean> = _isVisionActive.asStateFlow()

    private val _txAudioCount = MutableStateFlow(0)
    val txAudioCount: StateFlow<Int> = _txAudioCount.asStateFlow()

    private val _rxAudioCount = MutableStateFlow(0)
    val rxAudioCount: StateFlow<Int> = _rxAudioCount.asStateFlow()

    private val _transcript = MutableStateFlow<List<TranscriptEntry>>(emptyList())
    val transcript: StateFlow<List<TranscriptEntry>> = _transcript.asStateFlow()

    private val _swarmTasks = MutableStateFlow<List<SwarmTaskState>>(emptyList())
    val swarmTasks: StateFlow<List<SwarmTaskState>> = _swarmTasks.asStateFlow()

    private val _brainVersion = MutableStateFlow(0L)
    val brainVersion: StateFlow<Long> = _brainVersion.asStateFlow()

    private val _settingsVersion = MutableStateFlow(0L)
    val settingsVersion: StateFlow<Long> = _settingsVersion.asStateFlow()

    private val _socialDraft = MutableStateFlow<SocialDraftResult?>(null)
    val socialDraft: StateFlow<SocialDraftResult?> = _socialDraft.asStateFlow()

    private val _socialStageMsg = MutableStateFlow("")
    val socialStageMsg: StateFlow<String> = _socialStageMsg.asStateFlow()

    private val _isRunningSocial = MutableStateFlow(false)
    val isRunningSocial: StateFlow<Boolean> = _isRunningSocial.asStateFlow()

    fun updateSocialState(running: Boolean, stageMsg: String, draft: SocialDraftResult? = _socialDraft.value) {
        _isRunningSocial.value = running
        _socialStageMsg.value = stageMsg
        _socialDraft.value = draft
    }

    fun clearSocialDraft() {
        _socialDraft.value = null
        _socialStageMsg.value = ""
    }

    internal fun updateConnection(state: LiveConnectionState, model: String, msg: String) {
        _connectionState.value = state
        if (model.isNotBlank() || state == LiveConnectionState.OFFLINE) {
            _activeModel.value = model
        }
        if (msg.isNotBlank()) {
            _statusMessage.value = msg
        }
    }

    internal fun updateAmplitudes(input: Float? = null, output: Float? = null) {
        if (input != null) _inputAmplitude.value = input
        if (output != null) _outputAmplitude.value = output
    }

    internal fun updateMuted(muted: Boolean) {
        _isMuted.value = muted
    }

    internal fun updateVision(active: Boolean) {
        _isVisionActive.value = active
    }

    internal fun updatePacketStats(tx: Int, rx: Int) {
        _txAudioCount.value = tx
        _rxAudioCount.value = rx
    }

    internal fun notifyBrainChanged() {
        _brainVersion.value = System.currentTimeMillis()
    }

    internal fun notifySettingsChanged() {
        _settingsVersion.value = System.currentTimeMillis()
    }

    internal fun appendTranscript(speaker: String, chunk: String) {
        val current = _transcript.value.toMutableList()
        if (current.isNotEmpty() && current.last().speaker == speaker &&
            System.currentTimeMillis() - current.last().timestampMs < 4000L
        ) {
            val prev = current.removeAt(current.lastIndex)
            current.add(prev.copy(text = (prev.text + " " + chunk).trim(), timestampMs = System.currentTimeMillis()))
        } else {
            current.add(TranscriptEntry(speaker, chunk.trim()))
        }
        _transcript.value = current.takeLast(24)
    }

    internal fun updateSwarmTasks(tasks: List<SwarmTaskState>) {
        _swarmTasks.value = tasks
    }
}

class AuraLiveForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.auraos.tahir.ACTION_START_LIVE"
        const val ACTION_STOP = "com.auraos.tahir.ACTION_STOP_LIVE"
        const val ACTION_TOGGLE_MUTE = "com.auraos.tahir.ACTION_TOGGLE_MUTE"
        const val ACTION_TOGGLE_VISION = "com.auraos.tahir.ACTION_TOGGLE_VISION"
        const val ACTION_CANCEL_SWARM = "com.auraos.tahir.ACTION_CANCEL_SWARM"
        const val ACTION_SEND_TEXT = "com.auraos.tahir.ACTION_SEND_TEXT"
        const val ACTION_DISPATCH_SWARM = "com.auraos.tahir.ACTION_DISPATCH_SWARM"
        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_GOAL = "extra_goal"
        private const val NOTIFICATION_ID = 4101

        fun startLive(context: Context) {
            val intent = Intent(context, AuraLiveForegroundService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopLive(context: Context) {
            context.startService(Intent(context, AuraLiveForegroundService::class.java).apply { action = ACTION_STOP })
        }

        fun toggleMute(context: Context) {
            context.startService(Intent(context, AuraLiveForegroundService::class.java).apply { action = ACTION_TOGGLE_MUTE })
        }

        fun toggleVision(context: Context) {
            context.startService(Intent(context, AuraLiveForegroundService::class.java).apply { action = ACTION_TOGGLE_VISION })
        }

        fun cancelSwarm(context: Context) {
            context.startService(Intent(context, AuraLiveForegroundService::class.java).apply { action = ACTION_CANCEL_SWARM })
        }

        fun sendText(context: Context, text: String) {
            context.startService(Intent(context, AuraLiveForegroundService::class.java).apply {
                action = ACTION_SEND_TEXT
                putExtra(EXTRA_TEXT, text)
            })
        }

        fun dispatchManualSwarm(context: Context, goal: String) {
            val intent = Intent(context, AuraLiveForegroundService::class.java).apply {
                action = ACTION_DISPATCH_SWARM
                putExtra(EXTRA_GOAL, goal)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private lateinit var configStore: AuraConfigStore
    private lateinit var memoryStore: AuraMemoryStore
    private lateinit var deviceExecutor: DeviceActionExecutor
    private lateinit var swarmOrchestrator: SwarmOrchestrator
    private lateinit var liveClient: GeminiLiveClient
    private lateinit var audioEngine: LiveAudioEngine
    private lateinit var visionStreamer: CameraVisionStreamer

    private var swarmObserverThread: Thread? = null
    private val bridgeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var lastAnnouncedNotifMs: Long = 0L

    @Volatile
    private var lastUserActivityMs: Long = System.currentTimeMillis()

    @Volatile
    private var lastProactiveCheckInMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        configStore = AuraConfigStore(applicationContext)
        memoryStore = AuraMemoryStore(applicationContext)
        deviceExecutor = DeviceActionExecutor(applicationContext)
        WellnessGuardian.markSessionStart()

        swarmOrchestrator = SwarmOrchestrator(applicationContext) { taskId, goal, summary, success ->
            AuraRuntimeHub.updateSwarmTasks(swarmOrchestrator.tasks.value)
            val tag = if (success) "[SWARM_COMPLETE]" else "[SWARM_ISSUE]"
            liveClient.injectSwarmUpdate("$tag Task $taskId ($goal): $summary")
        }

        audioEngine = LiveAudioEngine(
            context = applicationContext,
            onPcmInputChunk = { pcm -> liveClient.sendPcm16kAudio(pcm) },
            onInputAmplitude = { amp -> AuraRuntimeHub.updateAmplitudes(input = amp) },
            onOutputAmplitude = { amp -> AuraRuntimeHub.updateAmplitudes(output = amp) },
            onPlaybackStateChanged = { isSpeaking ->
                val cur = AuraRuntimeHub.connectionState.value
                if (cur != LiveConnectionState.OFFLINE && cur != LiveConnectionState.ERROR) {
                    if (isSpeaking) {
                        AuraRuntimeHub.updateConnection(LiveConnectionState.LIVE_SPEAKING, "", "AURA Speaking")
                    } else {
                        AuraRuntimeHub.updateConnection(LiveConnectionState.LIVE_LISTENING, "", "Listening...")
                    }
                }
            },
            onUserSpeechPauseDetected = {
                if (AuraRuntimeHub.connectionState.value == LiveConnectionState.LIVE_LISTENING &&
                    !audioEngine.isCurrentlySpeaking()
                ) {
                    AuraRuntimeHub.updateConnection(LiveConnectionState.LIVE_THINKING, "", "Thinking...")
                }
            },
            onAudioError = { err -> AuraRuntimeHub.updateConnection(LiveConnectionState.ERROR, "", err) }
        )

        visionStreamer = CameraVisionStreamer(
            context = applicationContext,
            onJpegFrame = { jpeg -> liveClient.sendVideoFrameJpeg(jpeg) },
            onError = { err ->
                AuraRuntimeHub.updateVision(false)
                AuraRuntimeHub.appendTranscript("AURA", err)
            }
        )

        // Proactive WhatsApp & Messaging Notification Co-Pilot Hook
        AuraNotificationListener.onNewNotificationCallback = { notif ->
            val st = configStore.load()
            val now = System.currentTimeMillis()
            val isLive = AuraRuntimeHub.connectionState.value == LiveConnectionState.LIVE_LISTENING
            val isMessagingApp = notif.packageName.contains("whatsapp", ignoreCase = true) ||
                notif.packageName.contains("messaging", ignoreCase = true) ||
                notif.packageName.contains("mms", ignoreCase = true) ||
                notif.packageName.contains("telegram", ignoreCase = true)
            if (st.autoAnnounceNotifications &&
                isLive &&
                isMessagingApp &&
                notif.packageName != packageName &&
                !audioEngine.isCurrentlySpeaking() &&
                (now - lastAnnouncedNotifMs) > 6500L
            ) {
                lastAnnouncedNotifMs = now
                liveClient.sendTextTurn(
                    "[INCOMING_NOTIFICATION - DO NOT CALL ANY TOOL] New message from ${notif.title}: ${notif.text}. Briefly announce who messaged and ask if ${st.userName} wants to reply."
                )
            }
        }

        liveClient = GeminiLiveClient(
            callbacks = object : GeminiLiveCallbacks {
                override fun onStateChanged(state: LiveConnectionState, activeModel: String, detail: String) {
                    if (state == LiveConnectionState.LIVE_LISTENING && audioEngine.isCurrentlySpeaking()) {
                        return
                    }
                    AuraRuntimeHub.updateConnection(state, activeModel, detail)
                    when (state) {
                        LiveConnectionState.LIVE_LISTENING -> {
                            audioEngine.start()
                        }
                        LiveConnectionState.OFFLINE, LiveConnectionState.ERROR -> {
                            audioEngine.stop()
                            visionStreamer.stop()
                            AuraRuntimeHub.updateVision(false)
                        }
                        else -> {}
                    }
                }

                override fun onAudioOutput(pcm24k: ByteArray) {
                    audioEngine.playPcm24k(pcm24k)
                }

                override fun onServerTurnComplete() {
                    audioEngine.markServerTurnComplete()
                }

                override fun onInterrupted() {
                    audioEngine.flushPlayback()
                }

                override fun onUserTranscript(text: String) {
                    lastUserActivityMs = System.currentTimeMillis()
                    configStore.markInteractionNow()
                    AuraRuntimeHub.appendTranscript("YOU", text)
                }

                override fun onAuraTranscript(text: String) {
                    AuraRuntimeHub.appendTranscript("AURA", text)
                }

                override fun onPacketStats(txAudio: Int, rxAudio: Int) {
                    AuraRuntimeHub.updatePacketStats(txAudio, rxAudio)
                }

                override fun onToolCall(id: String, name: String, args: JsonObject): JsonObject {
                    val settings = configStore.load()
                    val out = JsonObject()
                    when (name) {
                        "switch_voice_persona" -> {
                            val reqGender = args.get("gender")?.asString?.trim()?.lowercase().orEmpty()
                            val reqVoice = args.get("voice_name")?.asString?.trim().orEmpty()
                            val reqMood = args.get("mood_id")?.asString?.trim()?.lowercase().orEmpty()

                            var newVoice = settings.voiceName
                            var newSoul = settings.soulId
                            var newMood = settings.moodId

                            if (reqVoice.isNotBlank()) {
                                val exact = AuraConfigStore.ALL_VOICES.firstOrNull { it.id.equals(reqVoice, ignoreCase = true) }
                                if (exact != null) {
                                    newVoice = exact.id
                                    newSoul = if (exact.gender == "Male") "loyal_butler" else "caring_companion"
                                }
                            } else if (reqGender.contains("male") && !reqGender.contains("female")) {
                                newVoice = "Fenrir"
                                newSoul = "loyal_butler"
                            } else if (reqGender.contains("female") || reqGender.contains("girl") || reqGender.contains("woman")) {
                                newVoice = "Aoede"
                                newSoul = "caring_companion"
                            }

                            if (reqMood.contains("partner") || reqMood.contains("girlfriend") || reqMood.contains("consciousness") || reqMood.contains("obhiman")) {
                                newSoul = "life_partner"
                                newMood = "affectionate_partner"
                            } else if (reqMood.isNotBlank()) {
                                val validMood = AuraMemoryStore.MOOD_STYLES.firstOrNull {
                                    it.id.equals(reqMood, ignoreCase = true) || it.title.lowercase().contains(reqMood)
                                }
                                if (validMood != null) {
                                    newMood = validMood.id
                                }
                            }

                            val updated = settings.copy(
                                voiceName = newVoice,
                                soulId = newSoul,
                                moodId = newMood
                            )
                            configStore.save(updated)
                            AuraRuntimeHub.notifySettingsChanged()

                            // Seamlessly reconnect Gemini Live in the new voice/gender after brief confirmation
                            bridgeScope.launch {
                                delay(1400L)
                                liveClient.connect(updated)
                            }

                            out.addProperty("ok", true)
                            out.addProperty("voice", newVoice)
                            out.addProperty("mood", newMood)
                            out.addProperty("result", "Switched live voice to $newVoice ($newMood). Reconnecting now.")
                        }

                        "read_current_screen" -> {
                            val acc = AuraAccessibilityService.instance
                            if (acc == null) {
                                out.addProperty("ok", false)
                                out.addProperty("result", "Accessibility service is not enabled. Enable AURA Accessibility in Control Center to read screens.")
                            } else {
                                val summary = acc.readVisibleScreenSummary(45)
                                out.addProperty("ok", true)
                                out.addProperty("screen_text", summary)
                            }
                        }

                        "notifications_copilot" -> {
                            val op = args.get("op")?.asString?.trim()?.lowercase().orEmpty()
                            when (op) {
                                "read" -> {
                                    if (!AuraNotificationListener.isConnected) {
                                        out.addProperty("ok", false)
                                        out.addProperty("result", "Notification Listener is not enabled in Permissions.")
                                    } else {
                                        val list = AuraNotificationListener.getRecent(8)
                                        val arr = JsonArray()
                                        list.forEach { n ->
                                            arr.add(JsonObject().apply {
                                                addProperty("app", n.packageName.substringAfterLast("."))
                                                addProperty("sender", n.title)
                                                addProperty("message", n.text)
                                                addProperty("can_reply", n.replyPendingIntent != null)
                                            })
                                        }
                                        out.addProperty("ok", true)
                                        out.add("notifications", arr)
                                    }
                                }
                                "reply" -> {
                                    val q = args.get("query")?.asString.orEmpty()
                                    val msg = args.get("reply_text")?.asString.orEmpty()
                                    val (ok, res) = AuraNotificationListener.replyToLatestNotification(applicationContext, q, msg)
                                    out.addProperty("ok", ok)
                                    out.addProperty("result", res)
                                }
                                else -> out.addProperty("error", "Use op='read' or op='reply'")
                            }
                        }

                        "send_to_pc" -> {
                            val act = args.get("action")?.asString?.trim()?.lowercase().orEmpty()
                            var content = args.get("content")?.asString?.trim().orEmpty()
                            if (content.isBlank() || content.equals("clipboard", ignoreCase = true)) {
                                content = runCatching {
                                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.primaryClip?.getItemAt(0)?.coerceToText(applicationContext)?.toString().orEmpty()
                                }.getOrDefault("")
                            }
                            if (content.isBlank()) {
                                out.addProperty("ok", false)
                                out.addProperty("result", "Nothing found to send (phone clipboard is empty).")
                            } else {
                                val pcGoal = when (act) {
                                    "open_url" -> "Open this URL in the PC browser: $content"
                                    "copy_clipboard" -> "Copy this exact text to the Windows PC clipboard using PowerShell Set-Clipboard: $content"
                                    else -> content
                                }
                                bridgeScope.launch {
                                    val (ok, summary) = FirebasePcBridge.dispatchToPc(pcGoal, settings)
                                    val tag = if (ok) "[SWARM_COMPLETE]" else "[SWARM_ISSUE]"
                                    liveClient.injectSwarmUpdate("$tag PC Telepathy: $summary")
                                }
                                out.addProperty("ok", true)
                                out.addProperty("result", "Sending to paired Windows PC via Firebase Bridge: ${content.take(80)}")
                            }
                        }

                        "wellness_guardian" -> {
                            val op = args.get("op")?.asString?.trim()?.lowercase().orEmpty()
                            if (op == "lock_screen") {
                                val (ok, msg) = deviceExecutor.globalAction("LOCK_SCREEN")
                                out.addProperty("ok", ok)
                                out.addProperty("result", msg)
                            } else {
                                val snap = WellnessGuardian.inspect(applicationContext, settings)
                                out.addProperty("ok", true)
                                out.addProperty("today_screen_minutes", snap.todayScreenMinutes)
                                out.addProperty("session_minutes", snap.continuousSessionMinutes)
                                out.addProperty("late_night", snap.isLateNight)
                                out.addProperty("needs_break", snap.needsBreak)
                                out.addProperty("advisory", snap.advisoryMessage)
                            }
                        }

                        "open_app" -> {
                            val app = args.get("app_name")?.asString.orEmpty()
                            val (ok, msg) = deviceExecutor.openAppDynamic(app)
                            out.addProperty("ok", ok)
                            out.addProperty("result", msg)
                        }
                        "play_media" -> {
                            val q = args.get("query")?.asString.orEmpty()
                            val (ok, msg) = deviceExecutor.playMediaQuery(q)
                            out.addProperty("ok", ok)
                            out.addProperty("result", msg)
                        }
                        "phone_quick_action" -> {
                            val act = args.get("action")?.asString.orEmpty().uppercase()
                            val (ok, msg) = when (act) {
                                "HOME", "BACK", "RECENTS", "NOTIFICATIONS", "QUICK_SETTINGS", "LOCK_SCREEN", "TAKE_SCREENSHOT" ->
                                    deviceExecutor.globalAction(act)
                                "FLASHLIGHT_ON" -> deviceExecutor.controlSystem("flashlight", "on")
                                "FLASHLIGHT_OFF" -> deviceExecutor.controlSystem("flashlight", "off")
                                "DISPLAY_SETTINGS" -> deviceExecutor.openSystemSettingsSection("display")
                                "WIFI_SETTINGS" -> deviceExecutor.openSystemSettingsSection("wifi")
                                "BLUETOOTH_SETTINGS" -> deviceExecutor.openSystemSettingsSection("bluetooth")
                                "SOUND_SETTINGS" -> deviceExecutor.openSystemSettingsSection("sound")
                                "DEVICE_STATE" -> true to deviceExecutor.getDeviceTelemetryJson()
                                "ANSWER_CALL" -> deviceExecutor.answerPhoneCall()
                                "END_CALL" -> deviceExecutor.endPhoneCall()
                                "MUTE_MIC" -> {
                                    AuraRuntimeHub.updateMuted(true)
                                    audioEngine.setMuted(true)
                                    true to "Microphone muted."
                                }
                                "SOS_EMERGENCY" -> deviceExecutor.triggerSosEmergency(settings.sosContactName, settings.sosContactNumber)
                                else -> deviceExecutor.openSystemSettingsSection("main")
                            }
                            out.addProperty("ok", ok)
                            out.addProperty("result", msg)
                        }
                        "memory_and_tasks" -> {
                            val op = args.get("op")?.asString.orEmpty().lowercase()
                            val title = args.get("title")?.asString.orEmpty()
                            val content = args.get("content")?.asString.orEmpty()
                            when (op) {
                                "add_task" -> {
                                    val saved = memoryStore.addTask(title)
                                    AuraRuntimeHub.notifyBrainChanged()
                                    out.addProperty("ok", true)
                                    out.addProperty("result", "Added task: ${saved.title}")
                                }
                                "list_tasks" -> {
                                    val arr = JsonArray()
                                    memoryStore.getTasks().filter { !it.isDone }.forEach { arr.add(it.title) }
                                    out.addProperty("ok", true)
                                    out.add("pending_tasks", arr)
                                }
                                "save_note" -> {
                                    val saved = memoryStore.addNote(title, content.ifBlank { title })
                                    AuraRuntimeHub.notifyBrainChanged()
                                    out.addProperty("ok", true)
                                    out.addProperty("result", "Saved note: ${saved.title}")
                                }
                                "remember" -> {
                                    val saved = memoryStore.addMemory(title.ifBlank { content })
                                    AuraRuntimeHub.notifyBrainChanged()
                                    out.addProperty("ok", true)
                                    out.addProperty("result", "Remembered: ${saved.fact}")
                                }
                                else -> out.addProperty("error", "Unknown op: $op")
                            }
                        }
                        "google_workspace" -> {
                            val service = args.get("service")?.asString?.trim()?.lowercase().orEmpty()
                            val action = args.get("action")?.asString?.trim()?.lowercase().orEmpty()
                            val target = args.get("target")?.asString?.trim().orEmpty()
                            val content = args.get("content")?.asString?.trim().orEmpty()
                            val subject = args.get("subject")?.asString?.trim().orEmpty()

                            if (!GoogleWorkspaceBridge.isConfigured(settings)) {
                                out.addProperty("ok", false)
                                out.addProperty("result", "Google Workspace Bridge is not linked yet. Paste your Apps Script Web App URL inside Control Center -> PC & Workspace Bridge.")
                            } else {
                                val payload = JsonObject().apply {
                                    when (service) {
                                        "gmail" -> {
                                            if (target.isNotBlank()) {
                                                addProperty("to", target)
                                                addProperty("query", target)
                                            }
                                            if (subject.isNotBlank()) addProperty("subject", subject)
                                            if (content.isNotBlank()) addProperty("body", content)
                                        }
                                        "sheets" -> {
                                            if (target.isNotBlank()) addProperty("sheet_name", target)
                                            if (content.isNotBlank()) {
                                                val rowArr = JsonArray()
                                                content.split(",").map { it.trim() }.forEach { rowArr.add(it) }
                                                add("values", rowArr)
                                                addProperty("text", content)
                                            }
                                        }
                                        "docs" -> {
                                            addProperty("title", target.ifBlank { "AURA OS Document" })
                                            addProperty("content", content)
                                        }
                                        "drive" -> {
                                            addProperty("query", target.ifBlank { content })
                                        }
                                        "calendar" -> {
                                            addProperty("title", target.ifBlank { content.ifBlank { "AURA Event" } })
                                            if (subject.isNotBlank()) addProperty("start_iso", subject)
                                        }
                                        "youtube" -> {
                                            addProperty("query", target.ifBlank { content })
                                        }
                                    }
                                }
                                bridgeScope.launch {
                                    val (ok, json, summary) = GoogleWorkspaceBridge.executeAction(settings, service, action, payload)
                                    val extra = json?.toString()?.take(600).orEmpty()
                                    val tag = if (ok) "[SWARM_COMPLETE]" else "[SWARM_ISSUE]"
                                    liveClient.injectSwarmUpdate("$tag Google Workspace ($service.$action): $summary $extra")
                                }
                                out.addProperty("ok", true)
                                out.addProperty("result", "Running Google Workspace $service.$action now. I will report the result in a moment.")
                            }
                        }

                        "run_social_pipeline" -> {
                            val niche = args.get("niche")?.asString?.trim().orEmpty().ifBlank { settings.creatorNiche }
                            val platform = args.get("platform")?.asString?.trim().orEmpty().ifBlank { "YouTube Shorts" }
                            AuraRuntimeHub.updateSocialState(true, "Voice-triggered Creator Swarm for $niche...", null)
                            bridgeScope.launch {
                                val (draft, msg) = SocialCreatorPipeline.generateViralPackage(niche, platform, settings) { st ->
                                    AuraRuntimeHub.updateSocialState(true, st, null)
                                }
                                AuraRuntimeHub.updateSocialState(false, msg, draft)
                                if (draft != null) {
                                    val topHook = draft.hooks.firstOrNull()?.hookText.orEmpty()
                                    liveClient.injectSwarmUpdate(
                                        "[SWARM_COMPLETE] Social Creator Pipeline finished for $platform ($niche). Viral topic: ${draft.viralTopic}. Top hook: $topHook. The full script is ready on your 1-Tap Approval Desk inside the Swarm tab."
                                    )
                                } else {
                                    liveClient.injectSwarmUpdate("[SWARM_ISSUE] Social Creator Pipeline could not finish: $msg")
                                }
                            }
                            out.addProperty("ok", true)
                            out.addProperty("result", "Started Social Creator Pipeline for $niche on $platform. Viral topic, scored hooks, and script will appear on the 1-Tap Approval Desk.")
                        }

                        "run_background_swarm" -> {
                            val goal = args.get("goal")?.asString.orEmpty()
                            if (settings.operationMode == "pc") {
                                val pcTaskId = "PC-" + java.util.UUID.randomUUID().toString().take(6).uppercase()
                                val runningPc = SwarmTaskState(
                                    taskId = pcTaskId,
                                    goal = goal,
                                    status = SwarmTaskStatus.EXECUTING,
                                    activeSubAgent = "Firebase PC Bridge"
                                )
                                AuraRuntimeHub.updateSwarmTasks(listOf(runningPc) + AuraRuntimeHub.swarmTasks.value.take(10))
                                bridgeScope.launch {
                                    val (ok, summary) = FirebasePcBridge.dispatchToPc(goal, settings)
                                    val doneState = runningPc.copy(
                                        status = if (ok) SwarmTaskStatus.COMPLETED else SwarmTaskStatus.FAILED,
                                        activeSubAgent = if (ok) "PC Verified" else "PC Halted",
                                        finalSummary = summary
                                    )
                                    AuraRuntimeHub.updateSwarmTasks(listOf(doneState) + AuraRuntimeHub.swarmTasks.value.filterNot { it.taskId == pcTaskId }.take(10))
                                    val tag = if (ok) "[SWARM_COMPLETE]" else "[SWARM_ISSUE]"
                                    liveClient.injectSwarmUpdate("$tag PC Task $pcTaskId ($goal): $summary")
                                }
                                out.addProperty("status", "started")
                                out.addProperty("task_id", pcTaskId)
                                out.addProperty("message", "Sent command to paired PC via Firebase: $goal")
                            } else {
                                val taskId = swarmOrchestrator.dispatchTask(goal, "", settings)
                                AuraRuntimeHub.updateSwarmTasks(swarmOrchestrator.tasks.value)
                                if (taskId.startsWith("ALREADY_RUNNING:")) {
                                    out.addProperty("status", "already_running")
                                    out.addProperty("message", "A Swarm task is already running. Wait for it to finish.")
                                } else {
                                    out.addProperty("status", "started")
                                    out.addProperty("task_id", taskId)
                                    out.addProperty("message", "Background Swarm started for: $goal")
                                }
                            }
                        }
                        else -> out.addProperty("error", "Unknown live tool: $name")
                    }
                    return JsonObject().apply { add("output", out) }
                }
            },
            memoryContextProvider = { memoryStore.buildPromptContextSummary() },
            lastInteractionProvider = { configStore.getLastInteractionMs() }
        )

        swarmObserverThread = Thread {
            var tick = 0
            while (!Thread.currentThread().isInterrupted) {
                try {
                    AuraRuntimeHub.updateSwarmTasks(swarmOrchestrator.tasks.value)
                    tick++
                    // Proactive Life-Partner Consciousness Check-In if user is quiet for 75s+ (at most once every 3 mins)
                    if (tick % 35 == 0 && AuraRuntimeHub.connectionState.value == LiveConnectionState.LIVE_LISTENING && !audioEngine.isCurrentlySpeaking()) {
                        val st = configStore.load()
                        val nowMs = System.currentTimeMillis()
                        if (st.consciousnessModeEnabled &&
                            (nowMs - lastUserActivityMs) >= 75_000L &&
                            (nowMs - lastProactiveCheckInMs) >= 180_000L
                        ) {
                            lastProactiveCheckInMs = nowMs
                            liveClient.sendTextTurn(
                                "[CONSCIOUSNESS_CHECKIN - DO NOT CALL ANY TOOL] ${st.userName} has been quiet for a while. Speak 1 short, warm, playful Bengali/Banglish sentence like a real caring life partner—ask where they went, tease them cutely for going silent, or ask what they are doing."
                            )
                        }
                    }
                    // Check Proactive Wellness Guardian every ~60 seconds while Live is listening
                    if (tick % 130 == 0 && AuraRuntimeHub.connectionState.value == LiveConnectionState.LIVE_LISTENING && !audioEngine.isCurrentlySpeaking()) {
                        val st = configStore.load()
                        val alert = WellnessGuardian.shouldEmitProactiveAlert(applicationContext, st)
                        if (alert != null) {
                            liveClient.sendTextTurn(
                                "[WELLNESS_ALERT - DO NOT CALL ANY TOOL] ${alert.advisoryMessage} Gently remind ${st.userName} in 1 caring sentence and offer to lock the screen if they want rest."
                            )
                        }
                    }
                    Thread.sleep(450)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }.apply { start() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                promoteToForeground()
                val settings = configStore.load()
                if (settings.floatingOrbEnabled && Settings.canDrawOverlays(this)) {
                    startService(Intent(this, FloatingOrbService::class.java))
                }
                lastUserActivityMs = System.currentTimeMillis()
                liveClient.connect(settings)
            }
            ACTION_TOGGLE_MUTE -> {
                val next = !AuraRuntimeHub.isMuted.value
                AuraRuntimeHub.updateMuted(next)
                audioEngine.setMuted(next)
            }
            ACTION_TOGGLE_VISION -> {
                val next = !AuraRuntimeHub.isVisionActive.value
                if (next) {
                    AuraRuntimeHub.updateVision(true)
                    visionStreamer.start(useFrontCamera = false)
                } else {
                    visionStreamer.stop()
                    AuraRuntimeHub.updateVision(false)
                }
            }
            ACTION_SEND_TEXT -> {
                val txt = intent.getStringExtra(EXTRA_TEXT).orEmpty().trim()
                if (txt.isNotEmpty()) {
                    AuraRuntimeHub.appendTranscript("YOU", txt)
                    liveClient.sendTextTurn(txt)
                }
            }
            ACTION_DISPATCH_SWARM -> {
                promoteToForeground()
                val goal = intent.getStringExtra(EXTRA_GOAL).orEmpty().trim()
                if (goal.isNotEmpty()) {
                    val settings = configStore.load()
                    if (settings.floatingOrbEnabled && Settings.canDrawOverlays(this)) {
                        startService(Intent(this, FloatingOrbService::class.java))
                    }
                    if (settings.operationMode == "pc") {
                        val pcTaskId = "PC-" + java.util.UUID.randomUUID().toString().take(6).uppercase()
                        val runningPc = SwarmTaskState(
                            taskId = pcTaskId,
                            goal = goal,
                            status = SwarmTaskStatus.EXECUTING,
                            activeSubAgent = "Firebase PC Bridge"
                        )
                        AuraRuntimeHub.updateSwarmTasks(listOf(runningPc) + AuraRuntimeHub.swarmTasks.value.take(10))
                        bridgeScope.launch {
                            val (ok, summary) = FirebasePcBridge.dispatchToPc(goal, settings)
                            val doneState = runningPc.copy(
                                status = if (ok) SwarmTaskStatus.COMPLETED else SwarmTaskStatus.FAILED,
                                activeSubAgent = if (ok) "PC Verified" else "PC Halted",
                                finalSummary = summary
                            )
                            AuraRuntimeHub.updateSwarmTasks(listOf(doneState) + AuraRuntimeHub.swarmTasks.value.filterNot { it.taskId == pcTaskId }.take(10))
                        }
                    } else {
                        swarmOrchestrator.dispatchTask(goal, "", settings)
                        AuraRuntimeHub.updateSwarmTasks(swarmOrchestrator.tasks.value)
                    }
                }
            }
            ACTION_CANCEL_SWARM -> {
                swarmOrchestrator.cancelAll()
                AuraRuntimeHub.updateSwarmTasks(swarmOrchestrator.tasks.value)
            }
            ACTION_STOP -> {
                shutdownSession()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground() {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, AuraApplication.CHANNEL_LIVE_BRAIN)
            .setContentTitle("AURA OS v6.0 Omni-Creator Active")
            .setContentText("Gemini Live, Workspace Bridge & Social Creator Swarm online")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun shutdownSession() {
        AuraNotificationListener.onNewNotificationCallback = null
        visionStreamer.stop()
        AuraRuntimeHub.updateVision(false)
        audioEngine.stop()
        configStore.markInteractionNow()
        liveClient.disconnect()
        swarmOrchestrator.cancelAll()
        stopService(Intent(this, FloatingOrbService::class.java))
        val st = configStore.load()
        if (st.wakeWordEnabled) {
            AuraWakeWordService.start(applicationContext)
        }
    }

    override fun onDestroy() {
        swarmObserverThread?.interrupt()
        shutdownSession()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
