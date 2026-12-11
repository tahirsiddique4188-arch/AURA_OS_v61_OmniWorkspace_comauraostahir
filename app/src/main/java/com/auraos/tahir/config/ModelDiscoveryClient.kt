package com.auraos.tahir.config

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ModelDiscoveryResult(
    val ok: Boolean,
    val liveModels: List<String> = emptyList(),
    val swarmModels: List<String> = emptyList(),
    val message: String
)

object ModelDiscoveryClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun discoverModels(apiKey: String): ModelDiscoveryResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ModelDiscoveryResult(false, message = "Enter your Gemini API key first.")
        }
        try {
            val url = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100&key=${apiKey.trim()}"
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext ModelDiscoveryResult(
                        ok = false,
                        message = "API check failed (HTTP ${resp.code}): ${body.take(180)}"
                    )
                }
                val root = JsonParser.parseString(body).asJsonObject
                val modelsArr = root.getAsJsonArray("models")
                val liveList = mutableListOf<String>()
                val swarmList = mutableListOf<String>()

                modelsArr?.forEach { elem ->
                    val obj = elem.asJsonObject
                    val rawName = obj.get("name")?.asString?.removePrefix("models/") ?: return@forEach
                    val methods = obj.getAsJsonArray("supportedGenerationMethods")
                        ?.mapNotNull { it.asString }
                        ?: emptyList()

                    if (methods.contains("bidiGenerateContent") || rawName.contains("live") || rawName.contains("native-audio")) {
                        liveList.add(rawName)
                    }
                    if (methods.contains("generateContent") && rawName.startsWith("gemini-") && !rawName.contains("embedding") && !rawName.contains("tts")) {
                        swarmList.add(rawName)
                    }
                }

                ModelDiscoveryResult(
                    ok = true,
                    liveModels = liveList.distinct(),
                    swarmModels = swarmList.distinct(),
                    message = "API verified. Found ${liveList.size} Live models and ${swarmList.size} Swarm models."
                )
            }
        } catch (e: Exception) {
            ModelDiscoveryResult(false, message = "Network error: ${e.message ?: "Unable to reach Gemini API"}")
        }
    }
}
