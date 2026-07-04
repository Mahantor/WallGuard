package com.example.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.MainActivity
import com.example.data.db.AppDatabase
import com.example.data.db.RuleEntity
import com.example.data.preferences.FirewallPreferences
import com.example.data.repository.FirewallRepository
import kotlinx.coroutines.*

class ConnectionRequestActivity : ComponentActivity() {

    private lateinit var preferences: FirewallPreferences
    private lateinit var repository: FirewallRepository
    private var appPackageName by mutableStateOf("com.example.mockapp")
    private var appName by mutableStateOf("برنامه تست")
    private var uid by mutableStateOf(10100)

    private companion object {
        // Shared list to track alert triggers globally for Smart Mode throttling
        val alertTimestamps = mutableListOf<Long>()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Show over lockscreen and turn screen on
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                android.view.WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        preferences = FirewallPreferences(this)
        val db = AppDatabase.getDatabase(this)
        repository = FirewallRepository(this, db, preferences)

        appPackageName = intent.getStringExtra("package_name") ?: "com.example.mockapp"
        appName = intent.getStringExtra("app_name") ?: "برنامه تست"
        uid = intent.getIntExtra("uid", 10100)

        cancelNotification()

        // Handle Smart Mode throttling logic
        handleSmartModeAudioThrottling()

        setContent {
            ConnectionRequestScreen(
                packageName = appPackageName,
                appName = appName,
                uid = uid,
                preferences = preferences,
                onDecision = { decision ->
                    handleDecision(decision)
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.let {
            appPackageName = it.getStringExtra("package_name") ?: "com.example.mockapp"
            appName = it.getStringExtra("app_name") ?: "برنامه تست"
            uid = it.getIntExtra("uid", 10100)

            cancelNotification()

            // Handle Smart Mode throttling logic
            handleSmartModeAudioThrottling()
        }
    }

    private fun handleSmartModeAudioThrottling() {
        val now = System.currentTimeMillis()
        
        if (preferences.isSmartModeEnabled) {
            // Remove older than 5 minutes timestamps
            alertTimestamps.removeAll { now - it > 5 * 60 * 1000 }
            
            // Check if silenced
            if (now < preferences.smartModeSilenceUntil) {
                // Currently silenced
                CoroutineScope(Dispatchers.IO).launch {
                    repository.log("Smart Mode Active: Connection alert sound and vibration silenced.", "WARNING", "SmartMode")
                }
                return
            }

            alertTimestamps.add(now)

            if (alertTimestamps.size > 3) {
                // Trigger silence for 10 minutes
                preferences.smartModeSilenceUntil = now + 10 * 60 * 1000
                sendSmartModeNotification()
                CoroutineScope(Dispatchers.IO).launch {
                    repository.log("Smart Mode Triggered: More than 3 dialogs in 5 mins. Silencing alerts for 10 minutes.", "WARNING", "SmartMode")
                }
                return
            }
        }

        // Play alert sound and vibration if not silenced
        AlertNotificationHelper.triggerSoundAndVibration(this, preferences)
    }

    private fun sendSmartModeNotification() {
        val channelId = "fireshield_smart_mode_channel"
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "حالت هوشمند فایروال (Smart Mode)",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("حالت هوشمند فعال شد")
            .setContentText("به دلیل تعدد پیام‌ها، صدا و لرزش هشدارها به مدت ۱۰ دقیقه بی‌صدا شد.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(3001, notification)
    }

    private fun killAppProcess(packageName: String) {
        try {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            activityManager.killBackgroundProcesses(packageName)
        } catch (e: Exception) {}
        try {
            val p = java.lang.Runtime.getRuntime().exec(arrayOf("su", "-c", "am force-stop $packageName"))
            p.waitFor()
        } catch (e: Exception) {}
        runOnUiThread {
            Toast.makeText(this, "برنامه $packageName با موفقیت بسته شد", Toast.LENGTH_SHORT).show()
        }
    }

    private fun handleDecision(decision: String) {
        cancelNotification()
        CoroutineScope(Dispatchers.IO).launch {
            repository.insertStat(appPackageName, appName, "${decision}_BY_USER")
            when {
                decision == "ALLOW" -> {
                    val rule = RuleEntity(
                        packageName = appPackageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = false,
                        isAlwaysAllow = true,
                        isAlwaysDeny = false
                    )
                    repository.saveRule(rule)
                }
                decision == "DENY" -> {
                    val rule = RuleEntity(
                        packageName = appPackageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = true,
                        isAlwaysAllow = false,
                        isAlwaysDeny = true,
                        isPermanentBlock = true
                    )
                    repository.saveRule(rule)
                }
                decision == "KILL" -> {
                    killAppProcess(appPackageName)
                }
                decision == "ALLOW_ONCE" -> {
                    // Temporarily allow (60 seconds)
                    val rule = RuleEntity(
                        packageName = appPackageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = false,
                        isAlwaysAllow = false,
                        isAlwaysDeny = false
                    )
                    repository.saveRule(rule)
                    repository.log("App $appPackageName allowed temporarily for 60 seconds.", "WARNING", "Firewall")

                    // Revert after 60 seconds
                    CoroutineScope(Dispatchers.IO).launch {
                        delay(60000)
                        val currentRule = repository.getRuleByPackage(appPackageName)
                        if (currentRule != null && !currentRule.isAlwaysAllow && !currentRule.isAlwaysDeny) {
                            repository.saveRule(currentRule.copy(isBlocked = true))
                            repository.log("Temporary allow expired. App $appPackageName is now blocked.", "INFO", "Firewall")
                        }
                    }
                }
                decision.startsWith("TEMP_ALLOW_") -> {
                    val durationMs = decision.substringAfter("TEMP_ALLOW_").toLongOrNull() ?: 60000L
                    val rule = RuleEntity(
                        packageName = appPackageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = false,
                        isAlwaysAllow = false,
                        isAlwaysDeny = false
                    )
                    repository.saveRule(rule)
                    repository.log("App $appPackageName allowed temporarily for ${durationMs / 1000} seconds.", "WARNING", "Firewall")

                    CoroutineScope(Dispatchers.IO).launch {
                        delay(durationMs)
                        val currentRule = repository.getRuleByPackage(appPackageName)
                        if (currentRule != null && !currentRule.isAlwaysAllow && !currentRule.isAlwaysDeny) {
                            repository.saveRule(currentRule.copy(isBlocked = true))
                            repository.log("Temporary allow expired. App $appPackageName is now blocked.", "INFO", "Firewall")
                        }
                    }
                }
                decision.startsWith("TEMP_DENY_") -> {
                    val durationMs = decision.substringAfter("TEMP_DENY_").toLongOrNull() ?: 60000L
                    val rule = RuleEntity(
                        packageName = appPackageName,
                        uid = uid,
                        appName = appName,
                        isBlocked = true,
                        isAlwaysAllow = false,
                        isAlwaysDeny = false
                    )
                    repository.saveRule(rule)
                    repository.log("App $appPackageName blocked temporarily for ${durationMs / 1000} seconds.", "WARNING", "Firewall")

                    CoroutineScope(Dispatchers.IO).launch {
                        delay(durationMs)
                        val currentRule = repository.getRuleByPackage(appPackageName)
                        if (currentRule != null && !currentRule.isAlwaysAllow && !currentRule.isAlwaysDeny) {
                            repository.saveRule(currentRule.copy(isBlocked = false))
                            repository.log("Temporary block expired. App $appPackageName is now unblocked.", "INFO", "Firewall")
                        }
                    }
                }
                decision == "SCHEDULE" -> {
                    // Redirects user to App Details page or schedules directly
                    val intent = Intent(this@ConnectionRequestActivity, MainActivity::class.java).apply {
                        putExtra("open_schedules_for", appPackageName)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    startActivity(intent)
                }
            }
            withContext(Dispatchers.Main) {
                finish()
            }
        }
    }

    private fun cancelNotification() {
        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.cancel(3000 + uid)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

@Composable
fun ConnectionRequestScreen(
    packageName: String,
    appName: String,
    uid: Int,
    preferences: FirewallPreferences,
    onDecision: (String) -> Unit
) {
    val context = LocalContext.current
    var secondsLeft by remember { mutableStateOf(preferences.dialogTimeoutSeconds) }
    var isVisible by remember { mutableStateOf(false) }

    // Start entrance animation
    LaunchedEffect(Unit) {
        isVisible = true
    }

    // Countdown Timer logic
    LaunchedEffect(secondsLeft) {
        if (secondsLeft > 0) {
            delay(1000)
            secondsLeft -= 1
        } else if (secondsLeft == 0) {
            // Auto-Deny on expiration
            onDecision("DENY")
        }
    }

    // Load App Icon
    val appIcon: Drawable? = remember(packageName) {
        try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (e: Exception) {
            null
        }
    }

    // Alignment based on preferences/template
    val isBottomSheet = preferences.dialogTemplateStyle == "BOTTOM_SHEET"
    val alignment = if (isBottomSheet) {
        Alignment.BottomCenter
    } else {
        when (preferences.dialogPosition) {
            "TOP" -> Alignment.TopCenter
            "BOTTOM" -> Alignment.BottomCenter
            else -> Alignment.Center
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f)),
        contentAlignment = alignment
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = when (preferences.dialogAnimation) {
                "SLIDE" -> slideInVertically(initialOffsetY = { if (preferences.dialogPosition == "TOP") -it else it }, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()
                "BOUNCE" -> scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = Spring.DampingRatioHighBouncy)) + fadeIn()
                "SCALE" -> scaleIn(initialScale = 0.8f, animationSpec = tween(durationMillis = 300)) + fadeIn()
                else -> fadeIn(animationSpec = tween(durationMillis = 300)) // FADE
            },
            exit = fadeOut()
        ) {
            when (preferences.dialogTemplateStyle) {
                "CAPSULE" -> {
                    // Minimalist Zen Alert Badge (Inspired by modern iOS widgets & Fort Firewall)
                    var selectedDurationIndex by remember { mutableStateOf(0) }
                    val durations = listOf(5 * 60 * 1000L, 30 * 60 * 1000L, 60 * 60 * 1000L, 24 * 60 * 60 * 1000L)
                    val durationLabels = listOf("۵ دقیقه", "۳۰ دقیقه", "۱ ساعت", "۲۴ ساعت")

                    Card(
                        shape = RoundedCornerShape(32.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .padding(20.dp)
                            .widthIn(max = 360.dp)
                            .wrapContentHeight()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Asymmetrical elegant float icon container
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f))
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(20.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (appIcon != null) {
                                        Image(
                                            bitmap = appIcon.toBitmap().asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier.size(40.dp)
                                        )
                                    } else {
                                        Text(appName.take(1), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(16.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appName,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "درخواست تبادل اطلاعات شبکه",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            if (secondsLeft > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    LinearProgressIndicator(
                                        progress = { secondsLeft.toFloat() / preferences.dialogTimeoutSeconds.toFloat() },
                                        modifier = Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("$secondsLeft ثانیه تا تصمیم خودکار", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }

                            // Primary Action Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onDecision("ALLOW") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.allowColor)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("تایید دائم", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                                Button(
                                    onClick = { onDecision("DENY") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.denyColor)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text("مسدود دائم", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Force Stop Process Button (Fort Firewall Inspired)
                            Button(
                                onClick = { onDecision("KILL") },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                shape = RoundedCornerShape(14.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cancel,
                                    contentDescription = "Force Stop",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("کشتن پروسس (بستن اجباری برنامه)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                            Spacer(modifier = Modifier.height(12.dp))

                            // Custom Temporary Rule Setup Panel (Inspired by Fort Firewall)
                            Text(
                                text = "ایجاد قانون موقت (برگرفته از Fort Firewall):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Right
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Duration Quick Chips Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                durations.forEachIndexed { index, ms ->
                                    val isSelected = selectedDurationIndex == index
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(32.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable { selectedDurationIndex = index },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = durationLabels[index],
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Temporary Actions
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onDecision("TEMP_ALLOW_${durations[selectedDurationIndex]}") },
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(preferences.allowColor).copy(alpha = 0.4f))
                                ) {
                                    Text("مجاز موقت", fontSize = 11.sp, color = Color(preferences.allowColor))
                                }
                                OutlinedButton(
                                    onClick = { onDecision("TEMP_DENY_${durations[selectedDurationIndex]}") },
                                    modifier = Modifier.weight(1f).height(38.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(preferences.denyColor).copy(alpha = 0.4f))
                                ) {
                                    Text("مسدود موقت", fontSize = 11.sp, color = Color(preferences.denyColor))
                                }
                            }
                        }
                    }
                }
                "NEON" -> {
                    // Futuristic Holographic Cyber Shield (Ultra Creative cyberpunk design)
                    var selectedDurationIndex by remember { mutableStateOf(0) }
                    val durations = listOf(5 * 60 * 1000L, 15 * 60 * 1000L, 60 * 60 * 1000L, 24 * 60 * 60 * 1000L)
                    val durationLabels = listOf("5 Min", "15 Min", "1 Hour", "1 Day")

                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF03060C)),
                        border = androidx.compose.foundation.BorderStroke(
                            2.dp, 
                            Brush.sweepGradient(
                                colors = listOf(Color(0xFF00FFCC), Color(0xFF9900FF), Color(0xFF00FFCC))
                            )
                        ),
                        modifier = Modifier
                            .padding(20.dp)
                            .widthIn(max = 360.dp)
                            .wrapContentHeight()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Futuristic Glowing Halo Icon
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0C101B))
                                    .border(
                                        2.dp, 
                                        Brush.sweepGradient(
                                            colors = listOf(Color(0xFF00FFCC), Color(0xFF9900FF), Color(0xFF00FFCC))
                                        ), 
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF131A2C)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (appIcon != null) {
                                        Image(
                                            bitmap = appIcon.toBitmap().asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    } else {
                                        Text(appName.take(1), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF00FFCC))
                                    }
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(14.dp))
                            
                            Text(
                                text = "CYBERNETIC INTERCEPTOR",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF00FFCC),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = appName,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = packageName,
                                fontSize = 9.sp,
                                color = Color.LightGray.copy(alpha = 0.5f),
                                textAlign = TextAlign.Center,
                                maxLines = 1
                            )
                            
                            Spacer(modifier = Modifier.height(18.dp))
                            
                            if (secondsLeft > 0) {
                                // High-tech Segmented Countdown Indicators
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val totalSegments = 10
                                    val activeSegments = (secondsLeft.toFloat() / preferences.dialogTimeoutSeconds.toFloat() * totalSegments).toInt()
                                    for (i in 0 until totalSegments) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(4.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    if (i < activeSegments) Color(0xFF00FFCC) else Color(0xFF131A2C)
                                                )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "SECURE AUTO-DENY IN $secondsLeft SECONDS",
                                    fontSize = 9.sp,
                                    color = Color(0xFFFF3366),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(20.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onDecision("ALLOW") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FFCC)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("ALLOW RULE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                                Button(
                                    onClick = { onDecision("DENY") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF3366)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("DENY RULE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(10.dp))

                            // Cybernetic Skull Kill Button
                            Button(
                                onClick = { onDecision("KILL") },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0x33FF3366)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF3366)),
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cancel,
                                    contentDescription = "Terminate App",
                                    tint = Color(0xFFFF3366),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("TERMINATE APP (KILL)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFF3366))
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Divider(color = Color(0xFF131A2C), thickness = 1.dp)
                            Spacer(modifier = Modifier.height(12.dp))

                            // Cyber temporary panel
                            Text(
                                text = "TEMPORARY RULES PANEL:",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF9900FF),
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Left
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                durations.forEachIndexed { index, ms ->
                                    val isSelected = selectedDurationIndex == index
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(30.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (isSelected) Color(0xFF9900FF) else Color(0xFF0C101B)
                                            )
                                            .border(
                                                1.dp,
                                                if (isSelected) Color(0xFF9900FF) else Color(0xFF131A2C),
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable { selectedDurationIndex = index },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = durationLabels[index],
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isSelected) Color.White else Color.LightGray
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onDecision("TEMP_ALLOW_${durations[selectedDurationIndex]}") },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF00FFCC).copy(alpha = 0.5f))
                                ) {
                                    Text("TEMP ALLOW", fontSize = 10.sp, color = Color(0xFF00FFCC))
                                }
                                OutlinedButton(
                                    onClick = { onDecision("TEMP_DENY_${durations[selectedDurationIndex]}") },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFF3366).copy(alpha = 0.5f))
                                ) {
                                    Text("TEMP BLOCK", fontSize = 10.sp, color = Color(0xFFFF3366))
                                }
                            }
                        }
                    }
                }
                "BOTTOM_SHEET" -> {
                    // Beautiful organic, fluid bottom sheet
                    Card(
                        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 420.dp)
                            .wrapContentHeight()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Drag Handle
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f))
                            )
                            
                            Spacer(modifier = Modifier.height(18.dp))
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (appIcon != null) {
                                        Image(
                                            bitmap = appIcon.toBitmap().asImageBitmap(),
                                            contentDescription = null,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    } else {
                                        Text(appName.take(1), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(appName, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    Text("درخواست دسترسی به ترافیک خروجی", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(18.dp))
                            
                            Text(
                                text = "برنامه قصد ارسال ترافیک شبکه را دارد. برای تایید یا انسداد دکمه زیر را انتخاب نمایید.",
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                            
                            Spacer(modifier = Modifier.height(18.dp))
                            
                            if (secondsLeft > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    LinearProgressIndicator(
                                        progress = { secondsLeft.toFloat() / preferences.dialogTimeoutSeconds.toFloat() },
                                        modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)),
                                        color = Color(preferences.denyColor)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text("قطع خودکار در $secondsLeft ثانیه", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(preferences.denyColor))
                                }
                            }
                            
                            Spacer(modifier = Modifier.height(20.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { onDecision("ALLOW") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.allowColor)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("تایید دسترسی", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                                Button(
                                    onClick = { onDecision("DENY") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.denyColor)),
                                    modifier = Modifier.weight(1f).height(44.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("مسدودسازی", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onDecision("ALLOW_ONCE") },
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("فقط یکبار", fontSize = 11.sp)
                                }
                                OutlinedButton(
                                    onClick = { onDecision("SCHEDULE") },
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("زمان‌بندی موقت", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
                else -> {
                    // CLASSIC style (Refined High-End Security Badge)
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 380.dp)
                            .wrapContentHeight()
                    ) {
                        Column(
                            modifier = Modifier
                                .padding(24.dp)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Shield security badge with outer glow ring
                            Box(
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                                MaterialTheme.colorScheme.surface
                                            )
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (appIcon != null) {
                                        Image(
                                            bitmap = appIcon.toBitmap().asImageBitmap(),
                                            contentDescription = "App Icon",
                                            modifier = Modifier.size(36.dp)
                                        )
                                    } else {
                                        Text(
                                            text = appName.take(1),
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Text(
                                text = "درخواست اتصال امن حفاظ فایروال",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "برنامه «$appName» خواهان اتصال به شبکه خروجی است. لطفا سطح دسترسی را تعیین نمایید.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                lineHeight = 18.sp
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            if (secondsLeft > 0) {
                                LinearProgressIndicator(
                                    progress = { secondsLeft.toFloat() / preferences.dialogTimeoutSeconds.toFloat() },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                    color = Color(preferences.denyColor)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "قطع اتصال هوشمند در $secondsLeft ثانیه",
                                    fontSize = 11.sp,
                                    color = Color(preferences.denyColor),
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onDecision("ALLOW") },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.allowColor)),
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Allow", modifier = Modifier.size(16.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("اتصال دائم", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }

                                    Button(
                                        onClick = { onDecision("DENY") },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(preferences.denyColor)),
                                        modifier = Modifier.weight(1f).height(42.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Deny", modifier = Modifier.size(16.dp), tint = Color.White)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("انسداد دائم", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onDecision("ALLOW_ONCE") },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.HourglassEmpty, contentDescription = "Once", modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("یکبار اتصال", fontSize = 11.sp)
                                    }

                                    OutlinedButton(
                                        onClick = { onDecision("SCHEDULE") },
                                        modifier = Modifier.weight(1f).height(38.dp),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.CalendarMonth, contentDescription = "Schedule", modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("زمان‌بندی", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
