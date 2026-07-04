package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.db.AppDatabase
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import com.example.ui.formatBytes
import com.example.vpn.FirewallVpnService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FirewallWidget : AppWidgetProvider() {

    private val widgetScope = CoroutineScope(Dispatchers.IO)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "TOGGLE_FIREWALL") {
            val prefs = FirewallPreferences(context)
            val currentState = prefs.isFirewallActive
            val targetState = !currentState

            prefs.isFirewallActive = targetState

            // Toggle services
            val serviceIntent = Intent(context, FirewallVpnService::class.java)
            if (targetState) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } else {
                serviceIntent.action = "STOP"
                context.startService(serviceIntent)
            }

            // Force widget layout refresh
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisAppWidget = ComponentName(context.packageName, FirewallWidget::class.java.name)
            val ids = appWidgetManager.getAppWidgetIds(thisAppWidget)
            for (id in ids) {
                updateAppWidget(context, appWidgetManager, id)
            }
        }
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        widgetScope.launch {
            val db = AppDatabase.getDatabase(context)
            val prefs = FirewallPreferences(context)
            val repository = FirewallRepository(context, db, prefs)

            val isFirewallActive = prefs.isFirewallActive
            val apps = repository.getInstalledApps()
            val totalBytes = apps.sumOf { it.todayTotalBytes }
            val formattedBytes = formatBytes(totalBytes)

            val views = RemoteViews(context.packageName, R.layout.firewall_widget_layout)

            // Update status text
            views.setTextViewText(R.id.widget_title, "حفاظ فایروال | FireShield")
            views.setTextViewText(
                R.id.widget_status,
                if (isFirewallActive) "وضعیت: فعال ✅" else "وضعیت: غیرفعال ❌"
            )
            views.setTextViewText(R.id.widget_usage, "مصرف امروز: $formattedBytes")

            // Set button intents
            val openIntent = Intent(context, MainActivity::class.java)
            val openPI = PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPI)

            // Toggle broadcast intent
            val toggleIntent = Intent(context, FirewallWidget::class.java).apply {
                action = "TOGGLE_FIREWALL"
            }
            val togglePI = PendingIntent.getBroadcast(
                context, 101, toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePI)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
