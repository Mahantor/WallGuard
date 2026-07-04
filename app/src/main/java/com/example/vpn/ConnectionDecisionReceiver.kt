package com.example.vpn

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.db.AppDatabase
import com.example.data.db.RuleEntity
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ConnectionDecisionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val packageName = intent.getStringExtra("package_name") ?: return
        val appName = intent.getStringExtra("app_name") ?: "برنامه"
        val uid = intent.getIntExtra("uid", -1)
        val notificationId = intent.getIntExtra("notification_id", -1)

        val db = AppDatabase.getDatabase(context)
        val preferences = FirewallPreferences(context)
        val repository = FirewallRepository(context, db, preferences)

        // Dismiss the notification immediately
        if (notificationId != -1) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(notificationId)
        }

        CoroutineScope(Dispatchers.IO).launch {
            repository.log("User clicked notification button: $action for $appName ($packageName)", "INFO", "NotificationDecision")
            when (action) {
                "com.example.vpn.ACTION_ALLOW" -> {
                    val rule = RuleEntity(
                        packageName = packageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = false,
                        isAlwaysAllow = true,
                        isAlwaysDeny = false
                    )
                    repository.saveRule(rule)
                    repository.insertStat(packageName, appName, "ALLOW_BY_USER")
                }
                "com.example.vpn.ACTION_DENY" -> {
                    val rule = RuleEntity(
                        packageName = packageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = true,
                        isAlwaysAllow = false,
                        isAlwaysDeny = true,
                        isPermanentBlock = true
                    )
                    repository.saveRule(rule)
                    repository.insertStat(packageName, appName, "DENY_BY_USER")
                }
            }
        }
    }
}
