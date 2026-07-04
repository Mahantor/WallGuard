package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.db.StatsEntity
import com.example.domain.AppInfo
import com.example.ui.FirewallViewModel
import com.example.ui.t
import com.example.ui.formatBytes
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(viewModel: FirewallViewModel) {
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    var selectedTab by remember { mutableStateOf(0) } // 0: Blocked, 1: Allowed, 2: Analytics
    var showResetDialog by remember { mutableStateOf(false) }

    val recentStats by viewModel.recentStats.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()

    val lastResetTime = remember(viewModel.preferences.lastStatsResetTime) {
        val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.getDefault())
        sdf.format(Date(viewModel.preferences.lastStatsResetTime))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = t("stats_title", currentLanguage),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(if (currentLanguage == "FA") Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(end = if (currentLanguage == "FA") 16.dp else 0.dp)
                        )
                    }
                },
                navigationIcon = {
                    if (currentLanguage == "FA" && selectedTab == 2) {
                        IconButton(onClick = { showResetDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Stats", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                actions = {
                    if (currentLanguage != "FA" && selectedTab == 2) {
                        IconButton(onClick = { showResetDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Stats", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Tab rows
            TabRow(selectedTabIndex = selectedTab) {
                if (currentLanguage == "FA") {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text(t("tab_allowed", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text(t("tab_blocked", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                        Text(t("tab_requested", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text(t("tab_blocked", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text(t("tab_allowed", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                        Text(t("tab_requested", currentLanguage), modifier = Modifier.padding(10.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (currentLanguage == "FA") {
                when (selectedTab) {
                    0 -> AllowedAppsTabContent(installedApps, viewModel, currentLanguage)
                    1 -> BlockedAppsTabContent(installedApps, viewModel, currentLanguage)
                    2 -> AnalyticsTabContent(recentStats, lastResetTime, currentLanguage)
                }
            } else {
                when (selectedTab) {
                    0 -> BlockedAppsTabContent(installedApps, viewModel, currentLanguage)
                    1 -> AllowedAppsTabContent(installedApps, viewModel, currentLanguage)
                    2 -> AnalyticsTabContent(recentStats, lastResetTime, currentLanguage)
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(t("clear_stats_confirm_title", currentLanguage)) },
            text = { Text(t("clear_stats_confirm_desc", currentLanguage)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetTodayStats()
                        showResetDialog = false
                        Toast.makeText(context, com.example.ui.Localization.getString("clear_stats_success", currentLanguage), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(t("clear", currentLanguage))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(t("cancel", currentLanguage))
                }
            }
        )
    }
}

@Composable
fun BlockedAppsTabContent(apps: List<AppInfo>, viewModel: FirewallViewModel, currentLanguage: String) {
    val blockedApps = remember(apps) {
        apps.filter { it.isBlocked || it.isAlwaysDeny || it.isPermanentBlock }
    }

    if (blockedApps.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.CheckCircleOutline,
                    contentDescription = null,
                    tint = Color(0xFF4CAF50),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (currentLanguage == "FA") "هیچ برنامه‌ای مسدود نیست." else "No blocked applications.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(blockedApps, key = { it.packageName }) { app ->
                AppBlockStatusRow(app, isBlocked = true, currentLanguage) {
                    viewModel.toggleAppBlock(app.packageName, false)
                }
            }
        }
    }
}

@Composable
fun AllowedAppsTabContent(apps: List<AppInfo>, viewModel: FirewallViewModel, currentLanguage: String) {
    val allowedApps = remember(apps) {
        apps.filter { !it.isBlocked && !it.isAlwaysDeny && !it.isPermanentBlock && it.hasConfiguredRule }
    }

    if (allowedApps.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier.size(52.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (currentLanguage == "FA") "هیچ قانون دسترسی آزادی ثبت نشده است." else "No custom allowed rules.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(allowedApps, key = { it.packageName }) { app ->
                AppBlockStatusRow(app, isBlocked = false, currentLanguage) {
                    viewModel.toggleAppBlock(app.packageName, true)
                }
            }
        }
    }
}

@Composable
fun AppBlockStatusRow(app: AppInfo, isBlocked: Boolean, currentLanguage: String, onToggle: () -> Unit) {
    val context = LocalContext.current
    val appIcon = remember(app.packageName) {
        try {
            context.packageManager.getApplicationIcon(app.packageName)
        } catch (e: Exception) {
            null
        }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Icon
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
                contentAlignment = Alignment.Center
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon.toBitmap().asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Text(
                        text = app.appName.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = app.packageName,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Action Button
            IconButton(
                onClick = onToggle,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        if (isBlocked) Color(0x1F4CAF50) else Color(0x1FF44336)
                    )
            ) {
                Icon(
                    imageVector = if (isBlocked) Icons.Default.LockOpen else Icons.Default.Block,
                    contentDescription = null,
                    tint = if (isBlocked) Color(0xFF4CAF50) else Color(0xFFF44336),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun AnalyticsTabContent(stats: List<StatsEntity>, lastResetTime: String, currentLanguage: String) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Last Reset Header
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                val resetHeader = String.format(com.example.ui.Localization.getString("last_reset", currentLanguage), lastResetTime)
                Text(
                    text = resetHeader,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 16.dp),
                    textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left
                )
            }
        }

        // Donut ratio chart
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                RateDonutChartTab(stats, currentLanguage)
            }
        }

        // Section Title: Requested logs
        item {
            Text(
                text = if (currentLanguage == "FA") "بیشترین درخواست‌های بررسی ترافیک" else "Most Traffic Connection Requests",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Requested apps list items
        val requested = stats.filter { it.eventType == "DIALOG_SHOW" || it.eventType.contains("DIALOG") }
            .groupBy { it.packageName }
            .map { (pkg, list) -> pkg to list }
            .sortedByDescending { it.second.size }

        if (requested.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = t("no_blocked_traffic", currentLanguage),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val totalReq = requested.sumOf { it.second.size }
            itemsIndexed(requested.take(10)) { index, (pkg, list) ->
                val count = list.size
                val pct = if (totalReq > 0) count.toFloat() / totalReq.toFloat() else 0f
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    StatRowItem(rank = index + 1, label = list.first().appName, pkg = pkg, count = count, pct = pct, currentLanguage = currentLanguage)
                }
            }
        }
    }
}

@Composable
fun RateDonutChartTab(stats: List<StatsEntity>, currentLanguage: String) {
    val blockCount = remember(stats) {
        stats.count { it.eventType.contains("BLOCK") || it.eventType.contains("DENY") }
    }
    val allowCount = remember(stats) {
        stats.count { it.eventType.contains("ALLOW") || it.eventType.contains("ACCEPT") }
    }

    val total = blockCount + allowCount
    val blockRate = if (total > 0) (blockCount.toFloat() / total.toFloat()) else 0.5f
    val allowRate = if (total > 0) (allowCount.toFloat() / total.toFloat()) else 0.5f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = t("ratio_title", currentLanguage),
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )
        Spacer(modifier = Modifier.height(24.dp))

        // Donut Chart Canvas
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(200.dp)) {
                val strokeWidth = 28.dp.toPx()
                val sizeVal = size.minDimension - strokeWidth
                val topLeftOffset = strokeWidth / 2

                // Allowed Arc (Green)
                drawArc(
                    color = Color(0xFF4CAF50),
                    startAngle = -90f,
                    sweepAngle = allowRate * 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    size = androidx.compose.ui.geometry.Size(sizeVal, sizeVal),
                    topLeft = Offset(topLeftOffset, topLeftOffset)
                )

                // Blocked Arc (Red)
                drawArc(
                    color = Color(0xFFF44336),
                    startAngle = -90f + (allowRate * 360f),
                    sweepAngle = blockRate * 360f,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    size = androidx.compose.ui.geometry.Size(sizeVal, sizeVal),
                    topLeft = Offset(topLeftOffset, topLeftOffset)
                )
            }

            // Central percent text
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${(blockRate * 100).toInt()}%",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF44336)
                )
                Text(
                    text = t("block_rate", currentLanguage),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(40.dp))

        // Legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            LegendItem(label = t("legend_allowed", currentLanguage), color = Color(0xFF4CAF50), count = allowCount, pct = (allowRate * 100).toInt(), currentLanguage = currentLanguage)
            LegendItem(label = t("legend_blocked", currentLanguage), color = Color(0xFFF44336), count = blockCount, pct = (blockRate * 100).toInt(), currentLanguage = currentLanguage)
        }
    }
}

@Composable
fun LegendItem(label: String, color: Color, count: Int, pct: Int, currentLanguage: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            val suffix = String.format(com.example.ui.Localization.getString("times_suffix", currentLanguage), count)
            Text("$suffix ($pct%)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun StatRowItem(rank: Int, label: String, pkg: String, count: Int, pct: Float, currentLanguage: String) {
    val rankColor = when (rank) {
        1 -> Color(0xFFFFD700) // Gold
        2 -> Color(0xFFC0C0C0) // Silver
        3 -> Color(0xFFCD7F32) // Bronze
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
    }

    val cardBg = when (rank) {
        1 -> MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
        2 -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.05f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, if (rank <= 3) rankColor.copy(alpha = 0.3f) else Color.Transparent),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rank circle badge with modern ring
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(rankColor.copy(alpha = 0.15f))
                    .border(1.dp, rankColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$rank",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (rank <= 3) rankColor else MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = pkg,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = rankColor,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(horizontalAlignment = Alignment.End) {
                val suffix = String.format(com.example.ui.Localization.getString("times_suffix", currentLanguage), count)
                Text(
                    text = suffix,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${(pct * 100).toInt()}%",
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
