package com.auraos.tahir.swarm

import com.auraos.tahir.config.AuraSettings
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Direct HTTPS Bridge to the user's Google Apps Script Web App (`AURA_Google_Workspace_Bridge.gs`).
 * Unlocks live automation across Gmail, Google Sheets, Google Docs, Google Drive, and Google Calendar
 * without exposing OAuth client secrets inside the Android APK.
 */
object GoogleWorkspaceBridge {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun isConfigured(settings: AuraSettings): Boolean {
        return settings.workspaceBridgeUrl.trim().startsWith("https://")
    }

    suspend fun testConnection(settings: AuraSettings): Pair<Boolean, String> {
        if (!isConfigured(settings)) {
            return false to "Paste your Google Apps Script Web App URL first (starts with https://script.google.com/...)."
        }
        val (ok, json, raw) = executeAction(settings, service = "system", action = "ping", payload = JsonObject())
        if (!ok) return false to raw
        val msg = json?.get("message")?.asString ?: "Google Workspace Bridge connected!"
        return true to msg
    }

    suspend fun executeAction(
        settings: AuraSettings,
        service: String,
        action: String,
        payload: JsonObject = JsonObject()
    ): Triple<Boolean, JsonObject?, String> = withContext(Dispatchers.IO) {
        val url = settings.workspaceBridgeUrl.trim()
        if (!url.startsWith("https://")) {
            return@withContext Triple(
                false,
                null,
                "Google Workspace Bridge is not configured. Open Control Center -> PC & Workspace Bridge and paste your Apps Script Web App URL."
            )
        }

        val bodyObj = JsonObject().apply {
            addProperty("token", settings.workspaceBridgeToken.trim())
            addProperty("service", service.trim().lowercase())
            addProperty("action", action.trim().lowercase())
            add("payload", payload)
        }

        val req = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Triple(false, null, "Workspace Bridge HTTP ${resp.code}: ${raw.take(180)}")
                }
                val parsed = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
                if (parsed == null) {
                    return@withContext Triple(
                        false,
                        null,
                        "Bridge returned non-JSON response. Make sure Apps Script Web App access is set to 'Anyone'."
                    )
                }
                val ok = parsed.get("ok")?.asBoolean ?: false
                val summary = parsed.get("summary")?.asString
                    ?: parsed.get("message")?.asString
                    ?: parsed.get("error")?.asString
                    ?: raw.take(260)
                Triple(ok, parsed, summary)
            }
        }.getOrElse { ex ->
            Triple(false, null, "Workspace Bridge error: ${ex.message ?: "network failure"}")
        }
    }

    suspend fun createDoc(settings: AuraSettings, title: String, content: String): Pair<Boolean, String> {
        val payload = JsonObject().apply {
            addProperty("title", title)
            addProperty("content", content)
        }
        val (ok, json, summary) = executeAction(settings, "docs", "create_doc", payload)
        val docUrl = json?.get("url")?.asString.orEmpty()
        return if (ok && docUrl.isNotBlank()) {
            true to "$summary ($docUrl)"
        } else {
            ok to summary
        }
    }

    suspend fun appendSheetRow(settings: AuraSettings, sheetName: String, values: List<String>): Pair<Boolean, String> {
        val arr = com.google.gson.JsonArray().apply { values.forEach { add(it) } }
        val payload = JsonObject().apply {
            addProperty("sheet_name", sheetName)
            add("values", arr)
        }
        val (ok, _, summary) = executeAction(settings, "sheets", "append_row", payload)
        return ok to summary
    }
}
