package com.auraos.tahir.config

import java.util.concurrent.atomic.AtomicInteger

/**
 * Thread-safe Multi-Gemini API Key Pool with automatic failover rotation on HTTP 429/403 rate limits.
 * Accepts the primary key plus comma- or newline-separated backup keys configured in Control Center.
 */
object GeminiKeyPool {

    private val cursor = AtomicInteger(0)

    fun allKeys(settings: AuraSettings): List<String> {
        val list = mutableListOf<String>()
        val primary = settings.apiKey.trim()
        if (primary.isNotEmpty()) {
            list.add(primary)
        }
        settings.backupApiKeys
            .split(",", "\n", ";", " ")
            .map { it.trim() }
            .filter { it.length >= 20 && !list.contains(it) }
            .forEach { list.add(it) }
        return list
    }

    fun keyCount(settings: AuraSettings): Int = allKeys(settings).size

    fun activeKey(settings: AuraSettings): String {
        val keys = allKeys(settings)
        if (keys.isEmpty()) return ""
        val idx = (cursor.get() and 0x7FFFFFFF) % keys.size
        return keys[idx]
    }

    /**
     * Rotates to the next available Gemini API key when the current key hits quota (429) or auth error (403).
     * Returns the next key if a different key exists, or null if no alternate key is configured.
     */
    fun rotateOnError(settings: AuraSettings, failedKey: String): String? {
        val keys = allKeys(settings)
        if (keys.size <= 1) return null
        val nextIdx = (cursor.incrementAndGet() and 0x7FFFFFFF) % keys.size
        val candidate = keys[nextIdx]
        return if (candidate == failedKey && keys.size > 1) {
            keys[(nextIdx + 1) % keys.size]
        } else {
            candidate
        }
    }
}
