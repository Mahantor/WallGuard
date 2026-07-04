package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rules")
    fun getAllRules(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules")
    suspend fun getAllRulesDirect(): List<RuleEntity>

    @Query("SELECT * FROM rules WHERE packageName = :packageName")
    suspend fun getRuleByPackage(packageName: String): RuleEntity?

    @Query("SELECT * FROM rules WHERE uid = :uid")
    suspend fun getRuleByUid(uid: Int): RuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateRule(rule: RuleEntity)

    @Update
    suspend fun updateRule(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE packageName = :packageName")
    suspend fun deleteRule(packageName: String)
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules WHERE packageName = :packageName ORDER BY priority ASC")
    fun getSchedulesForPackageFlow(packageName: String): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules WHERE packageName = :packageName ORDER BY priority ASC")
    suspend fun getSchedulesForPackage(packageName: String): List<ScheduleEntity>

    @Query("SELECT * FROM schedules")
    suspend fun getAllSchedules(): List<ScheduleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedule(schedule: ScheduleEntity)

    @Update
    suspend fun updateSchedule(schedule: ScheduleEntity)

    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun deleteSchedule(id: Int)
}

@Dao
interface TrafficDao {
    @Query("SELECT * FROM traffic WHERE date = :date ORDER BY totalBytes DESC")
    fun getTrafficForDayFlow(date: String): Flow<List<TrafficEntity>>

    @Query("SELECT * FROM traffic WHERE date = :date")
    suspend fun getTrafficForDayDirect(date: String): List<TrafficEntity>

    @Query("SELECT * FROM traffic WHERE uid = :uid AND date = :date")
    suspend fun getTrafficForAppAndDay(uid: Int, date: String): TrafficEntity?

    @Query("SELECT * FROM traffic WHERE packageName = :packageName ORDER BY date DESC LIMIT 45")
    fun getTrafficHistoryForAppFlow(packageName: String): Flow<List<TrafficEntity>>

    @Query("SELECT * FROM traffic ORDER BY date DESC")
    suspend fun getAllTraffic(): List<TrafficEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateTraffic(traffic: TrafficEntity)

    @Query("DELETE FROM traffic WHERE date < :expirationDate")
    suspend fun pruneTraffic(expirationDate: String)
}

@Dao
interface StatsDao {
    @Query("SELECT * FROM stats ORDER BY timestamp DESC LIMIT 500")
    fun getRecentStatsFlow(): Flow<List<StatsEntity>>

    @Query("SELECT * FROM stats")
    suspend fun getAllStats(): List<StatsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStat(stat: StatsEntity)

    @Query("DELETE FROM stats")
    suspend fun clearStats()
}

@Dao
interface LogDao {
    @Query("SELECT * FROM logs ORDER BY timestamp DESC LIMIT 500")
    fun getRecentLogsFlow(): Flow<List<LogEntity>>

    @Query("SELECT * FROM logs")
    suspend fun getAllLogs(): List<LogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: LogEntity)

    @Query("DELETE FROM logs")
    suspend fun clearLogs()
}
