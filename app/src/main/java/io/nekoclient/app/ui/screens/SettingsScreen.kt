package io.nekoclient.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.nekoclient.app.BuildConfig
import io.nekoclient.app.core.CoreBinaryStatus
import io.nekoclient.app.core.CoreRegistry
import io.nekoclient.app.core.CoreReleaseInfo
import io.nekoclient.app.model.*
import io.nekoclient.app.ui.components.*
import io.nekoclient.app.ui.theme.LocalNekoStrings

@Composable
fun SettingsScreen(
    settings: AppSettings,
    coreStatuses: Map<CoreType, CoreBinaryStatus>,
    coreReleases: Map<CoreType, CoreReleaseInfo>,
    isBusy: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshCores: () -> Unit,
    onCheckCoreUpdates: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportSettings: () -> Unit,
    onClearCache: () -> Unit,
    onResetSettings: () -> Unit
) {
    val s = LocalNekoStrings.current
    val context = LocalContext.current
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(s.settingsTitle, style = MaterialTheme.typography.headlineMedium)

        // 1. APPEARANCE (Material You vs Liquid Glass + Winter Layer)
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.appearanceSection)
            Spacer(Modifier.height(6.dp))

            Text(s.designSystemLabel, style = MaterialTheme.typography.titleMedium)
            Text(
                text = if (settings.designSystem == DesignSystem.LIQUID_GLASS) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "AGSL RuntimeShader Refraction Active (API ${Build.VERSION.SDK_INT})"
                    else "Optical Glass Fallback Mode (AGSL requires Android 13+)"
                } else {
                    "Material 3 Expressive · Monochrome Architecture"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            NekoSegmentedRow(
                options = listOf(
                    "Liquid Glass" to (settings.designSystem == DesignSystem.LIQUID_GLASS),
                    "Material You" to (settings.designSystem == DesignSystem.MATERIAL_YOU)
                ),
                onSelect = { idx ->
                    val next = if (idx == 0) DesignSystem.LIQUID_GLASS else DesignSystem.MATERIAL_YOU
                    onUpdateSettings { it.copy(designSystem = next) }
                }
            )

            Spacer(Modifier.height(14.dp))
            Text(s.themeModeLabel, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            NekoSegmentedRow(
                options = listOf(
                    "System" to (settings.themeMode == ThemeMode.SYSTEM),
                    "Dark" to (settings.themeMode == ThemeMode.DARK),
                    "Light" to (settings.themeMode == ThemeMode.LIGHT)
                ),
                onSelect = { idx ->
                    onUpdateSettings { it.copy(themeMode = ThemeMode.entries[idx]) }
                }
            )

            if (settings.designSystem == DesignSystem.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Spacer(Modifier.height(10.dp))
                SettingsToggleRow(
                    title = s.dynamicColorLabel,
                    subtitle = "Use Android system wallpaper accent colors",
                    checked = settings.dynamicColorEnabled,
                    onCheckedChange = { c -> onUpdateSettings { it.copy(dynamicColorEnabled = c) } }
                )
            }

            if (settings.designSystem == DesignSystem.LIQUID_GLASS) {
                Spacer(Modifier.height(14.dp))
                Text(s.effectIntensityLabel, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                NekoSegmentedRow(
                    options = listOf(
                        "Low (Eco)" to (settings.effectIntensity == EffectIntensity.LOW),
                        "Medium" to (settings.effectIntensity == EffectIntensity.MEDIUM),
                        "High (AGSL)" to (settings.effectIntensity == EffectIntensity.HIGH)
                    ),
                    onSelect = { idx ->
                        onUpdateSettings { it.copy(effectIntensity = EffectIntensity.entries[idx]) }
                    }
                )
            }

            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = s.animationsLabel,
                subtitle = "Spring physics and shader motion",
                checked = settings.animationsEnabled,
                onCheckedChange = { c -> onUpdateSettings { it.copy(animationsEnabled = c) } }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

            // Decoupled Seasonal Winter Atmosphere
            SettingsToggleRow(
                title = s.winterAtmosphereLabel,
                subtitle = "Subtle snow layer, frost highlights & Neko cap",
                checked = settings.seasonalWinterEnabled,
                onCheckedChange = { c -> onUpdateSettings { it.copy(seasonalWinterEnabled = c) } }
            )

            if (settings.seasonalWinterEnabled) {
                Spacer(Modifier.height(8.dp))
                Text(s.snowDensityLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                NekoSegmentedRow(
                    options = listOf(
                        "Off" to (settings.snowIntensity == SnowIntensity.OFF),
                        "Min" to (settings.snowIntensity == SnowIntensity.MINIMAL),
                        "Normal" to (settings.snowIntensity == SnowIntensity.NORMAL),
                        "Heavy" to (settings.snowIntensity == SnowIntensity.HEAVY)
                    ),
                    onSelect = { idx ->
                        onUpdateSettings { it.copy(snowIntensity = SnowIntensity.entries[idx]) }
                    }
                )
            }
        }

        // 2. CORE ENGINES MANAGER
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NekoSectionTitle(s.coresSection)
                Row {
                    IconButton(onClick = onRefreshCores) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Rescan Cores", modifier = Modifier.size(18.dp))
                    }
                    TextButton(onClick = onCheckCoreUpdates, enabled = !isBusy) {
                        Text(s.checkUpdates, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CoreType.entries.forEach { core ->
                    val status = coreStatuses[core]
                    val release = coreReleases[core]
                    val adapter = CoreRegistry.get(core)
                    val isSelected = settings.activeCore == core

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdateSettings { it.copy(activeCore = core) } },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isSelected) 0.9f else 0.4f),
                        border = androidx.compose.foundation.BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.75.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RadioButton(selected = isSelected, onClick = { onUpdateSettings { it.copy(activeCore = core) } })
                                    Column {
                                        Text(core.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            text = "${core.repo} · ${core.license}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                NekoPillBadge(
                                    text = if (status?.installed == true) "READY" else "NO BIN",
                                    emphasized = status?.installed == true
                                )
                            }
                            Text(
                                text = "Installed: ${status?.installedVersion ?: "Checking…"} · ABI: ${status?.deviceAbi ?: "—"} · TUN Bridge: ${if (status?.tunBridgeInstalled == true) "OK" else "Missing"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Protocols: ${adapter.capabilities.supportedProtocols.joinToString(", ") { it.label }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (release != null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Latest Official: ${release.latestTag} (${release.publishedAt})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                                    )
                                    TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                        }
                                    }) {
                                        Text("GitHub")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. CONNECTION BEHAVIOR & KILL SWITCH
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.connectionSection)
            SettingsToggleRow(
                title = s.autoConnectLaunch,
                subtitle = "Automatically connect selected server on app open",
                checked = settings.autoConnectOnLaunch,
                onCheckedChange = { c -> onUpdateSettings { it.copy(autoConnectOnLaunch = c) } }
            )
            SettingsToggleRow(
                title = s.autoConnectBoot,
                subtitle = "Start tunnel on Android device startup",
                checked = settings.autoConnectOnBoot,
                onCheckedChange = { c -> onUpdateSettings { it.copy(autoConnectOnBoot = c) } }
            )
            SettingsToggleRow(
                title = s.autoReconnect,
                subtitle = "Watch underlying network changes",
                checked = settings.autoReconnect,
                onCheckedChange = { c -> onUpdateSettings { it.copy(autoReconnect = c) } }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SettingsActionRow(
                icon = Icons.Rounded.Shield,
                title = s.killSwitchLabel,
                subtitle = s.killSwitchSub,
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                    }
                }
            )
        }

        // 4. SYSTEM & DATA
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.otherSection)
            Spacer(Modifier.height(6.dp))
            Text(s.languageLabel, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            NekoSegmentedRow(
                options = AppLanguage.entries.map { it.label to (settings.language == it) },
                onSelect = { idx -> onUpdateSettings { it.copy(language = AppLanguage.entries[idx]) } }
            )
            Spacer(Modifier.height(10.dp))
            SettingsToggleRow(
                title = s.notificationsLabel,
                subtitle = "Live speed & disconnect action in status bar",
                checked = settings.notificationsEnabled,
                onCheckedChange = { c -> onUpdateSettings { it.copy(notificationsEnabled = c) } }
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SettingsActionRow(Icons.Rounded.FileUpload, s.exportBackup, "Save all profiles as JSON", onExportBackup)
            SettingsActionRow(Icons.Rounded.FileDownload, s.importBackup, "Restore profiles from JSON or URI file", onImportBackup)
            SettingsActionRow(Icons.Rounded.Tune, "Export App Settings", "Save preferences JSON", onExportSettings)
            SettingsActionRow(Icons.Rounded.CleaningServices, s.clearCache, "Remove temporary runtime files", onClearCache)
            SettingsActionRow(Icons.Rounded.RestartAlt, s.resetSettings, "Restore default app preferences", { showResetConfirm = true })
            SettingsActionRow(Icons.Rounded.Info, s.aboutApp, "nekoclient v${BuildConfig.VERSION_NAME} · Open Source Licenses", { showAboutDialog = true })
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(s.resetSettings) },
            text = { Text("Reset theme, routing preferences, and app behavior to default values? Saved server profiles will not be deleted.") },
            confirmButton = {
                Button(onClick = { onResetSettings(); showResetConfirm = false }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("nekoclient v${BuildConfig.VERSION_NAME}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Native Kotlin + Jetpack Compose Android VPN client with dual Material You & AGSL Liquid Glass monochrome interfaces.")
                    Text(
                        text = "Third-Party Core Licenses:\n• sing-box (SagerNet) — GPL-3.0\n• Xray-core (XTLS) — MPL-2.0\n• tun2socks (xjasonlyu) — GPL-3.0\n• OkHttp, Jetpack Compose, Room — Apache-2.0",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurface)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
