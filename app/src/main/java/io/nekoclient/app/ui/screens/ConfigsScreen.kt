package io.nekoclient.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.nekoclient.app.core.CoreRegistry
import io.nekoclient.app.model.*
import io.nekoclient.app.ui.components.NekoCard
import io.nekoclient.app.ui.components.NekoPillBadge
import io.nekoclient.app.ui.theme.LocalNekoStrings
import io.nekoclient.app.utils.Formatters
import java.util.UUID

@Composable
fun ConfigsScreen(
    settings: AppSettings,
    profiles: List<ProxyProfile>,
    subscriptions: List<SubscriptionGroup>,
    isBusy: Boolean,
    onSelectProfile: (String) -> Unit,
    onImportClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onAddSubscription: (String, String?) -> Unit,
    onRefreshSubscriptions: () -> Unit,
    onDeleteSubscription: (String) -> Unit,
    onSaveProfile: (ProxyProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onRenameProfile: (String, String) -> Unit,
    onToggleFavorite: (ProxyProfile) -> Unit,
    onCopyProfileUri: (ProxyProfile) -> Unit,
    onExportAll: () -> Unit,
    onTestSingle: (ProxyProfile) -> Unit,
    onTestAll: () -> Unit
) {
    val s = LocalNekoStrings.current
    val adapter = CoreRegistry.get(settings.activeCore)

    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("ALL") }
    var sortOption by remember { mutableStateOf(SortOption.MANUAL) }
    var showAddMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    var renamingProfile by remember { mutableStateOf<ProxyProfile?>(null) }

    val folders = remember(profiles) {
        listOf("ALL", "FAV") + profiles.map { it.folder }.distinct().filter { it.isNotBlank() }
    }

    val filteredProfiles = remember(profiles, searchQuery, selectedFolder, sortOption) {
        val base = profiles.filter { p ->
            val matchesFolder = when (selectedFolder) {
                "ALL" -> true
                "FAV" -> p.isFavorite
                else -> p.folder == selectedFolder
            }
            val matchesQuery = searchQuery.isBlank() ||
                p.name.contains(searchQuery, true) ||
                p.address.contains(searchQuery, true) ||
                p.protocol.label.contains(searchQuery, true) ||
                p.countryCode.contains(searchQuery, true)
            matchesFolder && matchesQuery
        }
        when (sortOption) {
            SortOption.MANUAL -> base
            SortOption.NAME -> base.sortedBy { it.name.lowercase() }
            SortOption.LATENCY -> base.sortedBy { if (it.tcpPingMs > 0) it.tcpPingMs else Int.MAX_VALUE }
            SortOption.PROTOCOL -> base.sortedBy { it.protocol.label }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(s.navConfigs, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "${profiles.size} nodes · ${subscriptions.size} subs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onTestAll, enabled = !isBusy) {
                    Icon(Icons.Rounded.Speed, contentDescription = s.testAllPing)
                }
                if (subscriptions.isNotEmpty()) {
                    IconButton(onClick = onRefreshSubscriptions, enabled = !isBusy) {
                        Icon(Icons.Rounded.Sync, contentDescription = s.updateSubs)
                    }
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        SortOption.entries.forEach { opt ->
                            DropdownMenuItem(
                                text = { Text(opt.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                trailingIcon = { if (sortOption == opt) Icon(Icons.Rounded.Check, null) },
                                onClick = { sortOption = opt; showSortMenu = false }
                            )
                        }
                    }
                }
                Box {
                    FilledTonalButton(
                        onClick = { showAddMenu = true },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.addConfig, style = MaterialTheme.typography.labelLarge)
                    }
                    DropdownMenu(expanded = showAddMenu, onDismissRequest = { showAddMenu = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.ContentPaste, null) },
                            text = { Text(s.importClipboard) },
                            onClick = { showAddMenu = false; onImportClipboard() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Link, null) },
                            text = { Text(s.addSubscription) },
                            onClick = { showAddMenu = false; showSubDialog = true }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            text = { Text(s.manualEntry) },
                            onClick = {
                                showAddMenu = false
                                editingProfile = ProxyProfile(
                                    id = UUID.randomUUID().toString(),
                                    name = "New Server",
                                    protocol = ProxyProtocol.VLESS,
                                    address = "",
                                    port = 443,
                                    security = "reality",
                                    network = "tcp",
                                    folder = "Manual"
                                )
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                            text = { Text(s.importFile) },
                            onClick = { showAddMenu = false; onImportFile() }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.IosShare, null) },
                            text = { Text("Export All JSON") },
                            onClick = { showAddMenu = false; onExportAll() }
                        )
                    }
                }
            }
        }

        if (isBusy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(100))
            )
        }

        // Search field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(s.searchServers, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(10.dp))

        // Folder / Group Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            folders.forEach { folder ->
                val label = when (folder) {
                    "ALL" -> s.all
                    "FAV" -> s.favorites
                    else -> folder
                }
                val selected = selectedFolder == folder
                FilterChip(
                    selected = selected,
                    onClick = { selectedFolder = folder },
                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (filteredProfiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                NekoCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(28.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = null,
                            modifier = Modifier.size(40.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No configurations yet",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Import VLESS, VMess, Trojan, Shadowsocks, Hysteria2, TUIC, SOCKS5, WireGuard links or add a subscription URL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = onImportClipboard, shape = RoundedCornerShape(14.dp)) {
                                Text(s.importClipboard)
                            }
                            OutlinedButton(onClick = { showSubDialog = true }, shape = RoundedCornerShape(14.dp)) {
                                Text(s.addSubscription)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 112.dp)
            ) {
                // Active Subscriptions Summary Cards
                if (subscriptions.isNotEmpty() && selectedFolder == "ALL" && searchQuery.isBlank()) {
                    items(subscriptions, key = { "sub_${it.id}" }) { sub ->
                        NekoCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.RssFeed, null, modifier = Modifier.size(16.dp))
                                        Text(sub.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    val quotaText = if (sub.totalBytes > 0) {
                                        "${Formatters.formatBytes(sub.uploadBytes + sub.downloadBytes)} / ${Formatters.formatBytes(sub.totalBytes)}"
                                    } else {
                                        "Updated ${Formatters.formatDateTime(sub.lastUpdated)}"
                                    }
                                    Text(quotaText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row {
                                    IconButton(onClick = { onAddSubscription(sub.url, sub.name) }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onDeleteSubscription(sub.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Server Profile Items
                items(filteredProfiles, key = { it.id }) { profile ->
                    val isSelected = profile.id == settings.selectedProfileId
                    val supportedByCore = adapter.supportsProfile(profile)
                    var menuOpen by remember { mutableStateOf(false) }

                    NekoCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 20.dp,
                        onClick = { onSelectProfile(profile.id) },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = profile.countryCode,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (profile.isFavorite) {
                                        Icon(Icons.Rounded.Star, null, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    NekoPillBadge(text = profile.protocol.label)
                                    if (profile.security == "reality") {
                                        NekoPillBadge(text = "REALITY")
                                    }
                                    if (!supportedByCore) {
                                        NekoPillBadge(text = "Needs sing-box")
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${profile.address}:${profile.port}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                val pingDisplay = when (profile.pingStatus) {
                                    PingStatus.TESTING -> "…"
                                    PingStatus.REACHABLE -> "${profile.tcpPingMs} ms"
                                    PingStatus.TIMEOUT -> "Timeout"
                                    PingStatus.ERROR -> "Fail"
                                    PingStatus.UNTESTED -> "—"
                                }
                                Text(
                                    text = pingDisplay,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onTestSingle(profile) }
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                )
                                Box {
                                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Options", modifier = Modifier.size(18.dp))
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Speed, null) },
                                            text = { Text("Test TCP Ping") },
                                            onClick = { menuOpen = false; onTestSingle(profile) }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(if (profile.isFavorite) Icons.Rounded.StarBorder else Icons.Rounded.Star, null) },
                                            text = { Text(if (profile.isFavorite) "Unfavorite" else "Favorite") },
                                            onClick = { menuOpen = false; onToggleFavorite(profile) }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                            text = { Text("Edit Profile") },
                                            onClick = { menuOpen = false; editingProfile = profile }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                            text = { Text("Rename") },
                                            onClick = { menuOpen = false; renamingProfile = profile }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                            text = { Text("Copy URI") },
                                            onClick = { menuOpen = false; onCopyProfileUri(profile) }
                                        )
                                        DropdownMenuItem(
                                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                            text = { Text("Delete") },
                                            onClick = { menuOpen = false; onDeleteProfile(profile.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Subscription Dialog
    if (showSubDialog) {
        var url by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSubDialog = false },
            title = { Text(s.addSubscription) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Group Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("https://subscription-url") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (url.isNotBlank()) {
                        onAddSubscription(url.trim(), name.trim().ifBlank { null })
                        showSubDialog = false
                    }
                }) { Text("Sync") }
            },
            dismissButton = {
                TextButton(onClick = { showSubDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Dialog
    renamingProfile?.let { target ->
        var draftName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renamingProfile = null },
            title = { Text("Rename Node") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProfile(target.id, draftName)
                    renamingProfile = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingProfile = null }) { Text("Cancel") }
            }
        )
    }

    // Full Profile Editor Sheet
    editingProfile?.let { draft ->
        ProfileEditorSheet(
            initial = draft,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                onSaveProfile(updated)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun ProfileEditorSheet(
    initial: ProxyProfile,
    onDismiss: () -> Unit,
    onSave: (ProxyProfile) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var protocol by remember { mutableStateOf(initial.protocol) }
    var address by remember { mutableStateOf(initial.address) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var uuidOrPass by remember { mutableStateOf(initial.uuidOrPassword) }
    var username by remember { mutableStateOf(initial.username) }
    var method by remember { mutableStateOf(initial.method) }
    var network by remember { mutableStateOf(initial.network) }
    var security by remember { mutableStateOf(initial.security) }
    var sni by remember { mutableStateOf(initial.sni) }
    var flow by remember { mutableStateOf(initial.flow) }
    var pbk by remember { mutableStateOf(initial.realityPublicKey) }
    var sid by remember { mutableStateOf(initial.realityShortId) }
    var path by remember { mutableStateOf(initial.path) }
    var host by remember { mutableStateOf(initial.host) }
    var folder by remember { mutableStateOf(initial.folder) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Configuration Editor", style = MaterialTheme.typography.titleLarge)

            // Protocol chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProxyProtocol.entries.forEach { proto ->
                    FilterChip(
                        selected = protocol == proto,
                        onClick = { protocol = proto },
                        label = { Text(proto.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Server Host / IP") }, singleLine = true, modifier = Modifier.weight(2f))
                OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(
                value = uuidOrPass,
                onValueChange = { uuidOrPass = it },
                label = { Text(if (protocol == ProxyProtocol.VLESS || protocol == ProxyProtocol.VMESS) "UUID" else "Password / Auth") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (protocol == ProxyProtocol.SHADOWSOCKS || protocol == ProxyProtocol.VMESS) {
                OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Cipher / Method") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (protocol == ProxyProtocol.SOCKS5 || protocol == ProxyProtocol.TUIC) {
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username / TUIC UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (protocol == ProxyProtocol.VLESS || protocol == ProxyProtocol.VMESS || protocol == ProxyProtocol.TROJAN) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = network, onValueChange = { network = it }, label = { Text("Transport (tcp/ws/grpc)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = security, onValueChange = { security = it }, label = { Text("Security (none/tls/reality)") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (protocol == ProxyProtocol.VLESS) {
                    OutlinedTextField(value = flow, onValueChange = { flow = it }, label = { Text("Flow (e.g. xtls-rprx-vision)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (security.equals("reality", true)) {
                    OutlinedTextField(value = pbk, onValueChange = { pbk = it }, label = { Text("Reality Public Key (pbk)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = sid, onValueChange = { sid = it }, label = { Text("Reality Short ID (sid)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (network.equals("ws", true) || network.equals("httpupgrade", true)) {
                    OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host Header") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
            OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder / Group") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(6.dp))
            Button(
                onClick = {
                    val pNum = port.toIntOrNull()?.coerceIn(1, 65535) ?: 443
                    if (address.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.ifBlank { "$address:$pNum" },
                                protocol = protocol,
                                address = address.trim(),
                                port = pNum,
                                countryCode = Formatters.inferCountryCode(name),
                                uuidOrPassword = uuidOrPass.trim(),
                                username = username.trim(),
                                method = method.trim(),
                                network = network.trim().ifBlank { "tcp" },
                                security = security.trim().ifBlank { "none" },
                                sni = sni.trim(),
                                flow = flow.trim(),
                                realityPublicKey = pbk.trim(),
                                realityShortId = sid.trim(),
                                path = path.trim(),
                                host = host.trim(),
                                folder = folder.trim().ifBlank { "Manual" }
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Save Configuration")
            }
        }
    }
}
