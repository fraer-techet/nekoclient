package io.nekoclient.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.nekoclient.app.core.CoreRegistry
import io.nekoclient.app.model.*
import io.nekoclient.app.ui.components.*
import io.nekoclient.app.ui.theme.LocalNekoStrings
import io.nekoclient.app.viewmodel.InstalledAppItem

@Composable
fun RoutingScreen(
    settings: AppSettings,
    rules: List<RoutingRule>,
    installedApps: List<InstalledAppItem>,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onAddRule: (RuleMatchType, String, RuleAction) -> Unit,
    onToggleRule: (RoutingRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onRequestLoadApps: () -> Unit,
    onToggleAppPackage: (String) -> Unit
) {
    val s = LocalNekoStrings.current
    val caps = CoreRegistry.get(settings.activeCore).capabilities
    var showAppPicker by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    // Filter DNS options dynamically by active core capabilities
    val availableDnsProtocols = remember(caps) {
        buildList {
            if (caps.supportsDoH) add(DnsProtocol.DOH)
            if (caps.supportsDoT) add(DnsProtocol.DOT)
            add(DnsProtocol.UDP)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(s.routingTitle, style = MaterialTheme.typography.headlineMedium)
            NekoPillBadge(text = settings.activeCore.displayName)
        }

        // Routing Mode
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.routingMode)
            Spacer(Modifier.height(6.dp))
            NekoSegmentedRow(
                options = RoutingMode.entries.map { it.labelEn to (settings.routingMode == it) },
                onSelect = { idx ->
                    val mode = RoutingMode.entries[idx]
                    onUpdateSettings { it.copy(routingMode = mode) }
                }
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Bypass Private / LAN Subnets", style = MaterialTheme.typography.titleMedium)
                    Text("Keep local router & home network direct", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = settings.bypassLan,
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(bypassLan = checked) } }
                )
            }
        }

        // Per-App Split Tunneling
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.appSplitTunneling)
            Spacer(Modifier.height(6.dp))
            NekoSegmentedRow(
                options = listOf(
                    "All Apps" to (settings.appProxyMode == AppProxyMode.ALL_APPS),
                    "Include" to (settings.appProxyMode == AppProxyMode.INCLUDE_ONLY),
                    "Exclude" to (settings.appProxyMode == AppProxyMode.EXCLUDE_LIST)
                ),
                onSelect = { idx ->
                    val next = AppProxyMode.entries[idx]
                    onUpdateSettings { it.copy(appProxyMode = next) }
                }
            )
            if (settings.appProxyMode != AppProxyMode.ALL_APPS) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        onRequestLoadApps()
                        showAppPicker = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Apps, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Select Applications (${settings.selectedAppPackages.size} selected)")
                }
            }
        }

        // DNS Settings (Core Capability Filtered)
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.dnsSettings)
            Spacer(Modifier.height(6.dp))
            NekoSegmentedRow(
                options = availableDnsProtocols.map { proto ->
                    val short = when (proto) {
                        DnsProtocol.DOH -> "DoH"
                        DnsProtocol.DOT -> "DoT"
                        DnsProtocol.UDP -> "UDP"
                    }
                    short to (settings.dnsProtocol == proto)
                },
                onSelect = { idx ->
                    val chosen = availableDnsProtocols[idx]
                    val preset = when (chosen) {
                        DnsProtocol.DOH -> "https://1.1.1.1/dns-query"
                        DnsProtocol.DOT -> "tls://1.1.1.1"
                        DnsProtocol.UDP -> "1.1.1.1"
                    }
                    onUpdateSettings { it.copy(dnsProtocol = chosen, primaryDns = preset) }
                }
            )
            Spacer(Modifier.height(10.dp))
            var primaryDraft by remember(settings.primaryDns) { mutableStateOf(settings.primaryDns) }
            var fallbackDraft by remember(settings.fallbackDns) { mutableStateOf(settings.fallbackDns) }
            OutlinedTextField(
                value = primaryDraft,
                onValueChange = {
                    primaryDraft = it
                    onUpdateSettings { s0 -> s0.copy(primaryDns = it) }
                },
                label = { Text("Primary DNS") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = fallbackDraft,
                onValueChange = {
                    fallbackDraft = it
                    onUpdateSettings { s0 -> s0.copy(fallbackDns = it) }
                },
                label = { Text("Fallback / Direct DNS") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }

        // TUN & IPv6 Stack
        NekoCard(modifier = Modifier.fillMaxWidth()) {
            NekoSectionTitle(s.tunSettings)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("TUN MTU", style = MaterialTheme.typography.titleMedium)
                Text(
                    "${settings.tunMtu}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace)
                )
            }
            Slider(
                value = settings.tunMtu.toFloat(),
                onValueChange = { v -> onUpdateSettings { it.copy(tunMtu = (v.toInt() / 20) * 20) } },
                valueRange = 1280f..9000f
            )
            if (caps.supportsIpv6) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("IPv6 Tunneling", style = MaterialTheme.typography.titleMedium)
                        Text("Route IPv6 traffic through TUN", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = settings.ipv6Enabled,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(ipv6Enabled = checked) } }
                    )
                }
            }
        }

        // Custom Routing Rules
        if (caps.supportsRuleRouting) {
            NekoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NekoSectionTitle(s.customRules)
                    TextButton(onClick = { showAddRuleDialog = true }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.addRule)
                    }
                }
                if (rules.isEmpty()) {
                    Text(
                        text = "No custom rules added. Rules apply when Routing Mode is set to Rule-Based.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        rules.forEach { rule ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.value,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        NekoPillBadge(text = rule.matchType.name)
                                        NekoPillBadge(text = rule.action.name, emphasized = rule.action == RuleAction.PROXY)
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = rule.enabled, onCheckedChange = { onToggleRule(rule) })
                                    IconButton(onClick = { onDeleteRule(rule.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        var matchType by remember { mutableStateOf(RuleMatchType.DOMAIN_SUFFIX) }
        var action by remember { mutableStateOf(RuleAction.DIRECT) }
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text(s.addRule) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NekoSegmentedRow(
                        options = listOf(
                            "Domain" to (matchType == RuleMatchType.DOMAIN_SUFFIX),
                            "Keyword" to (matchType == RuleMatchType.DOMAIN_KEYWORD),
                            "IP CIDR" to (matchType == RuleMatchType.IP_CIDR)
                        ),
                        onSelect = { matchType = RuleMatchType.entries[it] }
                    )
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text(if (matchType == RuleMatchType.IP_CIDR) "e.g. 192.168.0.0/16" else "e.g. example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    NekoSegmentedRow(
                        options = listOf(
                            "Proxy" to (action == RuleAction.PROXY),
                            "Direct" to (action == RuleAction.DIRECT),
                            "Block" to (action == RuleAction.BLOCK)
                        ),
                        onSelect = { action = RuleAction.entries[it] }
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (value.isNotBlank()) {
                        onAddRule(matchType, value, action)
                        showAddRuleDialog = false
                    }
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAppPicker) {
        var appSearch by remember { mutableStateOf("") }
        var showSystem by remember { mutableStateOf(false) }
        val filteredApps = remember(installedApps, appSearch, showSystem) {
            installedApps.filter { app ->
                (showSystem || !app.isSystem) &&
                    (appSearch.isBlank() || app.label.contains(appSearch, true) || app.packageName.contains(appSearch, true))
            }
        }
        ModalBottomSheet(
            onDismissRequest = { showAppPicker = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(s.appSplitTunneling, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    placeholder = { Text("Search installed apps…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Show system apps", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = showSystem, onCheckedChange = { showSystem = it })
                }
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val checked = settings.selectedAppPackages.contains(app.packageName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(checked = checked, onCheckedChange = { onToggleAppPackage(app.packageName) })
                        }
                    }
                }
            }
        }
    }
}
