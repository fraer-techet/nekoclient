package io.nekoclient.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.nekoclient.app.model.*
import io.nekoclient.app.ui.components.*
import io.nekoclient.app.ui.theme.LocalNekoStrings
import io.nekoclient.app.ui.winter.NekoMascot
import io.nekoclient.app.utils.Formatters
import io.nekoclient.app.vpn.VpnStatusInfo

@Composable
fun HomeScreen(
    settings: AppSettings,
    profiles: List<ProxyProfile>,
    vpnStatus: VpnStatusInfo,
    traffic: TrafficSnapshot,
    isBusy: Boolean,
    onToggleVpn: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onQuickImportClipboard: () -> Unit,
    onAutoSelectBest: () -> Unit,
    onCycleRoutingMode: () -> Unit,
    onNavigateConfigs: () -> Unit,
    onNavigateCores: () -> Unit
) {
    val s = LocalNekoStrings.current
    val selectedProfile = remember(profiles, settings.selectedProfileId) {
        profiles.firstOrNull { it.id == settings.selectedProfileId } ?: profiles.firstOrNull()
    }
    var showServerPicker by remember { mutableStateOf(false) }

    val statusText = when (vpnStatus.state) {
        VpnState.CONNECTED -> s.connected
        VpnState.CONNECTING -> s.connecting
        VpnState.DISCONNECTING -> s.disconnecting
        VpnState.ERROR -> s.connectionError
        VpnState.DISCONNECTED -> s.disconnected
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Identity Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NekoMascot(vpnState = vpnStatus.state, size = 34.dp)
                Column {
                    Text(
                        text = "nekoclient",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${settings.activeCore.displayName} · ${settings.routingMode.labelEn}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                NekoPillBadge(
                    text = settings.activeCore.displayName,
                    modifier = Modifier.clickable { onNavigateCores() }
                )
            }
        }

        Spacer(Modifier.height(26.dp))

        // Connection Status + Live Timer
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (vpnStatus.state == VpnState.CONNECTED) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    )
            )
            Text(
                text = statusText.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = if (vpnStatus.state == VpnState.CONNECTED) {
                Formatters.formatDuration(traffic.sessionDurationSec)
            } else {
                if (selectedProfile != null) s.tapToConnect else s.noServerSelected
            },
            style = if (vpnStatus.state == VpnState.CONNECTED) {
                MaterialTheme.typography.displaySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                )
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = if (vpnStatus.state == VpnState.CONNECTED) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        Spacer(Modifier.height(14.dp))

        // Hero Connect Orb
        NekoConnectOrb(
            vpnState = vpnStatus.state,
            onClick = onToggleVpn
        )

        // Real Error Message Banner (only when an actual error occurs)
        AnimatedVisibility(visible = vpnStatus.state == VpnState.ERROR && !vpnStatus.errorMessage.isNullOrBlank()) {
            NekoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                cornerRadius = 18.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = vpnStatus.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Live Speed & Traffic Strip
        NekoCard(
            modifier = Modifier.fillMaxWidth(),
            useAgslRefraction = true,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricColumn(
                    icon = Icons.Rounded.ArrowDownward,
                    label = s.download,
                    value = Formatters.formatSpeed(traffic.downloadSpeedBps),
                    sub = Formatters.formatBytes(traffic.sessionRxBytes),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(42.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                MetricColumn(
                    icon = Icons.Rounded.ArrowUpward,
                    label = s.upload,
                    value = Formatters.formatSpeed(traffic.uploadSpeedBps),
                    sub = Formatters.formatBytes(traffic.sessionTxBytes),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(42.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                MetricColumn(
                    icon = Icons.Rounded.DataUsage,
                    label = s.totalTraffic,
                    value = Formatters.formatBytes(traffic.sessionRxBytes + traffic.sessionTxBytes),
                    sub = if (vpnStatus.liveUrlPingMs > 0) "${vpnStatus.liveUrlPingMs} ms" else "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Selected Server Card (tap opens server picker bottom sheet)
        NekoCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (profiles.isEmpty()) onNavigateConfigs() else showServerPicker = true
            },
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(0.75.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectedProfile?.countryCode ?: "--",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedProfile?.name ?: s.noServerSelected,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (selectedProfile != null) {
                                "${Formatters.countryName(selectedProfile.countryCode)} · ${selectedProfile.address}:${selectedProfile.port}"
                            } else {
                                s.addConfig
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selectedProfile != null) {
                        NekoPillBadge(text = selectedProfile.protocol.label)
                        val pingLabel = when {
                            selectedProfile.pingStatus == PingStatus.TESTING -> "…"
                            selectedProfile.tcpPingMs > 0 -> "${selectedProfile.tcpPingMs} ms"
                            selectedProfile.pingStatus == PingStatus.TIMEOUT -> "Timeout"
                            else -> "Untested"
                        }
                        Text(
                            text = pingLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Compact Quick Actions Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.AutoAwesome,
                label = s.autoBest,
                busy = isBusy,
                onClick = onAutoSelectBest,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.AltRoute,
                label = settings.routingMode.labelEn,
                busy = false,
                onClick = onCycleRoutingMode,
                modifier = Modifier.weight(1f)
            )
            QuickActionTile(
                icon = Icons.Rounded.ContentPasteGo,
                label = s.quickImport,
                busy = false,
                onClick = onQuickImportClipboard,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showServerPicker) {
        ModalBottomSheet(
            onDismissRequest = { showServerPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.selectedServer, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = {
                        showServerPicker = false
                        onNavigateConfigs()
                    }) {
                        Text(s.navConfigs)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        val isSelected = profile.id == selectedProfile?.id
                        NekoCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            onClick = {
                                onSelectProfile(profile.id)
                                showServerPicker = false
                            },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    NekoPillBadge(text = profile.countryCode, emphasized = isSelected)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${profile.protocol.label} · ${profile.address}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val pingText = if (profile.tcpPingMs > 0) "${profile.tcpPingMs} ms" else "—"
                                Text(
                                    text = pingText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricColumn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    busy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NekoCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        onClick = onClick,
        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
