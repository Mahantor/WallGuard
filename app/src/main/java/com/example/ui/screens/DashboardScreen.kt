package com.example.ui.screens

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.rotate
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.domain.AppInfo
import com.example.domain.NetworkStatus
import com.example.ui.FirewallViewModel
import com.example.ui.t
import com.example.ui.formatBytes
import java.util.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: FirewallViewModel,
    onNavigateToDetails: (String) -> Unit
) {
    val context = LocalContext.current
    val isFirewallActive by viewModel.isFirewallActive.collectAsState()
    val apps by viewModel.filteredApps.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val sortBy by viewModel.sortBy.collectAsState()
    val isTestingNetwork by viewModel.isTestingNetwork.collectAsState()
    val speedTestResult by viewModel.speedTestResult.collectAsState()
    val showSystemApps by viewModel.showSystemApps.collectAsState()
    val showUserApps by viewModel.showUserApps.collectAsState()
    val isSortAscending by viewModel.isSortAscending.collectAsState()

    val currentLanguage by viewModel.currentLanguage.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val appCount = installedApps.size

    var isTestPanelVisible by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("ALL") } // ALL, BLOCKED, ALLOWED
    var showFilterPanel by remember { mutableStateOf(false) }

    var networkTab by remember { mutableStateOf("WIFI") }
    var isMultiSelectActive by remember { mutableStateOf(false) }
    var selectedPackages by remember { mutableStateOf(setOf<String>()) }

    // Apply specific theme visual parameters
    val currentTheme by viewModel.currentTheme.collectAsState()
    val isGlass = currentTheme == "GLASS" || currentTheme == "FROSTED"
    val cardBackground = if (isGlass) {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.25f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }

    // Filter apps based on active category tab
    val appsFilteredByTab = remember(apps, selectedCategory) {
        when (selectedCategory) {
            "BLOCKED" -> apps.filter { (it.isBlocked || it.isAlwaysDeny || it.isPermanentBlock) && it.hasConfiguredRule }
            "ALLOWED" -> apps.filter { !it.isBlocked && !it.isAlwaysDeny && !it.isPermanentBlock && it.hasConfiguredRule }
            "NEW" -> apps.filter { !it.hasConfiguredRule }
            else -> apps
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { viewModel.toggleFirewall(!isFirewallActive) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Shield Icon",
                            tint = if (isFirewallActive) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .size(28.dp)
                                .clickable {
                                    isTestPanelVisible = !isTestPanelVisible
                                    if (isTestPanelVisible) {
                                        viewModel.runNetworkTest()
                                    }
                                }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isFirewallActive) "WallGuard : ON" else "WallGuard : OFF",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = if (isFirewallActive) Color(0xFF4CAF50) else MaterialTheme.colorScheme.error
                        )
                    }
                },
                actions = {
                    Switch(
                        checked = isFirewallActive,
                        onCheckedChange = { viewModel.toggleFirewall(it) },
                        modifier = Modifier
                            .padding(end = 16.dp)
                            .testTag("firewall_switch")
                    )
                }
            )
        }
    ) { innerPadding ->
        val screenContent = @Composable {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {
                // 1. Futuristic Glowing Connection Hero Section
                ConnectionHeroSection(
                    isFirewallActive = isFirewallActive,
                    onToggle = { viewModel.toggleFirewall(it) },
                    currentLanguage = currentLanguage
                )

                // 2. Interactive Speed Diagnostics Panel
            AnimatedVisibility(
                visible = isTestPanelVisible,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = t("ping_diagnostics", currentLanguage),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            if (isTestingNetwork) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            } else {
                                IconButton(onClick = { viewModel.runNetworkTest() }) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Retest",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (speedTestResult != null) {
                            val result = speedTestResult!!
                            val statusText = when (result.status) {
                                NetworkStatus.CONNECTED -> t("internet_connected", currentLanguage)
                                NetworkStatus.UNSTABLE -> t("internet_unstable", currentLanguage)
                                NetworkStatus.DISCONNECTED -> t("internet_disconnected", currentLanguage)
                                NetworkStatus.FIREWALL_ERROR -> t("firewall_error", currentLanguage)
                            }

                            Text(
                                text = statusText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                PingBadge(label = "Google", ms = result.pingGoogle.responseTimeMs, success = result.pingGoogle.isSuccessful, currentLanguage = currentLanguage)
                                PingBadge(label = "Cloudflare", ms = result.pingCloudflare.responseTimeMs, success = result.pingCloudflare.isSuccessful, currentLanguage = currentLanguage)
                                PingBadge(label = "Google DNS", ms = result.pingGoogleDns.responseTimeMs, success = result.pingGoogleDns.isSuccessful, currentLanguage = currentLanguage)
                            }
                        } else {
                            Text(
                                text = t("connecting_ping", currentLanguage),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 3. Search Bar and Consolidated Sort/Filter Button (Slim, narrow and elegant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val isDarkTheme = androidx.compose.foundation.isSystemInDarkTheme() || currentTheme != "LIGHT"
                val containerColor = if (isDarkTheme) Color(0xFF1E1E1E) else Color(0xFFF3F3F3)
                val placeholderText = if (currentLanguage == "EN") "Search $appCount apps" else "جستجوی $appCount برنامه"

                TextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    placeholder = {
                        Text(
                            text = placeholderText,
                            fontSize = 14.sp,
                            maxLines = 1,
                            color = if (isDarkTheme) Color(0xFF8E8E93) else Color(0xFF707070),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    textStyle = LocalTextStyle.current.copy(
                        fontSize = 14.sp,
                        color = if (isDarkTheme) Color.White else Color.Black,
                        textAlign = if (currentLanguage == "FA") TextAlign.Right else TextAlign.Left,
                        textDirection = if (currentLanguage == "FA") androidx.compose.ui.text.style.TextDirection.Rtl else androidx.compose.ui.text.style.TextDirection.Ltr
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search Icon",
                            tint = if (isDarkTheme) Color(0xFF8E8E93) else Color(0xFF707070),
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = if (isDarkTheme) Color(0xFF8E8E93) else Color(0xFF707070),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(1f) // Makes search narrower and leaves space for filter button!
                        .height(48.dp) // Elegant height exactly like image.png
                        .testTag("app_search_field"),
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = containerColor,
                        unfocusedContainerColor = containerColor,
                        disabledContainerColor = containerColor,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = MaterialTheme.colorScheme.primary
                    )
                )

                // Single Consolidated Button for Sort & Filters (Requirement 5)
                IconButton(
                    onClick = { showFilterPanel = !showFilterPanel },
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            if (showFilterPanel) MaterialTheme.colorScheme.primary else containerColor,
                            CircleShape
                        )
                        .testTag("sort_filter_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Sort and Filter",
                        tint = if (showFilterPanel) MaterialTheme.colorScheme.onPrimary else (if (isDarkTheme) Color(0xFF8E8E93) else Color(0xFF707070))
                    )
                }
            }

            // Expanded Modern Sorting and Filter Panel (Requirement 5)
            AnimatedVisibility(
                visible = showFilterPanel,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBackground),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. App Type Categories (User can select one or both)
                        Text(
                            text = if (currentLanguage == "EN") "App type (can select both)" else "نوع برنامه (امکان انتخاب همزمان):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = showUserApps,
                                onClick = { viewModel.toggleShowUserApps() },
                                label = { Text(if (currentLanguage == "EN") "User Apps" else "اپ‌های کاربر", fontSize = 11.sp) },
                                leadingIcon = {
                                    if (showUserApps) {
                                        Icon(Icons.Default.Check, contentDescription = "Selected", modifier = Modifier.size(12.dp))
                                    }
                                }
                            )
                            FilterChip(
                                selected = showSystemApps,
                                onClick = { viewModel.toggleShowSystemApps() },
                                label = { Text(if (currentLanguage == "EN") "System Apps" else "اپ‌های سیستمی", fontSize = 11.sp) },
                                leadingIcon = {
                                    if (showSystemApps) {
                                        Icon(Icons.Default.Check, contentDescription = "Selected", modifier = Modifier.size(12.dp))
                                    }
                                }
                            )
                        }

                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), thickness = 1.dp)

                        // 2. Firewall State Categories (All, Blocked, Allowed)
                        Text(
                            text = if (currentLanguage == "EN") "Filter by status" else "دسته‌بندی بر اساس وضعیت فایروال:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CategoryChip(
                                selected = selectedCategory == "ALL",
                                onClick = { selectedCategory = "ALL" },
                                label = if (currentLanguage == "EN") "All" else "همه",
                                icon = Icons.Default.Apps,
                                count = apps.size
                            )
                            CategoryChip(
                                selected = selectedCategory == "NEW",
                                onClick = { selectedCategory = "NEW" },
                                label = if (currentLanguage == "EN") "New" else "جدید",
                                icon = Icons.Default.NewReleases,
                                count = apps.count { !it.hasConfiguredRule },
                                isNewHighlight = true
                            )
                            CategoryChip(
                                selected = selectedCategory == "BLOCKED",
                                onClick = { selectedCategory = "BLOCKED" },
                                label = if (currentLanguage == "EN") "Blocked" else "مسدود شده",
                                icon = Icons.Default.Block,
                                count = apps.count { (it.isBlocked || it.isAlwaysDeny || it.isPermanentBlock) && it.hasConfiguredRule }
                            )
                            CategoryChip(
                                selected = selectedCategory == "ALLOWED",
                                onClick = { selectedCategory = "ALLOWED" },
                                label = if (currentLanguage == "EN") "Allowed" else "اجازه داده شده",
                                icon = Icons.Default.CheckCircle,
                                count = apps.count { !it.isBlocked && !it.isAlwaysDeny && !it.isPermanentBlock && it.hasConfiguredRule }
                            )
                        }

                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f), thickness = 1.dp)

                        // 3. Sorting Options (Name, Speed, Usage, Install Date) & Order (Ascending/Descending)
                        Text(
                            text = if (currentLanguage == "EN") "Sort by" else "مرتب‌سازی بر اساس:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = sortBy == "NAME",
                                onClick = { viewModel.updateSortBy("NAME") },
                                label = { Text(if (currentLanguage == "EN") "Name" else "نام", fontSize = 11.sp) },
                                modifier = Modifier.testTag("sort_name_chip")
                            )

                            FilterChip(
                                selected = sortBy == "SPEED",
                                onClick = { viewModel.updateSortBy("SPEED") },
                                label = { Text(if (currentLanguage == "EN") "Speed" else "سرعت", fontSize = 11.sp) },
                                modifier = Modifier.testTag("sort_speed_chip")
                            )

                            FilterChip(
                                selected = sortBy == "USAGE",
                                onClick = { viewModel.updateSortBy("USAGE") },
                                label = { Text(if (currentLanguage == "EN") "Usage" else "مصرف", fontSize = 11.sp) },
                                modifier = Modifier.testTag("sort_usage_chip")
                            )

                            FilterChip(
                                selected = sortBy == "INSTALL_DATE",
                                onClick = { viewModel.updateSortBy("INSTALL_DATE") },
                                label = { Text(if (currentLanguage == "EN") "Install Date" else "تاریخ نصب", fontSize = 11.sp) },
                                modifier = Modifier.testTag("sort_install_date_chip")
                            )

                            // Ascending/Descending Toggle
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.toggleSortOrder() },
                                label = {
                                    Text(
                                        text = if (isSortAscending) {
                                            if (currentLanguage == "EN") "Ascending ↑" else "صعودی ↑"
                                        } else {
                                            if (currentLanguage == "EN") "Descending ↓" else "نزولی ↓"
                                        },
                                        fontSize = 11.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (isSortAscending) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = "Sort Order",
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val selectedApps = remember(appsFilteredByTab, selectedPackages) {
                appsFilteredByTab.filter { selectedPackages.contains(it.packageName) }
            }

            val allWifiAllowed = if (isMultiSelectActive) {
                selectedApps.isNotEmpty() && selectedApps.all { !it.isWifiBlocked }
            } else {
                appsFilteredByTab.isNotEmpty() && appsFilteredByTab.all { !it.isWifiBlocked }
            }

            val allSim1Allowed = if (isMultiSelectActive) {
                selectedApps.isNotEmpty() && selectedApps.all { !it.isSim1Blocked }
            } else {
                appsFilteredByTab.isNotEmpty() && appsFilteredByTab.all { !it.isSim1Blocked }
            }

            val allSim2Allowed = if (isMultiSelectActive) {
                selectedApps.isNotEmpty() && selectedApps.all { !it.isSim2Blocked }
            } else {
                appsFilteredByTab.isNotEmpty() && appsFilteredByTab.all { !it.isSim2Blocked }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (isMultiSelectActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = {
                                isMultiSelectActive = false
                                selectedPackages = emptySet()
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel selection",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (currentLanguage == "EN") "${selectedPackages.size} selected" else "${selectedPackages.size} انتخاب شده",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                if (selectedPackages.size == appsFilteredByTab.size) {
                                    selectedPackages = emptySet()
                                    isMultiSelectActive = false
                                } else {
                                    selectedPackages = appsFilteredByTab.map { it.packageName }.toSet()
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = if (selectedPackages.size == appsFilteredByTab.size) {
                                    if (currentLanguage == "EN") "Deselect All" else "لغو همه"
                                } else {
                                    if (currentLanguage == "EN") "Select All" else "انتخاب همه"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (currentLanguage == "EN") "Apps" else "برنامه‌ها",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Left
                    )
                }

                // Header Checkboxes
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // SIM 1 column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularCheckButton(
                            checked = allSim1Allowed,
                            onCheckedChange = { isChecked ->
                                if (isMultiSelectActive) {
                                    viewModel.toggleMultiSelectBlock(selectedPackages.toList(), "SIM1", !isChecked)
                                } else {
                                    viewModel.toggleBulkBlock("SIM1", !isChecked, appsFilteredByTab)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (currentLanguage == "EN") "SIM 1" else "سیم ۱",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // SIM 2 column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularCheckButton(
                            checked = allSim2Allowed,
                            onCheckedChange = { isChecked ->
                                if (isMultiSelectActive) {
                                    viewModel.toggleMultiSelectBlock(selectedPackages.toList(), "SIM2", !isChecked)
                                } else {
                                    viewModel.toggleBulkBlock("SIM2", !isChecked, appsFilteredByTab)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (currentLanguage == "EN") "SIM 2" else "سیم ۲",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // wifi column
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularCheckButton(
                            checked = allWifiAllowed,
                            onCheckedChange = { isChecked ->
                                if (isMultiSelectActive) {
                                    viewModel.toggleMultiSelectBlock(selectedPackages.toList(), "WIFI", !isChecked)
                                } else {
                                    viewModel.toggleBulkBlock("WIFI", !isChecked, appsFilteredByTab)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (currentLanguage == "EN") "Wi-Fi" else "وایفای",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // 6. Scrollable Apps List
            if (appsFilteredByTab.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Empty list",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = t("no_apps_found", currentLanguage),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("installed_apps_list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(appsFilteredByTab, key = { it.packageName }) { app ->
                        AppListItem(
                            app = app,
                            isGlass = isGlass,
                            currentLanguage = currentLanguage,
                            networkTab = networkTab,
                            isMultiSelectActive = isMultiSelectActive,
                            isSelected = selectedPackages.contains(app.packageName),
                            onToggleSelect = {
                                val currentSelected = selectedPackages.toMutableSet()
                                if (currentSelected.contains(app.packageName)) {
                                    currentSelected.remove(app.packageName)
                                } else {
                                    currentSelected.add(app.packageName)
                                }
                                selectedPackages = currentSelected
                                if (selectedPackages.isEmpty()) {
                                    isMultiSelectActive = false
                                }
                            },
                            onLongClick = {
                                if (!isMultiSelectActive) {
                                    isMultiSelectActive = true
                                    selectedPackages = setOf(app.packageName)
                                } else {
                                    val currentSelected = selectedPackages.toMutableSet()
                                    if (currentSelected.contains(app.packageName)) {
                                        currentSelected.remove(app.packageName)
                                    } else {
                                        currentSelected.add(app.packageName)
                                    }
                                    selectedPackages = currentSelected
                                    if (selectedPackages.isEmpty()) {
                                        isMultiSelectActive = false
                                    }
                                }
                            },
                            onToggleWifiBlock = { viewModel.toggleAppWifiBlock(app.packageName, it) },
                            onToggleSim1Block = { viewModel.toggleAppSim1Block(app.packageName, it) },
                            onToggleSim2Block = { viewModel.toggleAppSim2Block(app.packageName, it) },
                            onClick = {
                                if (isMultiSelectActive) {
                                    val currentSelected = selectedPackages.toMutableSet()
                                    if (currentSelected.contains(app.packageName)) {
                                        currentSelected.remove(app.packageName)
                                    } else {
                                        currentSelected.add(app.packageName)
                                    }
                                    selectedPackages = currentSelected
                                    if (selectedPackages.isEmpty()) {
                                        isMultiSelectActive = false
                                    }
                                } else {
                                    onNavigateToDetails(app.packageName)
                                }
                            }
                        )
                    }
                }
            }
        }
        }

        screenContent()
    }
}

@Composable
fun CategoryChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    isNewHighlight: Boolean = false
) {
    val containerColor = when {
        selected -> MaterialTheme.colorScheme.primary
        isNewHighlight -> Color(0x1FFF9800)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    }
    val contentColor = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        isNewHighlight -> Color(0xFFE65100)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        selected -> null
        isNewHighlight -> BorderStroke(1.5.dp, Color(0xFFFF9800))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
        border = borderColor,
        modifier = Modifier
            .height(34.dp)
            .clickable { onClick() }
            .testTag("category_chip_${label}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) {
                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f)
                        } else if (isNewHighlight) {
                            Color(0xFFFF9800).copy(alpha = 0.2f)
                        } else {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = count.toString(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else if (isNewHighlight) Color(0xFFE65100) else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
fun ConnectionHeroSection(
    isFirewallActive: Boolean,
    onToggle: (Boolean) -> Unit,
    currentLanguage: String
) {
    val infiniteTransition = rememberInfiniteTransition(label = "shield_pulse")
    
    // Smooth pulsing animation for the outer glow ring
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    // Slower rotation animation for futuristic vibe
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(8000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotationAngle"
    )

    // Animated colors and dimensions based on connection state
    val targetColor = if (isFirewallActive) Color(0xFF00FF87) else Color(0xFFFF3366)
    val targetSecondaryColor = if (isFirewallActive) Color(0xFF60EFFF) else Color(0xFFFF9933)
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "shieldColor"
    )
    
    val animatedSecondaryColor by animateColorAsState(
        targetValue = targetSecondaryColor,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "shieldSecondaryColor"
    )

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF0D0A1C) // Futuristic deep dark background
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Header for Hero Section
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentLanguage == "FA") "وضعیت امنیت" else "SECURITY STATUS",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                
                // Secure Status Badge
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(animatedColor.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(animatedColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFirewallActive) {
                            if (currentLanguage == "FA") "امن" else "SECURED"
                        } else {
                            if (currentLanguage == "FA") "آسیب‌پذیر" else "UNPROTECTED"
                        },
                        color = animatedColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Main Interactive Orb Component
            Box(
                modifier = Modifier
                    .size(135.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = { onToggle(!isFirewallActive) }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Pulsing outer glow 1
                Box(
                    modifier = Modifier
                        .size(125.dp * pulseScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(animatedColor.copy(alpha = pulseAlpha), Color.Transparent)
                            )
                        )
                )

                // Pulsing outer glow 2 (slightly offset timing/scale)
                Box(
                    modifier = Modifier
                        .size(105.dp * (pulseScale * 0.95f))
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(animatedSecondaryColor.copy(alpha = pulseAlpha * 0.8f), Color.Transparent)
                            )
                        )
                )

                // Rotating futuristic thin dash border ring
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .size(100.dp)
                        .rotate(rotationAngle)
                ) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(animatedColor.copy(alpha = 0.1f), animatedColor, animatedColor.copy(alpha = 0.1f))
                        ),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(15f, 15f), 0f)
                        )
                    )
                }

                // Inner core glassy button
                Box(
                    modifier = Modifier
                        .size(82.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF231E3D), Color(0xFF141029))
                            )
                        )
                        .border(
                            2.dp,
                            Brush.verticalGradient(
                                colors = listOf(animatedColor, animatedSecondaryColor.copy(alpha = 0.3f))
                            ),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    // Shield Icon with glow
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = "Shield Toggle",
                        tint = animatedColor,
                        modifier = Modifier
                            .size(38.dp)
                            .animateContentSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Text Label under the Orb
            Text(
                text = if (isFirewallActive) {
                    if (currentLanguage == "FA") "حفاظت فعال است" else "WallGuard Shield ON"
                } else {
                    if (currentLanguage == "FA") "حفاظت غیرفعال است" else "WallGuard Shield OFF"
                },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isFirewallActive) {
                    if (currentLanguage == "FA") "برای قطع موقت ضربه بزنید" else "Tap to disconnect protection"
                } else {
                    if (currentLanguage == "FA") "برای فعال‌سازی ضربه بزنید" else "Tap to activate protection"
                },
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun CircularCheckButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (checked) 1.0f else 0.88f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "CircularCheckScale"
    )

    val backgroundColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF00FF87) else Color.Transparent, // Futuristic bright emerald green
        animationSpec = tween(200),
        label = "CircularCheckBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF00FF87) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        animationSpec = tween(200),
        label = "CircularCheckBorder"
    )
    
    Box(
        modifier = modifier
            .size(28.dp)
            .scale(scale)
            .clip(CircleShape)
            .background(backgroundColor)
            .border(1.5.dp, borderColor, CircleShape)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Checked",
                tint = Color(0xFF0D0A1C), // Deep dark color for strong contrast
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppListItem(
    app: AppInfo,
    isGlass: Boolean,
    currentLanguage: String,
    networkTab: String,
    isMultiSelectActive: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onToggleWifiBlock: (Boolean) -> Unit,
    onToggleSim1Block: (Boolean) -> Unit,
    onToggleSim2Block: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val appIcon: Drawable? = remember(app.packageName) {
        try {
            context.packageManager.getApplicationIcon(app.packageName)
        } catch (e: Exception) {
            null
        }
    }

    val itemScale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "itemScale"
    )

    val cardModifier = if (isGlass) {
        Modifier
            .fillMaxWidth()
            .scale(itemScale)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.15f)
            )
            .border(
                1.5.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(14.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    } else {
        Modifier
            .fillMaxWidth()
            .scale(itemScale)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else MaterialTheme.colorScheme.surface
            )
            .border(
                1.5.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.15f),
                RoundedCornerShape(14.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    }

    Row(
        modifier = cardModifier.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Multi-select Indicator Checkbox
        if (isMultiSelectActive) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        // Rounded Square App Icon
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon.toBitmap().asImageBitmap(),
                    contentDescription = "Icon of ${app.appName}",
                    modifier = Modifier.size(28.dp)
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

        // Name, Consumption, Speed Details
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(1.dp))

            // Formatted Traffic under App Name
            val formattedUsage = remember(app.todayTotalBytes) { formatBytes(app.todayTotalBytes) }
            Text(
                text = "${t("today_usage", currentLanguage)} $formattedUsage",
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(3.dp))

            // Live speeds display (Downloads / Uploads)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.ArrowDownward,
                    contentDescription = "Download speed",
                    tint = Color(0xFF4ADE80),
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = formatSpeedValue(app.rxSpeed),
                    fontSize = 9.sp,
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Upload speed",
                    tint = Color(0xFFD0BCFF),
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = formatSpeedValue(app.txSpeed),
                    fontSize = 9.sp,
                    color = Color(0xFFD0BCFF),
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Connection Checkboxes - ALWAYS show all three side-by-side aligned with the header!
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularCheckButton(
                checked = !app.isSim1Blocked,
                onCheckedChange = { onToggleSim1Block(!it) }
            )
            CircularCheckButton(
                checked = !app.isSim2Blocked,
                onCheckedChange = { onToggleSim2Block(!it) }
            )
            CircularCheckButton(
                checked = !app.isWifiBlocked,
                onCheckedChange = { onToggleWifiBlock(!it) }
            )
        }
    }
}

@Composable
fun PingBadge(label: String, ms: Long, success: Boolean, currentLanguage: String) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (success) Color(0x1F4CAF50) else Color(0x1FF44336)
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(
                text = if (success) "${ms}ms" else (if (currentLanguage == "EN") "Error" else "خطا"),
                fontSize = 10.sp,
                color = if (success) Color(0xFF4CAF50) else Color(0xFFF44336),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

fun formatSpeedValue(bytesPerSec: Long): String {
    return when {
        bytesPerSec < 1024 -> "$bytesPerSec B/s"
        bytesPerSec < 1024 * 1024 -> "${bytesPerSec / 1024} KB/s"
        else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
    }
}
