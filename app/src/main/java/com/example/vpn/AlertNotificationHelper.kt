package com.example.vpn

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.data.preferences.FirewallPreferences

object AlertNotificationHelper {

    private var currentRingtone: android.media.Ringtone? = null
    private var currentVibrator: Vibrator? = null

    fun triggerSoundAndVibration(context: Context, preferences: FirewallPreferences, isTest: Boolean = false) {
        // Stop any existing sound/vibration first
        stopSoundAndVibration(context)

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        // Respect Do Not Disturb (DND) mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val dndFilter = notificationManager.currentInterruptionFilter
            if (dndFilter == NotificationManager.INTERRUPTION_FILTER_NONE || 
                dndFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS ||
                dndFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY) {
                // If silent/no alerts, respect and skip sounds/vibrations
                if (preferences.soundType == "SILENT" || dndFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                    return
                }
            }
        }

        // 1. Play Sound
        if (preferences.isSoundEnabled && preferences.soundType != "SILENT") {
            try {
                val uri = when (preferences.soundType) {
                    "BEEP" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    "BELL" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    "ALERT" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                }
                val r = RingtoneManager.getRingtone(context, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    r.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    r.volume = preferences.soundVolume
                }
                r.play()
                currentRingtone = r
            } catch (e: Exception) {
                // Fallback
            }
        }

        // 2. Play Vibration
        if (preferences.isVibrationEnabled) {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vibratorManager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            currentVibrator = vibrator

            if (vibrator.hasVibrator()) {
                val pattern = when (preferences.vibrationPattern) {
                    "DOUBLE" -> longArrayOf(0, 150, 100, 150)
                    "TRIPLE" -> longArrayOf(0, 150, 100, 150, 100, 150)
                    else -> longArrayOf(0, 250) // SIMPLE
                }

                val amplitudeMultiplier = when (preferences.vibrationIntensity) {
                    "WEAK" -> 64
                    "STRONG" -> 255
                    else -> 128 // MEDIUM
                }

                val repeatIndex = if (isTest) 0 else -1

                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        if (pattern.size == 2 && !isTest) {
                            vibrator.vibrate(VibrationEffect.createOneShot(pattern[1], amplitudeMultiplier))
                        } else {
                            val amplitudes = IntArray(pattern.size) { index ->
                                if (index % 2 == 0) 0 else amplitudeMultiplier
                            }
                            vibrator.vibrate(VibrationEffect.createWaveform(pattern, amplitudes, repeatIndex))
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        vibrator.vibrate(pattern, repeatIndex)
                    }
                } catch (e: Exception) {
                    // Fallback
                }
            }
        }
    }

    fun stopSoundAndVibration(context: Context) {
        try {
            currentRingtone?.let {
                if (it.isPlaying) {
                    it.stop()
                }
            }
            currentRingtone = null
        } catch (e: Exception) {
            // Ignore
        }

        try {
            currentVibrator?.cancel()
            currentVibrator = null
        } catch (e: Exception) {
            // Ignore
        }
    }

    fun showConnectionAlertNotification(
        context: Context,
        packageName: String,
        appName: String,
        uid: Int,
        preferences: FirewallPreferences
    ) {
        val dialogIntent = Intent(context, ConnectionRequestActivity::class.java).apply {
            putExtra("package_name", packageName)
            putExtra("app_name", appName)
            putExtra("uid", uid)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }

        val hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            android.provider.Settings.canDrawOverlays(context)
        } else {
            true
        }

        val isRootMode = preferences.firewallMode == "ROOT_ONLY" || com.example.domain.RootChecker.isDeviceRooted()

        if (isRootMode || hasOverlayPermission) {
            // Since we have the overlay permission, or are in Root mode, starting the background activity is officially exempt
            // from background launch restrictions on Android 10+. We will try to show it immediately.
            try {
                context.startActivity(dialogIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (!isRootMode) {
            // ALWAYS show the high-priority heads-up notification as a fallback/complementary mechanism.
            // If the direct startActivity call succeeds, the ConnectionRequestActivity will immediately
            // dismiss/cancel this notification during its onCreate or onNewIntent, creating a seamless overlay experience.
            // If the OS background restrictions or custom ROM skin blocks the direct activity start,
            // this high-priority notification will pop up on the screen and allow the user to click or respond.
            showFallbackNotification(context, dialogIntent, appName, uid)
        }
    }

    private fun showFallbackNotification(context: Context, dialogIntent: Intent, appName: String, uid: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "fireshield_alert_channel"
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                channelId,
                "درخواست‌های اتصال فایروال (FireShield Alerts)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "نمایش هشدار برای برنامه‌های بدون قانون مشخص"
                enableLights(true)
                enableVibration(false) // Disable channel-level vibration to avoid duplicate/overlapping patterns
                setSound(null, null)    // Disable channel-level sound to avoid overlapping with custom ringtone player
            }
            notificationManager.createNotificationChannel(channel)
        }

        val notificationId = 3000 + uid
        val dialogPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            dialogIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // For better user action feedback, we add quick action buttons inside the notification
        // so they don't even have to open the activity if they are busy!
        val allowIntent = Intent(context, ConnectionDecisionReceiver::class.java).apply {
            action = "com.example.vpn.ACTION_ALLOW"
            putExtra("package_name", dialogIntent.getStringExtra("package_name"))
            putExtra("app_name", appName)
            putExtra("uid", uid)
            putExtra("notification_id", notificationId)
        }
        val allowPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 2,
            allowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val denyIntent = Intent(context, ConnectionDecisionReceiver::class.java).apply {
            action = "com.example.vpn.ACTION_DENY"
            putExtra("package_name", dialogIntent.getStringExtra("package_name"))
            putExtra("app_name", appName)
            putExtra("uid", uid)
            putExtra("notification_id", notificationId)
        }
        val denyPendingIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 3,
            denyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = androidx.core.app.NotificationCompat.Builder(context, channelId)
            .setContentTitle("تلاش برای اتصال به اینترنت: $appName")
            .setContentText("این برنامه قانونی ندارد. برای تعیین قانون کلیک کنید.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_CALL)
            .setFullScreenIntent(dialogPendingIntent, true)
            .setContentIntent(dialogPendingIntent)
            .setAutoCancel(true)
            .setSound(null) // Disable default notification sound to avoid overlapping
            .setDefaults(0) // Disable default lights/sounds/vibration
            .addAction(android.R.drawable.ic_menu_add, "اجازه دادن", allowPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "مسدود کردن", denyPendingIntent)
            .build()

        notificationManager.notify(notificationId, notification)
    }
}
