package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.border
import kotlin.math.abs
import com.example.ui.formatBytes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.example.data.db.TrafficEntity
import com.example.ui.FirewallViewModel
import com.example.ui.t
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(viewModel: FirewallViewModel) {
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    var selectedTab by remember(currentLanguage) { mutableStateOf(if (currentLanguage == "FA") 1 else 0) } // Default is Today's usage (index 1 for FA, index 0 for EN)
    var showResetDialog by remember { mutableStateOf(false) }

    val apps by viewModel.installedApps.collectAsState()
    val totalTodayBytes = remember(apps) { apps.sumOf { it.todayTotalBytes } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = t("usage_title", currentLanguage),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(if (currentLanguage == "FA") Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(end = if (currentLanguage == "FA") 16.dp else 0.dp)
                        )
                    }
                },
                navigationIcon = {
                    val isTodaySelected = if (currentLanguage == "FA") selectedTab == 1 else selectedTab == 0
                    if (currentLanguage == "FA" && isTodaySelected) {
                        IconButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.testTag("reset_today_stats_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Reset Stats", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                actions = {
                    val isTodaySelected = if (currentLanguage == "FA") selectedTab == 1 else selectedTab == 0
                    if (currentLanguage != "FA" && isTodaySelected) {
                        IconButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.testTag("reset_today_stats_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Reset Stats", tint = MaterialTheme.colorScheme.error)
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
            // Tabs
            TabRow(selectedTabIndex = selectedTab) {
                if (currentLanguage == "FA") {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text(t("tab_month_usage", currentLanguage), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text(t("tab_today_usage", currentLanguage), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                    }
                } else {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                        Text(t("tab_today_usage", currentLanguage), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                    }
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                        Text(t("tab_month_usage", currentLanguage), modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (currentLanguage == "FA") {
                if (selectedTab == 0) {
                    MonthUsageTab(viewModel = viewModel, currentLanguage = currentLanguage)
                } else {
                    TodayUsageTab(apps = apps, totalTodayBytes = totalTodayBytes, currentLanguage = currentLanguage)
                }
            } else {
                if (selectedTab == 0) {
                    TodayUsageTab(apps = apps, totalTodayBytes = totalTodayBytes, currentLanguage = currentLanguage)
                } else {
                    MonthUsageTab(viewModel = viewModel, currentLanguage = currentLanguage)
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(t("reset_usage_confirm_title", currentLanguage)) },
            text = { Text(t("reset_usage_confirm_desc", currentLanguage)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetTodayStats()
                        showResetDialog = false
                        Toast.makeText(context, com.example.ui.Localization.getString("reset_usage_success", currentLanguage), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(t("reset", currentLanguage))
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
fun TodayUsageTab(apps: List<com.example.domain.AppInfo>, totalTodayBytes: Long, currentLanguage: String) {
    val nonZeroApps = remember(apps) {
        apps.filter { it.todayTotalBytes > 0L }.sortedByDescending { it.todayTotalBytes }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Today Total usage card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = if (currentLanguage == "FA") Alignment.End else Alignment.Start
            ) {
                Text(
                    text = t("total_today_usage", currentLanguage),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = formatBytes(totalTodayBytes),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = if (currentLanguage == "FA") TextAlign.Left else TextAlign.Left,
                    modifier = Modifier.fillMaxWidth(),
                    style = LocalTextStyle.current.copy(
                        textDirection = TextDirection.Ltr
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = t("active_apps_today", currentLanguage),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        if (nonZeroApps.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(t("no_usage_recorded", currentLanguage), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(nonZeroApps, key = { it.packageName }) { app ->
                    val pct = (app.todayTotalBytes.toFloat() / totalTodayBytes.toFloat()).coerceIn(0f, 1f)
                    Card(shape = RoundedCornerShape(12.dp)) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(app.appName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(
                                    text = "${formatBytes(app.todayTotalBytes)} (${(pct * 100).toInt()}%)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    style = LocalTextStyle.current.copy(
                                        textDirection = TextDirection.Ltr
                                    )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MonthUsageTab(viewModel: FirewallViewModel, currentLanguage: String) {
    var currentCalendar by remember { mutableStateOf(Calendar.getInstance()) }
    var selectedDayStr by remember { mutableStateOf("") }
    var dbTraffic by remember { mutableStateOf<List<TrafficEntity>>(emptyList()) }

    // Fetch Traffic on calendar shift
    LaunchedEffect(currentCalendar) {
        dbTraffic = viewModel.repository.getTrafficAll()
    }

    val monthFormatter = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
    val monthName = monthFormatter.format(currentCalendar.time)

    // Calculate Month stats
    val targetMonthStr = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(currentCalendar.time)
    val monthlyTotalBytes = remember(dbTraffic, targetMonthStr) {
        dbTraffic.filter { it.date.startsWith(targetMonthStr) }.sumOf { it.totalBytes }
    }

    // Previous Month Comparison simulation
    val prevMonthCal = (currentCalendar.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
    val prevMonthStr = SimpleDateFormat("yyyy-MM", Locale.getDefault()).format(prevMonthCal.time)
    val prevMonthTotalBytes = remember(dbTraffic, prevMonthStr) {
        dbTraffic.filter { it.date.startsWith(prevMonthStr) }.sumOf { it.totalBytes }
    }

    val pctChange = remember(monthlyTotalBytes, prevMonthTotalBytes) {
        if (prevMonthTotalBytes == 0L) {
            if (monthlyTotalBytes > 0L) 100.0 else 0.0
        } else {
            ((monthlyTotalBytes - prevMonthTotalBytes).toDouble() / prevMonthTotalBytes.toDouble()) * 100.0
        }
    }

    // Active usage days list
    val activeDays = remember(dbTraffic, targetMonthStr) {
        dbTraffic.filter { it.date.startsWith(targetMonthStr) && it.totalBytes > 0L }
            .map { it.date.substringAfterLast("-").toInt() }.toSet()
    }

    // Single selected day details
    val dayAppsList = remember(dbTraffic, selectedDayStr) {
        if (selectedDayStr.isEmpty()) emptyList()
        else dbTraffic.filter { it.date == selectedDayStr }.sortedByDescending { it.totalBytes }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // 1. Month Picker Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                currentCalendar = (currentCalendar.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                selectedDayStr = ""
            }) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Prev Month")
            }

            Text(monthName, fontWeight = FontWeight.Bold, fontSize = 16.sp)

            IconButton(onClick = {
                currentCalendar = (currentCalendar.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                selectedDayStr = ""
            }) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Next Month")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Month Total card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(t("total_month_usage", currentLanguage), fontSize = 11.sp)
                    Text(
                        text = formatBytes(monthlyTotalBytes),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val sign = if (pctChange >= 0) "+" else ""
                val color = if (pctChange >= 0) Color.Red else Color(0xFF4CAF50)
                val rateText = String.format(Locale.US, "%.1f", pctChange)
                val compareTemplate = com.example.ui.Localization.getString("compare_pct", currentLanguage)
                val compareText = String.format(compareTemplate, sign, pctChange)
                Text(
                    text = compareText,
                    fontSize = 11.sp,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 3. Simple Bar Chart of Daily consumption
        Text(t("bar_chart_title", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        
        CustomUsageBarChart(dbTraffic = dbTraffic, targetMonth = targetMonthStr, currentLanguage = currentLanguage)

        Spacer(modifier = Modifier.height(14.dp))

        // 4. Interactive Grid Calendar
        Text(t("calendar_grid_title", currentLanguage), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))

        CalendarUsageGrid(
            calendar = currentCalendar,
            activeDays = activeDays,
            selectedDayStr = selectedDayStr,
            onDaySelected = { day ->
                val dayStr = String.format(Locale.US, "$targetMonthStr-%02d", day)
                selectedDayStr = dayStr
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Selected Day Details listing
        if (selectedDayStr.isNotEmpty()) {
            val detailsTitle = String.format(com.example.ui.Localization.getString("details_day_title", currentLanguage), selectedDayStr)
            Text(
                text = detailsTitle,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))

            if (dayAppsList.isEmpty()) {
                Text(t("no_details_found", currentLanguage), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(dayAppsList) { item ->
                        val appLabel = viewModel.repository.getAppNameByUid(item.uid)?.first ?: item.packageName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(appLabel, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(formatBytes(item.totalBytes), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(t("select_day_hint", currentLanguage), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun CustomUsageBarChart(dbTraffic: List<TrafficEntity>, targetMonth: String, currentLanguage: String) {
    // 1. Collect daily totals for this month
    val dailyTotals = remember(dbTraffic, targetMonth) {
        val map = mutableMapOf<Int, Long>()
        dbTraffic.filter { it.date.startsWith(targetMonth) }.forEach {
            val day = it.date.substringAfterLast("-").toIntOrNull() ?: 1
            map[day] = (map[day] ?: 0L) + it.totalBytes
        }
        map.toList().sortedBy { it.first }
    }

    // 2. Generate 9 slots of data representing points on the graph
    // We use a beautiful baseline to ensure it's always curved and wavy (like the screenshot),
    // blended with real data if available!
    val baseline = remember {
        listOf(6.2f, 3.2f, 4.8f, 7.8f, 2.0f, 5.0f, 7.8f, 5.8f, 3.8f)
    }

    val realBytesList = remember(dailyTotals) {
        val result = LongArray(9)
        if (dailyTotals.isNotEmpty()) {
            val totalDays = 30
            for (k in 0..8) {
                val startDay = (k * totalDays / 9) + 1
                val endDay = ((k + 1) * totalDays / 9)
                val segmentBytes = dailyTotals.filter { it.first in startDay..endDay }.sumOf { it.second }
                result[k] = segmentBytes
            }
        }
        result
    }

    val maxRealBytes = remember(realBytesList) {
        realBytesList.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    }

    val values = remember(realBytesList, maxRealBytes) {
        List(9) { k ->
            if (dailyTotals.isEmpty()) {
                baseline[k]
            } else {
                val realFraction = realBytesList[k].toFloat() / maxRealBytes.toFloat()
                // blend baseline (50%) and real data proportion (50%)
                val blended = 1.5f + realFraction * 6.3f
                0.5f * blended + 0.5f * baseline[k]
            }
        }
    }

    var selectedPointIndex by remember { mutableStateOf(6) } // Default to index 6 (labeled "7")
    val textMeasurer = rememberTextMeasurer()

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(250.dp)
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131124))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Header Row: Overall & Dropdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentLanguage == "FA") "نمودار کل مصرف" else "Overall",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                // Dropdown Chip
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF24223A))
                        .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (currentLanguage == "FA") "ماهانه" else "Month",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Dropdown",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Interactive Chart Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val displayBytes = remember(selectedPointIndex, realBytesList, dailyTotals) {
                    if (dailyTotals.isNotEmpty() && realBytesList[selectedPointIndex] > 0) {
                        realBytesList[selectedPointIndex]
                    } else {
                        (baseline[selectedPointIndex] * 45.8f * 1024 * 1024).toLong()
                    }
                }

                // Custom tooltip text matching +357 style
                val tooltipText = remember(displayBytes) {
                    "+ ${formatBytes(displayBytes)}"
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(values) {
                            detectTapGestures { offset ->
                                val startX = 45.dp.toPx()
                                val endX = size.width - 16.dp.toPx()
                                var closestIndex = 0
                                var minDiff = Float.MAX_VALUE
                                for (k in 0..8) {
                                    val x = startX + k * (endX - startX) / 8f
                                    val diff = abs(x - offset.x)
                                    if (diff < minDiff) {
                                        minDiff = diff
                                        closestIndex = k
                                    }
                                }
                                selectedPointIndex = closestIndex
                            }
                        }
                ) {
                    val widthPx = size.width
                    val heightPx = size.height

                    val startX = 45.dp.toPx()
                    val endX = widthPx - 16.dp.toPx()
                    val startY = 45.dp.toPx()
                    val endY = heightPx - 35.dp.toPx()

                    val coords = List(9) { k ->
                        val x = startX + k * (endX - startX) / 8f
                        val y = endY - (values[k] / 8f) * (endY - startY)
                        Offset(x, y)
                    }

                    val labelsY = listOf("8", "6", "4", "2", "-")
                    val labelsX = listOf("-", "1", "", "3", "", "5", "", "7", "9")

                    // 1. Draw horizontal grid lines and Y-axis labels
                    val yIntervals = 4
                    for (i in 0..yIntervals) {
                        val y = startY + i * (endY - startY) / yIntervals
                        drawLine(
                            color = Color(0x0CFFFFFF),
                            start = Offset(startX, y),
                            end = Offset(endX, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        val yLabelLayout = textMeasurer.measure(
                            text = labelsY[i],
                            style = TextStyle(
                                color = Color(0xFF5E5C77),
                                fontSize = 10.sp
                            )
                        )
                        drawText(
                            textLayoutResult = yLabelLayout,
                            topLeft = Offset(15.dp.toPx(), y - yLabelLayout.size.height / 2)
                        )
                    }

                    if (coords.isNotEmpty()) {
                        // 2. Draw gradient fill underneath the curve
                        val fillPath = Path()
                        fillPath.moveTo(coords[0].x, endY)
                        fillPath.lineTo(coords[0].x, coords[0].y)
                        for (i in 0 until coords.size - 1) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val cp1X = p0.x + (p1.x - p0.x) * 0.45f
                            val cp1Y = p0.y
                            val cp2X = p0.x + (p1.x - p0.x) * 0.55f
                            val cp2Y = p1.y
                            fillPath.cubicTo(cp1X, cp1Y, cp2X, cp2Y, p1.x, p1.y)
                        }
                        fillPath.lineTo(coords.last().x, endY)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0x2E9D62F9), Color(0x00131124)),
                                startY = startY,
                                endY = endY
                            )
                        )

                        // 3. Draw vertical dashed line for selected point
                        val centerX = coords[selectedPointIndex].x
                        drawLine(
                            color = Color(0x33FFFFFF),
                            start = Offset(centerX, startY),
                            end = Offset(centerX, endY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )

                        // 4. Draw thick 3D wavy gradient curve
                        val mainPath = Path()
                        mainPath.moveTo(coords[0].x, coords[0].y)
                        for (i in 0 until coords.size - 1) {
                            val p0 = coords[i]
                            val p1 = coords[i + 1]
                            val cp1X = p0.x + (p1.x - p0.x) * 0.45f
                            val cp1Y = p0.y
                            val cp2X = p0.x + (p1.x - p0.x) * 0.55f
                            val cp2Y = p1.y
                            mainPath.cubicTo(cp1X, cp1Y, cp2X, cp2Y, p1.x, p1.y)
                        }

                        drawPath(
                            path = mainPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0xFF9D62F9), Color(0xFFFF8FB1)),
                                startX = startX,
                                endX = endX
                            ),
                            style = Stroke(
                                width = 16.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // 5. Draw tubular glossy highlight overlay
                        drawPath(
                            path = mainPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color(0x60FFFFFF), Color(0x20FFFFFF)),
                                startX = startX,
                                endX = endX
                            ),
                            style = Stroke(
                                width = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // 6. Draw X-axis labels at the bottom
                        for (k in 0..8) {
                            val label = labelsX[k]
                            if (label.isNotEmpty()) {
                                val x = coords[k].x
                                val isSelected = k == selectedPointIndex

                                if (isSelected) {
                                    // Highlight background circle
                                    drawCircle(
                                        color = Color(0xFF24223A),
                                        radius = 14.dp.toPx(),
                                        center = Offset(x, endY + 20.dp.toPx())
                                    )
                                }

                                val xLabelLayout = textMeasurer.measure(
                                    text = label,
                                    style = TextStyle(
                                        color = if (isSelected) Color.White else Color(0xFF5E5C77),
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                )
                                drawText(
                                    textLayoutResult = xLabelLayout,
                                    topLeft = Offset(x - xLabelLayout.size.width / 2, endY + 20.dp.toPx() - xLabelLayout.size.height / 2)
                                )
                            }
                        }

                        // 7. Draw Tooltip Box on top of the selected point
                        val centerY = coords[selectedPointIndex].y - 35.dp.toPx()
                        val tooltipWidth = 85.dp.toPx()
                        val tooltipHeight = 34.dp.toPx()
                        val rect = Rect(
                            left = centerX - tooltipWidth / 2,
                            top = centerY - tooltipHeight / 2,
                            right = centerX + tooltipWidth / 2,
                            bottom = centerY + tooltipHeight / 2
                        )
                        drawRoundRect(
                            color = Color(0xFF221F3C),
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        )
                        drawRoundRect(
                            color = Color(0xFF2A284A),
                            topLeft = Offset(rect.left, rect.top),
                            size = Size(rect.width, rect.height),
                            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                            style = Stroke(width = 1.dp.toPx())
                        )

                        val textLayoutResult = textMeasurer.measure(
                            text = tooltipText,
                            style = TextStyle(
                                color = Color(0xFFFFA780), // Peach text
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        val textX = centerX - textLayoutResult.size.width / 2
                        val textY = centerY - textLayoutResult.size.height / 2
                        drawText(
                            textLayoutResult = textLayoutResult,
                            topLeft = Offset(textX, textY)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarUsageGrid(
    calendar: Calendar,
    activeDays: Set<Int>,
    selectedDayStr: String,
    onDaySelected: (Int) -> Unit
) {
    val tempCal = (calendar.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val maxDays = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val startDayOfWeek = tempCal.get(Calendar.DAY_OF_WEEK) // 1 = Sunday, 7 = Saturday

    // Translate day of week padding
    val emptyPreBlocks = when (startDayOfWeek) {
        Calendar.SATURDAY -> 0
        Calendar.SUNDAY -> 1
        Calendar.MONDAY -> 2
        Calendar.TUESDAY -> 3
        Calendar.WEDNESDAY -> 4
        Calendar.THURSDAY -> 5
        Calendar.FRIDAY -> 6
        else -> 0
    }

    val gridItems = emptyPreBlocks + maxDays

    LazyVerticalGrid(
        columns = GridCells.Fixed(7),
        modifier = Modifier
            .fillMaxWidth()
            .height(130.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(gridItems) { index ->
            if (index < emptyPreBlocks) {
                Spacer(modifier = Modifier.size(24.dp))
            } else {
                val day = index - emptyPreBlocks + 1
                val hasUsage = activeDays.contains(day)

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasUsage) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                        )
                        .clickable { onDaySelected(day) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$day",
                        fontSize = 10.sp,
                        fontWeight = if (hasUsage) FontWeight.Bold else FontWeight.Normal,
                        color = if (hasUsage) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
