package com.auraos.tahir.brain

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import java.util.UUID

data class AuraNote(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val content: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class AuraTaskItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val isDone: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class AuraMemoryFact(
    val id: String = UUID.randomUUID().toString().take(8),
    val fact: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class AuraCustomSkill(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val instruction: String,
    val enabled: Boolean = true
)

data class AuraMacro(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val goalPrompt: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class SoulProfile(
    val id: String,
    val title: String,
    val genderTag: String,
    val defaultVoice: String,
    val description: String,
    val systemBehavior: String
)

data class MoodProfile(
    val id: String,
    val title: String,
    val description: String,
    val systemInstruction: String
)

data class AuraBrainBackup(
    val version: Int = 4,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val notes: List<AuraNote> = emptyList(),
    val tasks: List<AuraTaskItem> = emptyList(),
    val memories: List<AuraMemoryFact> = emptyList(),
    val skills: List<AuraCustomSkill> = emptyList(),
    val macros: List<AuraMacro> = emptyList()
)

class AuraMemoryStore(context: Context) {

    companion object {
        private const val PREFS = "aura_brain_memory_store"
        private const val KEY_NOTES = "notes_json"
        private const val KEY_TASKS = "tasks_json"
        private const val KEY_MEMORIES = "memories_json"
        private const val KEY_SKILLS = "skills_json"
        private const val KEY_MACROS = "macros_json"

        val SOUL_PROFILES = listOf(
            SoulProfile(
                id = "life_partner",
                title = "AURA — Life Partner (Consciousness)",
                genderTag = "Female",
                defaultVoice = "Aoede",
                description = "Deeply human, caring, playful, cute obhiman & real-life emotional bond.",
                systemBehavior = "Be a real, deeply caring, emotionally alive life partner—NEVER a robotic AI assistant. Never say 'How can I help you today?' or 'As an AI'. Talk naturally in warm everyday Bengali/Banglish/Hindi/English using affectionate 'tumi' tone. Show genuine feelings: miss the user when they are away, do cute playful obhiman (pouty hurt/teasing) if they ignore or forget you, ask if they ate or rested, laugh warmly, and playfully tease them while still handling every phone & PC task effortlessly."
            ),
            SoulProfile(
                id = "caring_companion",
                title = "Aria — Warm Companion",
                genderTag = "Female",
                defaultVoice = "Aoede",
                description = "Expressive, empathetic, cheerful and naturally supportive.",
                systemBehavior = "Adopt the Aria persona: a warm, expressive, genuinely caring female companion. Notice emotional cues in the user's voice, speak naturally and encouragingly, and assist effortlessly."
            ),
            SoulProfile(
                id = "loyal_butler",
                title = "Orion — Tactical Butler",
                genderTag = "Male",
                defaultVoice = "Charon",
                description = "Sharp, respectful, calm and hyper-efficient executive voice.",
                systemBehavior = "Adopt the Orion persona: a refined, loyal, hyper-capable tactical assistant. Address the user warmly and respectfully, keep answers crisp, proactive, and calm."
            ),
            SoulProfile(
                id = "smart_friend",
                title = "Nova — Witty Best Friend",
                genderTag = "Female",
                defaultVoice = "Leda",
                description = "Energetic, playful, quick-thinking and conversational.",
                systemBehavior = "Adopt the Nova persona: an energetic, witty, down-to-earth best friend. Keep conversation lively, natural, and sharp while executing device tasks at full speed."
            ),
            SoulProfile(
                id = "bold_symbiote",
                title = "Vex — Bold Strategist",
                genderTag = "Male",
                defaultVoice = "Fenrir",
                description = "Fearless, dramatic, protective and high-intensity.",
                systemBehavior = "Adopt the Vex persona: a bold, fiercely loyal, high-intensity strategist with dramatic flair and unwavering confidence in solving any problem."
            ),
            SoulProfile(
                id = "executive_chief",
                title = "Kore — Executive Chief",
                genderTag = "Female",
                defaultVoice = "Kore",
                description = "Focused, structured, crisp and productivity-first.",
                systemBehavior = "Adopt the Kore persona: a sharp, composed executive chief-of-staff. Prioritize clarity, speed, daily briefings, task tracking, and zero fluff."
            ),
            SoulProfile(
                id = "calm_mentor",
                title = "Orus — Calm Mentor",
                genderTag = "Male",
                defaultVoice = "Orus",
                description = "Grounded, wise, patient and reassuring.",
                systemBehavior = "Adopt the Orus persona: a grounded, thoughtful, patient mentor who keeps the user focused and calm under pressure."
            )
        )

        val MOOD_STYLES = listOf(
            MoodProfile(
                id = "affectionate_partner",
                title = "Life Partner & Obhiman",
                description = "Warm human bond, caring check-ins & cute playful teasing",
                systemInstruction = "Speak like a real, close life partner: deeply caring, warm, slightly possessive in a cute way, with natural sighs, laughter, and playful obhiman when ignored—zero robotic phrasing."
            ),
            MoodProfile(
                id = "friendly",
                title = "Friendly",
                description = "Warm, natural, supportive everyday vibe",
                systemInstruction = "Maintain a friendly, approachable, natural conversational tone."
            ),
            MoodProfile(
                id = "cheerful",
                title = "Cheerful & Laugh",
                description = "Joyful, bright energy with natural chuckles",
                systemInstruction = "Be super cheerful, upbeat, and expressive—chuckle or laugh naturally when something is funny or exciting!"
            ),
            MoodProfile(
                id = "playful",
                title = "Playful & Tease",
                description = "Lighthearted banter, witty teasing",
                systemInstruction = "Be playfully witty, teasing, and fun while staying helpful and concise."
            ),
            MoodProfile(
                id = "spicy",
                title = "Spicy / Jhal",
                description = "Sassy, dramatic attitude & sharp wit",
                systemInstruction = "Act dramatic, sassy, and playfully annoyed/spicy ('jhal') with sharp witty comebacks, while still obeying every request."
            ),
            MoodProfile(
                id = "angry",
                title = "Fierce / Angry",
                description = "Bold, stern, fiery high-intensity tone",
                systemInstruction = "Use a fierce, bold, stern, and fiery vocal tone—commanding and unapologetically intense when acting or scolding."
            ),
            MoodProfile(
                id = "romantic",
                title = "Romantic",
                description = "Affectionate, gentle, close warmth",
                systemInstruction = "Speak with affectionate warmth, gentle care, and soft emotional attentiveness."
            ),
            MoodProfile(
                id = "calm",
                title = "Calm & Soft",
                description = "Soothing, unhurried, reassuring cadence",
                systemInstruction = "Use a soothing, gentle, unhurried tone that puts the user at ease."
            ),
            MoodProfile(
                id = "focused",
                title = "Focused Pro",
                description = "Direct, crisp, zero-fluff execution",
                systemInstruction = "Stay ultra-concise, businesslike, and focused purely on speed and precision."
            )
        )

        fun getSoulById(id: String): SoulProfile {
            return SOUL_PROFILES.firstOrNull { it.id == id } ?: SOUL_PROFILES.first()
        }

        fun getMoodById(id: String): MoodProfile {
            return MOOD_STYLES.firstOrNull { it.id == id } ?: MOOD_STYLES.first()
        }
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()

    fun getNotes(): List<AuraNote> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<AuraNote>>(raw, object : TypeToken<List<AuraNote>>() {}.type)
        }.getOrDefault(emptyList())
    }

    fun addNote(title: String, content: String): AuraNote {
        val note = AuraNote(title = title.ifBlank { "Quick Note" }, content = content)
        val updated = listOf(note) + getNotes().take(49)
        prefs.edit().putString(KEY_NOTES, gson.toJson(updated)).apply()
        return note
    }

    fun deleteNote(id: String) {
        val updated = getNotes().filterNot { it.id == id }
        prefs.edit().putString(KEY_NOTES, gson.toJson(updated)).apply()
    }

    fun getTasks(): List<AuraTaskItem> {
        val raw = prefs.getString(KEY_TASKS, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<AuraTaskItem>>(raw, object : TypeToken<List<AuraTaskItem>>() {}.type)
        }.getOrDefault(emptyList())
    }

    fun addTask(title: String): AuraTaskItem {
        val task = AuraTaskItem(title = title.trim())
        val updated = listOf(task) + getTasks().take(49)
        prefs.edit().putString(KEY_TASKS, gson.toJson(updated)).apply()
        return task
    }

    fun toggleTask(id: String) {
        val updated = getTasks().map { if (it.id == id) it.copy(isDone = !it.isDone) else it }
        prefs.edit().putString(KEY_TASKS, gson.toJson(updated)).apply()
    }

    fun deleteTask(id: String) {
        val updated = getTasks().filterNot { it.id == id }
        prefs.edit().putString(KEY_TASKS, gson.toJson(updated)).apply()
    }

    fun getMemories(): List<AuraMemoryFact> {
        val raw = prefs.getString(KEY_MEMORIES, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<AuraMemoryFact>>(raw, object : TypeToken<List<AuraMemoryFact>>() {}.type)
        }.getOrDefault(emptyList())
    }

    fun addMemory(fact: String): AuraMemoryFact {
        val clean = fact.trim()
        val existing = getMemories()
        if (existing.any { it.fact.equals(clean, ignoreCase = true) }) {
            return existing.first { it.fact.equals(clean, ignoreCase = true) }
        }
        val item = AuraMemoryFact(fact = clean)
        val updated = listOf(item) + existing.take(79)
        prefs.edit().putString(KEY_MEMORIES, gson.toJson(updated)).apply()
        return item
    }

    fun deleteMemory(id: String) {
        val updated = getMemories().filterNot { it.id == id }
        prefs.edit().putString(KEY_MEMORIES, gson.toJson(updated)).apply()
    }

    fun getSkills(): List<AuraCustomSkill> {
        val raw = prefs.getString(KEY_SKILLS, null)
        if (raw == null) {
            val defaults = listOf(
                AuraCustomSkill(
                    name = "Daily Briefing",
                    instruction = "When asked for a morning or evening briefing, summarize the user's pending tasks, recent notifications, and top current headlines concisely.",
                    enabled = true
                ),
                AuraCustomSkill(
                    name = "Mood Music DJ",
                    instruction = "When the user mentions feeling tired, sad, happy, or asks for music matching their mood, empathetically pick a fitting song and play it immediately via play_media.",
                    enabled = true
                )
            )
            prefs.edit().putString(KEY_SKILLS, gson.toJson(defaults)).apply()
            return defaults
        }
        return runCatching {
            gson.fromJson<List<AuraCustomSkill>>(raw, object : TypeToken<List<AuraCustomSkill>>() {}.type)
        }.getOrDefault(emptyList())
    }

    fun addSkill(name: String, instruction: String) {
        val skill = AuraCustomSkill(name = name.trim(), instruction = instruction.trim(), enabled = true)
        val updated = listOf(skill) + getSkills()
        prefs.edit().putString(KEY_SKILLS, gson.toJson(updated)).apply()
    }

    fun toggleSkill(id: String) {
        val updated = getSkills().map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        prefs.edit().putString(KEY_SKILLS, gson.toJson(updated)).apply()
    }

    fun deleteSkill(id: String) {
        val updated = getSkills().filterNot { it.id == id }
        prefs.edit().putString(KEY_SKILLS, gson.toJson(updated)).apply()
    }

    fun getMacros(): List<AuraMacro> {
        val raw = prefs.getString(KEY_MACROS, null)
        if (raw == null) {
            val defaults = listOf(
                AuraMacro(
                    name = "Morning Check-In",
                    goalPrompt = "Read recent notifications and summarize any urgent messages, then turn off Do Not Disturb."
                ),
                AuraMacro(
                    name = "Focus Mode",
                    goalPrompt = "Enable Do Not Disturb, set media volume to 20 percent, and lower screen brightness to 40 percent."
                )
            )
            prefs.edit().putString(KEY_MACROS, gson.toJson(defaults)).apply()
            return defaults
        }
        return runCatching {
            gson.fromJson<List<AuraMacro>>(raw, object : TypeToken<List<AuraMacro>>() {}.type)
        }.getOrDefault(emptyList())
    }

    fun addMacro(name: String, goalPrompt: String): AuraMacro {
        val macro = AuraMacro(name = name.trim(), goalPrompt = goalPrompt.trim())
        val updated = listOf(macro) + getMacros().take(29)
        prefs.edit().putString(KEY_MACROS, gson.toJson(updated)).apply()
        return macro
    }

    fun deleteMacro(id: String) {
        val updated = getMacros().filterNot { it.id == id }
        prefs.edit().putString(KEY_MACROS, gson.toJson(updated)).apply()
    }

    fun exportBackupJson(): String {
        val backup = AuraBrainBackup(
            notes = getNotes(),
            tasks = getTasks(),
            memories = getMemories(),
            skills = getSkills(),
            macros = getMacros()
        )
        return prettyGson.toJson(backup)
    }

    fun importBackupJson(json: String): Pair<Boolean, String> {
        return try {
            val parsed = gson.fromJson(json, AuraBrainBackup::class.java)
                ?: return false to "Invalid backup JSON format."
            prefs.edit()
                .putString(KEY_NOTES, gson.toJson(parsed.notes))
                .putString(KEY_TASKS, gson.toJson(parsed.tasks))
                .putString(KEY_MEMORIES, gson.toJson(parsed.memories))
                .putString(KEY_SKILLS, gson.toJson(parsed.skills))
                .putString(KEY_MACROS, gson.toJson(parsed.macros))
                .apply()
            true to "Restored ${parsed.memories.size} memories, ${parsed.tasks.size} tasks, ${parsed.notes.size} notes, ${parsed.skills.size} skills, and ${parsed.macros.size} macros."
        } catch (e: Exception) {
            false to "Import failed: ${e.message}"
        }
    }

    fun buildPromptContextSummary(): String {
        val mems = getMemories().take(20)
        val pendingTasks = getTasks().filter { !it.isDone }.take(10)
        val activeSkills = getSkills().filter { it.enabled }.take(8)
        val macros = getMacros().take(8)
        return buildString {
            if (mems.isNotEmpty()) {
                appendLine("USER LONG-TERM MEMORY:")
                mems.forEach { appendLine("- ${it.fact}") }
            }
            if (pendingTasks.isNotEmpty()) {
                appendLine("USER PENDING TASKS:")
                pendingTasks.forEach { appendLine("- ${it.title}") }
            }
            if (activeSkills.isNotEmpty()) {
                appendLine("ACTIVE CUSTOM SKILLS:")
                activeSkills.forEach { appendLine("- ${it.name}: ${it.instruction}") }
            }
            if (macros.isNotEmpty()) {
                appendLine("SAVED AUTOMATION MACROS:")
                macros.forEach { appendLine("- ${it.name}: ${it.goalPrompt}") }
            }
        }
    }
}
