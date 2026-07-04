package com.example.data.preferences

import android.content.Context
import android.content.SharedPreferences

class FirewallPreferences(context: Context) {
    val prefs: SharedPreferences = context.getSharedPreferences("fireshield_settings", Context.MODE_PRIVATE)

    var isFirewallActive: Boolean
        get() = prefs.getBoolean("is_firewall_active", false)
        set(value) = prefs.edit().putBoolean("is_firewall_active", value).apply()

    var firewallMode: String
        get() = prefs.getString("firewall_mode", "AUTO") ?: "AUTO" // AUTO, VPN_ONLY, ROOT_ONLY
        set(value) = prefs.edit().putString("firewall_mode", value).apply()

    var dialogTimeoutSeconds: Int
        get() = prefs.getInt("dialog_timeout_seconds", 10) // 3, 5, 10, 15, or -1 (infinite)
        set(value) = prefs.edit().putInt("dialog_timeout_seconds", value).apply()

    var dialogPosition: String
        get() = prefs.getString("dialog_position", "CENTER") ?: "CENTER" // CENTER, TOP, BOTTOM
        set(value) = prefs.edit().putString("dialog_position", value).apply()

    var allowColor: Int
        get() = prefs.getInt("allow_color", 0xFF4CAF50.toInt())
        set(value) = prefs.edit().putInt("allow_color", value).apply()

    var denyColor: Int
        get() = prefs.getInt("deny_color", 0xFFF44336.toInt())
        set(value) = prefs.edit().putInt("deny_color", value).apply()

    var isSoundEnabled: Boolean
        get() = prefs.getBoolean("is_sound_enabled", true)
        set(value) = prefs.edit().putBoolean("is_sound_enabled", value).apply()

    var soundType: String
        get() = prefs.getString("sound_type", "DEFAULT") ?: "DEFAULT" // DEFAULT, BEEP, BELL, ALERT, SILENT
        set(value) = prefs.edit().putString("sound_type", value).apply()

    var isVibrationEnabled: Boolean
        get() = prefs.getBoolean("is_vibration_enabled", true)
        set(value) = prefs.edit().putBoolean("is_vibration_enabled", value).apply()

    var vibrationIntensity: String
        get() = prefs.getString("vibration_intensity", "MEDIUM") ?: "MEDIUM" // WEAK, MEDIUM, STRONG
        set(value) = prefs.edit().putString("vibration_intensity", value).apply()

    var vibrationPattern: String
        get() = prefs.getString("vibration_pattern", "SIMPLE") ?: "SIMPLE" // SIMPLE, DOUBLE, TRIPLE
        set(value) = prefs.edit().putString("vibration_pattern", value).apply()

    var isSmartModeEnabled: Boolean
        get() = prefs.getBoolean("is_smart_mode_enabled", true)
        set(value) = prefs.edit().putBoolean("is_smart_mode_enabled", value).apply()

    var dialogAnimation: String
        get() = prefs.getString("dialog_animation", "SCALE") ?: "SCALE" // FADE, SLIDE, SCALE, BOUNCE
        set(value) = prefs.edit().putString("dialog_animation", value).apply()

    // Scheduler Default Out-Of-Bounds Mode
    var schedulerDefaultMode: String
        get() = prefs.getString("scheduler_default_mode", "ORIGINAL") ?: "ORIGINAL" // ALLOW, DENY, ORIGINAL
        set(value) = prefs.edit().putString("scheduler_default_mode", value).apply()

    var useAlarmManager: Boolean
        get() = prefs.getBoolean("use_alarm_manager", true)
        set(value) = prefs.edit().putBoolean("use_alarm_manager", value).apply()

    var showScheduleStatusNotification: Boolean
        get() = prefs.getBoolean("show_schedule_status_notification", true)
        set(value) = prefs.edit().putBoolean("show_schedule_status_notification", value).apply()

    var autoBackupEnabled: Boolean
        get() = prefs.getBoolean("auto_backup_enabled", true)
        set(value) = prefs.edit().putBoolean("auto_backup_enabled", value).apply()

    var lastBackupTimestamp: Long
        get() = prefs.getLong("last_backup_timestamp", 0L)
        set(value) = prefs.edit().putLong("last_backup_timestamp", value).apply()

    var currentTheme: String
        get() = prefs.getString("current_theme", "SYSTEM") ?: "SYSTEM" // SYSTEM, DARK, LIGHT, GLASS, FROSTED
        set(value) = prefs.edit().putString("current_theme", value).apply()

    var currentLanguage: String
        get() = prefs.getString("current_language", "FA") ?: "FA" // FA, EN
        set(value) = prefs.edit().putString("current_language", value).apply()

    var lastStatsResetTime: Long
        get() = prefs.getLong("last_stats_reset_time", System.currentTimeMillis())
        set(value) = prefs.edit().putLong("last_stats_reset_time", value).apply()

    // For smart alert mode throttling: tracking alerts count and silent start
    var smartModeSilenceUntil: Long
        get() = prefs.getLong("smart_mode_silence_until", 0L)
        set(value) = prefs.edit().putLong("smart_mode_silence_until", value).apply()

    var soundVolume: Float
        get() = prefs.getFloat("sound_volume", 0.1f)
        set(value) = prefs.edit().putFloat("sound_volume", value).apply()

    var dialogTemplateStyle: String
        get() = prefs.getString("dialog_template_style", "CLASSIC") ?: "CLASSIC" // CLASSIC, CAPSULE, NEON, BOTTOM_SHEET
        set(value) = prefs.edit().putString("dialog_template_style", value).apply()
}
