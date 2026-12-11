package com.auraos.tahir.system

import android.Manifest
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class PermissionCategory {
    CORE_AUTONOMOUS,
    SYSTEM_PRIVILEGED,
    COMMUNICATION_SENSORS
}

data class PermissionItemStatus(
    val id: String,
    val title: String,
    val description: String,
    val category: PermissionCategory,
    val isGranted: Boolean,
    val isSpecialSetting: Boolean,
    val runtimePermissions: List<String> = emptyList()
)

object PermissionManager {

    fun getAllRuntimePermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CALENDAR,
            Manifest.permission.WRITE_CALENDAR,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            list.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
            list.add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
            list.add(Manifest.permission.READ_MEDIA_IMAGES)
            list.add(Manifest.permission.READ_MEDIA_VIDEO)
            list.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            list.add(Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                list.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        return list.distinct().toTypedArray()
    }

    fun inspectAll(context: Context): List<PermissionItemStatus> {
        val items = mutableListOf<PermissionItemStatus>()

        // 1. Core Autonomous Permissions
        items.add(
            PermissionItemStatus(
                id = "accessibility",
                title = "Accessibility Autonomous Engine",
                description = "Required for hands-free screen reading, tapping, typing, swiping, and multi-app control.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = isAccessibilityEnabled(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "microphone",
                title = "Live Voice Microphone",
                description = "Streams real-time 16kHz audio directly to the Gemini Live Brain.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.RECORD_AUDIO)
            )
        )
        items.add(
            PermissionItemStatus(
                id = "overlay",
                title = "Display Over Other Apps",
                description = "Shows the floating AURA OS status orb while controlling other apps.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = Settings.canDrawOverlays(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "install_packages",
                title = "Allow Install Unknown Apps (OTA Updates)",
                description = "Allows AURA OS to install signed app updates directly in 1 tap.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = canInstallUnknownApps(context),
                isSpecialSetting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            )
        )
        items.add(
            PermissionItemStatus(
                id = "battery",
                title = "Unrestricted Background Power",
                description = "Prevents Android from killing Live Voice or Swarm Agents in background.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = isIgnoringBatteryOptimizations(context),
                isSpecialSetting = true
            )
        )

        // 2. System Privileged Permissions
        items.add(
            PermissionItemStatus(
                id = "default_assistant",
                title = "Default Digital Assistant",
                description = "Sets AURA OS as your system-wide default voice assistant.",
                category = PermissionCategory.CORE_AUTONOMOUS,
                isGranted = isDefaultAssistant(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "all_files",
                title = "All Files Storage Access",
                description = "Allows Swarm Agents to read, organize, and create files across phone storage.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = hasAllFilesAccess(context),
                isSpecialSetting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                runtimePermissions = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else emptyList()
            )
        )
        items.add(
            PermissionItemStatus(
                id = "notifications_listener",
                title = "Notification Sense Access",
                description = "Lets AURA read incoming messages, OTPs, and alerts in real time.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = isNotificationListenerEnabled(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "write_settings",
                title = "Modify System Settings",
                description = "Controls screen brightness, timeout, and system toggles directly.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = Settings.System.canWrite(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "dnd",
                title = "Do Not Disturb Control",
                description = "Switches ringer, silent mode, and DND profiles hands-free.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = isDndGranted(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "usage_stats",
                title = "App Usage & Context Access",
                description = "Detects active foreground apps and device workflow context.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = hasUsageStatsPermission(context),
                isSpecialSetting = true
            )
        )
        items.add(
            PermissionItemStatus(
                id = "exact_alarm",
                title = "Exact Alarms & Timers",
                description = "Enables precise scheduled autonomous triggers and reminders.",
                category = PermissionCategory.SYSTEM_PRIVILEGED,
                isGranted = hasExactAlarmPermission(context),
                isSpecialSetting = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            )
        )

        // 3. Communications & Sensors
        items.add(
            PermissionItemStatus(
                id = "post_notifications",
                title = "Post Notifications",
                description = "Required on Android 13-15 for live session & Swarm status notifications.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    hasPermission(context, Manifest.permission.POST_NOTIFICATIONS),
                isSpecialSetting = false,
                runtimePermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    listOf(Manifest.permission.POST_NOTIFICATIONS)
                } else emptyList()
            )
        )
        items.add(
            PermissionItemStatus(
                id = "camera",
                title = "Camera & Flashlight",
                description = "Powers live visual understanding and hardware torch control.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.CAMERA),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.CAMERA)
            )
        )
        items.add(
            PermissionItemStatus(
                id = "phone",
                title = "Phone Calls & Call State",
                description = "Places calls directly and monitors active call state hands-free.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.CALL_PHONE) &&
                    hasPermission(context, Manifest.permission.READ_PHONE_STATE),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
            )
        )
        items.add(
            PermissionItemStatus(
                id = "contacts",
                title = "Contacts Access",
                description = "Resolves names to phone numbers for calls, SMS, and messaging apps.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.READ_CONTACTS),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
            )
        )
        items.add(
            PermissionItemStatus(
                id = "sms",
                title = "SMS Send & Read",
                description = "Sends text messages and reads SMS directly without UI steps.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.SEND_SMS) &&
                    hasPermission(context, Manifest.permission.READ_SMS),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS)
            )
        )
        items.add(
            PermissionItemStatus(
                id = "location",
                title = "Precise Location",
                description = "Provides local weather, navigation, and nearby place context.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION),
                isSpecialSetting = false,
                runtimePermissions = listOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        )
        items.add(
            PermissionItemStatus(
                id = "calendar",
                title = "Calendar Events",
                description = "Reads and schedules appointments directly on your device calendar.",
                category = PermissionCategory.COMMUNICATION_SENSORS,
                isGranted = hasPermission(context, Manifest.permission.READ_CALENDAR),
                isSpecialSetting = false,
                runtimePermissions = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            items.add(
                PermissionItemStatus(
                    id = "bluetooth",
                    title = "Bluetooth Devices",
                    description = "Detects and manages connected wireless headsets and audio routing.",
                    category = PermissionCategory.COMMUNICATION_SENSORS,
                    isGranted = hasPermission(context, Manifest.permission.BLUETOOTH_CONNECT),
                    isSpecialSetting = false,
                    runtimePermissions = listOf(Manifest.permission.BLUETOOTH_CONNECT)
                )
            )
        }
        return items
    }

    fun openSpecialPermissionSettings(context: Context, permissionId: String) {
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intent = when (permissionId) {
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)
            "all_files" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            }
            "notifications_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "write_settings" -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)
            "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "usage_stats" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            "install_packages" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            }
            "battery" -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri)
            "default_assistant" -> Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)
            "exact_alarm" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkgUri)
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
            }
            else -> Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun openAppInfoForRestrictedSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun hasPermission(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        if (AuraAccessibilityService.isRunning()) return true
        val expected = ComponentName(context, AuraAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        if (AuraNotificationListener.isConnected) return true
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ).orEmpty()
        return enabled.contains(context.packageName)
    }

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDndGranted(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return nm.isNotificationPolicyAccessGranted
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasExactAlarmPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            am.canScheduleExactAlarms()
        } else true
    }

    fun isDefaultAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java)
            if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                return rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
            }
        }
        val assistant = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
        return assistant.contains(context.packageName)
    }
}
