@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
package com.auraos.tahir.swarm

import android.content.Context
import com.auraos.tahir.config.AuraConfigStore
import com.auraos.tahir.config.AuraSettings
import com.auraos.tahir.config.GeminiKeyPool
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class SwarmOrchestrator(
    private val context: Context,
    private val onTaskFinished: (taskId: String, goal: String, summary: String, success: Boolean) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = DeviceActionExecutor(context)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val _tasks = MutableStateFlow<List<SwarmTaskState>>(emptyList())
    val tasks: StateFlow<List<SwarmTaskState>> = _tasks.asStateFlow()

    @Synchronized
    fun dispatchTask(goal: String, extraContext: String, settings: AuraSettings): String {
        val running = _tasks.value.firstOrNull {
            it.status == SwarmTaskStatus.PLANNING || it.status == SwarmTaskStatus.EXECUTING
        }
        if (running != null && activeJobs[running.taskId]?.isActive == true) {
            return "ALREADY_RUNNING:${running.taskId}"
        }

        val taskId = "SWARM-" + UUID.randomUUID().toString().take(6).uppercase()
        val initialState = SwarmTaskState(
            taskId = taskId,
            goal = goal,
            status = SwarmTaskStatus.PLANNING,
            activeSubAgent = "Planner Agent"
        )
        upsertTask(initialState)

        val job = scope.launch {
            val useExternalGodMode = settings.swarmProvider != "gemini" && settings.externalApiKey.isNotBlank()
            if (useExternalGodMode) {
                runOpenAiCompatibleLoop(taskId, goal, extraContext, settings)
            } else {
                runAutonomousLoop(taskId, goal, extraContext, settings)
            }
        }
        activeJobs[taskId] = job
        return taskId
    }

    fun getTaskStatusSummary(taskId: String?): String {
        val list = _tasks.value
        val target = if (!taskId.isNullOrBlank()) {
            list.firstOrNull { it.taskId.equals(taskId, ignoreCase = true) }
        } else {
            list.firstOrNull()
        } ?: return "No active or recent Swarm tasks."

        return buildString {
            append("Task ${target.taskId} (${target.status.name}): ${target.goal}. ")
            append("Active agent: ${target.activeSubAgent}. ")
            append("Steps executed: ${target.steps.size}. ")
            if (target.finalSummary.isNotBlank()) {
                append("Result: ${target.finalSummary}")
            } else if (target.steps.isNotEmpty()) {
                val last = target.steps.last()
                append("Latest step: ${last.action} -> ${last.detail}")
            }
        }
    }

    fun cancelTask(taskId: String?): String {
        val targetId = if (!taskId.isNullOrBlank()) taskId else activeJobs.keys.firstOrNull()
        if (targetId == null) return "No running Swarm task to cancel."
        activeJobs.remove(targetId)?.cancel()
        updateTask(targetId) {
            it.copy(status = SwarmTaskStatus.CANCELLED, finalSummary = "Cancelled by user.")
        }
        return "Cancelled Swarm task $targetId."
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }

    private suspend fun runOpenAiCompatibleLoop(
        taskId: String,
        goal: String,
        extraContext: String,
        settings: AuraSettings
    ) {
        try {
            val providerPreset = AuraConfigStore.SWARM_PROVIDERS.firstOrNull { it.id == settings.swarmProvider }
            val baseUrl = settings.externalBaseUrl.ifBlank { providerPreset?.defaultBaseUrl.orEmpty() }.trimEnd('/')
            val modelName = settings.externalModel.ifBlank { providerPreset?.defaultModel ?: "deepseek-chat" }

            if (baseUrl.isBlank()) {
                if (settings.apiKey.isNotBlank()) {
                    runAutonomousLoop(taskId, goal, extraContext, settings)
                } else {
                    failTask(taskId, goal, "External Swarm Base URL is missing in Control Center.")
                }
                return
            }

            val telemetry = executor.getDeviceTelemetryJson()
            val initialScreen = executor.observeScreen().second
            val messages = JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", SWARM_SYSTEM_PROMPT)
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty(
                        "content",
                        buildString {
                            appendLine("AUTONOMOUS GOAL: $goal")
                            if (extraContext.isNotBlank()) appendLine("CONTEXT: $extraContext")
                            appendLine("DEVICE TELEMETRY: $telemetry")
                            appendLine("LIVE SCREEN SNAPSHOT: $initialScreen")
                            appendLine("Act fast and decisively. UI tools auto-return updated screen snapshots. Call finish_task immediately once done.")
                        }
                    )
                })
            }

            val toolsSchema = buildOpenAiToolsSchema()
            val maxSteps = 28
            var stepCounter = 0

            updateTask(taskId) {
                it.copy(status = SwarmTaskStatus.EXECUTING, activeSubAgent = "God Mode · ${settings.swarmProvider.uppercase()}")
            }

            while (stepCounter < maxSteps) {
                val respJson = callOpenAiCompatible(baseUrl, settings.externalApiKey, modelName, messages, toolsSchema)
                if (respJson == null) {
                    if (settings.apiKey.isNotBlank() && settings.autoFallback) {
                        runAutonomousLoop(taskId, goal, extraContext, settings)
                    } else {
                        failTask(taskId, goal, "External God Mode model ($modelName) could not be reached.")
                    }
                    return
                }

                val choices = respJson.getAsJsonArray("choices")
                val msgObj = choices?.firstOrNull()?.asJsonObject?.getAsJsonObject("message")
                if (msgObj == null) {
                    val err = respJson.getAsJsonObject("error")?.get("message")?.asString ?: "Empty God Mode response."
                    failTask(taskId, goal, err)
                    return
                }

                messages.add(msgObj)
                val toolCalls = msgObj.getAsJsonArray("tool_calls")
                val contentText = if (msgObj.has("content") && !msgObj.get("content").isJsonNull) {
                    msgObj.get("content").asString.trim()
                } else ""

                if (toolCalls == null || toolCalls.size() == 0) {
                    completeTask(taskId, goal, contentText.ifEmpty { "Task completed." })
                    return
                }

                for (tcEl in toolCalls) {
                    stepCounter++
                    val tc = tcEl.asJsonObject
                    val callId = tc.get("id")?.asString.orEmpty()
                    val fnObj = tc.getAsJsonObject("function") ?: JsonObject()
                    val fnName = fnObj.get("name")?.asString.orEmpty()
                    val argsRaw = fnObj.get("arguments")?.asString.orEmpty()
                    val args = runCatching {
                        if (argsRaw.isBlank()) JsonObject() else JsonParser.parseString(argsRaw).asJsonObject
                    }.getOrDefault(JsonObject())

                    if (fnName == "finish_task") {
                        val summary = args.get("summary")?.asString?.ifBlank { "Task completed." } ?: "Task completed."
                        appendStep(taskId, SwarmStepLog(stepCounter, "finish_task", summary, true))
                        completeTask(taskId, goal, summary)
                        return
                    }

                    updateTask(taskId) {
                        it.copy(activeSubAgent = "${resolveSubAgentRole(fnName)} · God Mode")
                    }

                    val (ok, output) = executePrimitive(fnName, args, settings)
                    appendStep(taskId, SwarmStepLog(stepCounter, fnName, output.take(140), ok))

                    val respObj = JsonObject().apply {
                        addProperty("ok", ok)
                        addProperty("result", output)
                    }
                    if (ok && fnName in UI_MUTATING_TOOLS) {
                        val (screenOk, screenJson) = executor.observeScreen()
                        if (screenOk) respObj.addProperty("screen", screenJson)
                    }

                    messages.add(JsonObject().apply {
                        addProperty("role", "tool")
                        addProperty("tool_call_id", callId)
                        addProperty("content", respObj.toString())
                    })
                }
                pruneOpenAiMessages(messages)
            }

            completeTask(taskId, goal, "Reached maximum God Mode step budget ($maxSteps steps). Check screen for final state.")
        } catch (_: CancellationException) {
            updateTask(taskId) { it.copy(status = SwarmTaskStatus.CANCELLED) }
        } catch (e: Exception) {
            failTask(taskId, goal, e.message ?: "Unexpected God Mode execution error.")
        } finally {
            activeJobs.remove(taskId)
        }
    }

    private suspend fun callOpenAiCompatible(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: JsonArray,
        tools: JsonArray
    ): JsonObject? = withContext(Dispatchers.IO) {
        val payload = JsonObject().apply {
            addProperty("model", model)
            add("messages", messages)
            add("tools", tools)
            addProperty("temperature", 0.2)
        }
        val endpoint = "$baseUrl/chat/completions"
        val req = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        try {
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null
                return@withContext runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun pruneOpenAiMessages(messages: JsonArray) {
        val keepFrom = (messages.size() - 4).coerceAtLeast(2)
        for (i in 2 until keepFrom) {
            val msg = messages[i]?.asJsonObject ?: continue
            if (msg.get("role")?.asString == "tool") {
                val raw = msg.get("content")?.asString ?: continue
                val parsed = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: continue
                if (parsed.has("screen")) {
                    parsed.addProperty("screen", "[pruned]")
                    msg.addProperty("content", parsed.toString())
                }
            }
        }
    }

    private suspend fun runAutonomousLoop(
        taskId: String,
        goal: String,
        extraContext: String,
        settings: AuraSettings
    ) {
        try {
            if (settings.apiKey.isBlank()) {
                failTask(taskId, goal, "Gemini API key is missing in AURA OS Settings.")
                return
            }

            val telemetry = executor.getDeviceTelemetryJson()
            val initialScreen = executor.observeScreen().second
            val contents = JsonArray()
            contents.add(JsonObject().apply {
                addProperty("role", "user")
                add("parts", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty(
                            "text",
                            buildString {
                                appendLine("AUTONOMOUS GOAL: $goal")
                                if (extraContext.isNotBlank()) appendLine("CONTEXT: $extraContext")
                                appendLine("DEVICE TELEMETRY: $telemetry")
                                appendLine("LIVE SCREEN SNAPSHOT: $initialScreen")
                                appendLine("Act fast and decisively. Every UI tool automatically returns the updated screen snapshot, so NEVER waste a turn calling observe_screen unless you need a fresh refresh. Call inspect_screen_vision if the UI tree is sparse or visual (images/WebView/custom icons). Call finish_task immediately once done.")
                            }
                        )
                    })
                })
            })

            val maxSteps = 26
            var stepCounter = 0
            var lastStepFailed = false

            updateTask(taskId) {
                it.copy(status = SwarmTaskStatus.EXECUTING, activeSubAgent = "Smart Router")
            }

            while (stepCounter < maxSteps) {
                val useDeepLane = shouldUseDeepLane(goal, stepCounter, lastStepFailed, settings)
                val laneTag = if (useDeepLane) "Deep" else "Fast"
                val responseJson = callSwarmModel(settings, contents, useDeepLane)
                if (responseJson == null) {
                    failTask(taskId, goal, "Swarm model could not be reached. Check internet or API key.")
                    return
                }

                val candidates = responseJson.getAsJsonArray("candidates")
                val modelContent = candidates?.firstOrNull()?.asJsonObject?.getAsJsonObject("content")
                if (modelContent == null) {
                    val err = responseJson.getAsJsonObject("error")?.get("message")?.asString
                        ?: "Empty response from Swarm model."
                    failTask(taskId, goal, err)
                    return
                }

                contents.add(modelContent)

                val parts = modelContent.getAsJsonArray("parts") ?: JsonArray()
                val functionCalls = mutableListOf<JsonObject>()
                val textAccumulator = StringBuilder()

                parts.forEach { partEl ->
                    val part = partEl.asJsonObject
                    if (part.has("functionCall")) {
                        functionCalls.add(part.getAsJsonObject("functionCall"))
                    }
                    if (part.has("text")) {
                        textAccumulator.append(part.get("text").asString)
                    }
                }

                if (functionCalls.isEmpty()) {
                    val finalMsg = textAccumulator.toString().trim().ifEmpty { "Task completed." }
                    completeTask(taskId, goal, finalMsg)
                    return
                }

                val responseParts = JsonArray()
                var attachedScreenshotB64: String? = null

                for (fc in functionCalls) {
                    stepCounter++
                    val fnName = fc.get("name")?.asString.orEmpty()
                    val args = fc.getAsJsonObject("args") ?: JsonObject()

                    if (fnName == "finish_task") {
                        val summary = args.get("summary")?.asString?.ifBlank { "Task completed." } ?: "Task completed."
                        appendStep(taskId, SwarmStepLog(stepCounter, "finish_task", summary, true))
                        completeTask(taskId, goal, summary)
                        return
                    }

                    updateTask(taskId) {
                        it.copy(activeSubAgent = "${resolveSubAgentRole(fnName)} · $laneTag")
                    }

                    val (ok, output) = executePrimitive(fnName, args, settings)
                    lastStepFailed = !ok
                    appendStep(taskId, SwarmStepLog(stepCounter, fnName, output.take(140), ok))

                    val respObj = JsonObject().apply {
                        addProperty("ok", ok)
                        addProperty("result", output)
                    }

                    if (ok && fnName in UI_MUTATING_TOOLS) {
                        val (screenOk, screenJson) = executor.observeScreen()
                        if (screenOk) {
                            respObj.addProperty("screen", screenJson)
                            val interactive = runCatching {
                                JsonParser.parseString(screenJson).asJsonObject.get("interactive")?.asInt ?: 10
                            }.getOrDefault(10)
                            if (interactive < 4 && attachedScreenshotB64 == null) {
                                attachedScreenshotB64 = executor.captureScreenVisionBase64()
                            }
                        }
                    } else if (fnName == "inspect_screen_vision") {
                        val (screenOk, screenJson) = executor.observeScreen()
                        if (screenOk) respObj.addProperty("screen", screenJson)
                        attachedScreenshotB64 = executor.captureScreenVisionBase64()
                    }

                    responseParts.add(JsonObject().apply {
                        add("functionResponse", JsonObject().apply {
                            addProperty("name", fnName)
                            add("response", respObj)
                        })
                    })
                }

                attachedScreenshotB64?.let { b64 ->
                    responseParts.add(JsonObject().apply {
                        add("inlineData", JsonObject().apply {
                            addProperty("mimeType", "image/jpeg")
                            addProperty("data", b64)
                        })
                    })
                }

                pruneOldScreenSnapshots(contents)

                contents.add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", responseParts)
                })
            }

            completeTask(taskId, goal, "Reached maximum autonomous step budget ($maxSteps steps). Check the phone screen for final state.")
        } catch (_: CancellationException) {
            updateTask(taskId) { it.copy(status = SwarmTaskStatus.CANCELLED) }
        } catch (e: Exception) {
            failTask(taskId, goal, e.message ?: "Unexpected Swarm execution error.")
        } finally {
            activeJobs.remove(taskId)
        }
    }

    private fun pruneOldScreenSnapshots(contents: JsonArray) {
        val keepFrom = (contents.size() - 2).coerceAtLeast(1)
        for (idx in 1 until keepFrom) {
            val turn = contents[idx]?.asJsonObject ?: continue
            val parts = turn.getAsJsonArray("parts") ?: continue
            for (pIdx in parts.size() - 1 downTo 0) {
                val part = parts[pIdx]?.asJsonObject ?: continue
                if (part.has("inlineData")) {
                    parts.remove(pIdx)
                    continue
                }
                val fr = part.getAsJsonObject("functionResponse")?.getAsJsonObject("response") ?: continue
                if (fr.has("screen")) {
                    fr.addProperty("screen", "[pruned]")
                }
            }
        }
    }

    private suspend fun executePrimitive(name: String, args: JsonObject, settings: AuraSettings): Pair<Boolean, String> {
        val startMs = System.currentTimeMillis()
        return when (name) {
            "observe_screen" -> executor.observeScreen()
            "inspect_screen_vision" -> true to "Captured visual screenshot + X-Ray UI tree."
            "list_installed_apps" -> true to executor.listInstalledApps(args.get("query")?.asString.orEmpty())
            "open_app" -> {
                val res = executor.openAppDynamic(args.get("app_name")?.asString.orEmpty())
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 420L, maxWaitMs = 1100L)
                res
            }
            "open_url" -> {
                val res = executor.openUrl(args.get("url")?.asString.orEmpty())
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 450L, maxWaitMs = 1100L)
                res
            }
            "tap_text" -> {
                val res = executor.tapText(args.get("query")?.asString.orEmpty())
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 220L, maxWaitMs = 700L)
                res
            }
            "tap_node" -> {
                val res = executor.tapNode(args.get("node_id")?.asInt ?: -1)
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 220L, maxWaitMs = 700L)
                res
            }
            "tap_point" -> {
                val res = executor.tapPoint(
                    args.get("x")?.asFloat ?: 0f,
                    args.get("y")?.asFloat ?: 0f
                )
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 220L, maxWaitMs = 700L)
                res
            }
            "type_text" -> {
                val nodeId = if (args.has("node_id") && !args.get("node_id").isJsonNull) args.get("node_id").asInt else null
                val pressEnter = args.get("press_enter")?.asBoolean ?: false
                val res = executor.typeIntoScreen(args.get("text")?.asString.orEmpty(), nodeId, pressEnter)
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 180L, maxWaitMs = 550L)
                res
            }
            "swipe" -> {
                val res = executor.swipeDirection(args.get("direction")?.asString ?: "UP")
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 220L, maxWaitMs = 600L)
                res
            }
            "global_action" -> {
                val res = executor.globalAction(args.get("action")?.asString.orEmpty())
                if (res.first) executor.waitForUiSettle(startMs, minWaitMs = 220L, maxWaitMs = 600L)
                res
            }
            "search_contacts" -> executor.searchContacts(args.get("query")?.asString.orEmpty())
            "make_call" -> executor.makePhoneCall(args.get("phone_number")?.asString.orEmpty())
            "answer_call" -> executor.answerPhoneCall()
            "end_call" -> executor.endPhoneCall()
            "send_sms" -> executor.sendSms(
                args.get("phone_number")?.asString.orEmpty(),
                args.get("message")?.asString.orEmpty()
            )
            "reply_notification" -> executor.replyToNotification(
                args.get("query")?.asString.orEmpty(),
                args.get("message")?.asString.orEmpty()
            )
            "trigger_sos" -> executor.triggerSosEmergency(settings.sosContactName, settings.sosContactNumber)
            "control_system" -> executor.controlSystem(
                args.get("setting")?.asString.orEmpty(),
                args.get("value")?.asString.orEmpty()
            )
            "set_alarm_or_timer" -> executor.setAlarmOrTimer(
                args.get("type")?.asString ?: "alarm",
                args.get("hour")?.asInt ?: 7,
                args.get("minute")?.asInt ?: 0,
                args.get("seconds")?.asInt ?: 60,
                args.get("label")?.asString.orEmpty()
            )
            "read_notifications" -> executor.readNotificationsJson()
            "manage_files" -> executor.manageFiles(
                args.get("action")?.asString ?: "list",
                args.get("path")?.asString.orEmpty(),
                args.get("content")?.asString.orEmpty()
            )
            "wait_ms" -> {
                val ms = (args.get("milliseconds")?.asLong ?: 1000L).coerceIn(200L, 5000L)
                delay(ms)
                true to "Waited ${ms}ms"
            }
            else -> false to "Unknown tool: $name"
        }
    }

    private fun resolveSubAgentRole(toolName: String): String = when (toolName) {
        "observe_screen", "inspect_screen_vision", "read_notifications" -> "Vision & Sensor Agent"
        "open_app", "tap_text", "tap_node", "tap_point", "type_text", "swipe", "global_action" -> "UI Action Agent"
        "search_contacts", "make_call", "answer_call", "end_call", "send_sms", "reply_notification", "trigger_sos" -> "Comms Agent"
        "manage_files", "control_system", "set_alarm_or_timer" -> "System Control Agent"
        else -> "Execution Agent"
    }

    private fun shouldUseDeepLane(
        goal: String,
        stepCounter: Int,
        lastStepFailed: Boolean,
        settings: AuraSettings
    ): Boolean {
        if (!settings.smartModelSplit) return true
        if (lastStepFailed) return true
        if (stepCounter > 0) return false
        val lower = goal.lowercase()
        val complexKeywords = listOf(
            "compare", "research", "analyze", "report", "summarize", "code",
            "debug", "multi", "schedule", "plan", "draft", "email", "spreadsheet", "document"
        )
        return goal.length > 90 || complexKeywords.any { lower.contains(it) }
    }

    private suspend fun callSwarmModel(
        settings: AuraSettings,
        contents: JsonArray,
        useDeepLane: Boolean
    ): JsonObject? =
        withContext(Dispatchers.IO) {
            val primaryModel = if (useDeepLane) {
                settings.swarmModel
            } else {
                settings.fastSwarmModel.ifBlank { "gemini-3.5-flash-lite" }
            }
            val modelsToTry = buildList {
                add(primaryModel)
                if (settings.autoFallback) {
                    val orderedFallback = if (useDeepLane) {
                        listOf(settings.fastSwarmModel, "gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-2.5-flash-lite", "gemini-4-neon")
                    } else {
                        listOf("gemini-3.5-flash-lite", "gemini-2.5-flash-lite", settings.swarmModel, "gemini-4-hydrogen")
                    }
                    orderedFallback
                        .map { it.trim() }
                        .filter { it.isNotBlank() && it != primaryModel }
                        .distinct()
                        .forEach { add(it) }
                }
            }

            val payload = JsonObject().apply {
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply {
                            addProperty("text", SWARM_SYSTEM_PROMPT)
                        })
                    })
                })
                add("contents", contents)
                add("tools", buildSwarmToolsSchema())
            }

            val bodyStr = payload.toString()
            val maxKeyTries = GeminiKeyPool.keyCount(settings).coerceIn(1, 4)
            var currentKey = GeminiKeyPool.activeKey(settings)
            for (model in modelsToTry) {
                var keyAttempts = 0
                while (keyAttempts < maxKeyTries && currentKey.isNotBlank()) {
                    keyAttempts++
                    val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$currentKey"
                    val req = Request.Builder()
                        .url(url)
                        .post(bodyStr.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    try {
                        var rotatedKey = false
                        httpClient.newCall(req).execute().use { resp ->
                            val text = resp.body?.string().orEmpty()
                            if (resp.isSuccessful && text.isNotBlank()) {
                                return@withContext JsonParser.parseString(text).asJsonObject
                            }
                            if (resp.code == 429 || resp.code == 403) {
                                val nextKey = GeminiKeyPool.rotateOnError(settings, currentKey)
                                if (nextKey != null) {
                                    currentKey = nextKey
                                    rotatedKey = true
                                }
                            }
                            if (!rotatedKey && resp.code != 404 && resp.code != 400 && resp.code != 429 && resp.code != 503 && !settings.autoFallback) {
                                return@withContext runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
                            }
                        }
                        if (rotatedKey) continue
                    } catch (_: Exception) {
                    }
                    break
                }
            }
            null
        }

    private fun completeTask(taskId: String, goal: String, summary: String) {
        updateTask(taskId) {
            it.copy(
                status = SwarmTaskStatus.COMPLETED,
                activeSubAgent = "Verified",
                finalSummary = summary
            )
        }
        onTaskFinished(taskId, goal, summary, true)
    }

    private fun failTask(taskId: String, goal: String, reason: String) {
        updateTask(taskId) {
            it.copy(
                status = SwarmTaskStatus.FAILED,
                activeSubAgent = "Halted",
                finalSummary = reason
            )
        }
        onTaskFinished(taskId, goal, reason, false)
    }

    private fun upsertTask(state: SwarmTaskState) {
        _tasks.value = listOf(state) + _tasks.value.filterNot { it.taskId == state.taskId }.take(14)
    }

    private fun updateTask(taskId: String, transform: (SwarmTaskState) -> SwarmTaskState) {
        _tasks.value = _tasks.value.map { if (it.taskId == taskId) transform(it) else it }
    }

    private fun appendStep(taskId: String, step: SwarmStepLog) {
        updateTask(taskId) { it.copy(steps = it.steps + step) }
    }

    private data class ToolSpec(
        val name: String,
        val desc: String,
        val props: Map<String, Pair<String, String>> = emptyMap(),
        val required: List<String> = emptyList()
    )

    private fun getToolSpecs(): List<ToolSpec> = listOf(
        ToolSpec("observe_screen", "Refreshes the compact X-Ray UI tree (keys: i=id, t=text, d=desc, h=hint, r=resId, x/y=center, f=C/E/S/F/K flags). Only call if needed—UI actions already auto-return the new screen."),
        ToolSpec("inspect_screen_vision", "Captures BOTH a real visual screenshot image AND the X-Ray UI tree. Use when icons, WebViews, images, or visual layout are unclear from text alone."),
        ToolSpec("list_installed_apps", "Lists installed apps on the device matching an optional query.", mapOf("query" to ("STRING" to "Optional app name filter"))),
        ToolSpec("open_app", "Launches any installed app by name or package ID and auto-returns the new screen.", mapOf("app_name" to ("STRING" to "App display name or package name")), listOf("app_name")),
        ToolSpec("open_url", "Opens any web URL or deep link URI and auto-returns the new screen.", mapOf("url" to ("STRING" to "Full URL or URI")), listOf("url")),
        ToolSpec("tap_text", "Fastest 1-step tap: finds and taps any visible button, chat, or icon matching text/description and auto-returns the new screen.", mapOf("query" to ("STRING" to "Exact or partial visible text/label to tap")), listOf("query")),
        ToolSpec("tap_node", "Taps a UI element by its numeric ID (i) from the latest screen snapshot and auto-returns the new screen.", mapOf("node_id" to ("INTEGER" to "Node ID i")), listOf("node_id")),
        ToolSpec("tap_point", "Taps exact screen pixel coordinates (x, y) and auto-returns the new screen.", mapOf("x" to ("NUMBER" to "X pixel"), "y" to ("NUMBER" to "Y pixel")), listOf("x", "y")),
        ToolSpec("type_text", "Types text into a focused or specified editable node (i), optionally pressing Enter/Send in 1 step, and auto-returns the new screen.", mapOf("text" to ("STRING" to "Text to input"), "node_id" to ("INTEGER" to "Optional editable node ID i"), "press_enter" to ("BOOLEAN" to "Set true to immediately submit/send/search after typing")), listOf("text")),
        ToolSpec("swipe", "Swipes or scrolls the screen.", mapOf("direction" to ("STRING" to "UP, DOWN, LEFT, or RIGHT")), listOf("direction")),
        ToolSpec("global_action", "Performs an Android OS navigation action.", mapOf("action" to ("STRING" to "BACK, HOME, RECENTS, NOTIFICATIONS, QUICK_SETTINGS, LOCK_SCREEN, TAKE_SCREENSHOT")), listOf("action")),
        ToolSpec("search_contacts", "Searches phone contacts by name.", mapOf("query" to ("STRING" to "Contact name query")), listOf("query")),
        ToolSpec("make_call", "Initiates a phone call.", mapOf("phone_number" to ("STRING" to "Phone number to call")), listOf("phone_number")),
        ToolSpec("answer_call", "Answers an incoming ringing phone call."),
        ToolSpec("end_call", "Ends the active phone call."),
        ToolSpec("send_sms", "Sends an SMS text message directly.", mapOf("phone_number" to ("STRING" to "Recipient number"), "message" to ("STRING" to "SMS body")), listOf("phone_number", "message")),
        ToolSpec("reply_notification", "Replies directly to a recent WhatsApp/Telegram/SMS notification without opening the app.", mapOf("query" to ("STRING" to "Sender name or app name"), "message" to ("STRING" to "Reply text")), listOf("query", "message")),
        ToolSpec("trigger_sos", "Triggers Emergency SOS SMS and call to the configured SOS contact."),
        ToolSpec("control_system", "Controls hardware/system settings.", mapOf("setting" to ("STRING" to "flashlight, volume, brightness, dnd, wifi_panel, bluetooth_panel"), "value" to ("STRING" to "on/off or 0-100")), listOf("setting", "value")),
        ToolSpec("set_alarm_or_timer", "Sets an alarm or countdown timer.", mapOf("type" to ("STRING" to "alarm or timer"), "hour" to ("INTEGER" to "24h hour"), "minute" to ("INTEGER" to "Minute"), "seconds" to ("INTEGER" to "Timer seconds"), "label" to ("STRING" to "Label")), listOf("type")),
        ToolSpec("read_notifications", "Reads recent device notifications."),
        ToolSpec("manage_files", "Lists, reads, or writes files in device storage.", mapOf("action" to ("STRING" to "list, read, or write"), "path" to ("STRING" to "Relative path in external storage"), "content" to ("STRING" to "Content for write")), listOf("action")),
        ToolSpec("wait_ms", "Waits briefly for an app or page to finish loading.", mapOf("milliseconds" to ("INTEGER" to "Milliseconds to wait (200-5000)")), listOf("milliseconds")),
        ToolSpec("finish_task", "Call when the autonomous goal is completed or cannot proceed further.", mapOf("summary" to ("STRING" to "Concise report of what was accomplished")), listOf("summary"))
    )

    private fun buildSwarmToolsSchema(): JsonArray {
        val declarations = JsonArray()
        getToolSpecs().forEach { spec ->
            declarations.add(JsonObject().apply {
                addProperty("name", spec.name)
                addProperty("description", spec.desc)
                add("parameters", JsonObject().apply {
                    addProperty("type", "OBJECT")
                    val propertiesObj = JsonObject()
                    spec.props.forEach { (k, v) ->
                        propertiesObj.add(k, JsonObject().apply {
                            addProperty("type", v.first)
                            addProperty("description", v.second)
                        })
                    }
                    add("properties", propertiesObj)
                    if (spec.required.isNotEmpty()) {
                        add("required", JsonArray().apply { spec.required.forEach { add(it) } })
                    }
                })
            })
        }
        return JsonArray().apply {
            add(JsonObject().apply {
                add("functionDeclarations", declarations)
            })
        }
    }

    private fun buildOpenAiToolsSchema(): JsonArray {
        val arr = JsonArray()
        getToolSpecs().forEach { spec ->
            arr.add(JsonObject().apply {
                addProperty("type", "function")
                add("function", JsonObject().apply {
                    addProperty("name", spec.name)
                    addProperty("description", spec.desc)
                    add("parameters", JsonObject().apply {
                        addProperty("type", "object")
                        val propertiesObj = JsonObject()
                        spec.props.forEach { (k, v) ->
                            propertiesObj.add(k, JsonObject().apply {
                                addProperty("type", v.first.lowercase())
                                addProperty("description", v.second)
                            })
                        }
                        add("properties", propertiesObj)
                        if (spec.required.isNotEmpty()) {
                            add("required", JsonArray().apply { spec.required.forEach { add(it) } })
                        }
                    })
                })
            })
        }
        return arr
    }

    companion object {
        private val UI_MUTATING_TOOLS = setOf(
            "open_app", "open_url", "tap_text", "tap_node", "tap_point", "type_text", "swipe", "global_action"
        )
        private const val SWARM_SYSTEM_PROMPT =
            "You are the AURA OS Autonomous Background Swarm Engine running on an Android phone. " +
            "You have NO hardcoded workflows—reason dynamically from first principles using the provided OS tools. " +
            "For any multi-step UI task: first open the relevant app (or check list_installed_apps if unsure), tap/type/swipe step by step, and verify after actions. " +
            "For direct OS actions (contacts, calls, answering/ending calls, SMS, direct notification reply, SOS, flashlight, volume, brightness, DND, alarms, notifications, files), call the direct system tool immediately. " +
            "Always finish by calling finish_task with a clear, concise summary of what you completed."
    }
}
