package com.auraos.tahir.swarm

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import com.auraos.tahir.system.AuraAccessibilityService
import com.auraos.tahir.system.AuraNotificationListener
import com.auraos.tahir.system.PermissionManager
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Universal, zero-hardcode OS primitive executor.
 * Every app launch, UI interaction, file operation, or system control is resolved dynamically at runtime.
 */
class DeviceActionExecutor(private val context: Context) {

    fun getDeviceTelemetryJson(): String {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1

        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val mediaVol = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: -1
        val maxMediaVol = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15

        val obj = JsonObject().apply {
            addProperty("time", SimpleDateFormat("yyyy-MM-dd HH:mm:ss EEEE", Locale.US).format(Date()))
            addProperty("batteryPercent", batteryPct)
            addProperty("mediaVolume", "$mediaVol/$maxMediaVol")
            addProperty("accessibilityReady", AuraAccessibilityService.isRunning())
            addProperty("foregroundPackage", AuraAccessibilityService.currentPackageName)
            addProperty("notificationSenseReady", AuraNotificationListener.isConnected)
            addProperty("recentNotificationCount", AuraNotificationListener.getRecent(10).size)
        }
        return obj.toString()
    }

    fun listInstalledApps(query: String = ""): String {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
        val q = query.trim().lowercase(Locale.US)
        val arr = JsonArray()
        apps.map { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            val pkg = ri.activityInfo.packageName
            label to pkg
        }.distinctBy { it.second }
            .filter { (label, pkg) ->
                q.isEmpty() || label.lowercase(Locale.US).contains(q) || pkg.lowercase(Locale.US).contains(q)
            }
            .sortedBy { it.first }
            .take(40)
            .forEach { (label, pkg) ->
                arr.add(JsonObject().apply {
                    addProperty("name", label)
                    addProperty("package", pkg)
                })
            }
        return arr.toString()
    }

    fun openAppDynamic(appQuery: String): Pair<Boolean, String> {
        val pm = context.packageManager
        // 1. Direct package match
        pm.getLaunchIntentForPackage(appQuery.trim())?.let { direct ->
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(direct)
            return true to "Launched package $appQuery"
        }

        // 2. Dynamic fuzzy match across all launchable apps on the device
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val q = appQuery.trim().lowercase(Locale.US)
        val candidates = pm.queryIntentActivities(mainIntent, 0).map { ri ->
            val label = ri.loadLabel(pm)?.toString().orEmpty()
            val pkg = ri.activityInfo.packageName
            Triple(label, pkg, label.lowercase(Locale.US))
        }

        val best = candidates.firstOrNull { it.third == q }
            ?: candidates.firstOrNull { it.third.startsWith(q) }
            ?: candidates.firstOrNull { it.third.contains(q) || it.second.lowercase(Locale.US).contains(q) }

        if (best != null) {
            val launch = pm.getLaunchIntentForPackage(best.second)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
                return true to "Opened ${best.first} (${best.second})"
            }
        }
        return false to "No installed app matched '$appQuery'"
    }

    fun openUrl(url: String): Pair<Boolean, String> {
        return try {
            val normalized = if (url.startsWith("http://") || url.startsWith("https://") || url.contains("://")) {
                url
            } else {
                "https://$url"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Opened URI: $normalized"
        } catch (e: Exception) {
            false to "Failed to open URL: ${e.message}"
        }
    }

    suspend fun observeScreen(): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility Autonomous Engine is not enabled in Settings."
        return true to svc.dumpUiTreeJson()
    }

    suspend fun captureScreenVisionBase64(): String? {
        val svc = AuraAccessibilityService.instance ?: return null
        return svc.captureScreenJpegBase64()
    }

    suspend fun waitForUiSettle(actionStartMs: Long, minWaitMs: Long = 220L, maxWaitMs: Long = 800L) {
        val svc = AuraAccessibilityService.instance ?: return
        svc.waitForUiSettle(actionStartMs, minWaitMs, maxWaitMs)
    }

    suspend fun tapNode(nodeId: Int): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        val ok = svc.tapNodeById(nodeId)
        return ok to if (ok) "Tapped node #$nodeId" else "Could not tap node #$nodeId"
    }

    suspend fun tapText(query: String): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        return svc.tapByText(query)
    }

    suspend fun tapPoint(x: Float, y: Float): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        val ok = svc.tapCoordinates(x, y)
        return ok to if (ok) "Tapped ($x, $y)" else "Tap failed at ($x, $y)"
    }

    suspend fun typeIntoScreen(text: String, nodeId: Int?, pressEnter: Boolean = false): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        val ok = svc.typeText(text, nodeId, pressEnter)
        return ok to if (ok) {
            if (pressEnter) "Typed text and submitted" else "Typed text into screen"
        } else "Failed to type text (no editable field focused)"
    }

    suspend fun swipeDirection(direction: String): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        val dm = context.resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val ok = when (direction.uppercase(Locale.US)) {
            "UP", "SCROLL_DOWN" -> svc.swipe(w * 0.5f, h * 0.78f, w * 0.5f, h * 0.25f)
            "DOWN", "SCROLL_UP" -> svc.swipe(w * 0.5f, h * 0.25f, w * 0.5f, h * 0.78f)
            "LEFT" -> svc.swipe(w * 0.85f, h * 0.5f, w * 0.15f, h * 0.5f)
            "RIGHT" -> svc.swipe(w * 0.15f, h * 0.5f, w * 0.85f, h * 0.5f)
            else -> svc.swipe(w * 0.5f, h * 0.75f, w * 0.5f, h * 0.25f)
        }
        return ok to if (ok) "Swiped $direction" else "Swipe failed"
    }

    fun globalAction(action: String): Pair<Boolean, String> {
        val svc = AuraAccessibilityService.instance
            ?: return false to "Accessibility service not active."
        val ok = svc.performSystemGlobalAction(action)
        return ok to if (ok) "Executed global action $action" else "Global action $action failed"
    }

    fun searchContacts(query: String): Pair<Boolean, String> {
        if (!PermissionManager.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
            return false to "Contacts permission not granted."
        }
        val results = JsonArray()
        val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
        val args = arrayOf("%${query.trim()}%")

        context.contentResolver.query(uri, projection, selection, args, null)?.use { cursor ->
            while (cursor.moveToNext() && results.size() < 15) {
                val name = cursor.getString(0).orEmpty()
                val num = cursor.getString(1).orEmpty()
                results.add(JsonObject().apply {
                    addProperty("name", name)
                    addProperty("number", num)
                })
            }
        }
        return true to results.toString()
    }

    fun makePhoneCall(phoneNumber: String): Pair<Boolean, String> {
        val clean = phoneNumber.trim()
        if (clean.isEmpty()) return false to "Empty phone number."
        val hasCallPerm = PermissionManager.hasPermission(context, Manifest.permission.CALL_PHONE)
        val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
        return try {
            val intent = Intent(action, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to if (hasCallPerm) "Calling $clean" else "Opened dialer for $clean"
        } catch (e: Exception) {
            false to "Call failed: ${e.message}"
        }
    }

    fun sendSms(phoneNumber: String, message: String): Pair<Boolean, String> {
        if (!PermissionManager.hasPermission(context, Manifest.permission.SEND_SMS)) {
            return false to "SEND_SMS permission not granted."
        }
        return try {
            val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(SmsManager::class.java)
            } else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = smsManager.divideMessage(message)
            smsManager.sendMultipartTextMessage(phoneNumber.trim(), null, parts, null, null)
            true to "SMS sent to $phoneNumber"
        } catch (e: Exception) {
            false to "SMS failed: ${e.message}"
        }
    }

    fun controlSystem(setting: String, value: String): Pair<Boolean, String> {
        return try {
            when (setting.lowercase(Locale.US)) {
                "flashlight", "torch" -> {
                    val cam = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                    val id = cam.cameraIdList.firstOrNull() ?: return false to "No camera flash found"
                    val on = value.equals("on", true) || value.equals("true", true) || value == "1"
                    cam.setTorchMode(id, on)
                    true to "Flashlight turned ${if (on) "ON" else "OFF"}"
                }
                "volume" -> {
                    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                    val pct = value.toIntOrNull()?.coerceIn(0, 100) ?: 50
                    val target = (max * pct) / 100
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                    true to "Media volume set to $pct%"
                }
                "brightness" -> {
                    if (!Settings.System.canWrite(context)) {
                        return false to "Modify System Settings permission required for brightness."
                    }
                    val pct = value.toIntOrNull()?.coerceIn(5, 100) ?: 50
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                    Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, (pct * 255) / 100)
                    true to "Screen brightness set to $pct%"
                }
                "dnd" -> {
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (!nm.isNotificationPolicyAccessGranted) {
                        return false to "Do Not Disturb access not granted."
                    }
                    val on = value.equals("on", true) || value.equals("true", true)
                    nm.setInterruptionFilter(
                        if (on) NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        else NotificationManager.INTERRUPTION_FILTER_ALL
                    )
                    true to "Do Not Disturb ${if (on) "enabled" else "disabled"}"
                }
                "wifi_panel" -> {
                    val intent = Intent(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI
                        else Settings.ACTION_WIFI_SETTINGS
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(intent)
                    true to "Opened Wi-Fi settings panel"
                }
                "bluetooth_panel" -> {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true to "Opened Bluetooth settings"
                }
                else -> false to "Unknown system setting '$setting'"
            }
        } catch (e: Exception) {
            false to "System control error: ${e.message}"
        }
    }

    fun setAlarmOrTimer(type: String, hour: Int, minute: Int, seconds: Int, label: String): Pair<Boolean, String> {
        return try {
            val intent = if (type.equals("timer", true)) {
                Intent(AlarmClock.ACTION_SET_TIMER).apply {
                    putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "AURA Timer" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                }
            } else {
                Intent(AlarmClock.ACTION_SET_ALARM).apply {
                    putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                    putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                    putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "AURA Alarm" })
                    putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                }
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true to "Scheduled $type ($label)"
        } catch (e: Exception) {
            false to "Alarm/Timer failed: ${e.message}"
        }
    }

    fun readNotificationsJson(): Pair<Boolean, String> {
        if (!PermissionManager.isNotificationListenerEnabled(context)) {
            return false to "Notification Sense permission not enabled."
        }
        val arr = JsonArray()
        AuraNotificationListener.getRecent(15).forEach { n ->
            arr.add(JsonObject().apply {
                addProperty("package", n.packageName)
                addProperty("title", n.title)
                addProperty("text", n.text)
            })
        }
        return true to arr.toString()
    }

    suspend fun manageFiles(action: String, relativePath: String, content: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            if (!PermissionManager.hasAllFilesAccess(context)) {
                return@withContext false to "All Files Storage Access permission is required."
            }
            try {
                val baseDir = Environment.getExternalStorageDirectory()
                val target = if (relativePath.isBlank()) baseDir else File(baseDir, relativePath.trimStart('/'))
                when (action.lowercase(Locale.US)) {
                    "list" -> {
                        val list = target.listFiles()?.take(40)?.map {
                            (if (it.isDirectory) "[DIR] " else "[FILE] ") + it.name
                        }.orEmpty()
                        true to list.joinToString("\n").ifEmpty { "Directory is empty." }
                    }
                    "read" -> {
                        if (!target.exists() || !target.isFile) return@withContext false to "File not found: ${target.path}"
                        true to target.readText().take(6000)
                    }
                    "write" -> {
                        target.parentFile?.mkdirs()
                        target.writeText(content)
                        true to "Wrote ${content.length} chars to ${target.path}"
                    }
                    else -> false to "Unknown file action: $action"
                }
            } catch (e: Exception) {
                false to "File operation error: ${e.message}"
            }
        }

    fun playMediaQuery(query: String): Pair<Boolean, String> {
        val q = query.trim()
        if (q.isEmpty()) return false to "Empty media query."
        return try {
            // Try direct Android MEDIA_PLAY_FROM_SEARCH (works with YouTube, YouTube Music, Spotify)
            val mediaIntent = Intent(android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(android.app.SearchManager.QUERY, q)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mediaIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mediaIntent)
                true to "Playing '$q' in media player"
            } else {
                val ytUrl = "https://www.youtube.com/results?search_query=" + Uri.encode(q)
                openUrl(ytUrl)
            }
        } catch (_: Exception) {
            val ytUrl = "https://www.youtube.com/results?search_query=" + Uri.encode(q)
            openUrl(ytUrl)
        }
    }

    fun openSystemSettingsSection(section: String): Pair<Boolean, String> {
        val action = when (section.lowercase(Locale.US).trim()) {
            "display", "brightness", "screen" -> Settings.ACTION_DISPLAY_SETTINGS
            "wifi", "wi-fi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "sound", "volume" -> Settings.ACTION_SOUND_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "apps", "applications" -> Settings.ACTION_APPLICATION_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "Opened $section settings"
        } catch (e: Exception) {
            false to "Could not open $section settings: ${e.message}"
        }
    }

    fun replyToNotification(query: String, message: String): Pair<Boolean, String> {
        if (!PermissionManager.isNotificationListenerEnabled(context)) {
            return false to "Notification Sense permission is not enabled."
        }
        return AuraNotificationListener.replyToLatestNotification(context, query, message)
    }

    fun answerPhoneCall(): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return false to "Answering calls programmatically requires Android 8.0+."
        }
        if (!PermissionManager.hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)) {
            return false to "ANSWER_PHONE_CALLS permission not granted."
        }
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false to "Telecom service unavailable."
            @Suppress("DEPRECATION")
            tm.acceptRingingCall()
            true to "Answered incoming phone call."
        } catch (e: Exception) {
            false to "Could not answer call: ${e.message}"
        }
    }

    fun endPhoneCall(): Pair<Boolean, String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return false to "Ending calls programmatically requires Android 9.0+."
        }
        if (!PermissionManager.hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)) {
            return false to "ANSWER_PHONE_CALLS permission not granted."
        }
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return false to "Telecom service unavailable."
            @Suppress("DEPRECATION")
            val ended = tm.endCall()
            if (ended) true to "Ended active phone call." else false to "No active call to end."
        } catch (e: Exception) {
            false to "Could not end call: ${e.message}"
        }
    }

    fun triggerSosEmergency(contactName: String, contactNumber: String): Pair<Boolean, String> {
        val clean = contactNumber.trim()
        if (clean.isEmpty()) {
            return false to "No SOS Emergency Contact configured in Control Center."
        }
        val label = contactName.ifBlank { clean }
        val smsRes = sendSms(clean, "EMERGENCY SOS from AURA OS: Please reach out to me immediately.")
        val callRes = makePhoneCall(clean)
        return true to "SOS triggered for $label (${smsRes.second}; ${callRes.second})"
    }
}
