package com.auraos.tahir.swarm

import com.auraos.tahir.config.AuraSettings
import com.auraos.tahir.config.GeminiKeyPool
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class ViralHookOption(
    val hookText: String,
    val score: Int
)

data class SocialDraftResult(
    val id: String = "CREATOR-" + java.util.UUID.randomUUID().toString().take(6).uppercase(),
    val niche: String,
    val platform: String,
    val viralTopic: String,
    val competitorFormatInsight: String,
    val hooks: List<ViralHookOption>,
    val fullScript: String,
    val caption: String,
    val hashtags: String,
    val shotPlan: String,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toDocumentBody(): String = buildString {
        appendLine("PLATFORM: $platform | NICHE: $niche")
        appendLine("VIRAL TOPIC: $viralTopic")
        appendLine()
        appendLine("COMPETITOR FORMAT INSIGHT:")
        appendLine(competitorFormatInsight)
        appendLine()
        appendLine("SCORED VIRAL HOOKS:")
        hooks.forEachIndexed { idx, h ->
            appendLine("${idx + 1}. [${h.score}/100] ${h.hookText}")
        }
        appendLine()
        appendLine("FULL SPOKEN SCRIPT (35-45s):")
        appendLine(fullScript)
        appendLine()
        appendLine("VISUAL SHOT PLAN:")
        appendLine(shotPlan)
        appendLine()
        appendLine("CAPTION & HASHTAGS:")
        appendLine(caption)
        appendLine(hashtags)
    }
}

/**
 * Multi-Agent Social Media Creator Pipeline powered by Gemini + Multi-Key Auto-Rotation Pool:
 * 1. Trend Researcher -> 2. Competitor Format Decoder -> 3. Script & Scored Hook Writer -> 4. 1-Tap Approval Desk
 */
object SocialCreatorPipeline {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    suspend fun generateViralPackage(
        niche: String,
        platform: String,
        settings: AuraSettings,
        onStageUpdate: (String) -> Unit = {}
    ): Pair<SocialDraftResult?, String> = withContext(Dispatchers.IO) {
        val keys = GeminiKeyPool.allKeys(settings)
        if (keys.isEmpty()) {
            return@withContext null to "Add at least one Gemini API key in Control Center -> AI Engine."
        }

        val cleanNiche = niche.trim().ifBlank { settings.creatorNiche.ifBlank { "AI & Tech" } }
        val cleanPlatform = platform.trim().ifBlank { "YouTube Shorts" }
        val languageHint = when (settings.preferredLanguage.lowercase()) {
            "bengali", "banglish" -> "Natural West Bengal Bengali / Banglish (easy to speak on camera)"
            "hindi" -> "Natural conversational Hindi / Hinglish"
            else -> "Clear punchy English"
        }

        onStageUpdate("Agent 1/3 · Trend Researcher scanning $cleanNiche...")

        val prompt = """
            You are AURA OS Social Creator Swarm (combining Trend Researcher, Competitor Format Decoder, and Viral Script & Hook Writer).
            Target Platform: $cleanPlatform
            Creator Niche: $cleanNiche
            Spoken Script Language: $languageHint

            Return ONLY a valid JSON object (no markdown fences, no extra text) with this exact schema:
            {
              "viral_topic": "One punchy high-retention video idea trending right now",
              "competitor_format": "2-sentence breakdown of the exact pacing, visual cut pattern, and retention loop top creators use for this format",
              "hooks": [
                {"text": "Scroll-stopping 3-second opening hook #1", "score": 96},
                {"text": "Curiosity-gap opening hook #2", "score": 92},
                {"text": "Contrarian/bold opening hook #3", "score": 89}
              ],
              "full_script": "Complete 35-45 second spoken script with [0-3s], [3-15s], [15-30s], [30-40s CTA] cues",
              "shot_plan": "3-4 concise visual/B-roll/on-screen text directions for fast mobile editing",
              "caption": "High-engagement post caption with call to comment",
              "hashtags": "#tag1 #tag2 #tag3 #tag4 #tag5"
            }
        """.trimIndent()

        onStageUpdate("Agent 2/3 · Decoding competitor format & writing scored hooks...")

        val model = settings.swarmModel.ifBlank { "gemini-2.5-flash" }
        val fallbackModel = settings.fastSwarmModel.ifBlank { "gemini-2.5-flash-lite" }
        val modelsToTry = listOf(model, fallbackModel, "gemini-2.5-flash").distinct()

        var currentKey = GeminiKeyPool.activeKey(settings)
        var lastError = "Failed to generate creator package."

        for (targetModel in modelsToTry) {
            var attemptsForModel = 0
            while (attemptsForModel < keys.size.coerceAtMost(4)) {
                attemptsForModel++
                val (code, rawBody) = callGeminiJson(currentKey, targetModel, prompt)
                if (code == 200 && rawBody != null) {
                    onStageUpdate("Agent 3/3 · Packaging 1-Tap Approval Desk...")
                    val parsed = parseSocialDraft(rawBody, cleanNiche, cleanPlatform)
                    if (parsed != null) {
                        return@withContext parsed to "Ready for 1-Tap Approval"
                    }
                    lastError = "Could not parse creator JSON output."
                    break
                } else if (code == 429 || code == 403) {
                    lastError = "Key hit HTTP $code on $targetModel."
                    val rotated = GeminiKeyPool.rotateOnError(settings, currentKey)
                    if (rotated != null) {
                        currentKey = rotated
                        onStageUpdate("Rate limit hit -> Auto-rotated to backup Gemini API key...")
                        continue
                    } else {
                        break
                    }
                } else {
                    lastError = "HTTP $code on $targetModel"
                    break
                }
            }
        }

        null to lastError
    }

    private fun callGeminiJson(apiKey: String, model: String, prompt: String): Pair<Int, String?> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
        val body = JsonObject().apply {
            add("contents", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "user")
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", prompt) })
                    })
                })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", 0.85)
                addProperty("responseMimeType", "application/json")
            })
        }

        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string()
            }
        }.getOrElse { 0 to it.message }
    }

    private fun parseSocialDraft(rawResponse: String, niche: String, platform: String): SocialDraftResult? {
        return runCatching {
            val root = JsonParser.parseString(rawResponse).asJsonObject
            val text = root.getAsJsonArray("candidates")
                ?.firstOrNull()?.asJsonObject
                ?.getAsJsonObject("content")
                ?.getAsJsonArray("parts")
                ?.firstOrNull()?.asJsonObject
                ?.get("text")?.asString
                ?.trim()
                ?.removePrefix("```json")
                ?.removePrefix("```")
                ?.removeSuffix("```")
                ?.trim()
                ?: return null

            val obj = JsonParser.parseString(text).asJsonObject
            val hooksList = mutableListOf<ViralHookOption>()
            obj.getAsJsonArray("hooks")?.forEach { el ->
                val h = el.asJsonObject
                val t = h.get("text")?.asString.orEmpty().trim()
                val s = h.get("score")?.asInt ?: 90
                if (t.isNotBlank()) hooksList.add(ViralHookOption(t, s))
            }

            SocialDraftResult(
                niche = niche,
                platform = platform,
                viralTopic = obj.get("viral_topic")?.asString.orEmpty().ifBlank { "$niche Viral Short" },
                competitorFormatInsight = obj.get("competitor_format")?.asString.orEmpty(),
                hooks = hooksList.ifEmpty { listOf(ViralHookOption("Watch this before you scroll past...", 91)) },
                fullScript = obj.get("full_script")?.asString.orEmpty(),
                caption = obj.get("caption")?.asString.orEmpty(),
                hashtags = obj.get("hashtags")?.asString.orEmpty(),
                shotPlan = obj.get("shot_plan")?.asString.orEmpty()
            )
        }.getOrNull()
    }
}
