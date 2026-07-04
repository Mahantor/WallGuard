package com.example.ui.screens

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import com.example.MainActivity
import com.example.data.db.ScheduleEntity
import com.example.domain.AppInfo
import com.example.ui.FirewallViewModel
import com.example.ui.t
import com.example.ui.formatBytes
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailsScreen(
    packageName: String,
    viewModel: FirewallViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val apps by viewModel.installedApps.collectAsState()
    val app = remember(apps, packageName) { apps.find { it.packageName == packageName } }

    val schedules by viewModel.getSchedulesForApp(packageName).collectAsState(initial = emptyList())

    var isAddScheduleVisible by remember { mutableStateOf(false) }
    var scheduleToEdit by remember { mutableStateOf<ScheduleEntity?>(null) }

    // Input States
    var limitInput by remember { mutableStateOf("") }

    LaunchedEffect(app) {
        if (app != null && limitInput.isEmpty() && app.volumeLimitBytes > 0L) {
            limitInput = (app.volumeLimitBytes / (1024 * 1024)).toString() // Convert back to MB
        }
    }

    // JSON Sharing contracts
    val shareRuleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {}

    val importDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importRule(uri) { success ->
                if (success) {
                    Toast.makeText(context, com.example.ui.Localization.getString("import_success", currentLanguage), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, com.example.ui.Localization.getString("import_error", currentLanguage), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (app == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val appIcon: Drawable? = remember(packageName) {
        try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (e: Exception) {
            null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(t("app_settings_title", currentLanguage), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    // Export JSON Button
                    IconButton(onClick = {
                        viewModel.exportRule(packageName) { filePath ->
                            if (filePath != null) {
                                try {
                                    val file = File(filePath)
                                    val contentUri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.provider",
                                        file
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_STREAM, contentUri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, com.example.ui.Localization.getString("export_rule", currentLanguage)))
                                } catch (e: Exception) {
                                    Toast.makeText(context, com.example.ui.Localization.getString("share_error", currentLanguage), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }) {
                        Icon(Icons.Default.Upload, contentDescription = "Export Rule")
                    }

                    // Import JSON Button
                    IconButton(onClick = {
                        importDocumentLauncher.launch(arrayOf("application/json"))
                    }) {
                        Icon(Icons.Default.Download, contentDescription = "Import Rule")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. App Header Card with Mini-Usage Chart
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                if (appIcon != null) {
                                    Image(
                                        bitmap = appIcon.toBitmap().asImageBitmap(),
                                        contentDescription = "App Icon",
                                        modifier = Modifier.size(40.dp)
                                    )
                                } else {
                                    Text(app.appName.take(1).uppercase(), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column {
                                Text(app.appName, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(app.packageName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Mini consumption visualizer (Today, Week, Month)
                        Text(
                            text = t("total_usage_stats", currentLanguage),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        UsageProgressBar(label = t("today", currentLanguage), bytes = app.todayTotalBytes, targetBytes = 1000 * 1024 * 1024L) // 1GB
                        UsageProgressBar(label = t("this_week", currentLanguage), bytes = app.todayTotalBytes * 4, targetBytes = 5000 * 1024 * 1024L) // 5GB
                        UsageProgressBar(label = t("this_month", currentLanguage), bytes = app.todayTotalBytes * 12, targetBytes = 20000 * 1024 * 1024L) // 20GB
                    }
                }
            }

            // 2. Rules Controls (Permanent & Network Restrictions)
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(t("access_restrictions", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(12.dp))

                        // Permanent block
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(t("permanent_block_lbl", currentLanguage), fontSize = 13.sp)
                            Switch(
                                checked = app.isPermanentBlock,
                                onCheckedChange = { viewModel.toggleAppPermanentBlock(app.packageName, it) },
                                modifier = Modifier.testTag("permanent_block_switch")
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                        // Network type selection chips
                        Text(t("allowed_network_type", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "ALL" to t("net_all", currentLanguage),
                                "WIFI_ONLY" to t("net_wifi", currentLanguage),
                                "MOBILE_ONLY" to t("net_mobile", currentLanguage),
                                "BLOCK_ROAMING" to t("net_roaming", currentLanguage)
                            ).forEach { (type, label) ->
                                val selected = app.networkType == type
                                FilterChip(
                                    selected = selected,
                                    onClick = { viewModel.updateAppNetworkType(app.packageName, type) },
                                    label = { Text(label, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Traffic limit block configurations
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(t("volume_threshold", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = limitInput,
                                onValueChange = { limitInput = it },
                                label = { Text(t("threshold_label", currentLanguage)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp)
                            )

                            Button(
                                onClick = {
                                    val mbVal = limitInput.toLongOrNull() ?: 0L
                                    val bytes = mbVal * 1024L * 1024L
                                    viewModel.updateAppVolumeLimit(app.packageName, bytes)
                                    Toast.makeText(context, com.example.ui.Localization.getString("rule_saved", currentLanguage), Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(t("save", currentLanguage))
                            }

                            if (app.volumeLimitBytes > 0L) {
                                IconButton(onClick = {
                                    viewModel.clearAppVolumeLimit(app.packageName)
                                    limitInput = ""
                                    Toast.makeText(context, com.example.ui.Localization.getString("rule_cleared", currentLanguage), Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Clear limit", tint = Color.Red)
                                }
                            }
                        }

                        if (app.volumeLimitBytes > 0L) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val pct = (app.todayTotalBytes.toFloat() / app.volumeLimitBytes.toFloat()).coerceAtMost(1.0f)
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (pct > 0.9f) Color.Red else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val pctText = String.format(com.example.ui.Localization.getString("consumed_pct", currentLanguage), (pct * 100).toInt(), formatBytes(app.volumeLimitBytes))
                            Text(
                                text = pctText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Warning trigger tester
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                        OutlinedButton(
                            onClick = {
                                triggerSimulatedWarningNotification(context, app.appName, 80)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.NotificationImportant, contentDescription = "Test Notification")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(t("test_simulated_warning", currentLanguage), fontSize = 12.sp)
                        }
                    }
                }
            }

            // 4. Time Schedules Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(t("schedules_and_blocking", currentLanguage), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Button(
                        onClick = {
                            if (schedules.size >= 10) {
                                Toast.makeText(context, com.example.ui.Localization.getString("max_schedules_toast", currentLanguage), Toast.LENGTH_SHORT).show()
                            } else {
                                scheduleToEdit = null
                                isAddScheduleVisible = true
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Schedule", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(t("add_new_schedule", currentLanguage), fontSize = 12.sp)
                    }
                }
            }

            // Schedules Listing
            if (schedules.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = t("no_schedules_msg", currentLanguage),
                            fontSize = 11.sp,
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(schedules, key = { it.id }) { s ->
                    ScheduleCardItem(
                        schedule = s,
                        currentLanguage = currentLanguage,
                        onDelete = { viewModel.deleteSchedule(s.id) },
                        onEdit = {
                            scheduleToEdit = s
                            isAddScheduleVisible = true
                        },
                        onPriorityChange = { newPriority ->
                            viewModel.updateSchedule(s.copy(priority = newPriority))
                        }
                    )
                }
            }
        }
    }

    // Schedule dialog overlay
    if (isAddScheduleVisible) {
        ScheduleDialog(
            schedule = scheduleToEdit,
            packageName = packageName,
            uid = app.uid,
            existingSchedules = schedules,
            currentLanguage = currentLanguage,
            onDismiss = { isAddScheduleVisible = false },
            onSave = { schedule ->
                if (scheduleToEdit == null) {
                    viewModel.addSchedule(schedule)
                } else {
                    viewModel.updateSchedule(schedule)
                }
                isAddScheduleVisible = false
            }
        )
    }
}

@Composable
fun UsageProgressBar(label: String, bytes: Long, targetBytes: Long) {
    val pct = (bytes.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatBytes(bytes), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(2.dp))
        LinearProgressIndicator(
            progress = { pct },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

@Composable
fun ScheduleCardItem(
    schedule: ScheduleEntity,
    currentLanguage: String,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
    onPriorityChange: (Int) -> Unit
) {
    val startStr = String.format(Locale.US, "%02d:%02d", schedule.startHour, schedule.startMinute)
    val endStr = String.format(Locale.US, "%02d:%02d", schedule.endHour, schedule.endMinute)
    val modeSymbol = if (schedule.ruleType == "ALLOW") {
        if (currentLanguage == "EN") "✅ Allow" else "✅ وصل"
    } else {
        if (currentLanguage == "EN") "❌ Deny" else "❌ قطع"
    }

    val daysText = getLocalizedDaysOfWeek(schedule.daysOfWeekBitMask, currentLanguage)

    Card(
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (currentLanguage == "EN") "$startStr to $endStr $modeSymbol" else "$startStr تا $endStr $modeSymbol",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${t("days", currentLanguage)}: $daysText",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))

                // Priority controller in layout
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${t("priority", currentLanguage)}: ${schedule.priority}", fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.width(12.dp))
                    IconButton(
                        onClick = { if (schedule.priority > 1) onPriorityChange(schedule.priority - 1) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.ArrowDropUp, contentDescription = "Increase Priority")
                    }
                    IconButton(
                        onClick = { if (schedule.priority < 10) onPriorityChange(schedule.priority + 1) },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Decrease Priority")
                    }
                }
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit Schedule", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Schedule", tint = Color.Red)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDialog(
    schedule: ScheduleEntity?,
    packageName: String,
    uid: Int,
    existingSchedules: List<ScheduleEntity>,
    currentLanguage: String,
    onDismiss: () -> Unit,
    onSave: (ScheduleEntity) -> Unit
) {
    val context = LocalContext.current
    var startHour by remember { mutableStateOf(schedule?.startHour ?: 8) }
    var startMinute by remember { mutableStateOf(schedule?.startMinute ?: 0) }
    var endHour by remember { mutableStateOf(schedule?.endHour ?: 10) }
    var endMinute by remember { mutableStateOf(schedule?.endMinute ?: 0) }

    var ruleType by remember { mutableStateOf(schedule?.ruleType ?: "ALLOW") }
    var daysBitMask by remember { mutableStateOf(schedule?.daysOfWeekBitMask ?: 127) } // Default all days
    var priority by remember { mutableStateOf(schedule?.priority ?: 1) }

    var showOverlapWarning by remember { mutableStateOf(false) }

    val daysText = getLocalizedDaysOfWeek(daysBitMask, currentLanguage)
    val startStr = String.format(Locale.US, "%02d:%02d", startHour, startMinute)
    val endStr = String.format(Locale.US, "%02d:%02d", endHour, endMinute)
    val modeText = if (ruleType == "ALLOW") {
        if (currentLanguage == "EN") "✅ Allow" else "✅ وصل"
    } else {
        if (currentLanguage == "EN") "❌ Deny" else "❌ قطع"
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = if (schedule == null) t("add_schedule_title", currentLanguage) else t("edit_schedule_title", currentLanguage),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Time configurations
                Text(t("start_end_time", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t("start_hour", currentLanguage), fontSize = 10.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { startHour = (startHour + 23) % 24 }) { Icon(Icons.Default.Remove, "") }
                            Text("$startHour", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            IconButton(onClick = { startHour = (startHour + 1) % 24 }) { Icon(Icons.Default.Add, "") }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t("start_minute", currentLanguage), fontSize = 10.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { startMinute = (startMinute + 59) % 60 }) { Icon(Icons.Default.Remove, "") }
                            Text("$startMinute", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            IconButton(onClick = { startMinute = (startMinute + 1) % 60 }) { Icon(Icons.Default.Add, "") }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t("end_hour", currentLanguage), fontSize = 10.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { endHour = (endHour + 23) % 24 }) { Icon(Icons.Default.Remove, "") }
                            Text("$endHour", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            IconButton(onClick = { endHour = (endHour + 1) % 24 }) { Icon(Icons.Default.Add, "") }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(t("end_minute", currentLanguage), fontSize = 10.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { endMinute = (endMinute + 59) % 60 }) { Icon(Icons.Default.Remove, "") }
                            Text("$endMinute", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            IconButton(onClick = { endMinute = (endMinute + 1) % 60 }) { Icon(Icons.Default.Add, "") }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Rule Type RadioGroup
                Text(t("rule_type", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = ruleType == "ALLOW", onClick = { ruleType = "ALLOW" })
                        Text(t("rule_allow", currentLanguage), fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = ruleType == "DENY", onClick = { ruleType = "DENY" })
                        Text(t("rule_deny", currentLanguage), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Weekdays Multi-select Chips
                Text(t("select_days", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val daysList = if (currentLanguage == "EN") {
                        listOf("Sa", "Su", "Mo", "Tu", "We", "Th", "Fr")
                    } else {
                        listOf("شن", "یک", "دو", "سه", "چهار", "پنج", "جم")
                    }
                    daysList.forEachIndexed { index, label ->
                        val selected = (daysBitMask and (1 shl index)) != 0
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    daysBitMask = if (selected) {
                                        daysBitMask and (1 shl index).inv()
                                    } else {
                                        daysBitMask or (1 shl index)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Priority Slider (1 to 10)
                Text(t("schedule_priority_label", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = priority.toFloat(),
                        onValueChange = { priority = it.toInt() },
                        valueRange = 1f..10f,
                        steps = 8,
                        modifier = Modifier.weight(1f)
                    )
                    Text("$priority", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Text preview
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f))
                ) {
                    val previewText = if (currentLanguage == "EN") {
                        "$startStr to $endStr $modeText ($daysText) - Priority: $priority"
                    } else {
                        "$startStr تا $endStr $modeText ($daysText) - اولویت: $priority"
                    }
                    Text(
                        text = previewText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(10.dp),
                        textAlign = TextAlign.Center
                    )
                }

                // Check for overlaps and warn
                val overlapping = remember(startHour, startMinute, endHour, endMinute, daysBitMask) {
                    checkSchedulesOverlap(
                        startHour, startMinute, endHour, endMinute, daysBitMask,
                        excludeId = schedule?.id ?: -1,
                        existingSchedules
                    )
                }

                if (overlapping) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = t("overlap_warning", currentLanguage),
                        color = Color.Red,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Decision buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(t("cancel", currentLanguage))
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Button(
                        onClick = {
                            val finalSchedule = ScheduleEntity(
                                id = schedule?.id ?: 0,
                                uid = uid,
                                packageName = packageName,
                                startHour = startHour,
                                startMinute = startMinute,
                                endHour = endHour,
                                endMinute = endMinute,
                                ruleType = ruleType,
                                daysOfWeekBitMask = daysBitMask,
                                priority = priority,
                                isActive = true
                             )
                             onSave(finalSchedule)
                         },
                         shape = RoundedCornerShape(12.dp)
                     ) {
                         Text(t("save", currentLanguage))
                     }
                 }
             }
         }
     }
}

fun checkSchedulesOverlap(
    startH: Int, startM: Int, endH: Int, endM: Int, daysBit: Int,
    excludeId: Int, schedules: List<ScheduleEntity>
): Boolean {
    val reqStart = startH * 60 + startM
    val reqEnd = endH * 60 + endM

    for (s in schedules) {
        if (s.id == excludeId) continue
        // Check days bitmask overlap
        if ((s.daysOfWeekBitMask and daysBit) != 0) {
            val sStart = s.startHour * 60 + s.startMinute
            val sEnd = s.endHour * 60 + s.endMinute

            // Overlap condition
            val overlap = if (reqStart <= reqEnd && sStart <= sEnd) {
                reqStart < sEnd && sStart < reqEnd
            } else {
                // Spans midnight handling
                true
            }
            if (overlap) return true
        }
    }
    return false
}

fun getLocalizedDaysOfWeek(mask: Int, currentLanguage: String): String {
    val days = if (currentLanguage == "EN") {
        listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
    } else {
        listOf("شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه")
    }
    val selected = mutableListOf<String>()
    for (i in 0..6) {
        if ((mask and (1 shl i)) != 0) {
            selected.add(days[i])
        }
    }
    if (selected.size == 7) {
        return if (currentLanguage == "EN") "Every day" else "هر روز"
    }
    val separator = if (currentLanguage == "EN") ", " else "، "
    return selected.joinToString(separator)
}

fun getFarsiDaysOfWeek(mask: Int): String {
    return getLocalizedDaysOfWeek(mask, "FA")
}

fun triggerSimulatedWarningNotification(context: Context, appName: String, percent: Int) {
    val prefs = com.example.data.preferences.FirewallPreferences(context)
    val currentLanguage = prefs.currentLanguage
    val channelId = "fireshield_usage_warning_channel"
    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val channelTitle = if (currentLanguage == "EN") "Usage Limit Warnings" else "هشدارهای سقف مصرف"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            channelId,
            channelTitle,
            NotificationManager.IMPORTANCE_HIGH
        )
        notificationManager.createNotificationChannel(channel)
    }

    val openIntent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPI = PendingIntent.getActivity(context, 201, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    val title = if (currentLanguage == "EN") "Internet Usage Alert" else "هشدار حد مصرف اینترنت"
    val content = if (currentLanguage == "EN") "App \"$appName\" has reached $percent% of its usage limit." else "برنامه «$appName» به $percent٪ از سقف مصرف خود رسیده است."
    val actionView = if (currentLanguage == "EN") "View" else "مشاهده"
    val actionIncrease = if (currentLanguage == "EN") "Increase Limit" else "افزایش محدودیت"
    val actionDismiss = if (currentLanguage == "EN") "Dismiss" else "رد کردن"

    val notification = NotificationCompat.Builder(context, channelId)
        .setContentTitle(title)
        .setContentText(content)
        .setSmallIcon(android.R.drawable.ic_dialog_alert)
        .setContentIntent(openPI)
        .addAction(android.R.drawable.button_onoff_indicator_on, actionView, openPI)
        .addAction(android.R.drawable.ic_input_add, actionIncrease, openPI)
        .addAction(android.R.drawable.ic_menu_close_clear_cancel, actionDismiss, openPI)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()

    notificationManager.notify(appName.hashCode() + percent, notification)
}
