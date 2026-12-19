package io.nekoclient.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.nekoclient.app.config.UriParser
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.RoutingMode
import io.nekoclient.app.model.VpnState
import io.nekoclient.app.ui.components.NekoBackdrop
import io.nekoclient.app.ui.components.NekoBottomNavigation
import io.nekoclient.app.ui.components.NekoNavItem
import io.nekoclient.app.ui.screens.*
import io.nekoclient.app.ui.theme.LocalNekoStrings
import io.nekoclient.app.ui.theme.NekoClientTheme
import io.nekoclient.app.ui.winter.SeasonalWinterOverlay
import io.nekoclient.app.viewmodel.NekoViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_QUICK_CONNECT = "io.nekoclient.app.ACTION_QUICK_CONNECT"
        const val ACTION_IMPORT_CLIPBOARD = "io.nekoclient.app.ACTION_IMPORT_CLIPBOARD"
    }

    private val viewModel: NekoViewModel by viewModels()
    private var pendingExportContent: String = ""

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            viewModel.startVpn()
        } else {
            viewModel.emitToast("VPN permission denied by system")
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully by Android NotificationManager */ }

    private val importFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { content ->
                viewModel.importRawText(content, folder = "Imported")
            }
        }
    }

    private val exportFileLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && pendingExportContent.isNotEmpty()) {
            runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(pendingExportContent.toByteArray(Charsets.UTF_8))
                }
                viewModel.emitToast("Exported successfully")
            }.onFailure {
                viewModel.emitToast("Export failed: ${it.message}")
            }
            pendingExportContent = ""
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleIncomingIntent(intent)

        // Auto-connect on launch if enabled
        lifecycleScope.launch {
            val s = (application as NekoApplication).settingsRepository.current()
            if (s.autoConnectOnLaunch && viewModel.vpnStatus.value.state == VpnState.DISCONNECTED) {
                requestVpnConnect()
            }
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val profiles by viewModel.profiles.collectAsStateWithLifecycle()
            val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
            val rules by viewModel.routingRules.collectAsStateWithLifecycle()
            val history by viewModel.sessionHistory.collectAsStateWithLifecycle()
            val vpnStatus by viewModel.vpnStatus.collectAsStateWithLifecycle()
            val traffic by viewModel.traffic.collectAsStateWithLifecycle()
            val logs by viewModel.logs.collectAsStateWithLifecycle()
            val coreStatuses by viewModel.coreStatuses.collectAsStateWithLifecycle()
            val coreReleases by viewModel.coreReleases.collectAsStateWithLifecycle()
            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
            val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

            val snackbarHostState = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                viewModel.toastMessage.collect { msg ->
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            }

            NekoClientTheme(settings = settings) {
                val strings = LocalNekoStrings.current
                val navController = rememberNavController()
                val backStack by navController.currentBackStackEntryAsState()
                val currentRoute = backStack?.destination?.route ?: "home"

                val navItems = remember(strings) {
                    listOf(
                        NekoNavItem("home", strings.navHome, Icons.Rounded.PowerSettingsNew),
                        NekoNavItem("configs", strings.navConfigs, Icons.Rounded.Dns),
                        NekoNavItem("routing", strings.navRouting, Icons.Rounded.AltRoute),
                        NekoNavItem("monitor", strings.navMonitor, Icons.Rounded.QueryStats),
                        NekoNavItem("settings", strings.navSettings, Icons.Rounded.Tune)
                    )
                }

                NekoBackdrop {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isTabletLayout = maxWidth >= 700.dp

                        Row(modifier = Modifier.fillMaxSize()) {
                            if (isTabletLayout) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                    modifier = Modifier.statusBarsPadding()
                                ) {
                                    Spacer(Modifier.height(16.dp))
                                    navItems.forEach { item ->
                                        NavigationRailItem(
                                            selected = currentRoute == item.route,
                                            onClick = {
                                                navController.navigate(item.route) {
                                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                    launchSingleTop = true
                                                    restoreState = true
                                                }
                                            },
                                            icon = { Icon(item.icon, contentDescription = item.label) },
                                            label = { Text(item.label) }
                                        )
                                    }
                                }
                            }

                            Scaffold(
                                containerColor = Color.Transparent,
                                snackbarHost = {
                                    SnackbarHost(
                                        hostState = snackbarHostState,
                                        modifier = Modifier.padding(bottom = if (isTabletLayout) 12.dp else 88.dp)
                                    )
                                }
                            ) { _ ->
                                Box(modifier = Modifier.fillMaxSize()) {
                                    NavHost(
                                        navController = navController,
                                        startDestination = "home"
                                    ) {
                                        composable("home") {
                                            HomeScreen(
                                                settings = settings,
                                                profiles = profiles,
                                                vpnStatus = vpnStatus,
                                                traffic = traffic,
                                                isBusy = isBusy,
                                                onToggleVpn = {
                                                    if (vpnStatus.state == VpnState.CONNECTED || vpnStatus.state == VpnState.CONNECTING) {
                                                        viewModel.stopVpn()
                                                    } else {
                                                        requestVpnConnect()
                                                    }
                                                },
                                                onSelectProfile = viewModel::selectProfile,
                                                onQuickImportClipboard = { importFromClipboard() },
                                                onAutoSelectBest = { viewModel.testAllProfiles(selectBestAfter = true) },
                                                onCycleRoutingMode = {
                                                    val modes = RoutingMode.entries
                                                    val next = modes[(modes.indexOf(settings.routingMode) + 1) % modes.size]
                                                    viewModel.updateSettings { it.copy(routingMode = next) }
                                                    viewModel.emitToast("Routing: ${next.labelEn}")
                                                },
                                                onNavigateConfigs = { navController.navigate("configs") },
                                                onNavigateCores = { navController.navigate("settings") }
                                            )
                                        }
                                        composable("configs") {
                                            ConfigsScreen(
                                                settings = settings,
                                                profiles = profiles,
                                                subscriptions = subscriptions,
                                                isBusy = isBusy,
                                                onSelectProfile = viewModel::selectProfile,
                                                onImportClipboard = { importFromClipboard() },
                                                onImportFile = {
                                                    importFileLauncher.launch(arrayOf("text/plain", "application/json", "*/*"))
                                                },
                                                onAddSubscription = viewModel::addSubscription,
                                                onRefreshSubscriptions = viewModel::refreshAllSubscriptions,
                                                onDeleteSubscription = viewModel::deleteSubscription,
                                                onSaveProfile = viewModel::saveProfile,
                                                onDeleteProfile = viewModel::deleteProfile,
                                                onRenameProfile = viewModel::renameProfile,
                                                onToggleFavorite = viewModel::toggleFavorite,
                                                onCopyProfileUri = { profile ->
                                                    copyToClipboard("nekoclient_uri", UriParser.toUri(profile))
                                                    viewModel.emitToast("URI copied to clipboard")
                                                },
                                                onExportAll = {
                                                    lifecycleScope.launch {
                                                        pendingExportContent = viewModel.exportBackupPayload()
                                                        exportFileLauncher.launch("nekoclient-profiles.json")
                                                    }
                                                },
                                                onTestSingle = viewModel::testSingleProfile,
                                                onTestAll = { viewModel.testAllProfiles(selectBestAfter = false) }
                                            )
                                        }
                                        composable("routing") {
                                            RoutingScreen(
                                                settings = settings,
                                                rules = rules,
                                                installedApps = installedApps,
                                                onUpdateSettings = viewModel::updateSettings,
                                                onAddRule = viewModel::addRoutingRule,
                                                onToggleRule = viewModel::toggleRoutingRule,
                                                onDeleteRule = viewModel::deleteRoutingRule,
                                                onRequestLoadApps = viewModel::loadInstalledApps,
                                                onToggleAppPackage = viewModel::toggleAppSelection
                                            )
                                        }
                                        composable("monitor") {
                                            MonitorScreen(
                                                vpnStatus = vpnStatus,
                                                traffic = traffic,
                                                history = history,
                                                logs = logs,
                                                onClearHistory = viewModel::clearSessionHistory,
                                                onClearLogs = { LogManager.clear() },
                                                onCopyLogs = {
                                                    copyToClipboard("nekoclient_logs", LogManager.exportSanitizedText())
                                                    viewModel.emitToast("Sanitized logs copied")
                                                },
                                                onExportLogs = {
                                                    pendingExportContent = LogManager.exportSanitizedText()
                                                    exportFileLauncher.launch("nekoclient-logs.txt")
                                                },
                                                onExportDiagnostics = {
                                                    pendingExportContent = viewModel.buildDiagnosticReport()
                                                    exportFileLauncher.launch("nekoclient-diagnostics.txt")
                                                }
                                            )
                                        }
                                        composable("settings") {
                                            SettingsScreen(
                                                settings = settings,
                                                coreStatuses = coreStatuses,
                                                coreReleases = coreReleases,
                                                isBusy = isBusy,
                                                onUpdateSettings = viewModel::updateSettings,
                                                onRefreshCores = viewModel::refreshCoreStatuses,
                                                onCheckCoreUpdates = viewModel::checkOfficialCoreUpdates,
                                                onExportBackup = {
                                                    lifecycleScope.launch {
                                                        pendingExportContent = viewModel.exportBackupPayload()
                                                        exportFileLauncher.launch("nekoclient-backup.json")
                                                    }
                                                },
                                                onImportBackup = {
                                                    importFileLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                                },
                                                onExportSettings = {
                                                    lifecycleScope.launch {
                                                        pendingExportContent = viewModel.exportSettingsPayload()
                                                        exportFileLauncher.launch("nekoclient-settings.json")
                                                    }
                                                },
                                                onClearCache = viewModel::clearAppCache,
                                                onResetSettings = viewModel::resetAllSettings
                                            )
                                        }
                                    }

                                    // Floating / Bottom Navigation Bar for Phone
                                    if (!isTabletLayout) {
                                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                                            NekoBottomNavigation(
                                                items = navItems,
                                                selectedRoute = currentRoute,
                                                onSelect = { route ->
                                                    navController.navigate(route) {
                                                        popUpTo(navController.graph.startDestinationId) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Decoupled touch-passthrough seasonal winter atmosphere overlay
                        SeasonalWinterOverlay()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            ACTION_QUICK_CONNECT -> requestVpnConnect()
            ACTION_IMPORT_CLIPBOARD -> importFromClipboard()
            Intent.ACTION_VIEW -> {
                val data = intent.data ?: return
                val raw = data.toString()
                if (raw.startsWith("content://") || raw.startsWith("file://")) {
                    runCatching {
                        contentResolver.openInputStream(data)?.bufferedReader()?.use { it.readText() }
                    }.getOrNull()?.let { viewModel.importRawText(it, folder = "Imported") }
                } else if (raw.startsWith("nekoclient://import?url=")) {
                    val url = data.getQueryParameter("url").orEmpty()
                    if (url.isNotBlank()) viewModel.addSubscription(url, null)
                } else {
                    viewModel.importRawText(raw, folder = "DeepLink")
                }
            }
        }
    }

    private fun requestVpnConnect() {
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            vpnPermissionLauncher.launch(prepare)
        } else {
            viewModel.startVpn()
        }
    }

    private fun importFromClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        if (text.isBlank()) {
            viewModel.emitToast("Clipboard is empty")
        } else {
            viewModel.importRawText(text)
        }
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
