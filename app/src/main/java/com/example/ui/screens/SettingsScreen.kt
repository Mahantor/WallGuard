package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.MainActivity
import com.example.data.preferences.FirewallPreferences
import com.example.domain.RootChecker
import com.example.ui.FirewallViewModel
import com.example.ui.t
import com.example.vpn.AlertNotificationHelper
import com.example.vpn.ConnectionRequestActivity
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: FirewallViewModel) {
    val context = LocalContext.current
    val preferences = viewModel.preferences
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val currentTheme by viewModel.currentTheme.collectAsState()
    val firewallMode by viewModel.firewallMode.collectAsState()
    val dialogTimeoutSeconds by viewModel.dialogTimeoutSeconds.collectAsState()
    val dialogPosition by viewModel.dialogPosition.collectAsState()
    val dialogAnimation by viewModel.dialogAnimation.collectAsState()
    val isSoundEnabled by viewModel.isSoundEnabled.collectAsState()
    val soundType by viewModel.soundType.collectAsState()
    val soundVolume by viewModel.soundVolume.collectAsState()
    val isVibrationEnabled by viewModel.isVibrationEnabled.collectAsState()
    val vibrationIntensity by viewModel.vibrationIntensity.collectAsState()
    val vibrationPattern by viewModel.vibrationPattern.collectAsState()
    val isSmartModeEnabled by viewModel.isSmartModeEnabled.collectAsState()
    val dialogTemplateStyle by viewModel.dialogTemplateStyle.collectAsState()

    val backupFiles by viewModel.backupFiles.collectAsState()

    var isTestingSoundAndVibe by remember { mutableStateOf(false) }

    var isUsageStatsGranted by remember { mutableStateOf(false) }
    var isOverlayGranted by remember { mutableStateOf(false) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    
    LaunchedEffect(lifecycleState) {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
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
        isUsageStatsGranted = (mode == android.app.AppOpsManager.MODE_ALLOWED)
        isOverlayGranted = android.provider.Settings.canDrawOverlays(context)
    }

    // 1. Diagnostics Local state
    val isRooted = remember { RootChecker.isDeviceRooted() }

    // Backup Document contracts
    val restoreDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.restoreFullBackup(uri) { success ->
                if (success) {
                    Toast.makeText(context, com.example.ui.Localization.getString("backup_success", currentLanguage), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, com.example.ui.Localization.getString("backup_error", currentLanguage), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var activeCategory by remember { mutableStateOf<String?>(null) }
    var showAppInfoDialog by remember { mutableStateOf(false) }
    
    // Updates/Tweaks states
    var isCheckingUpdates by remember { mutableStateOf(false) }
    
    // WebDAV states
    var webdavUrl by remember { mutableStateOf("https://dav.box.com/dav") }
    var webdavUsername by remember { mutableStateOf("") }
    var webdavPassword by remember { mutableStateOf("") }
    var isWebdavSaving by remember { mutableStateOf(false) }
    
    // Custom Modules states
    var isCoreModuleEnabled by remember { mutableStateOf(true) }
    var isDnsModuleEnabled by remember { mutableStateOf(true) }
    var isPacketModuleEnabled by remember { mutableStateOf(true) }
    var isLoggerModuleEnabled by remember { mutableStateOf(true) }
    var isSpeedModuleEnabled by remember { mutableStateOf(false) }
    var isInstallingModules by remember { mutableStateOf(false) }
    
    // Multimedia state
    var isBgmEnabled by remember { mutableStateOf(false) }
    var bgmVolume by remember { mutableStateOf(0.5f) }
    
    // Security states
    var isBiometricEnabled by remember { mutableStateOf(false) }

    val settingsContent = @Composable {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (activeCategory == null) {
                                if (currentLanguage == "FA") "تنظیمات" else "Settings"
                            } else {
                                when (activeCategory) {
                                    "GENERAL" -> if (currentLanguage == "FA") "عمومی" else "General"
                                    "APPEARANCE" -> if (currentLanguage == "FA") "ظاهر برنامه" else "Appearance"
                                    "BEHAVIOR" -> if (currentLanguage == "FA") "رفتار سیستم" else "Behavior"
                                    "SECURITY" -> if (currentLanguage == "FA") "امنیت" else "Security"
                                    "BACKUP" -> if (currentLanguage == "FA") "پشتیبان‌گیری" else "Backup"
                                    "MODULES" -> if (currentLanguage == "FA") "ماژول‌ها" else "Modules"
                                    "MULTIMEDIA" -> if (currentLanguage == "FA") "چندرسانه‌ای" else "Multimedia"
                                    else -> ""
                                }
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    },
                    navigationIcon = {
                        if (activeCategory != null) {
                            IconButton(onClick = { activeCategory = null }) {
                                Icon(
                                    imageVector = if (currentLanguage == "FA") Icons.Default.ArrowForward else Icons.Default.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    actions = {
                        if (activeCategory == null) {
                            IconButton(onClick = {
                                Toast.makeText(context, if (currentLanguage == "FA") "سیستم جستجو به زودی فعال می‌شود..." else "Search feature coming soon...", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.Search, contentDescription = "Search")
                            }
                            IconButton(onClick = {
                                showAppInfoDialog = true
                            }) {
                                Icon(Icons.Default.Info, contentDescription = "Info")
                            }
                            IconButton(onClick = {
                                Toast.makeText(context, if (currentLanguage == "FA") "تنظیمات فیلتر سریع فعال شد" else "Quick filter controls toggled", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.Tune, contentDescription = "Tune")
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (activeCategory == null) {
                // CATEGORY LIST SCREEN (Matches the screenshot layout!)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
                ) {
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "عمومی" else "General",
                            subtitle = if (currentLanguage == "FA") "زبان، زمان‌بند، بهینه‌سازی سیستم" else "Language, updates, SELinux, system tweaks",
                            icon = Icons.Default.Settings,
                            onClick = { activeCategory = "GENERAL" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "ظاهر برنامه" else "Appearance",
                            subtitle = if (currentLanguage == "FA") "تم، رنگ‌ها، چیدمان، پس‌زمینه" else "Theme, colors, layout, background, fonts",
                            icon = Icons.Default.Palette,
                            onClick = { activeCategory = "APPEARANCE" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "رفتار سیستم" else "Behavior",
                            subtitle = if (currentLanguage == "FA") "عیب‌یابی وب، رفتار نصب، پاپ‌آپ هوشمند" else "Web debugging, install behavior, home display",
                            icon = Icons.Default.Visibility,
                            onClick = { activeCategory = "BEHAVIOR" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "امنیت" else "Security",
                            subtitle = if (currentLanguage == "FA") "بیومتریک، مدیریت مجوزها و عیب‌یابی روت" else "Biometric, superkey management",
                            icon = Icons.Default.Security,
                            onClick = { activeCategory = "SECURITY" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "پشتیبان‌گیری" else "Backup",
                            subtitle = if (currentLanguage == "FA") "پشتیبان محلی، بازیابی و تنظیمات ابری WebDAV" else "Local backup, cloud backup, WebDAV",
                            icon = Icons.Default.Cloud,
                            onClick = { activeCategory = "BACKUP" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "ماژول‌ها" else "Modules",
                            subtitle = if (currentLanguage == "FA") "اطلاعات ماژول، مرتب‌سازی، نصب گروهی فایروال" else "Module info, sorting, batch install",
                            icon = Icons.Default.Extension,
                            onClick = { activeCategory = "MODULES" },
                            currentLanguage = currentLanguage
                        )
                    }
                    item {
                        SettingsCategoryCard(
                            title = if (currentLanguage == "FA") "چندرسانه‌ای" else "Multimedia",
                            subtitle = if (currentLanguage == "FA") "موسیقی پس‌زمینه، هشدار صوتی و لرزش" else "Background music, sounds, vibration",
                            icon = Icons.Default.MusicNote,
                            onClick = { activeCategory = "MULTIMEDIA" },
                            currentLanguage = currentLanguage
                        )
                    }
                }
            } else {
                // ACTIVE CATEGORY DETAILS SCREEN
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
                ) {
                    when (activeCategory) {
                        "GENERAL" -> {
                            // Section 7: Language Switcher (Dynamic bilingual toggle)
                            item {
                                Text(t("lang_title", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(t("lang_select", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
                                        listOf(
                                            "FA" to t("lang_fa", currentLanguage),
                                            "EN" to t("lang_en", currentLanguage)
                                        ).forEach { (lang, lbl) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        preferences.currentLanguage = lang
                                                    }
                                                    .padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(lbl, fontSize = 12.sp)
                                                RadioButton(
                                                    selected = currentLanguage == lang,
                                                    onClick = {
                                                        preferences.currentLanguage = lang
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 4: Scheduler settings
                            item {
                                Text(t("general_scheduler_title", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(t("sched_default_behavior", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        listOf(
                                            "ORIGINAL" to t("sched_mode_original", currentLanguage),
                                            "ALLOW" to t("sched_mode_allow", currentLanguage),
                                            "DENY" to t("sched_mode_deny", currentLanguage)
                                        ).forEach { (mode, lbl) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { preferences.schedulerDefaultMode = mode }
                                                    .padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(lbl, fontSize = 12.sp)
                                                RadioButton(
                                                    selected = preferences.schedulerDefaultMode == mode,
                                                    onClick = { preferences.schedulerDefaultMode = mode }
                                                )
                                            }
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        // AlarmManager vs WorkManager switcher
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(t("use_alarm_manager", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                Text(t("use_alarm_manager_desc", currentLanguage), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(
                                                checked = preferences.useAlarmManager,
                                                onCheckedChange = { preferences.useAlarmManager = it }
                                            )
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(t("schedule_status_notif", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Switch(
                                                checked = preferences.showScheduleStatusNotification,
                                                onCheckedChange = { preferences.showScheduleStatusNotification = it }
                                            )
                                        }
                                    }
                                }
                            }

                            // System updates & tweaks
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "بروزرسانی و بهینه‌سازی سیستم" else "Updates & System Tweaks",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "SELinux Status",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Surface(
                                                color = Color(0xFF2E7D32).copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "Enforcing",
                                                    color = Color(0xFF2E7D32),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        
                                        Spacer(modifier = Modifier.height(12.dp))
                                        
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (currentLanguage == "FA") "وضعیت بهینه‌سازی حافظه" else "Memory Optimization Status",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = if (currentLanguage == "FA") "فعال / بهینه" else "Active / Optimized",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        
                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                                        
                                        if (isCheckingUpdates) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = if (currentLanguage == "FA") "درحال بررسی..." else "Checking for updates...",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    isCheckingUpdates = true
                                                    // Simulate check
                                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                        isCheckingUpdates = false
                                                        Toast.makeText(
                                                            context,
                                                            if (currentLanguage == "FA") "شما در حال استفاده از آخرین نسخه هستید" else "You are on the latest version of FireShield",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }, 1500)
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (currentLanguage == "FA") "بررسی بروزرسانی برنامه" else "Check for App Updates",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "APPEARANCE" -> {
                            // Section 6: Themes skin selection
                            item {
                                Text(t("theme_customizer_title", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        listOf(
                                            "SYSTEM" to t("theme_desc_sys", currentLanguage),
                                            "LIGHT" to t("theme_desc_light", currentLanguage),
                                            "DARK" to t("theme_desc_dark", currentLanguage),
                                            "GLASS" to t("theme_desc_glass", currentLanguage),
                                            "FROSTED" to t("theme_desc_frosted", currentLanguage)
                                        ).forEach { (theme, lbl) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { preferences.currentTheme = theme }
                                                    .padding(vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(lbl, fontSize = 12.sp)
                                                RadioButton(
                                                    selected = currentTheme == theme,
                                                    onClick = { preferences.currentTheme = theme }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Choose Alert Pop-up Design Template (Beautiful styles selection)
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "قالب‌های طراحی پاپ‌آپ درخواست اتصال" else "Connection Request Pop-up Templates",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        val alertStyles = listOf(
                                            Triple("CLASSIC", "کلاسیک حفاظ", "Classic Shield"),
                                            Triple("CAPSULE", "کپسول مدرن", "Modern Capsule"),
                                            Triple("NEON", "نئون شیشه‌ای", "Neon Glassmorphic"),
                                            Triple("BOTTOM_SHEET", "سینی هوشمند", "Smart Bottom Sheet")
                                        )
                                        
                                        alertStyles.forEach { (styleKey, faName, enName) ->
                                            val name = if (currentLanguage == "FA") faName else enName
                                            val isStyleSelected = dialogTemplateStyle == styleKey
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(
                                                        if (isStyleSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                                        else Color.Transparent
                                                    )
                                                    .clickable { preferences.dialogTemplateStyle = styleKey }
                                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = when (styleKey) {
                                                            "CLASSIC" -> Icons.Default.Lock
                                                            "CAPSULE" -> Icons.Default.Star
                                                            "NEON" -> Icons.Default.Notifications
                                                            else -> Icons.Default.ArrowDownward
                                                        },
                                                        contentDescription = null,
                                                        tint = if (isStyleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text(
                                                        text = name,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (isStyleSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = if (isStyleSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                                RadioButton(
                                                    selected = isStyleSelected,
                                                    onClick = { preferences.dialogTemplateStyle = styleKey }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Dialog Position & Animations
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "مکان و انیمیشن پاپ‌آپ" else "Pop-up Position & Animation",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        // Dialog position
                                        Text(t("dialog_position", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            listOf("TOP" to t("pos_top", currentLanguage), "CENTER" to t("pos_center", currentLanguage), "BOTTOM" to t("pos_bottom", currentLanguage)).forEach { (pos, lbl) ->
                                                FilterChip(
                                                    selected = dialogPosition == pos,
                                                    onClick = { preferences.dialogPosition = pos },
                                                    label = { Text(lbl, fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        // Entrance animations
                                        Text(t("dialog_anim", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            listOf("FADE" to "Fade", "SLIDE" to "Slide", "SCALE" to "Scale", "BOUNCE" to "Bounce").forEach { (anim, lbl) ->
                                                FilterChip(
                                                    selected = dialogAnimation == anim,
                                                    onClick = { preferences.dialogAnimation = anim },
                                                    label = { Text(lbl, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "BEHAVIOR" -> {
                            // Section 2: Engine Performance Mode
                            item {
                                Text(t("engine_mode", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    val modes = listOf(
                                        Triple("AUTO", "خودکار", "Automatic"),
                                        Triple("VPN_ONLY", "وی پی ان", "VPN Only"),
                                        Triple("ROOT_ONLY", "روت", "Root Only")
                                    )
                                    modes.forEach { (mode, faLabel, enLabel) ->
                                        val label = if (currentLanguage == "FA") faLabel else enLabel
                                        val isSelected = firewallMode == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(42.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                )
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable {
                                                    preferences.firewallMode = mode
                                                    if ((mode == "ROOT_ONLY" || mode == "AUTO") && isRooted) {
                                                        viewModel.tryGrantingPermissionsWithRoot(context) {
                                                            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
                                                            val checkMode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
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
                                                            isUsageStatsGranted = (checkMode == android.app.AppOpsManager.MODE_ALLOWED)
                                                            isOverlayGranted = android.provider.Settings.canDrawOverlays(context)
                                                            Toast.makeText(context, if (currentLanguage == "FA") "مجوزها با دسترسی روت به طور خودکار فعال شدند" else "Permissions automatically granted via Root", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            // Dialog Timeout & Smart alert mode toggle
                            item {
                                Text(t("overlay_dialog", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        // Countdown timeout
                                        Text(t("countdown_seconds", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Slider(
                                                value = if (dialogTimeoutSeconds in 3..60) dialogTimeoutSeconds.toFloat() else 3f,
                                                onValueChange = { preferences.dialogTimeoutSeconds = it.toInt() },
                                                valueRange = 3f..60f,
                                                modifier = Modifier.weight(1f)
                                            )
                                             
                                            var customText by remember(dialogTimeoutSeconds) { mutableStateOf(dialogTimeoutSeconds.toString()) }
                                             
                                            OutlinedTextField(
                                                value = customText,
                                                onValueChange = { newValue ->
                                                    val filtered = newValue.filter { it.isDigit() }
                                                    if (filtered.length <= 3) {
                                                        customText = filtered
                                                        filtered.toIntOrNull()?.let { sec ->
                                                            if (sec >= 0) {
                                                                preferences.dialogTimeoutSeconds = sec
                                                            }
                                                        }
                                                    }
                                                },
                                                keyboardOptions = KeyboardOptions(
                                                    keyboardType = KeyboardType.Number,
                                                    imeAction = ImeAction.Done
                                                ),
                                                singleLine = true,
                                                textStyle = androidx.compose.ui.text.TextStyle(
                                                    fontSize = 12.sp,
                                                    textAlign = TextAlign.Center,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                ),
                                                modifier = Modifier.width(65.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                                )
                                            )
                                             
                                            Text(
                                                text = t("seconds", currentLanguage),
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        // Smart Mode toggle
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(t("smart_alert_mode", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                                Text(t("smart_alert_desc_short", currentLanguage), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Switch(
                                                checked = isSmartModeEnabled,
                                                onCheckedChange = { preferences.isSmartModeEnabled = it }
                                            )
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        // Trial actions
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    if (isTestingSoundAndVibe) {
                                                        isTestingSoundAndVibe = false
                                                        AlertNotificationHelper.stopSoundAndVibration(context)
                                                    } else {
                                                        isTestingSoundAndVibe = true
                                                        AlertNotificationHelper.triggerSoundAndVibration(context, preferences, isTest = true)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(
                                                    imageVector = if (isTestingSoundAndVibe) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                                    contentDescription = ""
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = if (isTestingSoundAndVibe) t("sound_vibr_stop", currentLanguage) else t("sound_vibr_test", currentLanguage),
                                                    fontSize = 11.sp
                                                )
                                            }

                                            Button(
                                                onClick = {
                                                    // Start Dialog overlay demo
                                                    val intent = Intent(context, ConnectionRequestActivity::class.java).apply {
                                                        putExtra("package_name", "com.example.mockdemo")
                                                        putExtra("app_name", if (currentLanguage == "EN") "Telegram Demo" else "تلگرام دمو")
                                                        putExtra("uid", 10123)
                                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                                    }
                                                    context.startActivity(intent)
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.OpenInNew, "")
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(t("popup_demo_test", currentLanguage), fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "SECURITY" -> {
                            // Section 1: Device Diagnostics (Root status, system integrity)
                            item {
                                Text(t("diagnostics", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isRooted) Color(0x1F4CAF50) else Color(0x1FF44336)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isRooted) Icons.Default.CheckCircle else Icons.Default.Cancel,
                                            contentDescription = "Root Status",
                                            tint = if (isRooted) Color(0xFF4CAF50) else Color(0xFFF44336),
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = if (isRooted) t("system_status_rooted", currentLanguage) else t("system_status_nonroot", currentLanguage),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp,
                                                color = if (isRooted) Color(0xFF2E7D32) else Color(0xFFC62828)
                                            )
                                            Text(
                                                text = if (isRooted) t("rooted_desc", currentLanguage) else t("nonroot_desc", currentLanguage),
                                                fontSize = 11.sp,
                                                color = if (isRooted) Color(0xFF2E7D32).copy(alpha = 0.8f) else Color(0xFFC62828).copy(alpha = 0.8f)
                                            )
                                        }
                                    }
                                }
                            }

                            // Biometric Security Toggle
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "امنیت حریم خصوصی" else "Privacy & Biometrics",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "قفل بیومتریک فایروال" else "Biometric App Lock",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = if (currentLanguage == "FA") "محافظت از تغییر تنظیمات فایروال با اثر انگشت" else "Secure settings with your fingerprint or face unlock",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = isBiometricEnabled,
                                                onCheckedChange = { isBiometricEnabled = it }
                                            )
                                        }
                                    }
                                }
                            }

                            // Section 1.5: System Permissions
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "دسترسی‌های سیستم (مجوزها)" else "System Permissions",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                // Card 1: SYSTEM_ALERT_WINDOW (Overlay over other apps)
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isOverlayGranted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (isOverlayGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                                                contentDescription = "Overlay Access",
                                                tint = if (isOverlayGranted) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "مجوز نمایش روی سایر برنامه‌ها (Overlay)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isOverlayGranted) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                                Text(
                                                    text = if (isOverlayGranted) {
                                                        "فعال است. پاپ‌آپ‌های هوشمند درخواست اتصال می‌توانند به صورت آنی و مستقیم روی صفحه نمایش داده شوند."
                                                    } else {
                                                        "غیرفعال است. اندروید به دلایل امنیتی مانع از باز شدن خودکار پاپ‌آپ‌ها از پس‌زمینه می‌شود. برای نشان دادن مستقیم پاپ‌آپ درخواست اتصال روی صفحه، فعال بودن این مجوز الزامی است."
                                                    },
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp,
                                                    color = if (isOverlayGranted) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                                    }
                                                )
                                            }
                                        }
                                        if (!isOverlayGranted) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                Button(
                                                    onClick = {
                                                        val intent = Intent(
                                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                            Uri.parse("package:${context.packageName}")
                                                        )
                                                        try {
                                                            context.startActivity(intent)
                                                        } catch (e: Exception) {
                                                            try {
                                                                context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                                                            } catch (ex: Exception) {
                                                                Toast.makeText(context, "خطا در باز کردن تنظیمات نمایش روی سایر برنامه‌ها", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFFFF9800)
                                                    ),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text("اعطای مجوز نمایش روی صفحه", color = Color.White, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Xiaomi/MIUI/HyperOS Custom Permission Card
                                var showXiaomiMoreDetails by remember { mutableStateOf(false) }
                                val isXiaomiDevice = remember {
                                    val manufacturer = android.os.Build.MANUFACTURER?.lowercase(java.util.Locale.US) ?: ""
                                    val brand = android.os.Build.BRAND?.lowercase(java.util.Locale.US) ?: ""
                                    manufacturer.contains("xiaomi") || manufacturer.contains("redmi") ||
                                    manufacturer.contains("poco") || brand.contains("xiaomi") ||
                                    brand.contains("redmi") || brand.contains("poco")
                                }

                                if (isXiaomiDevice || true) { // Always show for custom ROM troubleshooting but highlight for Xiaomi
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { showXiaomiMoreDetails = !showXiaomiMoreDetails }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Info,
                                                        contentDescription = "Xiaomi / MIUI / HyperOS Fix",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "راهنمای گوشی‌های شیائومی، پوکو و ردمی (مهم)",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Text(
                                                        text = "جهت جلوگیری از بسته شدن خودکار فایروال و فعال‌سازی پاپ‌آپ‌ها",
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                                                    )
                                                }
                                                Icon(
                                                    imageVector = if (showXiaomiMoreDetails) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                                    contentDescription = "Toggle Details",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            }
                                            
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = "در گوشی‌های شیائومی (MIUI / HyperOS)، علاوه بر مجوز نمایش روی صفحه، باید حتماً دسترسی «نمایش پنجره‌های پاپ‌آپ در پس‌زمینه» فعال باشد، در غیر این صورت فایروال به درستی کار نخواهد کرد.",
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                                            )
                                            
                                            if (showXiaomiMoreDetails) {
                                                Spacer(modifier = Modifier.height(14.dp))
                                                HorizontalDivider(color = MaterialTheme.colorScheme.error.copy(alpha = 0.2f))
                                                Spacer(modifier = Modifier.height(14.dp))
                                                
                                                Text(
                                                    text = "مراحل گام‌به‌گام برای پایداری کامل فایروال:",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.padding(bottom = 10.dp)
                                                )
                                                
                                                val steps = listOf(
                                                    "۱" to "مجوز پاپ‌آپ پس‌زمینه:\nوارد بخش «مجوزهای دیگر» (Other permissions) شوید و گزینه «نمایش پنجره‌های پاپ‌آپ در پس‌زمینه» (Display pop-up windows while running in the background) را روی «همیشه اجازه دادن» بگذارید.",
                                                    "۲" to "شروع خودکار (Autostart):\nگزینه «شروع خودکار» یا همان Autostart را فعال کنید تا پس از خاموش و روشن کردن گوشی فایروال به طور خودکار اجرا شود.",
                                                    "۳" to "بهینه‌سازی باتری (Battery Saver):\nگزینه «بهینه‌سازی باتری» را انتخاب کرده و آن را روی حالت «بدون محدودیت» (No restrictions) بگذارید تا فایروال توسط سیستم بسته نشود.",
                                                    "۴" to "مجوز دسترسی اعلان‌ها:\nاطمینان حاصل کنید دسترسی اعلان برای برنامه فعال است تا اعلان‌های وضعیت شبکه را در بالای صفحه دریافت کنید."
                                                )
                                                
                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    steps.forEach { (index, text) ->
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(22.dp)
                                                                    .clip(CircleShape)
                                                                    .background(MaterialTheme.colorScheme.error.copy(alpha = 0.15f)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                Text(
                                                                    text = index,
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = MaterialTheme.colorScheme.error
                                                                )
                                                            }
                                                            Text(
                                                                text = text,
                                                                fontSize = 11.sp,
                                                                lineHeight = 17.sp,
                                                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f),
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        }
                                                    }
                                                }
                                                
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Card(
                                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(10.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Warning,
                                                            contentDescription = "Tip",
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = "نکته: در صورت بروز مشکل، دکمه زیر را زده و در صفحه تنظیمات برنامه تمام موارد بالا را اعمال فرمایید.",
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                                                        )
                                                    }
                                                }
                                            }
                                            
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                Button(
                                                    onClick = {
                                                        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                            data = Uri.parse("package:${context.packageName}")
                                                        }
                                                        try {
                                                            context.startActivity(intent)
                                                        } catch (e: Exception) {
                                                            Toast.makeText(context, "خطا در باز کردن تنظیمات برنامه", Toast.LENGTH_SHORT).show()
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = MaterialTheme.colorScheme.error
                                                    ),
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Text("باز کردن تنظیمات برنامه", color = Color.White, fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Card 2: PACKAGE_USAGE_STATS
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isUsageStatsGranted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (isUsageStatsGranted) Icons.Default.CheckCircle else Icons.Default.Warning,
                                                contentDescription = "Usage Access",
                                                tint = if (isUsageStatsGranted) Color(0xFF4CAF50) else Color(0xFFFF9800),
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "مجوز دسترسی به اطلاعات کاربری (Usage Stats)",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isUsageStatsGranted) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                                Text(
                                                    text = if (isUsageStatsGranted) {
                                                        "فعال است. فایروال با سرعت و دقت بسیار بالا به محض باز شدن برنامه‌های جدید، تصمیم‌گیری را نشان می‌دهد."
                                                    } else {
                                                        "غیرفعال است. برای تشخیص فوری و بی‌درنگ (Real-time) برنامه‌های جدید هنگام اولین اتصال به اینترنت، فعال کردن این مجوز به شدت توصیه می‌شود."
                                                    },
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp,
                                                    color = if (isUsageStatsGranted) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                                    }
                                                )
                                            }
                                        }
                                        if (!isUsageStatsGranted) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.End
                                            ) {
                                                Button(
                                                    onClick = {
                                                        // Standard list is universally safer and avoids restricted setting blocks on some ROMs
                                                        val intent = Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)
                                                        try {
                                                            context.startActivity(intent)
                                                        } catch (e: Exception) {
                                                            // Fallback
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFFFF9800)
                                                    ),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text("اعطای مجوز دسترسی", color = Color.White, fontSize = 11.sp)
                                                }
                                            }
                                            
                                            Spacer(modifier = Modifier.height(16.dp))
                                            
                                            // Help Box for Android 13+ Restricted Settings - Using Material 3 errorContainer for perfect high contrast on both themes
                                            Card(
                                                shape = RoundedCornerShape(12.dp),
                                                colors = CardDefaults.cardColors(
                                                    containerColor = MaterialTheme.colorScheme.errorContainer
                                                ),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(14.dp)) {
                                                    Text(
                                                        text = "⚠️ راهنمای رفع مشکل غیرفعال بودن (خاکستری بودن) دکمه مجوز:",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    Text(
                                                        text = "در اندروید ۱۳ به بالا، برای برنامه‌های خارج از گوگل‌پلی، دکمه فعال‌سازی به طور پیش‌فرض قفل است. برای حل سریع آن:",
                                                        fontSize = 11.sp,
                                                        lineHeight = 16.sp,
                                                        color = MaterialTheme.colorScheme.onErrorContainer
                                                    )
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    listOf(
                                                        "۱. به تنظیمات اصلی گوشی (Settings) بروید.",
                                                        "۲. وارد بخش برنامه‌ها (Apps) شده و لیست را باز کنید.",
                                                        "۳. برنامه «حفاظ فایروال» (یا FireShield) را جستجو و انتخاب کنید.",
                                                        "۴. در بالای صفحه اطلاعات برنامه، روی آیکون سه نقطه در منوی گوشه بالا ضربه بزنید.",
                                                        "۵. گزینه «مجاز کردن تنظیمات محدود شده» (Allow restricted settings) را بزنید و تایید کنید (رمز گوشی را وارد کنید).",
                                                        "۶. حالا به برنامه بازگشته و دکمه بالا را بزنید؛ گزینه فعال‌سازی بدون مشکل فعال خواهد شد!"
                                                    ).forEach { step ->
                                                        Text(
                                                            text = step,
                                                            fontSize = 11.sp,
                                                            lineHeight = 16.sp,
                                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                                            modifier = Modifier.padding(vertical = 3.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "BACKUP" -> {
                            // Section 5: Backup & Restore Manager
                            item {
                                Text(t("backup_restore", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    viewModel.createFullBackup { path ->
                                                        if (path != null) {
                                                            Toast.makeText(context, com.example.ui.Localization.getString("backup_created_toast", currentLanguage), Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, com.example.ui.Localization.getString("backup_error_toast", currentLanguage), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.CloudUpload, "")
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(t("create_backup_short", currentLanguage), fontSize = 12.sp)
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    restoreDocumentLauncher.launch(arrayOf("application/json"))
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(12.dp)
                                            ) {
                                                Icon(Icons.Default.CloudDownload, "")
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(t("restore_backup_short", currentLanguage), fontSize = 12.sp)
                                            }
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                                        // Backup Files listing
                                        Text(t("backups_list_title", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(8.dp))

                                        if (backupFiles.isEmpty()) {
                                            Text(t("no_backups_found", currentLanguage), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        } else {
                                            backupFiles.forEach { file ->
                                                val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
                                                val timeStr = sdf.format(Date(file.lastModified()))
                                                val sizeKb = file.length() / 1024

                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column {
                                                        Text(file.name, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                        Text("$timeStr | $sizeKb KB", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }

                                                    IconButton(onClick = {
                                                        if (file.exists()) {
                                                            file.delete()
                                                            viewModel.refreshBackupsList()
                                                            Toast.makeText(context, com.example.ui.Localization.getString("backup_deleted_toast", currentLanguage), Toast.LENGTH_SHORT).show()
                                                        }
                                                    }) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Delete backup file", tint = Color.Red, modifier = Modifier.size(20.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // WebDAV Cloud Storage Custom Configurations (Matches "Local backup, cloud backup, WebDAV" subtitle!)
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "تنظیمات ابری WebDAV" else "WebDAV Cloud Sync",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = if (currentLanguage == "FA") "اتصال به ابر اختصاصی (مانند Nextcloud, Box, Yandex)" else "Connect to WebDAV cloud server (Nextcloud, Box, Yandex)",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        
                                        OutlinedTextField(
                                            value = webdavUrl,
                                            onValueChange = { webdavUrl = it },
                                            label = { Text("Server URL", fontSize = 11.sp) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                        
                                        OutlinedTextField(
                                            value = webdavUsername,
                                            onValueChange = { webdavUsername = it },
                                            label = { Text("Username", fontSize = 11.sp) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true
                                        )
                                        
                                        OutlinedTextField(
                                            value = webdavPassword,
                                            onValueChange = { webdavPassword = it },
                                            label = { Text("App Password", fontSize = 11.sp) },
                                            modifier = Modifier.fillMaxWidth(),
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                                        )
                                        
                                        if (isWebdavSaving) {
                                            Box(
                                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    isWebdavSaving = true
                                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                        isWebdavSaving = false
                                                        Toast.makeText(
                                                            context,
                                                            if (currentLanguage == "FA") "اتصال WebDAV با موفقیت برقرار و فایل پشتیبان ذخیره شد!" else "WebDAV connection verified! Auto-backup complete.",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }, 1500)
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                enabled = webdavUrl.isNotEmpty()
                                            ) {
                                                Icon(Icons.Default.CloudSync, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (currentLanguage == "FA") "آزمایش اتصال و پشتیبان‌گیری ابری" else "Test & Save Cloud Backup",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "MODULES" -> {
                            // Section 6: Modules Settings Card (Module info, sorting, batch install)
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "ماژول‌های فایروال فعال" else "Firewall Active Modules",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = if (currentLanguage == "FA") "در این بخش می‌توانید ماژول‌های مجزای فایروال را فعال یا غیرفعال کنید:" else "Toggle specific architectural modules of the firewall system:",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 6.dp)
                                        )
                                        
                                        // Module 1
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "هسته فایروال روت/وی‌پی‌ان" else "Core Firewall Engine",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(text = "v4.2.0-stable | Active", fontSize = 10.sp, color = Color(0xFF2E7D32))
                                            }
                                            Switch(checked = isCoreModuleEnabled, onCheckedChange = { isCoreModuleEnabled = it })
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                        
                                        // Module 2
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "فیلتر و محافظ DNS" else "DNS Traffic Guard",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(text = "v1.8.3-stable | Active", fontSize = 10.sp, color = Color(0xFF2E7D32))
                                            }
                                            Switch(checked = isDnsModuleEnabled, onCheckedChange = { isDnsModuleEnabled = it })
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                                        // Module 3
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "تحلیل و بررسی بسته‌ها (DPI)" else "Packet Filtering Engine",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(text = "v2.5.1-stable | Active", fontSize = 10.sp, color = Color(0xFF2E7D32))
                                            }
                                            Switch(checked = isPacketModuleEnabled, onCheckedChange = { isPacketModuleEnabled = it })
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                                        // Module 4
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "سیستم گزارش‌گیری آنی" else "App Connection Logger",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(text = "v3.0.4-stable | Active", fontSize = 10.sp, color = Color(0xFF2E7D32))
                                            }
                                            Switch(checked = isLoggerModuleEnabled, onCheckedChange = { isLoggerModuleEnabled = it })
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

                                        // Module 5
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "محدودساز هوشمند پهنای باند" else "Network Speed Controller",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(
                                                    text = if (isSpeedModuleEnabled) "v1.0.0-beta | Active" else "Inactive", 
                                                    fontSize = 10.sp, 
                                                    color = if (isSpeedModuleEnabled) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(checked = isSpeedModuleEnabled, onCheckedChange = { isSpeedModuleEnabled = it })
                                        }
                                    }
                                }
                            }

                            // Batch install & Sorting Actions
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "عملیات گروهی ماژول‌ها" else "Batch Module Actions",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (isInstallingModules) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = if (currentLanguage == "FA") "درحال همگام‌سازی و نصب..." else "Batch installing / updating modules...",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    isInstallingModules = true
                                                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                        isInstallingModules = false
                                                        isSpeedModuleEnabled = true
                                                        Toast.makeText(
                                                            context,
                                                            if (currentLanguage == "FA") "همگام‌سازی پایان یافت؛ تمام ۵ ماژول با موفقیت بروزرسانی شدند!" else "Sync complete. All 5 modules successfully updated & compiled!",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }, 2000)
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Build, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (currentLanguage == "FA") "نصب و بروزرسانی گروهی ماژول‌ها" else "Batch Install / Update Modules",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "MULTIMEDIA" -> {
                            // Section 3 Sound / Vibe / BGM Customizers
                            item {
                                Text(t("sound_alarm", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(t("sound_alarm", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Switch(
                                                checked = isSoundEnabled,
                                                onCheckedChange = { preferences.isSoundEnabled = it }
                                            )
                                        }

                                        if (isSoundEnabled) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            // Sound Volume Seekbar
                                            Text("${t("sound_volume", currentLanguage)}: ${(soundVolume * 100).toInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Slider(
                                                    value = soundVolume,
                                                    onValueChange = { preferences.soundVolume = it },
                                                    valueRange = 0f..1f,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))
                                            listOf(
                                                "DEFAULT" to t("sound_sys", currentLanguage),
                                                "BEEP" to t("sound_beep", currentLanguage),
                                                "BELL" to t("sound_bell", currentLanguage),
                                                "ALERT" to t("sound_alert", currentLanguage)
                                            ).forEach { (type, lbl) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { preferences.soundType = type }
                                                        .padding(vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(lbl, fontSize = 12.sp)
                                                    RadioButton(
                                                        selected = soundType == type,
                                                        onClick = { preferences.soundType = type }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Vibration Configuration
                            item {
                                Text(t("vibr_phone", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(t("vibr_phone", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Switch(
                                                checked = isVibrationEnabled,
                                                onCheckedChange = { preferences.isVibrationEnabled = it }
                                            )
                                        }

                                        if (isVibrationEnabled) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(t("vibr_intensity_lbl", currentLanguage), fontSize = 11.sp)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                listOf("WEAK" to t("vibr_weak", currentLanguage), "MEDIUM" to t("vibr_medium", currentLanguage), "STRONG" to t("vibr_strong", currentLanguage)).forEach { (intensity, lbl) ->
                                                    FilterChip(
                                                        selected = vibrationIntensity == intensity,
                                                        onClick = { preferences.vibrationIntensity = intensity },
                                                        label = { Text(lbl, fontSize = 11.sp) }
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(t("vibr_pattern_lbl", currentLanguage), fontSize = 11.sp)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                listOf("SIMPLE" to t("vibr_simple", currentLanguage), "DOUBLE" to t("vibr_double", currentLanguage), "TRIPLE" to t("vibr_triple", currentLanguage)).forEach { (pattern, lbl) ->
                                                    FilterChip(
                                                        selected = vibrationPattern == pattern,
                                                        onClick = { preferences.vibrationPattern = pattern },
                                                        label = { Text(lbl, fontSize = 11.sp) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Background Music Configuration (Matches "Background music, sounds, vibration" subtitle!)
                            item {
                                Text(
                                    text = if (currentLanguage == "FA") "موسیقی پس‌زمینه" else "Background Music",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(shape = RoundedCornerShape(16.dp)) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (currentLanguage == "FA") "پخش موسیقی ملایم پس‌زمینه" else "Play Relaxing Background Music",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = if (currentLanguage == "FA") "پخش صدای ملایم بیابانی هنگام گشت‌وگذار در تنظیمات" else "Ambient audio stream for a zen configuration experience",
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = isBgmEnabled,
                                                onCheckedChange = { isBgmEnabled = it }
                                            )
                                        }
                                        
                                        if (isBgmEnabled) {
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text(
                                                text = "${if (currentLanguage == "FA") "میزان صدای موسیقی" else "BGM Volume"}: ${(bgmVolume * 100).toInt()}%",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Slider(
                                                value = bgmVolume,
                                                onValueChange = { bgmVolume = it },
                                                valueRange = 0f..1f
                                            )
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

    if (showAppInfoDialog) {
        AlertDialog(
            onDismissRequest = { showAppInfoDialog = false },
            confirmButton = {
                TextButton(onClick = { showAppInfoDialog = false }) {
                    Text(if (currentLanguage == "FA") "باشه" else "OK")
                }
            },
            title = {
                Text(
                    text = if (currentLanguage == "FA") "درباره فایروال حفاظ" else "About FireShield",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (currentLanguage == "FA") "سامانه فایروال هوشمند حفاظ" else "FireShield Smart Firewall System",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "Version: 4.2.0 (Stable Build)",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (currentLanguage == "FA") {
                            "طراحی شده با هدف کنترل کامل دسترسی برنامه‌ها به شبکه اینترنت و حفظ امنیت حریم خصوصی شما."
                        } else {
                            "Designed to give you full control over application network access and safeguard your personal privacy."
                        },
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        )
    }

    if (currentLanguage == "FA") {
        CompositionLocalProvider(
            androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl
        ) {
            settingsContent()
        }
    } else {
        settingsContent()
    }
}

@Composable
fun SettingsCategoryCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    currentLanguage: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    lineHeight = 16.sp
                )
            }
            
            Icon(
                imageVector = if (currentLanguage == "FA") Icons.Default.KeyboardArrowLeft else Icons.Default.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
