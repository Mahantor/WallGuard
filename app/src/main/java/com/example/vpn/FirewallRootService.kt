package com.example.vpn

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.db.AppDatabase
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import com.example.root.RootFirewallManager
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class FirewallRootService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)

    private lateinit var repository: FirewallRepository
    private lateinit var preferences: FirewallPreferences
    private lateinit var rootFirewallManager: RootFirewallManager

    @Volatile
    private var existingRulesSet = emptySet<String>()
    private val sessionBaselines = mutableMapOf<Int, Long>()
    private val promptedPackages = mutableSetOf<String>()

    private val NOTIFICATION_ID = 2005
    private val CHANNEL_ID = "fireshield_root_channel"

    @Volatile
    private var isRunning = false

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.getDatabase(this)
        preferences = FirewallPreferences(this)
        repository = FirewallRepository(this, db, preferences)
        rootFirewallManager = RootFirewallManager(this, repository)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopRootService()
            return START_NOT_STICKY
        }

        startRootService()
        return START_STICKY
    }

    private fun startRootService() {
        if (isRunning) return
        isRunning = true
        preferences.isFirewallActive = true

        startForeground(NOTIFICATION_ID, buildNotification("Active", 0, "0 KB/s"))

        // Dynamic rules observation and root iptables application
        serviceScope.launch {
            repository.log("Root Firewall service starting...", "INFO", "RootService")
            repository.getAllRulesFlow().collect { rules ->
                existingRulesSet = rules.map { it.packageName }.toSet()

                // Apply root rules dynamically: block apps without rules & explicitly blocked apps, allow explicitly allowed & safe system apps
                val apps = repository.getInstalledApps()
                val blockedUids = mutableListOf<Int>()
                val allowedUids = mutableListOf<Int>()
                
                for (app in apps) {
                    if (app.packageName == packageName) {
                        allowedUids.add(app.uid)
                        continue
                    }
                    
                    val isExplicitlyAllowed = !app.isBlocked && app.isAlwaysAllow
                    val isSystemAppNotBlocked = app.isSystemApp && !app.isBlocked && !app.isPermanentBlock && !app.isAlwaysDeny
                    
                    if (isExplicitlyAllowed || isSystemAppNotBlocked) {
                        allowedUids.add(app.uid)
                    } else {
                        blockedUids.add(app.uid)
                    }
                }
                rootFirewallManager.applyRules(blockedUids, allowedUids)
            }
        }

        // Start background connection interception for apps without rules
        startConnectionInterception()

        // Periodically update the notification with speeds and blocked apps count
        serviceScope.launch {
            while (isRunning) {
                delay(2000)
                try {
                    val apps = repository.getInstalledApps()
                    val blockedCount = apps.count { it.isBlocked || it.isPermanentBlock || it.isAlwaysDeny }
                    val totalRxSpeed = apps.sumOf { it.rxSpeed }
                    val totalTxSpeed = apps.sumOf { it.txSpeed }
                    val totalSpeedStr = formatSpeed(totalRxSpeed + totalTxSpeed)

                    val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    notificationManager.notify(NOTIFICATION_ID, buildNotification("Active", blockedCount, totalSpeedStr))
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun stopRootService() {
        if (!isRunning) return
        isRunning = false
        preferences.isFirewallActive = false

        // Clean up root iptables blocking/synchronously so it is guaranteed to complete before destruction
        runBlocking {
            withContext(Dispatchers.IO) {
                rootFirewallManager.clearAllRules()
            }
        }

        serviceJob.cancelChildren()

        stopForeground(true)
        stopSelf()

        CoroutineScope(Dispatchers.IO).launch {
            repository.log("Root Firewall service stopped.", "INFO", "RootService")
        }
    }

    private fun isUsageStatsPermissionGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                context.packageName
            )
        }
        return mode == android.app.AppOpsManager.MODE_ALLOWED
    }

    private fun getForegroundPackage(context: Context): String? {
        try {
            val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as android.app.usage.UsageStatsManager
            val now = System.currentTimeMillis()
            // Query usage stats for the last 15 seconds
            val stats = usageStatsManager.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY, now - 15000, now)
            if (stats != null && stats.isNotEmpty()) {
                var activeStats = stats[0]
                for (stat in stats) {
                    if (stat.lastTimeUsed > activeStats.lastTimeUsed) {
                        activeStats = stat
                    }
                }
                return activeStats.packageName
            }
        } catch (e: Exception) {
            // Ignore
        }
        return null
    }

    private fun getUidBytes(uid: Int): Long {
        var bytes = TrafficStats.getUidRxBytes(uid) + TrafficStats.getUidTxBytes(uid)
        if (bytes <= 0) {
            try {
                val rcvFile = java.io.File("/proc/uid_stat/$uid/tcp_rcv")
                val sndFile = java.io.File("/proc/uid_stat/$uid/tcp_snd")
                var procBytes = 0L
                if (rcvFile.exists()) {
                    procBytes += rcvFile.readText().trim().toLongOrNull() ?: 0L
                }
                if (sndFile.exists()) {
                    procBytes += sndFile.readText().trim().toLongOrNull() ?: 0L
                }
                if (procBytes > 0) {
                    bytes = procBytes
                }
            } catch (e: Exception) {
                // Ignore
            }
        }
        return bytes
    }

    private fun startConnectionInterception() {
        serviceScope.launch(Dispatchers.IO) {
            // Wait a brief moment for initial list loading
            delay(3000)
            while (isRunning) {
                try {
                    val apps = repository.getInstalledApps()
                    
                    // 1. Dual-strategy check: Check if Usage Stats is granted and use foreground app detection
                    var foregroundPackage: String? = null
                    if (isUsageStatsPermissionGranted(this@FirewallRootService)) {
                        foregroundPackage = getForegroundPackage(this@FirewallRootService)
                    }

                    for (app in apps) {
                        val packageName = app.packageName
                        val uid = app.uid
                        val appName = app.appName

                        // Skip our own app to avoid recursive prompt loops or blocking ourselves!
                        if (packageName == this@FirewallRootService.packageName) continue

                        // Check if there is an existing rule for this package
                        val hasRule = existingRulesSet.contains(packageName)
                        if (!hasRule) {
                            // This app has no rule in the database!
                            var shouldTriggerAlert = false

                            // Strategy A: If it's the current foreground package (Usage Stats)
                            if (foregroundPackage != null && packageName == foregroundPackage) {
                                shouldTriggerAlert = true
                            }

                            // Strategy B: Traffic Stats / /proc/uid_stat polling (highly reliable on Root or standard APIs)
                            val currentBytes = getUidBytes(uid)
                            val baseline = sessionBaselines[uid]
                            if (baseline == null) {
                                sessionBaselines[uid] = currentBytes
                            } else if (currentBytes > baseline) {
                                shouldTriggerAlert = true
                                // Update baseline to avoid repeating
                                sessionBaselines[uid] = currentBytes
                            }

                            if (shouldTriggerAlert) {
                                // Let's check if we already prompted for this package
                                if (!promptedPackages.contains(packageName)) {
                                    promptedPackages.add(packageName)
                                    
                                    repository.log("Root Intercepted connection/launch attempt from $appName ($packageName). Triggering alert.", "WARNING", "RootIntercepter")
                                    
                                    // Trigger sound/vibration dynamically
                                    AlertNotificationHelper.triggerSoundAndVibration(this@FirewallRootService, preferences)

                                    // Display the high priority heads-up alert notification + full screen dialog fallback
                                    AlertNotificationHelper.showConnectionAlertNotification(
                                        context = this@FirewallRootService,
                                        packageName = packageName,
                                        appName = appName,
                                        uid = uid,
                                        preferences = preferences
                                    )
                                }
                            }
                        } else {
                            // If a rule is created, remove from prompted tracking
                            if (promptedPackages.contains(packageName)) {
                                promptedPackages.remove(packageName)
                            }
                        }
                    }
                } catch (e: Exception) {
                    // Ignore any polling errors
                }
                delay(1500) // Poll for connection attempts
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                CHANNEL_ID,
                "FireShield Root Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows real-time status of the Firewall (Root Mode)"
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(status: String, blockedCount: Int, speed: String): Notification {
        val stopIntent = Intent(this, FirewallRootService::class.java).apply {
            action = "STOP"
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(this, MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("حفاظ فایروال فعال است (روت) | FireShield")
            .setContentText("وضعیت: $status | اپ‌های مسدودشده: $blockedCount | سرعت: $speed")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "قطع فایروال", stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        return when {
            bytesPerSec < 1024 -> "$bytesPerSec B/s"
            bytesPerSec < 1024 * 1024 -> "${bytesPerSec / 1024} KB/s"
            else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        stopRootService()
        serviceJob.cancel()
        super.onDestroy()
    }
}
