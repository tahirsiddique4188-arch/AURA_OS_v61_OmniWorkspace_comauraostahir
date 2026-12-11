package com.auraos.tahir.system

import android.app.usage.UsageStatsManager
import android.content.Context
import com.auraos.tahir.config.AuraSettings
import java.util.Calendar

data class WellnessSnapshot(
    val todayScreenMinutes: Long,
    val continuousSessionMinutes: Long,
    val isLateNight: Boolean,
    val currentHour: Int,
    val needsBreak: Boolean,
    val advisoryMessage: String
)

/**
 * Proactive Wellness & Screen-Time Guardian (v5.0).
 * Tracks daily screen usage via UsageStatsManager + continuous session duration + late-night hours
 * so AURA can proactively care for the user's health and lock the screen on request.
 */
object WellnessGuardian {

    @Volatile
    private var sessionStartMs: Long = System.currentTimeMillis()

    @Volatile
    private var lastAlertMs: Long = 0L

    fun markSessionStart() {
        sessionStartMs = System.currentTimeMillis()
    }

    fun getTodayScreenTimeMinutes(context: Context): Long {
        return runCatching {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0L
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            val end = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
            val totalMs = stats.sumOf { it.totalTimeInForeground }
            totalMs / 60_000L
        }.getOrDefault(0L)
    }

    fun inspect(context: Context, settings: AuraSettings): WellnessSnapshot {
        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val isLateNight = (hour == 23 && minute >= 30) || hour in 0..4
        val todayMin = getTodayScreenTimeMinutes(context)
        val sessionMin = ((System.currentTimeMillis() - sessionStartMs) / 60_000L).coerceAtLeast(0L)
        val limit = settings.wellnessLimitMinutes.coerceAtLeast(20).toLong()

        val needsBreak = isLateNight || sessionMin >= limit || todayMin >= (limit * 4)
        val advisory = when {
            isLateNight -> "It is late night (${hour}:${minute.toString().padStart(2, '0')}). Recommend resting your eyes and locking the phone."
            sessionMin >= limit -> "Continuous session reached ${sessionMin} minutes (limit: ${limit}m). Suggest a 5-minute eye and water break."
            todayMin >= (limit * 4) -> "Today's total screen time is ${todayMin} minutes. Encourage taking a healthy break."
            else -> "Wellness looks healthy: ${sessionMin}m current session, ${todayMin}m today."
        }
        return WellnessSnapshot(
            todayScreenMinutes = todayMin,
            continuousSessionMinutes = sessionMin,
            isLateNight = isLateNight,
            currentHour = hour,
            needsBreak = needsBreak,
            advisoryMessage = advisory
        )
    }

    fun shouldEmitProactiveAlert(context: Context, settings: AuraSettings): WellnessSnapshot? {
        if (!settings.wellnessGuardianEnabled) return null
        val now = System.currentTimeMillis()
        // At most one proactive wellness alert every 35 minutes
        if (now - lastAlertMs < 35 * 60_000L) return null
        val snap = inspect(context, settings)
        if (snap.needsBreak) {
            lastAlertMs = now
            return snap
        }
        return null
    }
}
