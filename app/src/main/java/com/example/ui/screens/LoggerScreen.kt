package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import com.example.data.db.LogEntity
import com.example.ui.FirewallViewModel
import com.example.ui.t
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoggerScreen(viewModel: FirewallViewModel) {
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val logs by viewModel.debugLogs.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedLevelFilter by remember { mutableStateOf("ALL") } // ALL, INFO, WARNING, ERROR
    var autoScrollEnabled by remember { mutableStateOf(true) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Filter logs
    val filteredLogs = remember(logs, searchQuery, selectedLevelFilter) {
        logs.filter { log ->
            val matchesSearch = log.message.contains(searchQuery, ignoreCase = true) || log.tag.contains(searchQuery, ignoreCase = true)
            val matchesLevel = selectedLevelFilter == "ALL" || log.level == selectedLevelFilter
            matchesSearch && matchesLevel
        }
    }

    // Auto scroll logic
    LaunchedEffect(filteredLogs.size, autoScrollEnabled) {
        if (autoScrollEnabled && filteredLogs.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    val topAppBarActions = @Composable {
        // Copy All
        IconButton(onClick = {
            val clipText = filteredLogs.joinToString("\n") { "[${it.level}] [${it.tag}] ${it.message}" }
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("FireShield Logs", clipText))
            Toast.makeText(context, com.example.ui.Localization.getString("logs_copied", currentLanguage), Toast.LENGTH_SHORT).show()
        }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copy logs")
        }

        // Share
        IconButton(onClick = {
            val shareText = filteredLogs.joinToString("\n") { "[${it.level}] [${it.tag}] ${it.message}" }
            val sendIntent = Intent().apply {
                action = Intent.ACTION_SEND
                putExtra(Intent.EXTRA_TEXT, shareText)
                type = "text/plain"
            }
            context.startActivity(Intent.createChooser(sendIntent, com.example.ui.Localization.getString("share_logs", currentLanguage)))
        }) {
            Icon(Icons.Default.Share, contentDescription = "Share logs")
        }

        // Export to .log File
        IconButton(onClick = {
            try {
                val logFile = File(context.cacheDir, "fireshield_exported_${System.currentTimeMillis()}.log")
                val logText = filteredLogs.joinToString("\n") { "[${it.level}] [${it.tag}] ${it.message}" }
                logFile.writeText(logText)
                val successTemplate = com.example.ui.Localization.getString("export_log_success", currentLanguage)
                val successMsg = String.format(successTemplate, logFile.name)
                Toast.makeText(context, successMsg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, com.example.ui.Localization.getString("export_log_error", currentLanguage), Toast.LENGTH_SHORT).show()
            }
        }) {
            Icon(Icons.Default.Save, contentDescription = "Export logs")
        }

        // Clear Logs
        IconButton(onClick = { showClearConfirm = true }) {
            Icon(Icons.Default.Delete, contentDescription = "Clear logs", tint = MaterialTheme.colorScheme.error)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = t("dbg_title", currentLanguage),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(if (currentLanguage == "FA") Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(end = if (currentLanguage == "FA") 16.dp else 0.dp)
                        )
                    }
                },
                navigationIcon = {
                    if (currentLanguage == "FA") {
                        Row {
                            topAppBarActions()
                        }
                    }
                },
                actions = {
                    if (currentLanguage != "FA") {
                        topAppBarActions()
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            // Search text field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = t("search_logs_placeholder", currentLanguage),
                        color = Color.Gray,
                        textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
                        modifier = if (currentLanguage == "FA") Modifier.fillMaxWidth() else Modifier
                    )
                },
                textStyle = LocalTextStyle.current.copy(
                    textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
                    textDirection = if (currentLanguage == "FA") TextDirection.Rtl else TextDirection.Ltr
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "") },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                singleLine = true
            )

            // Horizontal Filter Chips & Autoscroll Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedLevelFilter == "ALL",
                    onClick = { selectedLevelFilter = "ALL" },
                    label = { Text(t("all", currentLanguage), fontSize = 11.sp) }
                )
                FilterChip(
                    selected = selectedLevelFilter == "INFO",
                    onClick = { selectedLevelFilter = "INFO" },
                    label = { Text("Info", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = selectedLevelFilter == "WARNING",
                    onClick = { selectedLevelFilter = "WARNING" },
                    label = { Text("Warning", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = selectedLevelFilter == "ERROR",
                    onClick = { selectedLevelFilter = "ERROR" },
                    label = { Text("Error", fontSize = 11.sp) }
                )

                Spacer(modifier = Modifier.weight(1f))

                // Auto Scroll lock
                IconButton(onClick = { autoScrollEnabled = !autoScrollEnabled }) {
                    Icon(
                        imageVector = if (autoScrollEnabled) Icons.Default.VerticalAlignBottom else Icons.Default.VerticalAlignTop,
                        contentDescription = "Auto Scroll Lock",
                        tint = if (autoScrollEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Logs Listing
            if (filteredLogs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text(t("no_logs_found", currentLanguage), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredLogs, key = { it.id }) { log ->
                        LogCardItem(log)
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(t("clear_logs_confirm_title", currentLanguage)) },
            text = { Text(t("clear_logs_confirm_desc", currentLanguage)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearLogs()
                        showClearConfirm = false
                        Toast.makeText(context, com.example.ui.Localization.getString("clear_logs_success", currentLanguage), Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(t("delete_logs", currentLanguage))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(t("cancel", currentLanguage))
                }
            }
        )
    }
}

@Composable
fun LogCardItem(log: LogEntity) {
    val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault())
    val dateStr = sdf.format(Date(log.timestamp))

    val colorAccent = when (log.level) {
        "ERROR" -> Color(0xFFF44336)
        "WARNING" -> Color(0xFFFF9800)
        else -> Color(0xFF4CAF50) // INFO
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colorAccent.copy(alpha = 0.08f))
            .border(0.5.dp, colorAccent.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
            .padding(10.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[${log.level}] [${log.tag}]",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colorAccent,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = dateStr,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = log.message,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = FontFamily.Monospace,
                lineHeight = 16.sp
            )
        }
    }
}
