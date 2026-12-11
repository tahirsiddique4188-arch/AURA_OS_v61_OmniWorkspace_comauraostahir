package com.auraos.tahir.swarm

enum class SwarmTaskStatus {
    QUEUED,
    PLANNING,
    EXECUTING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class SwarmStepLog(
    val stepNumber: Int,
    val action: String,
    val detail: String,
    val succeeded: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SwarmTaskState(
    val taskId: String,
    val goal: String,
    val status: SwarmTaskStatus = SwarmTaskStatus.QUEUED,
    val activeSubAgent: String = "Master Gemini",
    val steps: List<SwarmStepLog> = emptyList(),
    val finalSummary: String = ""
)

data class SwarmAgentProfile(
    val id: String,
    val name: String,
    val role: String,
    val badge: String,
    val sampleGoal: String
)

object SwarmAgentRegistry {
    val ALL_AGENTS = listOf(
        SwarmAgentProfile("ui_navigator", "UI Navigator", "Screen & App Control", "Active", "Open WhatsApp and scroll recent chats"),
        SwarmAgentProfile("comms_agent", "Comms Agent", "Calls, SMS & Replies", "Ready", "Check unread notifications and summarize"),
        SwarmAgentProfile("pc_commander", "PC Commander", "Windows & PowerShell", "Firebase", "Open Chrome on my Windows PC"),
        SwarmAgentProfile("vision_sense", "Vision Sense", "Screen & Camera OCR", "Ready", "Read what is currently on my screen"),
        SwarmAgentProfile("web_research", "Web Research", "Live Search & Synthesis", "Ready", "Search latest AI news and summarize"),
        SwarmAgentProfile("file_media", "File & Media", "Files, Notes & Player", "Ready", "Play my favorite relaxing music"),
        SwarmAgentProfile("scheduler", "Scheduler & Alarms", "Reminders & Calendar", "Ready", "Set an alarm for 7:00 AM tomorrow"),
        SwarmAgentProfile("system_guard", "System Guardian", "Wi-Fi, DND & Battery", "Ready", "Check battery level and toggle Wi-Fi")
    )

    fun resolveAgentId(goalOrAction: String, isPcMode: Boolean = false): String {
        val text = goalOrAction.lowercase()
        return when {
            isPcMode || text.contains("pc") || text.contains("laptop") || text.contains("windows") || text.contains("powershell") -> "pc_commander"
            text.contains("whatsapp") || text.contains("sms") || text.contains("call") || text.contains("message") || text.contains("reply") || text.contains("mail") -> "comms_agent"
            text.contains("camera") || text.contains("vision") || text.contains("read screen") || text.contains("ocr") || text.contains("look") -> "vision_sense"
            text.contains("search") || text.contains("google") || text.contains("web") || text.contains("youtube") || text.contains("browse") -> "web_research"
            text.contains("alarm") || text.contains("timer") || text.contains("remind") || text.contains("calendar") || text.contains("schedule") -> "scheduler"
            text.contains("wifi") || text.contains("bluetooth") || text.contains("flashlight") || text.contains("torch") || text.contains("dnd") || text.contains("battery") || text.contains("brightness") -> "system_guard"
            text.contains("file") || text.contains("note") || text.contains("music") || text.contains("song") || text.contains("play") || text.contains("pdf") -> "file_media"
            else -> "ui_navigator"
        }
    }
}
