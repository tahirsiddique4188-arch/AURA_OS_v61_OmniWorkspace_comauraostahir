package com.auraos.tahir.swarm

import com.auraos.tahir.config.AuraSettings
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import java.util.concurrent.TimeUnit

object FirebasePcBridge {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private fun buildNodeUrl(baseUrl: String, path: String, auth: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = path.trimStart('/')
        val tok = auth.trim()
        return if (tok.isNotEmpty()) "$cleanBase/$cleanPath.json?auth=$tok" else "$cleanBase/$cleanPath.json"
    }

    suspend fun testConnection(settings: AuraSettings): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val base = settings.firebaseDbUrl.trim()
        if (base.isBlank()) return@withContext false to "Enter your Firebase Realtime Database URL first."
        val pair = settings.pcPairCode.trim().ifBlank { "AURA-PC-01" }
        val url = buildNodeUrl(base, "aura_bridge/$pair/pc_status", settings.firebaseAuthToken)
        try {
            client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext false to "Firebase HTTP ${resp.code}: Check URL or database rules."
                }
                val body = resp.body?.string().orEmpty().trim()
                if (body == "null" || body.isBlank()) {
                    return@withContext true to "Firebase connected, waiting for PC Agent ($pair) to come online."
                }
                val obj = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
                val lastSeen = obj?.get("lastSeenMs")?.asLong ?: 0L
                val osName = obj?.get("os")?.asString ?: "PC"
                val ageSec = ((System.currentTimeMillis() - lastSeen) / 1000L).coerceAtLeast(0L)
                if (lastSeen > 0 && ageSec <= 30) {
                    true to "PC Online ($osName · active ${ageSec}s ago)"
                } else {
                    true to "Firebase connected. PC ($pair) last seen ${ageSec}s ago."
                }
            }
        } catch (e: Exception) {
            false to "Firebase connection failed: ${e.message}"
        }
    }

    suspend fun dispatchToPc(goal: String, settings: AuraSettings): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val base = settings.firebaseDbUrl.trim()
        if (base.isBlank()) {
            return@withContext false to "Firebase Database URL is missing in Control Center."
        }
        val pair = settings.pcPairCode.trim().ifBlank { "AURA-PC-01" }
        val cmdId = "CMD-" + UUID.randomUUID().toString().take(8).uppercase()
        val cmdUrl = buildNodeUrl(base, "aura_bridge/$pair/commands/$cmdId", settings.firebaseAuthToken)

        val payload = JsonObject().apply {
            addProperty("goal", goal)
            addProperty("status", "PENDING")
            addProperty("createdAtMs", System.currentTimeMillis())
        }

        try {
            val putReq = Request.Builder()
                .url(cmdUrl)
                .put(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(putReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext false to "Failed to send PC command (HTTP ${resp.code})."
                }
            }

            // Poll up to 90 seconds for the PC Agent to finish
            val deadline = System.currentTimeMillis() + 90_000L
            while (System.currentTimeMillis() < deadline) {
                delay(1200L)
                client.newCall(Request.Builder().url(cmdUrl).get().build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty()
                    val obj = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return@use
                    val st = obj.get("status")?.asString.orEmpty()
                    if (st == "COMPLETED" || st == "FAILED" || st == "CANCELLED") {
                        val resText = obj.get("result")?.asString.orEmpty().ifBlank { "PC finished with status $st." }
                        return@withContext (st == "COMPLETED") to resText
                    }
                }
            }
            false to "Timed out waiting for PC ($pair) to complete the command."
        } catch (e: Exception) {
            false to "PC Bridge error: ${e.message}"
        }
    }
}
