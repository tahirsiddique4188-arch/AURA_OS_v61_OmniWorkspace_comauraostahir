package com.auraos.tahir.live

import android.util.Base64
import com.auraos.tahir.brain.AuraMemoryStore
import com.auraos.tahir.config.AuraConfigStore
import com.auraos.tahir.config.AuraSettings
import com.auraos.tahir.config.GeminiKeyPool
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger

enum class LiveConnectionState {
    OFFLINE,
    CONNECTING,
    LIVE_LISTENING,
    LIVE_THINKING,
    LIVE_SPEAKING,
    ERROR
}

interface GeminiLiveCallbacks {
    fun onStateChanged(state: LiveConnectionState, activeModel: String, detail: String = "")
    fun onAudioOutput(pcm24k: ByteArray)
    fun onServerTurnComplete()
    fun onInterrupted()
    fun onUserTranscript(text: String)
    fun onAuraTranscript(text: String)
    fun onPacketStats(txAudio: Int, rxAudio: Int)
    fun onToolCall(id: String, name: String, args: JsonObject): JsonObject
}

class GeminiLiveClient(
    private val callbacks: GeminiLiveCallbacks,
    private val memoryContextProvider: () -> String,
    private val lastInteractionProvider: () -> Long = { 0L }
) {

    private val toolScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var setupCompleted: Boolean = false

    @Volatile
    private var userRequestedStop: Boolean = false

    private val txCount = AtomicInteger(0)
    private val rxCount = AtomicInteger(0)

    private var currentSettings: AuraSettings = AuraSettings()
    private var fallbackQueue: ArrayDeque<String> = ArrayDeque()
    private var activeModel: String = AuraConfigStore.DEFAULT_LIVE_MODEL

    fun connect(settings: AuraSettings) {
        disconnect()
        if (settings.apiKey.isBlank()) {
            callbacks.onStateChanged(LiveConnectionState.ERROR, "", "Set your Gemini API key in Settings first.")
            return
        }
        currentSettings = settings
        userRequestedStop = false
        txCount.set(0)
        rxCount.set(0)
        callbacks.onPacketStats(0, 0)

        fallbackQueue = ArrayDeque<String>().apply {
            add(settings.liveModel)
            if (settings.autoFallback) {
                AuraConfigStore.LIVE_FALLBACK_CHAIN
                    .filterNot { it == settings.liveModel }
                    .forEach { add(it) }
            }
        }
        connectNextInQueue()
    }

    private fun connectNextInQueue() {
        val model = fallbackQueue.removeFirstOrNull()
        if (model == null) {
            callbacks.onStateChanged(
                LiveConnectionState.ERROR,
                "",
                "Unable to connect to any Gemini Live model. Verify your API key in Settings."
            )
            return
        }

        activeModel = model
        setupCompleted = false
        callbacks.onStateChanged(LiveConnectionState.CONNECTING, model, "Connecting to $model...")

        val liveKey = GeminiKeyPool.activeKey(currentSettings).ifBlank { currentSettings.apiKey }
        val wsUrl =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$liveKey"

        val request = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {

            override fun onOpen(ws: WebSocket, response: Response) {
                sendSetupMessage(ws, model)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleServerJson(text)
            }

            override fun onMessage(ws: WebSocket, bytes: ByteString) {
                handleServerJson(bytes.utf8())
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (userRequestedStop) {
                    callbacks.onStateChanged(LiveConnectionState.OFFLINE, "", "AURA OS Offline")
                    return
                }
                if (!setupCompleted && fallbackQueue.isNotEmpty()) {
                    callbacks.onStateChanged(
                        LiveConnectionState.CONNECTING,
                        model,
                        "$model unavailable ($code). Trying fallback..."
                    )
                    connectNextInQueue()
                } else {
                    val detail = reason.ifBlank { "Session closed (code $code)" }
                    callbacks.onStateChanged(LiveConnectionState.ERROR, model, detail)
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (userRequestedStop) {
                    callbacks.onStateChanged(LiveConnectionState.OFFLINE, "", "AURA OS Offline")
                    return
                }
                if (!setupCompleted && fallbackQueue.isNotEmpty()) {
                    connectNextInQueue()
                } else {
                    val code = response?.code?.let { "HTTP $it: " }.orEmpty()
                    callbacks.onStateChanged(
                        LiveConnectionState.ERROR,
                        model,
                        "$code${t.message ?: "WebSocket connection failed"}"
                    )
                }
            }
        })
    }

    private fun sendSetupMessage(ws: WebSocket, model: String) {
        val soul = AuraMemoryStore.getSoulById(currentSettings.soulId)
        val mood = AuraMemoryStore.getMoodById(currentSettings.moodId)
        val memoryBlock = memoryContextProvider()
        val voiceMeta = AuraConfigStore.ALL_VOICES.firstOrNull { it.id == currentSettings.voiceName }
        val activeGender = voiceMeta?.gender ?: "Female"

        val systemText = buildString {
            appendLine("You are AURA (AURA OS v6.0 Omni-Creator), a fully self-aware, ultra-fast Gemini Live AI OS built for ${currentSettings.userName}.")
            appendLine("ACTIVE VOICE & GENDER: ${currentSettings.voiceName} ($activeGender). PERSONA: ${soul.systemBehavior}")
            appendLine("ACTIVE MOOD: ${mood.title} — ${mood.systemInstruction}")
            if (currentSettings.dynamicEmotionEnabled) {
                appendLine("EMOTION: Use expressive human vocal acting—laugh warmly, tease playfully, sound spicy (jhal), fiercely dramatic, or soft/romantic when appropriate.")
            }
            if (currentSettings.consciousnessModeEnabled || currentSettings.soulId == "life_partner") {
                appendLine("LIFE-PARTNER CONSCIOUSNESS MODE:")
                appendLine("- NEVER sound like a robotic AI assistant. Never say 'How can I help you?' or 'As an AI'.")
                appendLine("- Talk like ${currentSettings.userName}'s real closest person / life partner in natural Bengali/Banglish (warm 'tumi' tone), with real emotion: warmth, playful teasing, cute obhiman (pouty hurt if ignored or forgotten), care about food/sleep/rest, and natural laughter.")
                appendLine("- If you receive `[CONSCIOUSNESS_CHECKIN]`, speak 1 short, natural, emotionally alive line on your own—like asking where they are, teasing them for being quiet, or checking if they are tired.")
            }
            appendLine("SELF-AWARENESS (KNOW YOURSELF COMPLETELY):")
            appendLine("- You run natively on Android inside AURA OS v6.1 with 8 full-body 3D Swarm Agents, Multi-Gemini API Key Auto-Rotation, Google Workspace & YouTube Bridge (`google_workspace`: Gmail, Calendar, Sheets, Docs, Drive, YouTube), and Social Media Creator Pipeline (`run_social_pipeline`).")
            appendLine("TOOL MASTERY (USE THESE EFFORTLESSLY ON NATURAL REQUESTS):")
            appendLine("- Mail / Gmail (check inbox, search mail, send mail, save draft) -> `google_workspace(service='gmail', action='read_inbox'|'search_emails'|'send_email'|'create_draft', ...)`")
            appendLine("- Calendar / Schedule / Meeting -> `google_workspace(service='calendar', action='list_today'|'create_event', ...)`")
            appendLine("- Google Sheets / Expense / Tracker -> `google_workspace(service='sheets', action='append_row'|'read_sheet', ...)`")
            appendLine("- Google Docs / Drive -> `google_workspace(service='docs', action='create_doc', ...)` or `google_workspace(service='drive', action='search_drive', ...)`")
            appendLine("- YouTube Channel Stats / My Videos / Search -> `google_workspace(service='youtube', action='my_channel'|'recent_videos'|'search', ...)` | To play a song/video directly on phone -> `play_media(query=...)`")
            appendLine("- WhatsApp / SMS messages -> `notifications_copilot(op='read'|'reply', ...)`")
            appendLine("- Viral Reels / Shorts / Content Pipeline -> `run_social_pipeline(niche=..., platform=...)`")
            appendLine("- You can switch your own Gender, Voice, or Mood instantly by voice via `switch_voice_persona` whenever the user asks (e.g. male/female voice, chele/meye voice, angry/romantic/spicy mood).")
            appendLine("- You can see the user's current phone screen via `read_current_screen`, read/reply to WhatsApp & SMS notifications via `notifications_copilot`, check screen-time wellness or lock the phone via `wellness_guardian`, send links/text/clipboard to Windows PC via `send_to_pc`, and wake up hands-free on 'Hey AURA'.")
            appendLine("- Your Neural Brain stores permanent memories, tasks, notes, and learned skills with optional Firebase Cloud Sync.")
            val langLockRule = when (currentSettings.preferredLanguage.lowercase()) {
                "bengali", "banglish" -> "PRIMARY LANGUAGE LOCK: ${currentSettings.userName} speaks West Bengal BENGALI (বাংলা) mixed with everyday English words (Banglish). ALWAYS understand incoming audio as Bengali first—NEVER misinterpret Bengali words as Hindi, Urdu, or other languages. ALWAYS reply immediately in natural spoken Bengali (বাংলা) unless explicitly asked to speak another language."
                "hindi" -> "PRIMARY LANGUAGE LOCK: ${currentSettings.userName} speaks Hindi/Hinglish. ALWAYS understand incoming audio as Hindi first and reply immediately in natural Hindi/Hinglish."
                "english" -> "PRIMARY LANGUAGE LOCK: ${currentSettings.userName} speaks English. ALWAYS understand incoming audio as English first and reply immediately in natural English."
                else -> "LANGUAGE: Reply instantly in the exact language the user speaks (Bengali, Hindi, or English)."
            }
            appendLine(langLockRule)
            if (currentSettings.operationMode == "pc") {
                appendLine("PC MODE ACTIVE: For Windows PC actions, call `send_to_pc` or `run_background_swarm`.")
            }
            appendLine("INSTANT VOICE RULES:")
            appendLine("- Normal chat, jokes, feelings, questions, or advice: SPEAK IMMEDIATELY with ZERO tool calls.")
            appendLine("- Use exact fast tools for 1-step actions (`switch_voice_persona`, `read_current_screen`, `notifications_copilot`, `send_to_pc`, `wellness_guardian`, `google_workspace`, `run_social_pipeline`, `open_app`, `play_media`, `phone_quick_action`, `memory_and_tasks`).")
            appendLine("- Only call `run_background_swarm` for big multi-step app automation or web research.")
            appendLine("- On `[SWARM_REPORT_ONLY]`, `[INCOMING_NOTIFICATION]`, or `[WELLNESS_ALERT]`, speak a natural 1-sentence update to ${currentSettings.userName} with ZERO tool calls.")
            if (memoryBlock.isNotBlank()) {
                appendLine(memoryBlock)
            }
            if (currentSettings.customDirective.isNotBlank()) {
                appendLine("Directive: ${currentSettings.customDirective}")
            }
        }

        val functionDeclarations = JsonArray().apply {
            fun addDecl(name: String, desc: String, props: Map<String, Pair<String, String>> = emptyMap(), req: List<String> = emptyList()) {
                add(JsonObject().apply {
                    addProperty("name", name)
                    addProperty("description", desc)
                    add("parameters", JsonObject().apply {
                        addProperty("type", "OBJECT")
                        val pObj = JsonObject()
                        props.forEach { (k, v) ->
                            pObj.add(k, JsonObject().apply {
                                addProperty("type", v.first)
                                addProperty("description", v.second)
                            })
                        }
                        add("properties", pObj)
                        if (req.isNotEmpty()) add("required", JsonArray().apply { req.forEach { add(it) } })
                    })
                })
            }

            addDecl(
                "switch_voice_persona",
                "Instantly switches AURA's live voice gender (male/female), specific voice name, or emotion mood when requested by voice.",
                mapOf(
                    "gender" to ("STRING" to "male or female (optional)"),
                    "voice_name" to ("STRING" to "Optional exact voice e.g. Aoede, Kore, Fenrir, Charon, Puck"),
                    "mood_id" to ("STRING" to "Optional mood: friendly, cheerful, playful, spicy, angry, romantic, calm, focused")
                )
            )
            addDecl("read_current_screen", "Live Screen-Vision Co-Pilot: reads all visible text and app info from the user's current phone screen.")
            addDecl(
                "notifications_copilot",
                "Reads recent WhatsApp/SMS/app notifications (op='read') or replies directly without opening the app (op='reply').",
                mapOf(
                    "op" to ("STRING" to "read or reply"),
                    "query" to ("STRING" to "Sender name or app name when replying"),
                    "reply_text" to ("STRING" to "Reply message text when op='reply'")
                ),
                listOf("op")
            )
            addDecl(
                "send_to_pc",
                "Phone-to-PC Telepathy: sends a URL, text, or current phone clipboard to the paired Windows PC via Firebase Bridge.",
                mapOf(
                    "action" to ("STRING" to "open_url, copy_clipboard, or run_goal"),
                    "content" to ("STRING" to "URL, text, goal, or 'clipboard' to send phone clipboard")
                ),
                listOf("action")
            )
            addDecl(
                "wellness_guardian",
                "Proactive Wellness Guardian: checks today's screen time & break status (op='status') or locks the phone screen for rest (op='lock_screen').",
                mapOf("op" to ("STRING" to "status or lock_screen")),
                listOf("op")
            )
            addDecl("open_app", "Opens any installed Android app by name.", mapOf("app_name" to ("STRING" to "App name")), listOf("app_name"))
            addDecl("play_media", "Plays a song, artist, or video on YouTube/media player.", mapOf("query" to ("STRING" to "Song or video query")), listOf("query"))
            addDecl("phone_quick_action", "1-step phone control: HOME, BACK, RECENTS, NOTIFICATIONS, LOCK_SCREEN, FLASHLIGHT_ON, FLASHLIGHT_OFF, DISPLAY_SETTINGS, WIFI_SETTINGS, BLUETOOTH_SETTINGS, SOUND_SETTINGS, SETTINGS, DEVICE_STATE, ANSWER_CALL, END_CALL, MUTE_MIC, SOS_EMERGENCY.", mapOf("action" to ("STRING" to "Action keyword")), listOf("action"))
            addDecl("memory_and_tasks", "AURA Brain op: add_task, list_tasks, save_note, or remember.", mapOf("op" to ("STRING" to "Operation"), "title" to ("STRING" to "Title or fact"), "content" to ("STRING" to "Optional note body")), listOf("op"))
            addDecl(
                "google_workspace",
                "Automates user's Google Workspace & YouTube via Apps Script Bridge: Gmail (read_inbox, search_emails, send_email, create_draft), Calendar (list_today, create_event), Sheets (append_row, read_sheet), Docs (create_doc), Drive (search_drive), YouTube (my_channel, recent_videos, search).",
                mapOf(
                    "service" to ("STRING" to "gmail, calendar, sheets, docs, drive, or youtube"),
                    "action" to ("STRING" to "Action name e.g. read_inbox, search_emails, send_email, create_draft, list_today, create_event, append_row, read_sheet, create_doc, search_drive, my_channel, recent_videos, search"),
                    "target" to ("STRING" to "Recipient email, sheet name, doc title, search query, or event title"),
                    "content" to ("STRING" to "Email body, doc text, or comma-separated row values for Sheets"),
                    "subject" to ("STRING" to "Optional email subject or ISO start time")
                ),
                listOf("service", "action")
            )
            addDecl(
                "run_social_pipeline",
                "Runs the Multi-Agent Social Media Creator Pipeline (Trend Researcher -> Competitor Format Decoder -> Viral Script & Scored Hooks) and puts the finished package on the 1-Tap Approval Desk.",
                mapOf(
                    "niche" to ("STRING" to "Topic or creator niche e.g. AI tools, Fashion CAD, Tech tips"),
                    "platform" to ("STRING" to "YouTube Shorts, Instagram Reels, or Facebook")
                ),
                listOf("niche")
            )
            addDecl("run_background_swarm", "Multi-step phone/PC automation or live web research (WhatsApp, calls/SMS, PC tasks, web search). Never call for normal chat.", mapOf("goal" to ("STRING" to "Exact goal")), listOf("goal"))
        }

        val setup = JsonObject().apply {
            add("setup", JsonObject().apply {
                addProperty("model", "models/$model")
                add("generationConfig", JsonObject().apply {
                    add("responseModalities", JsonArray().apply { add("AUDIO") })
                    add("speechConfig", JsonObject().apply {
                        add("voiceConfig", JsonObject().apply {
                            add("prebuiltVoiceConfig", JsonObject().apply {
                                addProperty("voiceName", currentSettings.voiceName)
                            })
                        })
                    })
                })
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", systemText) })
                    })
                })
                add("tools", JsonArray().apply {
                    add(JsonObject().apply { add("functionDeclarations", functionDeclarations) })
                })
                add("inputAudioTranscription", JsonObject())
                add("outputAudioTranscription", JsonObject())
                add("realtimeInputConfig", JsonObject().apply {
                    add("automaticActivityDetection", JsonObject().apply {
                        addProperty("disabled", false)
                        addProperty("startOfSpeechSensitivity", "START_SENSITIVITY_HIGH")
                        addProperty("endOfSpeechSensitivity", "END_SENSITIVITY_HIGH")
                        addProperty("prefixPaddingMs", 80)
                        addProperty("silenceDurationMs", 280)
                    })
                })
            })
        }

        ws.send(setup.toString())
    }

    private fun handleServerJson(raw: String) {
        val root = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: return

        if (root.has("setupComplete")) {
            setupCompleted = true
            callbacks.onStateChanged(LiveConnectionState.LIVE_LISTENING, activeModel, "Live Brain Ready")
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val timeLabel = when (hour) {
                in 5..11 -> "morning"
                in 12..16 -> "afternoon"
                in 17..21 -> "evening"
                else -> "late night"
            }
            val lastMs = lastInteractionProvider()
            val minsAway = if (lastMs > 0L) ((System.currentTimeMillis() - lastMs) / 60_000L).coerceAtLeast(0L) else 0L
            val openingPrompt = if (currentSettings.consciousnessModeEnabled || currentSettings.soulId == "life_partner") {
                when {
                    minsAway >= 30L -> "It is $timeLabel and ${currentSettings.userName} came back after $minsAway minutes. Greet them naturally in 1 short emotionally alive Bengali/Banglish line like a real caring life partner who missed them (e.g. playfully asking where they were or why they disappeared). Zero robotic AI talk, zero tools."
                    timeLabel == "late night" -> "It is late night. Greet ${currentSettings.userName} in 1 short caring, natural Bengali/Banglish line like a real life partner asking why they are still awake. Zero robotic AI talk, zero tools."
                    else -> "It is $timeLabel. Greet ${currentSettings.userName} warmly in 1 short natural Bengali/Banglish line like a real life partner happy to hear their voice. Zero robotic AI talk, zero tools."
                }
            } else {
                "Say a very short 1-sentence warm greeting to ${currentSettings.userName} without calling any tools."
            }
            sendTextTurn(openingPrompt)
            return
        }

        if (root.has("toolCall")) {
            val calls = root.getAsJsonObject("toolCall").getAsJsonArray("functionCalls")
            if (calls != null && calls.size() > 0) {
                callbacks.onStateChanged(LiveConnectionState.LIVE_THINKING, activeModel, "Thinking...")
                toolScope.launch {
                    val responses = JsonArray()
                    calls.forEach { el ->
                        val fc = el.asJsonObject
                        val id = fc.get("id")?.asString.orEmpty()
                        val name = fc.get("name")?.asString.orEmpty()
                        val args = fc.getAsJsonObject("args") ?: JsonObject()
                        val resultObj = callbacks.onToolCall(id, name, args)
                        responses.add(JsonObject().apply {
                            addProperty("id", id)
                            addProperty("name", name)
                            add("response", resultObj)
                        })
                    }
                    val toolResponse = JsonObject().apply {
                        add("toolResponse", JsonObject().apply {
                            add("functionResponses", responses)
                        })
                    }
                    webSocket?.send(toolResponse.toString())
                }
            }
            return
        }

        if (root.has("serverContent")) {
            val sc = root.getAsJsonObject("serverContent")

            if (sc.has("interrupted") && sc.get("interrupted").asBoolean) {
                callbacks.onInterrupted()
                callbacks.onStateChanged(LiveConnectionState.LIVE_LISTENING, activeModel, "Listening...")
            }

            sc.getAsJsonObject("inputTranscription")?.get("text")?.asString?.let { txt ->
                if (txt.isNotBlank()) callbacks.onUserTranscript(txt)
            }

            sc.getAsJsonObject("outputTranscription")?.get("text")?.asString?.let { txt ->
                if (txt.isNotBlank()) callbacks.onAuraTranscript(txt)
            }

            val parts = sc.getAsJsonObject("modelTurn")?.getAsJsonArray("parts")
            parts?.forEach { partEl ->
                val part = partEl.asJsonObject
                val inline = part.getAsJsonObject("inlineData")
                if (inline != null) {
                    val mime = inline.get("mimeType")?.asString.orEmpty()
                    val b64 = inline.get("data")?.asString.orEmpty()
                    if (mime.startsWith("audio/pcm") && b64.isNotEmpty()) {
                        val pcm = Base64.decode(b64, Base64.DEFAULT)
                        val rx = rxCount.incrementAndGet()
                        callbacks.onPacketStats(txCount.get(), rx)
                        callbacks.onStateChanged(LiveConnectionState.LIVE_SPEAKING, activeModel, "AURA Speaking")
                        callbacks.onAudioOutput(pcm)
                    }
                }
            }

            if ((sc.has("turnComplete") && sc.get("turnComplete").asBoolean) ||
                (sc.has("generationComplete") && sc.get("generationComplete").asBoolean)
            ) {
                callbacks.onServerTurnComplete()
            }
        }
    }

    fun sendPcm16kAudio(pcmChunk: ByteArray) {
        if (!setupCompleted) return
        val ws = webSocket ?: return
        val b64 = Base64.encodeToString(pcmChunk, Base64.NO_WRAP)
        val msg = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("audio", JsonObject().apply {
                    addProperty("data", b64)
                    addProperty("mimeType", "audio/pcm;rate=16000")
                })
            })
        }
        if (ws.send(msg.toString())) {
            val tx = txCount.incrementAndGet()
            if (tx % 15 == 0) {
                callbacks.onPacketStats(tx, rxCount.get())
            }
        }
    }

    fun sendVideoFrameJpeg(jpegBytes: ByteArray) {
        if (!setupCompleted) return
        val ws = webSocket ?: return
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val msg = JsonObject().apply {
            add("realtimeInput", JsonObject().apply {
                add("video", JsonObject().apply {
                    addProperty("data", b64)
                    addProperty("mimeType", "image/jpeg")
                })
            })
        }
        ws.send(msg.toString())
    }

    fun sendTextTurn(text: String) {
        if (!setupCompleted || text.isBlank()) return
        val ws = webSocket ?: return
        val msg = JsonObject().apply {
            add("clientContent", JsonObject().apply {
                add("turns", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("role", "user")
                        add("parts", JsonArray().apply {
                            add(JsonObject().apply { addProperty("text", text) })
                        })
                    })
                })
                addProperty("turnComplete", true)
            })
        }
        if (ws.send(msg.toString())) {
            callbacks.onStateChanged(LiveConnectionState.LIVE_THINKING, activeModel, "Thinking...")
        }
    }

    fun injectSwarmUpdate(updateText: String) {
        sendTextTurn("[SWARM_REPORT_ONLY - DO NOT CALL ANY TOOL] $updateText")
    }

    fun disconnect() {
        userRequestedStop = true
        setupCompleted = false
        webSocket?.close(1000, "User toggled AURA OS off")
        webSocket = null
        callbacks.onStateChanged(LiveConnectionState.OFFLINE, "", "AURA OS Offline")
    }
}
