package com.example.scheduler

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.db.AppDatabase
import com.example.data.db.RuleEntity
import com.example.data.db.ScheduleEntity
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*

class FirewallScheduleReceiver : BroadcastReceiver() {

    private val receiverScope = CoroutineScope(Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()

        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val prefs = FirewallPreferences(context)
                val repository = FirewallRepository(context, db, prefs)

                repository.log("ScheduleReceiver: Checking schedule rules...", "INFO", "Scheduler")
                evaluateSchedules(context, repository, prefs)

                // Schedule the next minute alarm if using AlarmManager
                if (prefs.useAlarmManager) {
                    scheduleNextAlarm(context)
                }
            } catch (e: Exception) {
                // Log failure
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun evaluateSchedules(
        context: Context,
        repository: FirewallRepository,
        prefs: FirewallPreferences
    ) {
        val calendar = Calendar.getInstance()
        val currentDay = calendar.get(Calendar.DAY_OF_WEEK)
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        val currentMinute = calendar.get(Calendar.MINUTE)

        val dayBit = getBitForCalendarDay(currentDay)
        val currentTimeInMins = currentHour * 60 + currentMinute

        val allRules = repository.getAllRulesFlow() // Flow, let's load current apps
        val apps = repository.getInstalledApps()
        val schedules = repository.getAllSchedules().filter { it.isActive }

        // Group schedules by package
        val schedulesByApp = schedules.groupBy { it.packageName }

        for (app in apps) {
            val appSchedules = schedulesByApp[app.packageName] ?: emptyList()

            // Find matching active schedules for this app today and right now
            val activeMatching = appSchedules.filter { s ->
                val dayMatches = (s.daysOfWeekBitMask and (1 shl dayBit)) != 0
                if (dayMatches) {
                    val startMins = s.startHour * 60 + s.startMinute
                    val endMins = s.endHour * 60 + s.endMinute
                    if (startMins <= endMins) {
                        currentTimeInMins in startMins..endMins
                    } else {
                        // Spans midnight
                        currentTimeInMins >= startMins || currentTimeInMins <= endMins
                    }
                } else {
                    false
                }
            }

            var targetIsBlocked = app.isBlocked

            if (activeMatching.isNotEmpty()) {
                // In case of overlap, find highest priority (smallest priority number, e.g. 1 is highest)
                // If priorities are equal, the newest one (highest ID) wins
                val winningSchedule = activeMatching.sortedWith(
                    compareBy<ScheduleEntity> { it.priority }.thenByDescending { it.id }
                ).first()

                val ruleMatchesAllow = winningSchedule.ruleType == "ALLOW"
                targetIsBlocked = !ruleMatchesAllow // if ALLOW -> NOT blocked. if DENY -> IS blocked.
            } else {
                // Outside schedules, apply the default out-of-schedule rule preference
                when (prefs.schedulerDefaultMode) {
                    "ALLOW" -> {
                        targetIsBlocked = false
                    }
                    "DENY" -> {
                        targetIsBlocked = true
                    }
                    "ORIGINAL" -> {
                        // Revert to main app rule: Permanent block, always deny, etc.
                        targetIsBlocked = app.isPermanentBlock || app.isAlwaysDeny
                    }
                }
            }

            // Only update and notify if state actually changed
            if (app.isBlocked != targetIsBlocked) {
                val dbRule = repository.getRuleByPackage(app.packageName) ?: RuleEntity(
                    packageName = app.packageName,
                    uid = app.uid,
                    appName = app.appName
                )
                repository.saveRule(dbRule.copy(isBlocked = targetIsBlocked))

                // Optionally trigger notifications
                if (prefs.showScheduleStatusNotification) {
                    sendScheduleNotification(context, app.appName, targetIsBlocked)
                }

                repository.log(
                    "Schedule state change for ${app.appName}: blocked=$targetIsBlocked",
                    "INFO",
                    "Scheduler"
                )
            }
        }
    }

    private fun getBitForCalendarDay(calendarDay: Int): Int {
        return when (calendarDay) {
            Calendar.SATURDAY -> 0
            Calendar.SUNDAY -> 1
            Calendar.MONDAY -> 2
            Calendar.TUESDAY -> 3
            Calendar.WEDNESDAY -> 4
            Calendar.THURSDAY -> 5
            Calendar.FRIDAY -> 6
            else -> 0
        }
    }

    private fun sendScheduleNotification(context: Context, appName: String, isBlocked: Boolean) {
        val channelId = "fireshield_schedule_channel"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "تغییرات زمانبندی فایروال",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }

        val statusStr = if (isBlocked) "قطع شد ❌" else "وصل شد ✅"
        val notification = NotificationCompat.Builder(context, channelId)
            .setContentTitle("تغییر دسترسی برنامه‌ریزی شده")
            .setContentText("دسترسی اینترنت برنامه «$appName» طبق زمانبندی $statusStr.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(appName.hashCode(), notification)
    }

    companion object {
        fun scheduleNextAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, FirewallScheduleReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val calendar = Calendar.getInstance().apply {
                timeInMillis = System.currentTimeMillis()
                add(Calendar.MINUTE, 1)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val info = AlarmManager.AlarmClockInfo(calendar.timeInMillis, pendingIntent)
                alarmManager.setAlarmClock(info, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, calendar.timeInMillis, pendingIntent)
            }
        }
    }
}
