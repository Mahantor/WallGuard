package com.example.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.FirewallPreferences
import com.example.vpn.FirewallVpnService
import com.example.vpn.FirewallRootService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val prefs = FirewallPreferences(context)
            if (prefs.isFirewallActive) {
                val isRooted = com.example.domain.RootChecker.isDeviceRooted()
                val useRoot = prefs.firewallMode == "ROOT_ONLY" || (prefs.firewallMode == "AUTO" && isRooted)
                val serviceClass = if (useRoot) FirewallRootService::class.java else FirewallVpnService::class.java
                val serviceIntent = Intent(context, serviceClass)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }
            if (prefs.useAlarmManager) {
                FirewallScheduleReceiver.scheduleNextAlarm(context)
            }
        }
    }
}
