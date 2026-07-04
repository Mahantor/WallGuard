package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.net.Uri
import android.util.Log
import com.example.data.db.*
import com.example.data.preferences.FirewallPreferences
import com.example.domain.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.*

class FirewallRepository(
    private val context: Context,
    private val database: AppDatabase,
    private val preferences: FirewallPreferences
) {
    private val ruleDao = database.ruleDao()
    private val scheduleDao = database.scheduleDao()
    private val trafficDao = database.trafficDao()
    private val statsDao = database.statsDao()
    private val logDao = database.logDao()
    private val packageManager: PackageManager = context.packageManager

    // Speed tracking cache
    private val lastRxBytes = mutableMapOf<Int, Long>()
    private val lastTxBytes = mutableMapOf<Int, Long>()
    private val lastSpeedTime = mutableMapOf<Int, Long>()

    // Local cached in-memory traffic map to batch DB writes every 30 minutes
    private val trafficCache = mutableMapOf<Int, Pair<Long, Long>>() // uid -> (rx, tx)
    private var lastDbWriteTime = System.currentTimeMillis()

    init {
        // Record repository initialization in logs
        CoroutineScope(Dispatchers.IO).launch {
            log("FirewallRepository initialized.", "INFO", "FirewallRepo")
        }
    }

    suspend fun log(message: String, level: String = "INFO", tag: String = "Firewall") {
        withContext(Dispatchers.IO) {
            val logEntity = LogEntity(level = level, tag = tag, message = message)
            logDao.insertLog(logEntity)
            Log.d(tag, "[$level] $message")

            // Append to offline log file as requested
            try {
                val logFile = File(context.filesDir, "fireshield_offline.log")
                val timeStamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                logFile.appendText("[$timeStamp] [$level] [$tag] $message\n")
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    fun getRecentLogs(): Flow<List<LogEntity>> = logDao.getRecentLogsFlow()

    suspend fun clearLogs() {
        withContext(Dispatchers.IO) {
            logDao.clearLogs()
            try {
                val logFile = File(context.filesDir, "fireshield_offline.log")
                if (logFile.exists()) logFile.delete()
            } catch (e: Exception) {}
            log("Logs cleared by user", "INFO", "Debugger")
        }
    }

    suspend fun getInstalledApps(): List<AppInfo> = withContext(Dispatchers.IO) {
        val todayStr = getTodayString()
        val appList = mutableListOf<AppInfo>()
        val packages = try {
            packageManager.getInstalledApplications(0)
        } catch (e: Exception) {
            packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        }
        val now = System.currentTimeMillis()

        // Query rules directly from DB
        val dbRules = ruleDao.getAllRulesDirect().associateBy { it.packageName }
        
        // Query today's traffic for all apps in a single query
        val dbTrafficMap = trafficDao.getTrafficForDayDirect(todayStr).associateBy { it.uid }

        for (app in packages) {
            // Only process non-system apps or system apps that have launchers (or filter appropriately)
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val appName = app.loadLabel(packageManager).toString()
            val packageName = app.packageName
            val uid = app.uid

            val dbRule = dbRules[packageName]

            // Calculate live speed
            val currentRx = TrafficStats.getUidRxBytes(uid)
            val currentTx = TrafficStats.getUidTxBytes(uid)

            val prevRx = lastRxBytes[uid] ?: currentRx
            val prevTx = lastTxBytes[uid] ?: currentTx
            val prevTime = lastSpeedTime[uid] ?: (now - 1000)

            val rxDiff = if (currentRx >= prevRx) currentRx - prevRx else 0L
            val txDiff = if (currentTx >= prevTx) currentTx - prevTx else 0L
            val timeDiff = (now - prevTime).coerceAtLeast(100L) // prevent division by zero

            val rxSpeed = (rxDiff * 1000) / timeDiff
            val txSpeed = (txDiff * 1000) / timeDiff

            lastRxBytes[uid] = currentRx
            lastTxBytes[uid] = currentTx
            lastSpeedTime[uid] = now

            // Update local memory cache of traffic consumption
            updateTrafficCache(uid, rxDiff, txDiff)

            // Get traffic consumption from database/cache
            val dbTraffic = dbTrafficMap[uid]
            val cacheTraffic = trafficCache[uid] ?: Pair(0L, 0L)
            val todayRx = (dbTraffic?.rxBytes ?: 0L) + cacheTraffic.first
            val todayTx = (dbTraffic?.txBytes ?: 0L) + cacheTraffic.second
            val todayTotal = todayRx + todayTx

            val installTime = try {
                packageManager.getPackageInfo(packageName, 0).firstInstallTime
            } catch (e: Exception) {
                0L
            }

            val appInfo = AppInfo(
                packageName = packageName,
                uid = uid,
                appName = appName,
                isSystemApp = isSystem,
                isBlocked = dbRule?.isBlocked ?: false,
                isPermanentBlock = dbRule?.isPermanentBlock ?: false,
                networkType = dbRule?.networkType ?: "ALL",
                volumeLimitBytes = dbRule?.volumeLimitBytes ?: 0L,
                isAlwaysAllow = dbRule?.isAlwaysAllow ?: false,
                isAlwaysDeny = dbRule?.isAlwaysDeny ?: false,
                rxSpeed = rxSpeed,
                txSpeed = txSpeed,
                todayRxBytes = todayRx,
                todayTxBytes = todayTx,
                todayTotalBytes = todayTotal,
                hasConfiguredRule = dbRule != null,
                firstInstallTime = installTime,
                isWifiBlocked = dbRule?.isWifiBlocked ?: false,
                isSim1Blocked = dbRule?.isSim1Blocked ?: false,
                isSim2Blocked = dbRule?.isSim2Blocked ?: false
            )
            appList.add(appInfo)
        }

        // Flush cache to DB if 30 minutes elapsed
        if (now - lastDbWriteTime > 30 * 60 * 1000) {
            flushTrafficCacheToDatabase()
        }

        appList
    }

    suspend fun getLightweightApps(): List<LightAppInfo> = withContext(Dispatchers.IO) {
        val appList = mutableListOf<LightAppInfo>()
        val packages = try {
            packageManager.getInstalledApplications(0)
        } catch (e: Exception) {
            emptyList()
        }
        for (app in packages) {
            val appName = app.loadLabel(packageManager).toString()
            appList.add(LightAppInfo(app.packageName, app.uid, appName))
        }
        appList
    }

    private fun updateTrafficCache(uid: Int, rx: Long, tx: Long) {
        val existing = trafficCache[uid] ?: Pair(0L, 0L)
        trafficCache[uid] = Pair(existing.first + rx, existing.second + tx)
    }

    suspend fun flushTrafficCacheToDatabase() = withContext(Dispatchers.IO) {
        val todayStr = getTodayString()
        log("Flushing traffic cache to database...", "INFO", "TrafficService")
        for ((uid, value) in trafficCache) {
            if (value.first == 0L && value.second == 0L) continue
            val existing = trafficDao.getTrafficForAppAndDay(uid, todayStr)
            val appInfo = getAppNameByUid(uid)
            val packageName = appInfo?.second ?: "unknown.package"

            val newRx = (existing?.rxBytes ?: 0L) + value.first
            val newTx = (existing?.txBytes ?: 0L) + value.second
            val newTotal = newRx + newTx

            val entity = TrafficEntity(
                id = existing?.id ?: 0,
                uid = uid,
                packageName = packageName,
                date = todayStr,
                rxBytes = newRx,
                txBytes = newTx,
                totalBytes = newTotal
            )
            trafficDao.insertOrUpdateTraffic(entity)

            // Check if application has reached its traffic limit
            val rule = ruleDao.getRuleByPackage(packageName)
            if (rule != null && rule.volumeLimitBytes > 0 && newTotal >= rule.volumeLimitBytes) {
                // Block app
                if (!rule.isBlocked) {
                    ruleDao.insertOrUpdateRule(rule.copy(isBlocked = true))
                    log("App $packageName reached traffic limit of ${rule.volumeLimitBytes} bytes. Blocking app.", "WARNING", "Firewall")
                    insertStat(packageName, appInfo?.first ?: "App", "AUTO_BLOCKED_VOLUME")
                }
            }
        }
        trafficCache.clear()
        lastDbWriteTime = System.currentTimeMillis()
    }

    fun getAppNameByUid(uid: Int): Pair<String, String>? {
        val packages = packageManager.getPackagesForUid(uid) ?: return null
        for (pkg in packages) {
            try {
                val appInfo = packageManager.getApplicationInfo(pkg, 0)
                val label = packageManager.getApplicationLabel(appInfo).toString()
                return Pair(label, pkg)
            } catch (e: Exception) {}
        }
        return null
    }

    fun getTodayString(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    fun getTodayTrafficFlow(): Flow<List<TrafficEntity>> {
        return trafficDao.getTrafficForDayFlow(getTodayString())
    }

    fun getTrafficHistoryForApp(packageName: String): Flow<List<TrafficEntity>> {
        return trafficDao.getTrafficHistoryForAppFlow(packageName)
    }

    suspend fun getTrafficAll(): List<TrafficEntity> = withContext(Dispatchers.IO) {
        trafficDao.getAllTraffic()
    }

    suspend fun pruneOldTraffic() = withContext(Dispatchers.IO) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -45)
        val limitDateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.time)
        trafficDao.pruneTraffic(limitDateStr)
        log("Pruned traffic older than $limitDateStr", "INFO", "DatabasePruner")
    }

    // Rules logic
    fun getAllRulesFlow(): Flow<List<RuleEntity>> = ruleDao.getAllRules()

    suspend fun getRuleByPackage(packageName: String): RuleEntity? = withContext(Dispatchers.IO) {
        ruleDao.getRuleByPackage(packageName)
    }

    suspend fun saveRule(rule: RuleEntity) = withContext(Dispatchers.IO) {
        ruleDao.insertOrUpdateRule(rule)
        log("Rule updated for ${rule.packageName}: blocked=${rule.isBlocked}, permanentBlock=${rule.isPermanentBlock}, net=${rule.networkType}", "INFO", "FirewallConfig")
    }

    suspend fun deleteRule(packageName: String) = withContext(Dispatchers.IO) {
        ruleDao.deleteRule(packageName)
        log("Rule deleted for $packageName", "INFO", "FirewallConfig")
    }

    // Statistics logic
    fun getRecentStats(): Flow<List<StatsEntity>> = statsDao.getRecentStatsFlow()

    suspend fun insertStat(packageName: String, appName: String, eventType: String) = withContext(Dispatchers.IO) {
        statsDao.insertStat(StatsEntity(packageName = packageName, appName = appName, eventType = eventType))
    }

    suspend fun clearStats() = withContext(Dispatchers.IO) {
        statsDao.clearStats()
        preferences.lastStatsResetTime = System.currentTimeMillis()
        log("Stats cleared by user", "INFO", "StatsService")
    }

    // Schedule logic
    fun getSchedulesForPackage(packageName: String): Flow<List<ScheduleEntity>> {
        return scheduleDao.getSchedulesForPackageFlow(packageName)
    }

    suspend fun getSchedulesForPackageList(packageName: String): List<ScheduleEntity> = withContext(Dispatchers.IO) {
        scheduleDao.getSchedulesForPackage(packageName)
    }

    suspend fun getAllSchedules(): List<ScheduleEntity> = withContext(Dispatchers.IO) {
        scheduleDao.getAllSchedules()
    }

    suspend fun insertSchedule(schedule: ScheduleEntity) = withContext(Dispatchers.IO) {
        scheduleDao.insertSchedule(schedule)
        log("Schedule added for ${schedule.packageName}", "INFO", "Scheduler")
    }

    suspend fun deleteSchedule(id: Int) = withContext(Dispatchers.IO) {
        scheduleDao.deleteSchedule(id)
        log("Schedule deleted: id=$id", "INFO", "Scheduler")
    }

    suspend fun updateSchedule(schedule: ScheduleEntity) = withContext(Dispatchers.IO) {
        scheduleDao.updateSchedule(schedule)
        log("Schedule updated: id=${schedule.id}", "INFO", "Scheduler")
    }

    // Diagnostics (Internet Speed Test)
    suspend fun runPingTest(): SpeedTestResult = withContext(Dispatchers.IO) {
        log("Starting internet speed/ping test...", "INFO", "NetworkDiagnostics")
        val pingG = pingHost("google.com")
        val pingCF = pingHost("1.1.1.1")
        val pingGDNS = pingHost("8.8.8.8")

        val successfulCount = listOf(pingG.isSuccessful, pingCF.isSuccessful, pingGDNS.isSuccessful).count { it }

        val status = when {
            !preferences.isFirewallActive && preferences.firewallMode == "VPN_ONLY" -> NetworkStatus.FIREWALL_ERROR
            successfulCount == 3 -> NetworkStatus.CONNECTED
            successfulCount >= 1 -> NetworkStatus.UNSTABLE
            else -> NetworkStatus.DISCONNECTED
        }

        log("Ping test completed: status=$status, avgResponse=${(pingG.responseTimeMs + pingCF.responseTimeMs + pingGDNS.responseTimeMs)/3}ms", "INFO", "NetworkDiagnostics")
        SpeedTestResult(status, pingG, pingCF, pingGDNS)
    }

    private fun pingHost(host: String): PingResult {
        val start = System.currentTimeMillis()
        var success = false
        try {
            val address = InetAddress.getByName(host)
            success = address.isReachable(2000)
        } catch (e: Exception) {
            success = false
        }
        val duration = System.currentTimeMillis() - start
        return PingResult(host, success, if (success) duration else 2000L)
    }

    // Export/Import app rule
    suspend fun exportAppRule(packageName: String): String? = withContext(Dispatchers.IO) {
        try {
            val rule = ruleDao.getRuleByPackage(packageName) ?: RuleEntity(packageName = packageName, uid = 0, appName = "")
            val schedules = scheduleDao.getSchedulesForPackage(packageName)

            val jsonObject = JSONObject().apply {
                put("packageName", rule.packageName)
                put("uid", rule.uid)
                put("appName", rule.appName)
                put("isBlocked", rule.isBlocked)
                put("isPermanentBlock", rule.isPermanentBlock)
                put("networkType", rule.networkType)
                put("volumeLimitBytes", rule.volumeLimitBytes)
                put("isAlwaysAllow", rule.isAlwaysAllow)
                put("isAlwaysDeny", rule.isAlwaysDeny)
                put("isWifiBlocked", rule.isWifiBlocked)
                put("isSim1Blocked", rule.isSim1Blocked)
                put("isSim2Blocked", rule.isSim2Blocked)

                val schedArr = JSONArray()
                for (s in schedules) {
                    val sj = JSONObject().apply {
                        put("startHour", s.startHour)
                        put("startMinute", s.startMinute)
                        put("endHour", s.endHour)
                        put("endMinute", s.endMinute)
                        put("ruleType", s.ruleType)
                        put("daysOfWeekBitMask", s.daysOfWeekBitMask)
                        put("priority", s.priority)
                        put("isActive", s.isActive)
                    }
                    schedArr.put(sj)
                }
                put("schedules", schedArr)
            }

            val timestamp = System.currentTimeMillis()
            val fileName = "rule_${packageName}_$timestamp.json"
            val file = File(context.cacheDir, fileName)
            file.writeText(jsonObject.toString(4))

            log("Exported rules for $packageName to $fileName", "INFO", "BackupExport")
            file.absolutePath
        } catch (e: Exception) {
            log("Failed to export rule for $packageName: ${e.message}", "ERROR", "BackupExport")
            null
        }
    }

    suspend fun previewImportRule(uri: Uri): RuleEntity? = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            contentResolver.openInputStream(uri)?.use { inputStream ->
                val reader = BufferedReader(InputStreamReader(inputStream))
                val jsonStr = reader.readText()
                val json = JSONObject(jsonStr)

                RuleEntity(
                    packageName = json.getString("packageName"),
                    uid = json.getInt("uid"),
                    appName = json.getString("appName"),
                    isBlocked = json.optBoolean("isBlocked", false),
                    isPermanentBlock = json.optBoolean("isPermanentBlock", false),
                    networkType = json.optString("networkType", "ALL"),
                    volumeLimitBytes = json.optLong("volumeLimitBytes", 0L),
                    isAlwaysAllow = json.optBoolean("isAlwaysAllow", false),
                    isAlwaysDeny = json.optBoolean("isAlwaysDeny", false),
                    isWifiBlocked = json.optBoolean("isWifiBlocked", false),
                    isSim1Blocked = json.optBoolean("isSim1Blocked", false),
                    isSim2Blocked = json.optBoolean("isSim2Blocked", false)
                )
            }
        } catch (e: Exception) {
            log("Failed to preview imported rule: ${e.message}", "ERROR", "BackupExport")
            null
        }
    }

    suspend fun importAppRule(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            contentResolver.openInputStream(uri)?.use { inputStream ->
                val reader = BufferedReader(InputStreamReader(inputStream))
                val jsonStr = reader.readText()
                val json = JSONObject(jsonStr)

                val packageName = json.getString("packageName")
                val uid = json.getInt("uid")
                val appName = json.getString("appName")

                val rule = RuleEntity(
                    packageName = packageName,
                    uid = uid,
                    appName = appName,
                    isBlocked = json.optBoolean("isBlocked", false),
                    isPermanentBlock = json.optBoolean("isPermanentBlock", false),
                    networkType = json.optString("networkType", "ALL"),
                    volumeLimitBytes = json.optLong("volumeLimitBytes", 0L),
                    isAlwaysAllow = json.optBoolean("isAlwaysAllow", false),
                    isAlwaysDeny = json.optBoolean("isAlwaysDeny", false),
                    isWifiBlocked = json.optBoolean("isWifiBlocked", false),
                    isSim1Blocked = json.optBoolean("isSim1Blocked", false),
                    isSim2Blocked = json.optBoolean("isSim2Blocked", false)
                )

                ruleDao.insertOrUpdateRule(rule)

                // Import schedules
                val schedulesArray = json.optJSONArray("schedules")
                if (schedulesArray != null) {
                    for (i in 0 until schedulesArray.length()) {
                        val sJson = schedulesArray.getJSONObject(i)
                        val schedule = ScheduleEntity(
                            uid = uid,
                            packageName = packageName,
                            startHour = sJson.getInt("startHour"),
                            startMinute = sJson.getInt("startMinute"),
                            endHour = sJson.getInt("endHour"),
                            endMinute = sJson.getInt("endMinute"),
                            ruleType = sJson.getString("ruleType"),
                            daysOfWeekBitMask = sJson.getInt("daysOfWeekBitMask"),
                            priority = sJson.getInt("priority"),
                            isActive = sJson.optBoolean("isActive", true)
                        )
                        scheduleDao.insertSchedule(schedule)
                    }
                }
                log("Successfully imported rule and schedules for $packageName", "INFO", "BackupExport")
                return@use true
            } ?: false
        } catch (e: Exception) {
            log("Failed to import rule: ${e.message}", "ERROR", "BackupExport")
            false
        }
    }

    // Full Backup & Restore
    suspend fun createFullBackup(): String? = withContext(Dispatchers.IO) {
        try {
            val rules = ruleDao.getAllRulesDirect()
            val schedules = scheduleDao.getAllSchedules()

            val rulesArr = JSONArray()
            for (r in rules) {
                rulesArr.put(JSONObject().apply {
                    put("packageName", r.packageName)
                    put("uid", r.uid)
                    put("appName", r.appName)
                    put("isBlocked", r.isBlocked)
                    put("isPermanentBlock", r.isPermanentBlock)
                    put("networkType", r.networkType)
                    put("volumeLimitBytes", r.volumeLimitBytes)
                    put("isAlwaysAllow", r.isAlwaysAllow)
                    put("isAlwaysDeny", r.isAlwaysDeny)
                    put("isWifiBlocked", r.isWifiBlocked)
                    put("isSim1Blocked", r.isSim1Blocked)
                    put("isSim2Blocked", r.isSim2Blocked)
                })
            }

            val schedulesArr = JSONArray()
            for (s in schedules) {
                schedulesArr.put(JSONObject().apply {
                    put("packageName", s.packageName)
                    put("uid", s.uid)
                    put("startHour", s.startHour)
                    put("startMinute", s.startMinute)
                    put("endHour", s.endHour)
                    put("endMinute", s.endMinute)
                    put("ruleType", s.ruleType)
                    put("daysOfWeekBitMask", s.daysOfWeekBitMask)
                    put("priority", s.priority)
                    put("isActive", s.isActive)
                })
            }

            val backupJson = JSONObject().apply {
                put("version", "1.0")
                put("timestamp", System.currentTimeMillis())
                val dataObj = JSONObject().apply {
                    put("rules", rulesArr)
                    put("schedules", schedulesArr)
                    put("isFirewallActive", preferences.isFirewallActive)
                    put("firewallMode", preferences.firewallMode)
                    put("schedulerDefaultMode", preferences.schedulerDefaultMode)
                    put("useAlarmManager", preferences.useAlarmManager)
                }
                put("data", dataObj)
            }

            val backupDir = File(context.filesDir, "FirewallBackups")
            if (!backupDir.exists()) backupDir.mkdirs()

            val timestampStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupFile = File(backupDir, "backup_$timestampStr.json")
            backupFile.writeText(backupJson.toString(4))

            preferences.lastBackupTimestamp = System.currentTimeMillis()
            log("Full system backup created successfully at ${backupFile.name}", "INFO", "BackupExport")
            backupFile.absolutePath
        } catch (e: Exception) {
            log("Full backup failed: ${e.message}", "ERROR", "BackupExport")
            null
        }
    }

    suspend fun restoreFullBackup(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            contentResolver.openInputStream(uri)?.use { inputStream ->
                val reader = BufferedReader(InputStreamReader(inputStream))
                val jsonStr = reader.readText()
                val json = JSONObject(jsonStr)

                val version = json.getString("version")
                val data = json.getJSONObject("data")

                val rulesArr = data.getJSONArray("rules")
                for (i in 0 until rulesArr.length()) {
                    val r = rulesArr.getJSONObject(i)
                    val rule = RuleEntity(
                        packageName = r.getString("packageName"),
                        uid = r.getInt("uid"),
                        appName = r.getString("appName"),
                        isBlocked = r.optBoolean("isBlocked", false),
                        isPermanentBlock = r.optBoolean("isPermanentBlock", false),
                        networkType = r.optString("networkType", "ALL"),
                        volumeLimitBytes = r.optLong("volumeLimitBytes", 0L),
                        isAlwaysAllow = r.optBoolean("isAlwaysAllow", false),
                        isAlwaysDeny = r.optBoolean("isAlwaysDeny", false),
                        isWifiBlocked = r.optBoolean("isWifiBlocked", false),
                        isSim1Blocked = r.optBoolean("isSim1Blocked", false),
                        isSim2Blocked = r.optBoolean("isSim2Blocked", false)
                    )
                    ruleDao.insertOrUpdateRule(rule)
                }

                val schedulesArr = data.getJSONArray("schedules")
                for (i in 0 until schedulesArr.length()) {
                    val s = schedulesArr.getJSONObject(i)
                    val schedule = ScheduleEntity(
                        uid = s.getInt("uid"),
                        packageName = s.getString("packageName"),
                        startHour = s.getInt("startHour"),
                        startMinute = s.getInt("startMinute"),
                        endHour = s.getInt("endHour"),
                        endMinute = s.getInt("endMinute"),
                        ruleType = s.getString("ruleType"),
                        daysOfWeekBitMask = s.getInt("daysOfWeekBitMask"),
                        priority = s.getInt("priority"),
                        isActive = s.optBoolean("isActive", true)
                    )
                    scheduleDao.insertSchedule(schedule)
                }

                preferences.isFirewallActive = data.optBoolean("isFirewallActive", false)
                preferences.firewallMode = data.optString("firewallMode", "AUTO")
                preferences.schedulerDefaultMode = data.optString("schedulerDefaultMode", "ORIGINAL")
                preferences.useAlarmManager = data.optBoolean("useAlarmManager", true)

                log("Full system backup restored successfully. Imported ${rulesArr.length()} rules and ${schedulesArr.length()} schedules.", "INFO", "BackupExport")
                return@use true
            } ?: false
        } catch (e: Exception) {
            log("Restore backup failed: ${e.message}", "ERROR", "BackupExport")
            false
        }
    }

    fun getBackupFiles(): List<File> {
        val backupDir = File(context.filesDir, "FirewallBackups")
        if (!backupDir.exists()) return emptyList()
        return backupDir.listFiles()?.filter { it.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }
}
