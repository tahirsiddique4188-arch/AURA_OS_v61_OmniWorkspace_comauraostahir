package com.auraos.tahir.config

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.auraos.tahir.BuildConfig

data class ModelOption(
    val id: String,
    val label: String,
    val note: String
)

data class VoiceOption(
    val id: String,
    val gender: String,
    val tone: String
)

data class OrbStyleOption(
    val id: String,
    val label: String,
    val subtitle: String
)

data class SwarmProviderOption(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String
)

data class AuraSettings(
    val apiKey: String = "",
    val liveModel: String = AuraConfigStore.DEFAULT_LIVE_MODEL,
    val swarmModel: String = AuraConfigStore.DEFAULT_SWARM_MODEL,
    val fastSwarmModel: String = AuraConfigStore.DEFAULT_FAST_SWARM_MODEL,
    val smartModelSplit: Boolean = true,
    val voiceName: String = "Aoede",
    val autoFallback: Boolean = true,
    val floatingOrbEnabled: Boolean = true,
    val userName: String = "Tahir",
    val customDirective: String = "",
    val updateRepo: String = BuildConfig.UPDATE_REPO,
    val soulId: String = "caring_companion",
    val moodId: String = "friendly",
    val dynamicEmotionEnabled: Boolean = true,
    val orbStyle: String = "aurora_glass",
    val swarmProvider: String = "gemini",
    val externalApiKey: String = "",
    val externalBaseUrl: String = "",
    val externalModel: String = "deepseek-chat",
    val sosContactName: String = "",
    val sosContactNumber: String = "",
    val operationMode: String = "mobile",
    val firebaseDbUrl: String = "",
    val pcPairCode: String = "AURA-PC-01",
    val firebaseAuthToken: String = "",
    val brainCloudSyncEnabled: Boolean = false,
    val brainFirebaseUrl: String = "",
    val brainFirebaseToken: String = "",
    val wakeWordEnabled: Boolean = false,
    val wellnessGuardianEnabled: Boolean = true,
    val wellnessLimitMinutes: Int = 60,
    val autoAnnounceNotifications: Boolean = true,
    val consciousnessModeEnabled: Boolean = true,
    val preferredLanguage: String = "Bengali",
    val backupApiKeys: String = "",
    val workspaceBridgeUrl: String = "",
    val workspaceBridgeToken: String = "",
    val creatorNiche: String = "AI & Tech"
)

class AuraConfigStore(context: Context) {

    companion object {
        const val DEFAULT_LIVE_MODEL = "gemini-3.1-flash-live-preview"
        const val DEFAULT_SWARM_MODEL = "gemini-4-hydrogen"
        const val DEFAULT_FAST_SWARM_MODEL = "gemini-3.5-flash-lite"

        val LIVE_MODEL_PRESETS = listOf(
            ModelOption("gemini-3.1-flash-live-preview", "Gemini 3.1 Flash Live (Recommended)", "Reliable realtime voice on Free & Paid tiers"),
            ModelOption("gemini-4-live", "Gemini 4 Live (Flagship)", "Next-gen native audio, video & tool calling"),
            ModelOption("gemini-2.5-flash-native-audio-preview-12-2025", "Gemini 2.5 Flash Native Audio", "Stable legacy Live API fallback")
        )

        val LIVE_FALLBACK_CHAIN = listOf(
            "gemini-3.1-flash-live-preview",
            "gemini-4-live",
            "gemini-2.5-flash-native-audio-preview-12-2025"
        )

        val SWARM_MODEL_PRESETS = listOf(
            ModelOption("gemini-4-hydrogen", "Gemini 4 Hydrogen (Deep Planner)", "Fast 1M-context agentic planner & executor"),
            ModelOption("gemini-4-neon", "Gemini 4 Neon (Deep Reasoning)", "Frontier multi-step reasoning for complex tasks"),
            ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Ultra Fast)", "Lowest latency & cost for rapid UI loops")
        )

        val FAST_SWARM_MODEL_PRESETS = listOf(
            ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (Recommended)", "Ultra-fast, lowest quota for routine UI taps & steps"),
            ModelOption("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite (Backup)", "Lightweight fast fallback for high-frequency loops"),
            ModelOption("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Balanced fast planner")
        )

        val ALL_VOICES = listOf(
            // Female Voices (13)
            VoiceOption("Aoede", "Female", "Breezy & warm"),
            VoiceOption("Kore", "Female", "Firm & crisp"),
            VoiceOption("Leda", "Female", "Youthful & bright"),
            VoiceOption("Zephyr", "Female", "Bright & airy"),
            VoiceOption("Autonoe", "Female", "Upbeat & radiant"),
            VoiceOption("Callirrhoe", "Female", "Easy-going"),
            VoiceOption("Despina", "Female", "Smooth & silky"),
            VoiceOption("Erinome", "Female", "Clear & poised"),
            VoiceOption("Gacrux", "Female", "Mature & warm"),
            VoiceOption("Laomedeia", "Female", "Lively & bright"),
            VoiceOption("Pulcherrima", "Female", "Expressive"),
            VoiceOption("Sulafat", "Female", "Soft & warm"),
            VoiceOption("Vindemiatrix", "Female", "Gentle & calm"),
            // Male Voices (16)
            VoiceOption("Puck", "Male", "Upbeat & witty"),
            VoiceOption("Charon", "Male", "Deep & informative"),
            VoiceOption("Fenrir", "Male", "Bold & intense"),
            VoiceOption("Orus", "Male", "Firm & steady"),
            VoiceOption("Achird", "Male", "Friendly & open"),
            VoiceOption("Algenib", "Male", "Gravelly & rich"),
            VoiceOption("Algieba", "Male", "Smooth & calm"),
            VoiceOption("Alnilam", "Male", "Confident & firm"),
            VoiceOption("Enceladus", "Male", "Soft & breathy"),
            VoiceOption("Iapetus", "Male", "Clear & direct"),
            VoiceOption("Rasalgethi", "Male", "Measured & sharp"),
            VoiceOption("Sadachbia", "Male", "Lively & energetic"),
            VoiceOption("Sadaltager", "Male", "Knowledgeable"),
            VoiceOption("Schedar", "Male", "Balanced & even"),
            VoiceOption("Umbriel", "Male", "Relaxed & easy"),
            VoiceOption("Zubenelgenubi", "Male", "Casual & natural")
        )

        val VOICE_PRESETS = ALL_VOICES.map { it.id }
        val LANGUAGE_PRESETS = listOf("Bengali", "Banglish", "Hindi", "English", "Auto")

        val ORB_STYLES = listOf(
            OrbStyleOption("aurora_glass", "Aurora Glass", "Rotating silk ribbons & wave rings"),
            OrbStyleOption("liquid_core", "Liquid Core", "Morphing plasma sphere with glow"),
            OrbStyleOption("particle_swarm", "Particle Swarm", "Orbiting neural particles"),
            OrbStyleOption("pulse_reactor", "Pulse Reactor", "Precision geometric equalizer rings")
        )

        val SWARM_PROVIDERS = listOf(
            SwarmProviderOption("gemini", "Gemini Native (Built-in Vision)", "", DEFAULT_SWARM_MODEL),
            SwarmProviderOption("deepseek", "DeepSeek (God Mode)", "https://api.deepseek.com/v1", "deepseek-chat"),
            SwarmProviderOption("groq", "Groq Ultra-Fast", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
            SwarmProviderOption("openrouter", "OpenRouter Multi-Model", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
            SwarmProviderOption("custom", "Custom OpenAI-Compatible", "", "")
        )

        private const val PREF_FILE = "aura_secure_prefs"
        private const val KEY_API = "gemini_api_key"
        private const val KEY_LIVE_MODEL = "live_model"
        private const val KEY_SWARM_MODEL = "swarm_model"
        private const val KEY_FAST_SWARM_MODEL = "fast_swarm_model"
        private const val KEY_SMART_SPLIT = "smart_model_split"
        private const val KEY_VOICE = "voice_name"
        private const val KEY_FALLBACK = "auto_fallback"
        private const val KEY_FLOATING_ORB = "floating_orb"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_DIRECTIVE = "custom_directive"
        private const val KEY_UPDATE_REPO = "update_repo"
        private const val KEY_INSTALLED_STAMP = "installed_build_stamp"
        private const val KEY_SOUL_ID = "soul_id"
        private const val KEY_MOOD_ID = "mood_id"
        private const val KEY_DYNAMIC_EMOTION = "dynamic_emotion"
        private const val KEY_ORB_STYLE = "orb_style"
        private const val KEY_SWARM_PROVIDER = "swarm_provider"
        private const val KEY_EXT_API_KEY = "external_api_key"
        private const val KEY_EXT_BASE_URL = "external_base_url"
        private const val KEY_EXT_MODEL = "external_model"
        private const val KEY_SOS_NAME = "sos_contact_name"
        private const val KEY_SOS_NUMBER = "sos_contact_number"
        private const val KEY_OPERATION_MODE = "operation_mode"
        private const val KEY_FIREBASE_URL = "firebase_db_url"
        private const val KEY_PC_PAIR_CODE = "pc_pair_code"
        private const val KEY_FIREBASE_AUTH = "firebase_auth_token"
        private const val KEY_BRAIN_SYNC = "brain_cloud_sync"
        private const val KEY_BRAIN_URL = "brain_firebase_url"
        private const val KEY_BRAIN_TOKEN = "brain_firebase_token"
        private const val KEY_WAKE_WORD = "wake_word_enabled"
        private const val KEY_WELLNESS_GUARD = "wellness_guardian_enabled"
        private const val KEY_WELLNESS_LIMIT = "wellness_limit_minutes"
        private const val KEY_AUTO_ANNOUNCE_NOTIF = "auto_announce_notifications"
        private const val KEY_CONSCIOUSNESS_MODE = "consciousness_mode_enabled"
        private const val KEY_LAST_INTERACTION_MS = "last_interaction_ms"
        private const val KEY_PREFERRED_LANG = "preferred_language"
        private const val KEY_BACKUP_API_KEYS = "backup_gemini_api_keys"
        private const val KEY_WORKSPACE_URL = "workspace_bridge_url"
        private const val KEY_WORKSPACE_TOKEN = "workspace_bridge_token"
        private const val KEY_CREATOR_NICHE = "creator_niche"
    }

    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREF_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (_: Exception) {
        context.getSharedPreferences(PREF_FILE + "_fallback", Context.MODE_PRIVATE)
    }

    fun load(): AuraSettings {
        val storedLive = prefs.getString(KEY_LIVE_MODEL, DEFAULT_LIVE_MODEL).orEmpty().ifBlank { DEFAULT_LIVE_MODEL }
        val safeLive = if (storedLive == "gemini-3.8-live") DEFAULT_LIVE_MODEL else storedLive
        val storedRepo = prefs.getString(KEY_UPDATE_REPO, "").orEmpty().trim()
        val effectiveRepo = storedRepo.ifBlank { BuildConfig.UPDATE_REPO }
        return AuraSettings(
            apiKey = prefs.getString(KEY_API, "")?.trim().orEmpty(),
            liveModel = safeLive,
            swarmModel = prefs.getString(KEY_SWARM_MODEL, DEFAULT_SWARM_MODEL).orEmpty().ifBlank { DEFAULT_SWARM_MODEL },
            fastSwarmModel = prefs.getString(KEY_FAST_SWARM_MODEL, DEFAULT_FAST_SWARM_MODEL).orEmpty().ifBlank { DEFAULT_FAST_SWARM_MODEL },
            smartModelSplit = prefs.getBoolean(KEY_SMART_SPLIT, true),
            voiceName = prefs.getString(KEY_VOICE, "Aoede").orEmpty().ifBlank { "Aoede" },
            autoFallback = prefs.getBoolean(KEY_FALLBACK, true),
            floatingOrbEnabled = prefs.getBoolean(KEY_FLOATING_ORB, true),
            userName = prefs.getString(KEY_USER_NAME, "Tahir").orEmpty().ifBlank { "Tahir" },
            customDirective = prefs.getString(KEY_DIRECTIVE, "").orEmpty(),
            updateRepo = effectiveRepo,
            soulId = prefs.getString(KEY_SOUL_ID, "caring_companion").orEmpty().ifBlank { "caring_companion" },
            moodId = prefs.getString(KEY_MOOD_ID, "friendly").orEmpty().ifBlank { "friendly" },
            dynamicEmotionEnabled = prefs.getBoolean(KEY_DYNAMIC_EMOTION, true),
            orbStyle = prefs.getString(KEY_ORB_STYLE, "aurora_glass").orEmpty().ifBlank { "aurora_glass" },
            swarmProvider = prefs.getString(KEY_SWARM_PROVIDER, "gemini").orEmpty().ifBlank { "gemini" },
            externalApiKey = prefs.getString(KEY_EXT_API_KEY, "")?.trim().orEmpty(),
            externalBaseUrl = prefs.getString(KEY_EXT_BASE_URL, "")?.trim().orEmpty(),
            externalModel = prefs.getString(KEY_EXT_MODEL, "deepseek-chat").orEmpty().ifBlank { "deepseek-chat" },
            sosContactName = prefs.getString(KEY_SOS_NAME, "")?.trim().orEmpty(),
            sosContactNumber = prefs.getString(KEY_SOS_NUMBER, "")?.trim().orEmpty(),
            operationMode = prefs.getString(KEY_OPERATION_MODE, "mobile").orEmpty().ifBlank { "mobile" },
            firebaseDbUrl = prefs.getString(KEY_FIREBASE_URL, "")?.trim().orEmpty(),
            pcPairCode = prefs.getString(KEY_PC_PAIR_CODE, "AURA-PC-01").orEmpty().ifBlank { "AURA-PC-01" },
            firebaseAuthToken = prefs.getString(KEY_FIREBASE_AUTH, "")?.trim().orEmpty(),
            brainCloudSyncEnabled = prefs.getBoolean(KEY_BRAIN_SYNC, false),
            brainFirebaseUrl = prefs.getString(KEY_BRAIN_URL, "")?.trim().orEmpty(),
            brainFirebaseToken = prefs.getString(KEY_BRAIN_TOKEN, "")?.trim().orEmpty(),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_WORD, false),
            wellnessGuardianEnabled = prefs.getBoolean(KEY_WELLNESS_GUARD, true),
            wellnessLimitMinutes = prefs.getInt(KEY_WELLNESS_LIMIT, 60),
            autoAnnounceNotifications = prefs.getBoolean(KEY_AUTO_ANNOUNCE_NOTIF, true),
            consciousnessModeEnabled = prefs.getBoolean(KEY_CONSCIOUSNESS_MODE, true),
            preferredLanguage = prefs.getString(KEY_PREFERRED_LANG, "Bengali").orEmpty().ifBlank { "Bengali" },
            backupApiKeys = prefs.getString(KEY_BACKUP_API_KEYS, "")?.trim().orEmpty(),
            workspaceBridgeUrl = prefs.getString(KEY_WORKSPACE_URL, "")?.trim().orEmpty(),
            workspaceBridgeToken = prefs.getString(KEY_WORKSPACE_TOKEN, "")?.trim().orEmpty(),
            creatorNiche = prefs.getString(KEY_CREATOR_NICHE, "AI & Tech").orEmpty().ifBlank { "AI & Tech" }
        )
    }

    fun save(settings: AuraSettings) {
        prefs.edit()
            .putString(KEY_API, settings.apiKey.trim())
            .putString(KEY_LIVE_MODEL, settings.liveModel.trim().ifBlank { DEFAULT_LIVE_MODEL })
            .putString(KEY_SWARM_MODEL, settings.swarmModel.trim().ifBlank { DEFAULT_SWARM_MODEL })
            .putString(KEY_FAST_SWARM_MODEL, settings.fastSwarmModel.trim().ifBlank { DEFAULT_FAST_SWARM_MODEL })
            .putBoolean(KEY_SMART_SPLIT, settings.smartModelSplit)
            .putString(KEY_VOICE, settings.voiceName.trim().ifBlank { "Aoede" })
            .putBoolean(KEY_FALLBACK, settings.autoFallback)
            .putBoolean(KEY_FLOATING_ORB, settings.floatingOrbEnabled)
            .putString(KEY_USER_NAME, settings.userName.trim().ifBlank { "Tahir" })
            .putString(KEY_DIRECTIVE, settings.customDirective.trim())
            .putString(KEY_UPDATE_REPO, settings.updateRepo.trim())
            .putString(KEY_SOUL_ID, settings.soulId.trim().ifBlank { "caring_companion" })
            .putString(KEY_MOOD_ID, settings.moodId.trim().ifBlank { "friendly" })
            .putBoolean(KEY_DYNAMIC_EMOTION, settings.dynamicEmotionEnabled)
            .putString(KEY_ORB_STYLE, settings.orbStyle.trim().ifBlank { "aurora_glass" })
            .putString(KEY_SWARM_PROVIDER, settings.swarmProvider.trim().ifBlank { "gemini" })
            .putString(KEY_EXT_API_KEY, settings.externalApiKey.trim())
            .putString(KEY_EXT_BASE_URL, settings.externalBaseUrl.trim())
            .putString(KEY_EXT_MODEL, settings.externalModel.trim().ifBlank { "deepseek-chat" })
            .putString(KEY_SOS_NAME, settings.sosContactName.trim())
            .putString(KEY_SOS_NUMBER, settings.sosContactNumber.trim())
            .putString(KEY_OPERATION_MODE, settings.operationMode.trim().ifBlank { "mobile" })
            .putString(KEY_FIREBASE_URL, settings.firebaseDbUrl.trim())
            .putString(KEY_PC_PAIR_CODE, settings.pcPairCode.trim().ifBlank { "AURA-PC-01" })
            .putString(KEY_FIREBASE_AUTH, settings.firebaseAuthToken.trim())
            .putBoolean(KEY_BRAIN_SYNC, settings.brainCloudSyncEnabled)
            .putString(KEY_BRAIN_URL, settings.brainFirebaseUrl.trim())
            .putString(KEY_BRAIN_TOKEN, settings.brainFirebaseToken.trim())
            .putBoolean(KEY_WAKE_WORD, settings.wakeWordEnabled)
            .putBoolean(KEY_WELLNESS_GUARD, settings.wellnessGuardianEnabled)
            .putInt(KEY_WELLNESS_LIMIT, settings.wellnessLimitMinutes)
            .putBoolean(KEY_AUTO_ANNOUNCE_NOTIF, settings.autoAnnounceNotifications)
            .putBoolean(KEY_CONSCIOUSNESS_MODE, settings.consciousnessModeEnabled)
            .putString(KEY_PREFERRED_LANG, settings.preferredLanguage.trim().ifBlank { "Bengali" })
            .putString(KEY_BACKUP_API_KEYS, settings.backupApiKeys.trim())
            .putString(KEY_WORKSPACE_URL, settings.workspaceBridgeUrl.trim())
            .putString(KEY_WORKSPACE_TOKEN, settings.workspaceBridgeToken.trim())
            .putString(KEY_CREATOR_NICHE, settings.creatorNiche.trim().ifBlank { "AI & Tech" })
            .apply()
    }

    fun getInstalledBuildStamp(): String = prefs.getString(KEY_INSTALLED_STAMP, "").orEmpty()

    fun setInstalledBuildStamp(stamp: String) {
        prefs.edit().putString(KEY_INSTALLED_STAMP, stamp).apply()
    }

    fun getLastInteractionMs(): Long = prefs.getLong(KEY_LAST_INTERACTION_MS, 0L)

    fun markInteractionNow() {
        prefs.edit().putLong(KEY_LAST_INTERACTION_MS, System.currentTimeMillis()).apply()
    }
}
