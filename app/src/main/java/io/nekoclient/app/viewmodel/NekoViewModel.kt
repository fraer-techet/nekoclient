package io.nekoclient.app.viewmodel

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.nekoclient.app.NekoApplication
import io.nekoclient.app.config.UriParser
import io.nekoclient.app.core.CoreBinaryStatus
import io.nekoclient.app.core.CoreReleaseInfo
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.*
import io.nekoclient.app.network.ServerLatencyTester
import io.nekoclient.app.storage.toDomain
import io.nekoclient.app.storage.toEntity
import io.nekoclient.app.vpn.NekoVpnService
import io.nekoclient.app.vpn.VpnRuntimeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean
)

class NekoViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NekoApplication
    private val db = app.database
    private val settingsRepo = app.settingsRepository
    private val subManager = app.subscriptionManager
    private val binaryManager = app.coreBinaryManager

    val settings: StateFlow<AppSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val profiles: StateFlow<List<ProxyProfile>> = db.profileDao().observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val subscriptions: StateFlow<List<SubscriptionGroup>> = db.subscriptionDao().observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val routingRules: StateFlow<List<RoutingRule>> = db.routingRuleDao().observeAll()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sessionHistory: StateFlow<List<SessionRecord>> = db.sessionHistoryDao().observeRecent()
        .map { list -> list.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vpnStatus = VpnRuntimeState.status
    val traffic = VpnRuntimeState.traffic
    val logs = LogManager.logs

    private val _coreStatuses = MutableStateFlow<Map<CoreType, CoreBinaryStatus>>(emptyMap())
    val coreStatuses: StateFlow<Map<CoreType, CoreBinaryStatus>> = _coreStatuses.asStateFlow()

    private val _coreReleases = MutableStateFlow<Map<CoreType, CoreReleaseInfo>>(emptyMap())
    val coreReleases: StateFlow<Map<CoreType, CoreReleaseInfo>> = _coreReleases.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    init {
        refreshCoreStatuses()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepo.update(transform) }
    }

    fun selectProfile(profileId: String) {
        viewModelScope.launch {
            settingsRepo.update { it.copy(selectedProfileId = profileId) }
            if (vpnStatus.value.state == VpnState.CONNECTED) {
                NekoVpnService.start(app, profileId)
            }
        }
    }

    fun startVpn() {
        val selectedId = settings.value.selectedProfileId ?: profiles.value.firstOrNull()?.id
        if (selectedId == null) {
            emitToast("Add at least one server configuration first.")
            return
        }
        NekoVpnService.start(app, selectedId)
    }

    fun stopVpn() {
        NekoVpnService.stop(app)
    }

    fun importRawText(raw: String, folder: String = "Manual") {
        viewModelScope.launch {
            val trimmed = raw.trim()
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                addSubscription(trimmed, customName = null)
                return@launch
            }
            val parsed = withContext(Dispatchers.Default) {
                UriParser.parseBulk(trimmed, folder = folder)
            }
            if (parsed.isEmpty()) {
                emitToast("No valid VLESS/VMess/Trojan/SS/Hy2/TUIC/WG links found.")
                return@launch
            }
            db.profileDao().upsertAll(parsed.map { it.toEntity() })
            if (settings.value.selectedProfileId == null) {
                settingsRepo.update { it.copy(selectedProfileId = parsed.first().id) }
            }
            LogManager.i("Config", "Imported ${parsed.size} profile(s) into '$folder'")
            emitToast("Imported ${parsed.size} server(s)")
        }
    }

    fun saveProfile(profile: ProxyProfile) {
        viewModelScope.launch {
            val withUri = profile.copy(rawUri = UriParser.toUri(profile))
            db.profileDao().upsert(withUri.toEntity())
            if (settings.value.selectedProfileId == null) {
                settingsRepo.update { it.copy(selectedProfileId = withUri.id) }
            }
            LogManager.i("Config", "Saved profile '${withUri.name}' (${withUri.protocol.label})")
            emitToast("Saved '${withUri.name}'")
        }
    }

    fun deleteProfile(id: String) {
        viewModelScope.launch {
            db.profileDao().deleteById(id)
            if (settings.value.selectedProfileId == id) {
                val next = db.profileDao().getAll().firstOrNull()?.id
                settingsRepo.update { it.copy(selectedProfileId = next) }
            }
            emitToast("Profile deleted")
        }
    }

    fun toggleFavorite(profile: ProxyProfile) {
        viewModelScope.launch {
            db.profileDao().setFavorite(profile.id, !profile.isFavorite)
        }
    }

    fun renameProfile(id: String, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            db.profileDao().rename(id, newName.trim())
        }
    }

    fun addSubscription(url: String, customName: String?) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = subManager.addOrUpdateSubscription(url, customName)
            _isBusy.value = false
            res.onSuccess { count ->
                emitToast("Subscription synced ($count nodes)")
                if (settings.value.selectedProfileId == null) {
                    db.profileDao().getAll().firstOrNull()?.let { first ->
                        settingsRepo.update { it.copy(selectedProfileId = first.id) }
                    }
                }
            }.onFailure { err ->
                emitToast("Subscription error: ${err.message}")
            }
        }
    }

    fun refreshAllSubscriptions() {
        viewModelScope.launch {
            _isBusy.value = true
            val count = subManager.refreshAll()
            _isBusy.value = false
            emitToast("Subscriptions updated ($count nodes)")
        }
    }

    fun deleteSubscription(subId: String) {
        viewModelScope.launch {
            db.profileDao().deleteBySubscriptionId(subId)
            db.subscriptionDao().deleteById(subId)
            emitToast("Subscription removed")
        }
    }

    fun testSingleProfile(profile: ProxyProfile) {
        viewModelScope.launch {
            db.profileDao().updatePing(profile.id, -1, -1, PingStatus.TESTING.name, System.currentTimeMillis())
            val res = ServerLatencyTester.measureTcpLatency(profile)
            db.profileDao().updatePing(res.profileId, res.tcpPingMs, res.urlPingMs, res.status.name, System.currentTimeMillis())
        }
    }

    fun testAllProfiles(selectBestAfter: Boolean = false) {
        viewModelScope.launch {
            val all = profiles.value
            if (all.isEmpty()) {
                emitToast("No servers to test")
                return@launch
            }
            _isBusy.value = true
            all.forEach { p ->
                db.profileDao().updatePing(p.id, -1, -1, PingStatus.TESTING.name, System.currentTimeMillis())
            }
            val results = mutableListOf<Pair<String, Int>>()
            ServerLatencyTester.testAllAsync(all) { res ->
                db.profileDao().updatePing(res.profileId, res.tcpPingMs, res.urlPingMs, res.status.name, System.currentTimeMillis())
                if (res.status == PingStatus.REACHABLE && res.tcpPingMs > 0) {
                    synchronized(results) { results += (res.profileId to res.tcpPingMs) }
                }
            }
            _isBusy.value = false
            if (selectBestAfter) {
                val best = results.minByOrNull { it.second }
                if (best != null) {
                    selectProfile(best.first)
                    emitToast("Selected fastest node (${best.second} ms)")
                } else {
                    emitToast("No reachable nodes found")
                }
            } else {
                emitToast("Ping test finished (${results.size}/${all.size} reachable)")
            }
        }
    }

    fun addRoutingRule(matchType: RuleMatchType, value: String, action: RuleAction) {
        if (value.isBlank()) return
        viewModelScope.launch {
            val rule = RoutingRule(
                id = UUID.randomUUID().toString(),
                matchType = matchType,
                value = value.trim(),
                action = action,
                enabled = true
            )
            db.routingRuleDao().upsert(rule.toEntity())
            LogManager.i("Routing", "Added rule: ${matchType.name} '${rule.value}' -> ${action.name}")
        }
    }

    fun toggleRoutingRule(rule: RoutingRule) {
        viewModelScope.launch {
            db.routingRuleDao().setEnabled(rule.id, !rule.enabled)
        }
    }

    fun deleteRoutingRule(ruleId: String) {
        viewModelScope.launch {
            db.routingRuleDao().deleteById(ruleId)
        }
    }

    fun loadInstalledApps() {
        if (_installedApps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val pm = app.packageManager
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                .filter { it.packageName != app.packageName }
                .map { info ->
                    InstalledAppItem(
                        packageName = info.packageName,
                        label = pm.getApplicationLabel(info).toString(),
                        isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
                .sortedWith(compareBy<InstalledAppItem> { it.isSystem }.thenBy { it.label.lowercase() })
            _installedApps.value = apps
        }
    }

    fun toggleAppSelection(packageName: String) {
        updateSettings { s ->
            val next = s.selectedAppPackages.toMutableSet()
            if (!next.add(packageName)) next.remove(packageName)
            s.copy(selectedAppPackages = next)
        }
    }

    fun refreshCoreStatuses() {
        viewModelScope.launch {
            val map = CoreType.entries.associateWith { binaryManager.inspectStatus(it) }
            _coreStatuses.value = map
        }
    }

    fun checkOfficialCoreUpdates() {
        viewModelScope.launch {
            _isBusy.value = true
            val out = mutableMapOf<CoreType, CoreReleaseInfo>()
            CoreType.entries.forEach { core ->
                binaryManager.checkLatestOfficialRelease(core).onSuccess { rel ->
                    out[core] = rel
                    LogManager.i("CoreUpdate", "${core.displayName} latest official release: ${rel.latestTag}")
                }.onFailure { err ->
                    LogManager.w("CoreUpdate", "Could not check ${core.displayName}: ${err.message}")
                }
            }
            _coreReleases.value = out
            _isBusy.value = false
            emitToast(if (out.isNotEmpty()) "Checked official GitHub releases" else "Could not reach GitHub API")
        }
    }

    fun clearSessionHistory() {
        viewModelScope.launch {
            db.sessionHistoryDao().clearAll()
            emitToast("Session history cleared")
        }
    }

    fun clearAppCache() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.cacheDir.deleteRecursively() }
            File(app.filesDir, "runtime").listFiles()?.forEach { f -> runCatching { f.delete() } }
            emitToast("Cache cleared")
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepo.resetToDefaults()
            emitToast("Settings reset to defaults")
        }
    }

    suspend fun exportBackupPayload(): String = UriParser.exportProfilesJson(profiles.value)

    suspend fun exportSettingsPayload(): String = settingsRepo.exportSettingsJson()

    fun importSettingsPayload(raw: String) {
        viewModelScope.launch {
            settingsRepo.importSettingsJson(raw)
                .onSuccess { emitToast("Settings imported") }
                .onFailure { emitToast("Invalid settings JSON") }
        }
    }

    fun buildDiagnosticReport(): String = buildString {
        val s = settings.value
        val st = vpnStatus.value
        appendLine("=== nekoclient Diagnostic Report ===")
        appendLine("Android SDK: ${android.os.Build.VERSION.SDK_INT} (${android.os.Build.MODEL})")
        appendLine("Active Core: ${s.activeCore.displayName}")
        appendLine("Design System: ${s.designSystem.name} / Theme: ${s.themeMode.name}")
        appendLine("Routing Mode: ${s.routingMode.name}, DNS: ${s.dnsProtocol.name}, IPv6: ${s.ipv6Enabled}, MTU: ${s.tunMtu}")
        appendLine("VPN State: ${st.state.name}")
        appendLine("Profiles count: ${profiles.value.size}, Subscriptions: ${subscriptions.value.size}")
        _coreStatuses.value.values.forEach { cs ->
            appendLine("Core ${cs.coreType.displayName}: installed=${cs.installed}, version=${cs.installedVersion}, abi=${cs.deviceAbi}, tunBridge=${cs.tunBridgeInstalled}")
        }
        appendLine()
        append(LogManager.exportSanitizedText())
    }

    fun emitToast(msg: String) {
        _toastMessage.tryEmit(msg)
    }
}
