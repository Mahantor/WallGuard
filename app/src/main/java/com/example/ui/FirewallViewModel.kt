package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.db.RuleEntity
import com.example.data.db.ScheduleEntity
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import com.example.domain.*
import com.example.root.RootFirewallManager
import com.example.vpn.FirewallVpnService
import com.example.vpn.FirewallRootService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class FirewallViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    val preferences = FirewallPreferences(application)
    val repository = FirewallRepository(application, database, preferences)
    private val rootFirewallManager = RootFirewallManager(application, repository)

    // UI States
    private val _isFirewallActive = MutableStateFlow(preferences.isFirewallActive)
    val isFirewallActive: StateFlow<Boolean> = _isFirewallActive.asStateFlow()

    private val _currentLanguage = MutableStateFlow(preferences.currentLanguage)
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    private val _currentTheme = MutableStateFlow(preferences.currentTheme)
    val currentTheme: StateFlow<String> = _currentTheme.asStateFlow()

    private val _firewallMode = MutableStateFlow(preferences.firewallMode)
    val firewallMode: StateFlow<String> = _firewallMode.asStateFlow()

    private val _dialogTimeoutSeconds = MutableStateFlow(preferences.dialogTimeoutSeconds)
    val dialogTimeoutSeconds: StateFlow<Int> = _dialogTimeoutSeconds.asStateFlow()

    private val _dialogPosition = MutableStateFlow(preferences.dialogPosition)
    val dialogPosition: StateFlow<String> = _dialogPosition.asStateFlow()

    private val _dialogAnimation = MutableStateFlow(preferences.dialogAnimation)
    val dialogAnimation: StateFlow<String> = _dialogAnimation.asStateFlow()

    private val _isSoundEnabled = MutableStateFlow(preferences.isSoundEnabled)
    val isSoundEnabled: StateFlow<Boolean> = _isSoundEnabled.asStateFlow()

    private val _soundType = MutableStateFlow(preferences.soundType)
    val soundType: StateFlow<String> = _soundType.asStateFlow()

    private val _soundVolume = MutableStateFlow(preferences.soundVolume)
    val soundVolume: StateFlow<Float> = _soundVolume.asStateFlow()

    private val _isVibrationEnabled = MutableStateFlow(preferences.isVibrationEnabled)
    val isVibrationEnabled: StateFlow<Boolean> = _isVibrationEnabled.asStateFlow()

    private val _vibrationIntensity = MutableStateFlow(preferences.vibrationIntensity)
    val vibrationIntensity: StateFlow<String> = _vibrationIntensity.asStateFlow()

    private val _vibrationPattern = MutableStateFlow(preferences.vibrationPattern)
    val vibrationPattern: StateFlow<String> = _vibrationPattern.asStateFlow()

    private val _isSmartModeEnabled = MutableStateFlow(preferences.isSmartModeEnabled)
    val isSmartModeEnabled: StateFlow<Boolean> = _isSmartModeEnabled.asStateFlow()

    private val _dialogTemplateStyle = MutableStateFlow(preferences.dialogTemplateStyle)
    val dialogTemplateStyle: StateFlow<String> = _dialogTemplateStyle.asStateFlow()

    private val preferenceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "current_language" -> _currentLanguage.value = preferences.currentLanguage
            "current_theme" -> _currentTheme.value = preferences.currentTheme
            "firewall_mode" -> {
                _firewallMode.value = preferences.firewallMode
                if (_isFirewallActive.value) {
                    viewModelScope.launch {
                        stopFirewallServices()
                        startFirewallServices()
                    }
                }
            }
            "is_firewall_active" -> _isFirewallActive.value = preferences.isFirewallActive
            "dialog_timeout_seconds" -> _dialogTimeoutSeconds.value = preferences.dialogTimeoutSeconds
            "dialog_position" -> _dialogPosition.value = preferences.dialogPosition
            "dialog_animation" -> _dialogAnimation.value = preferences.dialogAnimation
            "is_sound_enabled" -> _isSoundEnabled.value = preferences.isSoundEnabled
            "sound_type" -> _soundType.value = preferences.soundType
            "sound_volume" -> _soundVolume.value = preferences.soundVolume
            "is_vibration_enabled" -> _isVibrationEnabled.value = preferences.isVibrationEnabled
            "vibration_intensity" -> _vibrationIntensity.value = preferences.vibrationIntensity
            "vibration_pattern" -> _vibrationPattern.value = preferences.vibrationPattern
            "is_smart_mode_enabled" -> _isSmartModeEnabled.value = preferences.isSmartModeEnabled
            "dialog_template_style" -> _dialogTemplateStyle.value = preferences.dialogTemplateStyle
        }
    }

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val installedApps: StateFlow<List<AppInfo>> = _installedApps.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortBy = MutableStateFlow("NAME") // NAME, USAGE, SPEED
    val sortBy: StateFlow<String> = _sortBy.asStateFlow()

    private val _showSystemApps = MutableStateFlow(true)
    val showSystemApps: StateFlow<Boolean> = _showSystemApps.asStateFlow()

    private val _showUserApps = MutableStateFlow(true)
    val showUserApps: StateFlow<Boolean> = _showUserApps.asStateFlow()

    private val _isSortAscending = MutableStateFlow(true)
    val isSortAscending: StateFlow<Boolean> = _isSortAscending.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Internet Test States
    private val _speedTestResult = MutableStateFlow<SpeedTestResult?>(null)
    val speedTestResult: StateFlow<SpeedTestResult?> = _speedTestResult.asStateFlow()

    private val _isTestingNetwork = MutableStateFlow(false)
    val isTestingNetwork: StateFlow<Boolean> = _isTestingNetwork.asStateFlow()

    // Log & Stats Flows (direct streams from Room)
    val debugLogs: StateFlow<List<com.example.data.db.LogEntity>> = repository.getRecentLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentStats: StateFlow<List<com.example.data.db.StatsEntity>> = repository.getRecentStats()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Backups list state
    private val _backupFiles = MutableStateFlow<List<File>>(emptyList())
    val backupFiles: StateFlow<List<File>> = _backupFiles.asStateFlow()

    init {
        preferences.prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
        // Load initial apps list
        refreshAppsList()

        // Periodically refresh application list every 1 second to update live speeds and data usage dynamically!
        viewModelScope.launch {
            while (true) {
                delay(1000)
                try {
                    val apps = repository.getInstalledApps()
                    _installedApps.value = apps
                } catch (e: Exception) {
                    // Ignore transient exceptions during list fetching
                }
            }
        }

        // Auto backup verification (once per day/week)
        viewModelScope.launch {
            verifyAutoBackup()
        }

        // Load backup list
        refreshBackupsList()
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortBy(sort: String) {
        _sortBy.value = sort
    }

    fun toggleShowSystemApps() {
        _showSystemApps.value = !_showSystemApps.value
    }

    fun toggleShowUserApps() {
        _showUserApps.value = !_showUserApps.value
    }

    fun toggleSortOrder() {
        _isSortAscending.value = !_isSortAscending.value
    }

    fun refreshAppsList() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val apps = repository.getInstalledApps()
                _installedApps.value = apps
            } catch (e: Exception) {
                repository.log("Failed to load apps: ${e.message}", "ERROR", "ViewModel")
            } finally {
                _isLoading.value = false
            }
        }
    }

    data class FilterParams(
        val query: String,
        val sort: String,
        val showSystem: Boolean,
        val showUser: Boolean,
        val isAsc: Boolean
    )

    private val filterParams = combine(
        _searchQuery,
        _sortBy,
        _showSystemApps,
        _showUserApps,
        _isSortAscending
    ) { query, sort, showSystem, showUser, isAsc ->
        FilterParams(query, sort, showSystem, showUser, isAsc)
    }

    // Filtered and Sorted Apps List for Dashboard
    val filteredApps: StateFlow<List<AppInfo>> = combine(
        _installedApps,
        filterParams
    ) { apps, params ->
        var filtered = if (params.query.isEmpty()) {
            apps
        } else {
            apps.filter { it.appName.contains(params.query, ignoreCase = true) || it.packageName.contains(params.query, ignoreCase = true) }
        }

        // Apply System vs User category filter (user can choose one or both)
        filtered = filtered.filter { app ->
            (app.isSystemApp && params.showSystem) || (!app.isSystemApp && params.showUser)
        }

        when (params.sort) {
            "USAGE" -> {
                if (params.isAsc) filtered.sortedBy { it.todayTotalBytes }
                else filtered.sortedByDescending { it.todayTotalBytes }
            }
            "SPEED" -> {
                if (params.isAsc) filtered.sortedBy { it.rxSpeed + it.txSpeed }
                else filtered.sortedByDescending { it.rxSpeed + it.txSpeed }
            }
            "INSTALL_DATE" -> {
                if (params.isAsc) filtered.sortedBy { it.firstInstallTime }
                else filtered.sortedByDescending { it.firstInstallTime }
            }
            else -> { // "NAME"
                if (params.isAsc) filtered.sortedBy { it.appName.lowercase() }
                else filtered.sortedByDescending { it.appName.lowercase() }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Toggle Firewall Master State
    fun toggleFirewall(enabled: Boolean) {
        viewModelScope.launch {
            preferences.isFirewallActive = enabled
            _isFirewallActive.value = enabled

            val mode = preferences.firewallMode
            repository.log("User toggled firewall to $enabled in $mode mode", "INFO", "FirewallController")

            if (enabled) {
                startFirewallServices()
            } else {
                stopFirewallServices()
            }
        }
    }

    private suspend fun startFirewallServices() {
        val context = getApplication<Application>().applicationContext
        val mode = preferences.firewallMode
        val isRooted = com.example.domain.RootChecker.isDeviceRooted()
        val useRoot = mode == "ROOT_ONLY" || (mode == "AUTO" && isRooted)

        if (useRoot) {
            // Stop VPN service to ensure no conflicts
            val stopVpnIntent = Intent(context, FirewallVpnService::class.java).apply {
                action = "STOP"
            }
            context.startService(stopVpnIntent)

            // Launch FirewallRootService
            val intent = Intent(context, FirewallRootService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } else {
            // Stop Root service
            val stopRootIntent = Intent(context, FirewallRootService::class.java).apply {
                action = "STOP"
            }
            context.startService(stopRootIntent)

            // Launch FirewallVpnService
            val intent = Intent(context, FirewallVpnService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private suspend fun stopFirewallServices() {
        val context = getApplication<Application>().applicationContext
        
        // Stop VPN service
        val vpnIntent = Intent(context, FirewallVpnService::class.java).apply {
            action = "STOP"
        }
        context.startService(vpnIntent)

        // Stop Root service
        val rootIntent = Intent(context, FirewallRootService::class.java).apply {
            action = "STOP"
        }
        context.startService(rootIntent)
    }

    // Toggle status of single application (Temporary block)
    fun toggleAppBlock(packageName: String, isBlocked: Boolean) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )

            val updatedRule = dbRule.copy(isBlocked = isBlocked)
            repository.saveRule(updatedRule)
            repository.insertStat(packageName, app.appName, if (isBlocked) "BLOCKED_BY_USER" else "ALLOWED_BY_USER")

            // Refresh lists
            refreshAppsList()

            // If firewall is active, re-apply the rules dynamically!
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    fun toggleAppWifiBlock(packageName: String, isWifiBlocked: Boolean) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )
            val updatedRule = dbRule.copy(isWifiBlocked = isWifiBlocked)
            repository.saveRule(updatedRule)
            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    fun toggleAppSim1Block(packageName: String, isSim1Blocked: Boolean) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )
            val updatedRule = dbRule.copy(isSim1Blocked = isSim1Blocked)
            repository.saveRule(updatedRule)
            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    fun toggleAppSim2Block(packageName: String, isSim2Blocked: Boolean) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )
            val updatedRule = dbRule.copy(isSim2Blocked = isSim2Blocked)
            repository.saveRule(updatedRule)
            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    fun toggleBulkBlock(blockType: String, blockAll: Boolean, targetApps: List<AppInfo>) {
        viewModelScope.launch {
            for (app in targetApps) {
                val dbRule = repository.getRuleByPackage(app.packageName) ?: RuleEntity(
                    packageName = app.packageName,
                    uid = app.uid,
                    appName = app.appName
                )
                val updatedRule = when (blockType) {
                    "WIFI" -> dbRule.copy(isWifiBlocked = blockAll)
                    "SIM1" -> dbRule.copy(isSim1Blocked = blockAll)
                    "SIM2" -> dbRule.copy(isSim2Blocked = blockAll)
                    else -> dbRule
                }
                repository.saveRule(updatedRule)
            }
            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    fun toggleMultiSelectBlock(packageNames: List<String>, blockType: String, blockAll: Boolean) {
        viewModelScope.launch {
            for (pkgName in packageNames) {
                val app = _installedApps.value.find { it.packageName == pkgName } ?: continue
                val dbRule = repository.getRuleByPackage(pkgName) ?: RuleEntity(
                    packageName = pkgName,
                    uid = app.uid,
                    appName = app.appName
                )
                val updatedRule = when (blockType) {
                    "WIFI" -> dbRule.copy(isWifiBlocked = blockAll)
                    "SIM1" -> dbRule.copy(isSim1Blocked = blockAll)
                    "SIM2" -> dbRule.copy(isSim2Blocked = blockAll)
                    else -> dbRule
                }
                repository.saveRule(updatedRule)
            }
            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    // Toggle permanent block rule
    fun toggleAppPermanentBlock(packageName: String, isPermanent: Boolean) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )

            val updatedRule = dbRule.copy(isPermanentBlock = isPermanent, isBlocked = isPermanent)
            repository.saveRule(updatedRule)

            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    // Update Network Specific rules
    fun updateAppNetworkType(packageName: String, networkType: String) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )

            val updatedRule = dbRule.copy(networkType = networkType)
            repository.saveRule(updatedRule)

            refreshAppsList()
            if (preferences.isFirewallActive) {
                startFirewallServices()
            }
        }
    }

    // Update traffic limit volume constraint
    fun updateAppVolumeLimit(packageName: String, limitBytes: Long) {
        viewModelScope.launch {
            val app = _installedApps.value.find { it.packageName == packageName } ?: return@launch
            val dbRule = repository.getRuleByPackage(packageName) ?: RuleEntity(
                packageName = packageName,
                uid = app.uid,
                appName = app.appName
            )

            val updatedRule = dbRule.copy(volumeLimitBytes = limitBytes)
            repository.saveRule(updatedRule)

            refreshAppsList()
        }
    }

    // Clear Volume limit
    fun clearAppVolumeLimit(packageName: String) {
        updateAppVolumeLimit(packageName, 0L)
    }

    // Reset Today Stats
    fun resetTodayStats() {
        viewModelScope.launch {
            repository.clearStats()
            repository.flushTrafficCacheToDatabase()
            repository.log("User reset traffic consumption statistics", "INFO", "StatsService")
            refreshAppsList()
        }
    }

    // Run Diagnostic Internet test
    fun runNetworkTest() {
        viewModelScope.launch {
            _isTestingNetwork.value = true
            _speedTestResult.value = null
            val result = repository.runPingTest()
            _speedTestResult.value = result
            _isTestingNetwork.value = false
        }
    }

    // Schedules
    fun getSchedulesForApp(packageName: String): Flow<List<ScheduleEntity>> {
        return repository.getSchedulesForPackage(packageName)
    }

    fun addSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch {
            repository.insertSchedule(schedule)
            repository.log("Added schedule for ${schedule.packageName}", "INFO", "Scheduler")
        }
    }

    fun deleteSchedule(id: Int) {
        viewModelScope.launch {
            repository.deleteSchedule(id)
        }
    }

    fun updateSchedule(schedule: ScheduleEntity) {
        viewModelScope.launch {
            repository.updateSchedule(schedule)
        }
    }

    // Log actions
    fun clearLogs() {
        viewModelScope.launch {
            repository.clearLogs()
        }
    }

    // Exports and Imports
    fun exportRule(packageName: String, onExportCompleted: (String?) -> Unit) {
        viewModelScope.launch {
            val path = repository.exportAppRule(packageName)
            onExportCompleted(path)
        }
    }

    fun importRule(uri: Uri, onImportCompleted: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = repository.importAppRule(uri)
            onImportCompleted(result)
            refreshAppsList()
        }
    }

    // Full Backup and Restore
    fun createFullBackup(onBackupCompleted: (String?) -> Unit) {
        viewModelScope.launch {
            val path = repository.createFullBackup()
            onBackupCompleted(path)
            refreshBackupsList()
        }
    }

    fun restoreFullBackup(uri: Uri, onRestoreCompleted: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = repository.restoreFullBackup(uri)
            onRestoreCompleted(result)
            _isFirewallActive.value = preferences.isFirewallActive
            refreshAppsList()
            refreshBackupsList()
        }
    }

    fun refreshBackupsList() {
        _backupFiles.value = repository.getBackupFiles()
    }

    private suspend fun verifyAutoBackup() {
        if (preferences.autoBackupEnabled) {
            val now = System.currentTimeMillis()
            val sevenDays = 7L * 24 * 60 * 60 * 1000
            if (now - preferences.lastBackupTimestamp > sevenDays) {
                repository.createFullBackup()
                refreshBackupsList()
            }
        }
    }

    fun tryGrantingPermissionsWithRoot(context: Context, onCompleted: () -> Unit = {}) {
        if (com.example.domain.RootChecker.isDeviceRooted()) {
            viewModelScope.launch(Dispatchers.IO) {
                try {
                    val pkg = context.packageName
                    val commands = arrayOf(
                        "pm grant $pkg android.permission.SYSTEM_ALERT_WINDOW",
                        "appops set $pkg SYSTEM_ALERT_WINDOW allow",
                        "appops set $pkg GET_USAGE_STATS allow",
                        "pm grant $pkg android.permission.POST_NOTIFICATIONS",
                        "appops set $pkg POST_NOTIFICATIONS allow",
                        "dumpsys deviceidle whitelist +$pkg"
                    )
                    for (cmd in commands) {
                        try {
                            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                            p.waitFor()
                        } catch (e: Exception) {}
                    }
                } catch (e: Exception) {}
                withContext(Dispatchers.Main) {
                    onCompleted()
                }
            }
        } else {
            onCompleted()
        }
    }

    override fun onCleared() {
        super.onCleared()
        preferences.prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
    }
}
