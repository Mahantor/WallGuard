package com.example

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.ui.FirewallViewModel
import com.example.ui.t
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import com.google.accompanist.permissions.*
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign

class MainActivity : ComponentActivity() {

    private val vpnPrepareLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            Toast.makeText(this, "سرویس VPN فایروال با موفقیت تایید شد", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "مجوز VPN داده نشد. فایروال قادر به تصفیه ترافیک نیست.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // If the device is rooted, proactively grant required permissions programmatically via su commands
        tryGrantingPermissionsWithRoot()

        setContent {
            val viewModel: FirewallViewModel = viewModel()
            val currentTheme by viewModel.currentTheme.collectAsState()
            val currentLanguage by viewModel.currentLanguage.collectAsState()

            MyApplicationTheme(
                themeName = currentTheme,
                darkTheme = isSystemInDarkThemeCustom(),
                currentLanguage = currentLanguage
            ) {
                MainLayout(viewModel = viewModel, intent = intent, onPrepareVpn = { prepareVpn() })
            }
        }
    }

    private fun tryGrantingPermissionsWithRoot() {
        if (com.example.domain.RootChecker.isDeviceRooted()) {
            Thread {
                try {
                    val pkg = packageName
                    val commands = arrayOf(
                        "pm grant $pkg android.permission.SYSTEM_ALERT_WINDOW",
                        "appops set $pkg SYSTEM_ALERT_WINDOW allow",
                        "appops set $pkg GET_USAGE_STATS allow",
                        "pm grant $pkg android.permission.POST_NOTIFICATIONS",
                        "appops set $pkg POST_NOTIFICATIONS allow",
                        "dumpsys deviceidle whitelist +$pkg"
                    )
                    for (cmd in commands) {
                        try {
                            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
                            p.waitFor()
                        } catch (e: Exception) {}
                    }
                } catch (e: Exception) {}
            }.start()
        }
    }

    private fun prepareVpn() {
        val vpnIntent = VpnService.prepare(this)
        if (vpnIntent != null) {
            vpnPrepareLauncher.launch(vpnIntent)
        }
    }
}

@Composable
fun isSystemInDarkThemeCustom(): Boolean {
    // Basic dark theme fallback check
    return true
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun MainLayout(
    viewModel: FirewallViewModel,
    intent: Intent?,
    onPrepareVpn: () -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val currentLanguage by viewModel.currentLanguage.collectAsState()

    // Request Notification Permissions dynamically using Accompanist (Mandatory for API 33+)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val notificationPermissionState = rememberPermissionState(
            permission = android.Manifest.permission.POST_NOTIFICATIONS
        )
        LaunchedEffect(Unit) {
            if (!notificationPermissionState.status.isGranted) {
                notificationPermissionState.launchPermissionRequest()
            }
        }
    }

    // Auto routing if opened with detailed packages
    LaunchedEffect(intent) {
        val openPkg = intent?.getStringExtra("open_schedules_for")
        if (!openPkg.isNullOrEmpty()) {
            navController.navigate("details/$openPkg")
        }
    }

    // Prepare VPN on active start based on firewall mode
    val isFirewallActive by viewModel.isFirewallActive.collectAsState()
    val firewallMode by viewModel.firewallMode.collectAsState()
    LaunchedEffect(isFirewallActive, firewallMode) {
        if (isFirewallActive) {
            val isRooted = com.example.domain.RootChecker.isDeviceRooted()
            val shouldStartVpn = firewallMode == "VPN_ONLY" || (firewallMode == "AUTO" && !isRooted)
            if (shouldStartVpn) {
                onPrepareVpn()
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            val currentBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = currentBackStackEntry?.destination?.route

            // Render bottom bar only on primary screens
            val mainRoutes = listOf("dashboard", "usage", "stats", "settings", "logs")
            if (currentRoute in mainRoutes) {
                val selectedIndex = when (currentRoute) {
                    "dashboard" -> 0
                    "usage" -> 1
                    "stats" -> 2
                    "logs" -> 3
                    "settings" -> 4
                    else -> 0
                }

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                        .testTag("bottom_nav_bar")
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .padding(vertical = 4.dp)
                    ) {
                        val widthDp = maxWidth
                        val itemWidthDp = widthDp / 5

                        // Sliding background pill indicator
                        val animatedXOffset by animateDpAsState(
                            targetValue = itemWidthDp * selectedIndex,
                            animationSpec = spring(
                                dampingRatio = 0.75f,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "TabIndicatorOffset"
                        )

                        Box(
                            modifier = Modifier
                                .offset(x = animatedXOffset)
                                .width(itemWidthDp)
                                .fillMaxHeight()
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        )

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                        ) {
                            val navItems = listOf(
                                "dashboard" to (Icons.Default.Shield to t("dashboard", currentLanguage)),
                                "usage" to (Icons.Default.History to t("usage_chart", currentLanguage)),
                                "stats" to (Icons.Default.PieChart to t("block_stats", currentLanguage)),
                                "logs" to (Icons.Default.BugReport to t("debugger", currentLanguage)),
                                "settings" to (Icons.Default.Settings to t("settings", currentLanguage))
                            )

                            navItems.forEachIndexed { index, (route, pair) ->
                                val (icon, label) = pair
                                val isSelected = selectedIndex == index
                                
                                val iconScale by animateFloatAsState(
                                    targetValue = if (isSelected) 1.15f else 1.0f,
                                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                                    label = "IconScale"
                                )

                                val tintColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    label = "IconColor"
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (route == "dashboard") {
                                                navController.navigate("dashboard") {
                                                    popUpTo("dashboard") { inclusive = true }
                                                }
                                            } else {
                                                navController.navigate(route)
                                            }
                                        }
                                        .testTag("nav_$route"),
                                    contentAlignment = androidx.compose.ui.Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.graphicsLayer(
                                            scaleX = iconScale,
                                            scaleY = iconScale
                                        )
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = label,
                                            tint = tintColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = tintColor,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "dashboard",
            modifier = Modifier.padding(innerPadding)
        ) {
            composable("dashboard") {
                DashboardScreen(
                    viewModel = viewModel,
                    onNavigateToDetails = { pkg ->
                        navController.navigate("details/$pkg")
                    }
                )
            }

            composable(
                route = "details/{packageName}",
                arguments = listOf(navArgument("packageName") { type = NavType.StringType })
            ) { backStackEntry ->
                val pkg = backStackEntry.arguments?.getString("packageName") ?: ""
                AppDetailsScreen(
                    packageName = pkg,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("usage") {
                UsageScreen(viewModel = viewModel)
            }

            composable("stats") {
                StatsScreen(viewModel = viewModel)
            }

            composable("logs") {
                LoggerScreen(viewModel = viewModel)
            }

            composable("settings") {
                SettingsScreen(viewModel = viewModel)
            }
        }
    }
}
