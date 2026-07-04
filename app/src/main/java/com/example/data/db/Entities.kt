package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val packageName: String,
    val uid: Int,
    val appName: String,
    val isBlocked: Boolean = false, // temporary disconnect switch
    val isPermanentBlock: Boolean = false, // high-priority always block
    val networkType: String = "ALL", // ALL, WIFI_ONLY, MOBILE_ONLY, BLOCK_ROAMING
    val volumeLimitBytes: Long = 0L, // 0 means no limit
    val isAlwaysAllow: Boolean = false, // Whitelist
    val isAlwaysDeny: Boolean = false, // Blacklist
    val lastKnownSpeedRx: Long = 0L,
    val lastKnownSpeedTx: Long = 0L,
    val isWifiBlocked: Boolean = false,
    val isSim1Blocked: Boolean = false,
    val isSim2Blocked: Boolean = false
)

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val uid: Int,
    val packageName: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val ruleType: String, // ALLOW, DENY
    val daysOfWeekBitMask: Int, // 0 to 127 (bit 0 = Sat, bit 1 = Sun, ..., bit 6 = Fri)
    val priority: Int, // 1 to 10 (1 is highest)
    val isActive: Boolean = true
)

@Entity(tableName = "traffic")
data class TrafficEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val uid: Int,
    val packageName: String,
    val date: String, // "yyyy-MM-dd"
    val rxBytes: Long,
    val txBytes: Long,
    val totalBytes: Long
)

@Entity(tableName = "stats")
data class StatsEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val packageName: String,
    val appName: String,
    val eventType: String, // DIALOG_SHOW, BLOCKED_BY_USER, ALLOWED_BY_USER, AUTO_BLOCKED_VOLUME, SCHEDULE_TOGGLE
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "logs")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val level: String, // INFO, WARNING, ERROR
    val tag: String,
    val message: String
)
