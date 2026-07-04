package com.example.domain

import android.graphics.drawable.Drawable

data class AppInfo(
    val packageName: String,
    val uid: Int,
    val appName: String,
    val isSystemApp: Boolean,
    val isBlocked: Boolean = false,
    val isPermanentBlock: Boolean = false,
    val networkType: String = "ALL", // ALL, WIFI_ONLY, MOBILE_ONLY, BLOCK_ROAMING
    val volumeLimitBytes: Long = 0L,
    val isAlwaysAllow: Boolean = false,
    val isAlwaysDeny: Boolean = false,
    val rxSpeed: Long = 0L, // in bytes per second
    val txSpeed: Long = 0L, // in bytes per second
    val todayRxBytes: Long = 0L,
    val todayTxBytes: Long = 0L,
    val todayTotalBytes: Long = 0L,
    val hasConfiguredRule: Boolean = false,
    val firstInstallTime: Long = 0L,
    val isWifiBlocked: Boolean = false,
    val isSim1Blocked: Boolean = false,
    val isSim2Blocked: Boolean = false
)

data class PingResult(
    val host: String,
    val isSuccessful: Boolean,
    val responseTimeMs: Long
)

enum class NetworkStatus {
    CONNECTED,
    UNSTABLE,
    DISCONNECTED,
    FIREWALL_ERROR
}

data class SpeedTestResult(
    val status: NetworkStatus,
    val pingGoogle: PingResult,
    val pingCloudflare: PingResult,
    val pingGoogleDns: PingResult
)

data class LightAppInfo(
    val packageName: String,
    val uid: Int,
    val appName: String
)
