package com.example.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.db.AppDatabase
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import com.example.root.RootFirewallManager
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.Locale

class FirewallVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.Main + serviceJob)
    private var packetThread: Thread? = null

    private lateinit var repository: FirewallRepository
    private lateinit var preferences: FirewallPreferences
    private lateinit var rootFirewallManager: RootFirewallManager

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    private fun registerNetworkCallback() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val request = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        
        networkCallback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                super.onAvailable(network)
                serviceScope.launch {
                    repository.log("Network state changed. Rebuilding VPN tunnel for network adjustments.", "INFO", "VpnService")
                    rebuildTunnel()
                }
            }
            override fun onCapabilitiesChanged(network: android.net.Network, networkCapabilities: android.net.NetworkCapabilities) {
                super.onCapabilitiesChanged(network, networkCapabilities)
                serviceScope.launch {
                    rebuildTunnel()
                }
            }
        }
        try {
            cm.registerNetworkCallback(request, networkCallback!!)
        } catch (e: Exception) {
            // Ignore
        }
    }

    private fun unregisterNetworkCallback() {
        val callback = networkCallback ?: return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (e: Exception) {
            // Ignore
        }
        networkCallback = null
    }

    @Volatile
    private var existingRulesSet = emptySet<String>()
    private val sessionBaselines = mutableMapOf<Int, Long>()
    private val promptedPackages = mutableSetOf<String>()

    private val NOTIFICATION_ID = 2001
    private val CHANNEL_ID = "fireshield_vpn_channel"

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
            stopVpn()
            return START_NOT_STICKY
        }

        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        if (isRunning) return
        isRunning = true
        preferences.isFirewallActive = true

        startForeground(NOTIFICATION_ID, buildNotification("Active", 0, "0 KB/s"))

        // Start rules observation and VPN tunnel / iptables thread dynamically
        serviceScope.launch {
            repository.log("Firewall service starting...", "INFO", "VpnService")
            repository.getAllRulesFlow().collect { rules ->
                existingRulesSet = rules.map { it.packageName }.toSet()

                // Always establish and update VPN tunnel for 100% reliable traffic interception, prompting and DNS filtering
                repository.log("Establishing/updating VPN tunnel for dual-layer traffic interception.", "INFO", "VpnService")
                rebuildTunnel()

                val mode = preferences.firewallMode
                val isRooted = com.example.domain.RootChecker.isDeviceRooted()
                val useRoot = mode == "ROOT_ONLY" || (mode == "AUTO" && isRooted)

                if (useRoot) {
                    // For root devices, apply hardware-level iptables block rules to 100% prevent bypasses for blocked apps
                    val apps = repository.getInstalledApps()
                    
                    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                    val activeNetwork = cm.activeNetwork
                    val capabilities = cm.getNetworkCapabilities(activeNetwork)
                    val isWifi = capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
                    val isMobile = capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true

                    val blockedUids = apps.filter { app ->
                        val isNetworkBlocked = if (isWifi) app.isWifiBlocked else if (isMobile) (app.isSim1Blocked || app.isSim2Blocked) else false
                        app.isBlocked || app.isAlwaysDeny || app.isPermanentBlock || isNetworkBlocked
                    }.map { it.uid }

                    val allowedUids = apps.filter { app ->
                        val isNetworkBlocked = if (isWifi) app.isWifiBlocked else if (isMobile) (app.isSim1Blocked || app.isSim2Blocked) else false
                        !(app.isBlocked || app.isAlwaysDeny || app.isPermanentBlock || isNetworkBlocked)
                    }.map { it.uid }
                    
                    repository.log("Root active. Applying iptables rules to ${blockedUids.size} explicitly blocked apps.", "INFO", "VpnService")
                    rootFirewallManager.applyRules(blockedUids, allowedUids)
                } else {
                    // Non-rooted device or mode, clear any lingering iptables rules to stay clean
                    rootFirewallManager.clearAllRules()
                }
            }
        }

        // Start background connection interception for apps without rules
        startConnectionInterception()
        
        // Register connection change callback to rebuild tunnel when switching Wi-Fi/Mobile
        registerNetworkCallback()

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

    private suspend fun rebuildTunnel() {
        try {
            vpnInterface?.close()
            vpnInterface = null
        } catch (e: Exception) {}

        val builder = Builder()
            .setSession("FireShield VPN Tunnel")
            .setMtu(1500)
            .addAddress("10.0.0.2", 32)
            .addRoute("0.0.0.0", 0)

        // Route everything into the VPN tunnel except allowed apps and our own app
        val disallowedPackages = mutableListOf<String>()
        disallowedPackages.add(packageName)

        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val activeNetwork = cm.activeNetwork
        val capabilities = cm.getNetworkCapabilities(activeNetwork)
        val isWifi = capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        val isMobile = capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true

        try {
            val apps = repository.getInstalledApps()
            for (app in apps) {
                if (app.packageName == packageName) continue
                
                val isNetworkBlocked = if (isWifi) {
                    app.isWifiBlocked
                } else if (isMobile) {
                    app.isSim1Blocked || app.isSim2Blocked
                } else {
                    false
                }

                val isBlockedOnCurrentNetwork = app.isBlocked || app.isPermanentBlock || app.isAlwaysDeny || isNetworkBlocked
                
                val isExplicitlyAllowed = !isBlockedOnCurrentNetwork && app.isAlwaysAllow
                val isSystemAppNotBlocked = app.isSystemApp && !isBlockedOnCurrentNetwork
                
                if (isExplicitlyAllowed || isSystemAppNotBlocked) {
                    disallowedPackages.add(app.packageName)
                }
            }
        } catch (e: Exception) {
            // Ignore pre-loading error
        }

        var validAppAdded = false
        for (pkg in disallowedPackages) {
            try {
                builder.addDisallowedApplication(pkg)
                validAppAdded = true
            } catch (e: Exception) {
                // Application might have been uninstalled
            }
        }

        try {
            vpnInterface = builder.establish()
            serviceScope.launch {
                repository.log("VPN Tunnel established. Default-blocking ${disallowedPackages.size} packages.", "INFO", "VpnService")
            }
            startPacketReader()
        } catch (e: Exception) {
            serviceScope.launch {
                repository.log("Failed to establish VPN tunnel: ${e.message}", "ERROR", "VpnService")
            }
            retryEstablish(1)
        }
    }

    private fun retryEstablish(attempt: Int) {
        if (attempt > 3) {
            serviceScope.launch {
                repository.log("Failed to establish VPN after 3 attempts. Sending notification.", "ERROR", "VpnService")
            }
            showCrashNotification()
            return
        }
        serviceScope.launch {
            delay(3000)
            repository.log("Retrying to establish VPN (Attempt $attempt)...", "WARNING", "VpnService")
            rebuildTunnel()
        }
    }

    private fun startPacketReader() {
        packetThread?.interrupt()
        packetThread = Thread {
            val pfd = vpnInterface ?: return@Thread
            val inputStream = FileInputStream(pfd.fileDescriptor)
            val buffer = ByteBuffer.allocate(32767)

            try {
                while (isRunning && !Thread.currentThread().isInterrupted) {
                    val read = inputStream.read(buffer.array())
                    if (read > 0) {
                        // Simply drop the packets! We do not forward them, which blocks internet for these apps.
                        buffer.clear()
                    } else {
                        Thread.sleep(10)
                    }
                }
            } catch (e: IOException) {
                // Closed
            } catch (e: InterruptedException) {
                // Interrupted
            }
        }.apply {
            name = "FireShieldPacketReader"
            start()
        }
    }

    private fun stopVpn() {
        if (!isRunning) return
        isRunning = false
        preferences.isFirewallActive = false

        // Unregister connection change callback
        unregisterNetworkCallback()

        // Clean up root iptables blocking/synchronously so it is guaranteed to complete before destruction
        runBlocking {
            withContext(Dispatchers.IO) {
                rootFirewallManager.clearAllRules()
            }
        }

        serviceJob.cancelChildren()

        try {
            vpnInterface?.close()
            vpnInterface = null
        } catch (e: Exception) {}

        packetThread?.interrupt()
        packetThread = null

        stopForeground(true)
        stopSelf()

        CoroutineScope(Dispatchers.IO).launch {
            repository.log("Firewall service stopped.", "INFO", "VpnService")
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
            delay(2000)
            var lastAppFetchTime = 0L
            var cachedApps = emptyList<com.example.domain.LightAppInfo>()

            while (isRunning) {
                try {
                    val now = System.currentTimeMillis()
                    // Fetch list every 15 seconds, otherwise use cache for maximum speed and efficiency
                    if (now - lastAppFetchTime > 15000 || cachedApps.isEmpty()) {
                        cachedApps = repository.getLightweightApps()
                        lastAppFetchTime = now
                    }
                    
                    // 1. Dual-strategy check: Check if Usage Stats is granted and use foreground app detection
                    var foregroundPackage: String? = null
                    if (isUsageStatsPermissionGranted(this@FirewallVpnService)) {
                        foregroundPackage = getForegroundPackage(this@FirewallVpnService)
                    }

                    for (app in cachedApps) {
                        val packageName = app.packageName
                        val uid = app.uid
                        val appName = app.appName

                        // Skip our own app to avoid recursive prompt loops or blocking ourselves!
                        if (packageName == this@FirewallVpnService.packageName) continue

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
                                    
                                    // Launch ConnectionRequestActivity
                                    repository.log("Intercepted connection/launch attempt from $appName ($packageName). Triggering prompt.", "WARNING", "FirewallIntercepter")
                                    
                                    // Trigger sound/vibration
                                    AlertNotificationHelper.triggerSoundAndVibration(this@FirewallVpnService, preferences)

                                    // Display the high priority heads-up alert notification + full screen dialog fallback
                                    AlertNotificationHelper.showConnectionAlertNotification(
                                        context = this@FirewallVpnService,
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
                delay(300) // Poll every 300 ms for highly responsive prompt feedback!
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FireShield Service Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows real-time status of the Firewall"
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(status: String, blockedCount: Int, speed: String): Notification {
        val stopIntent = Intent(this, FirewallVpnService::class.java).apply {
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
            .setContentTitle("حفاظ فایروال فعال است | FireShield")
            .setContentText("وضعیت: $status | اپ‌های مسدودشده: $blockedCount | سرعت: $speed")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "قطع موقت", stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun showCrashNotification() {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("خطای سرویس فایروال")
            .setContentText("سرویس فایروال چند بار متوالی با خطا مواجه شد. لطفا برنامه را دوباره باز کنید.")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(2002, notification)
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        return when {
            bytesPerSec < 1024 -> "$bytesPerSec B/s"
            bytesPerSec < 1024 * 1024 -> "${bytesPerSec / 1024} KB/s"
            else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        }
    }

    override fun onDestroy() {
        stopVpn()
        serviceJob.cancel()
        super.onDestroy()
    }
}
