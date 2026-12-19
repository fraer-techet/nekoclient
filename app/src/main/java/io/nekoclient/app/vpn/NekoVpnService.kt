package io.nekoclient.app.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.TrafficStats
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import io.nekoclient.app.core.CoreBinaryManager
import io.nekoclient.app.core.CoreRegistry
import io.nekoclient.app.logs.LogLevel
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.*
import io.nekoclient.app.network.ServerLatencyTester
import io.nekoclient.app.settings.SettingsRepository
import io.nekoclient.app.storage.NekoDatabase
import io.nekoclient.app.storage.SessionHistoryEntity
import io.nekoclient.app.storage.toDomain
import io.nekoclient.app.widget.NekoWidgetProvider
import kotlinx.coroutines.*
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

class NekoVpnService : VpnService() {

    companion object {
        const val ACTION_START = "io.nekoclient.app.vpn.START"
        const val ACTION_STOP = "io.nekoclient.app.vpn.STOP"
        const val EXTRA_PROFILE_ID = "profile_id"
        const val LOCAL_SOCKS_PORT = 10808
        const val LOCAL_HTTP_PORT = 10809

        fun start(context: Context, profileId: String? = null) {
            val intent = Intent(context, NekoVpnService::class.java).apply {
                action = ACTION_START
                if (profileId != null) putExtra(EXTRA_PROFILE_ID, profileId)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, NekoVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var db: NekoDatabase
    private lateinit var settingsRepo: SettingsRepository
    private lateinit var binaryManager: CoreBinaryManager
    private lateinit var notifications: NekoNotificationManager

    private var tunInterface: ParcelFileDescriptor? = null
    private var coreProcess: Process? = null
    private var tun2SocksProcess: Process? = null
    private var monitorJob: Job? = null
    private var sessionStartMillis: Long = 0L
    private var activeProfile: ProxyProfile? = null
    private var activeCoreType: CoreType = CoreType.SING_BOX
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        db = NekoDatabase.getInstance(applicationContext)
        settingsRepo = SettingsRepository(applicationContext)
        binaryManager = CoreBinaryManager(applicationContext)
        notifications = NekoNotificationManager(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { stopTunnel(userInitiated = true) }
            }
            ACTION_START, null -> {
                val requestedProfileId = intent?.getStringExtra(EXTRA_PROFILE_ID)
                serviceScope.launch { startTunnel(requestedProfileId) }
            }
        }
        return START_STICKY
    }

    private suspend fun startTunnel(requestedProfileId: String?) {
        // Clean up any existing session before starting fresh
        if (tunInterface != null || coreProcess != null) {
            teardownProcessesAndTun(saveSession = true)
        }

        val settings = settingsRepo.current()
        val profileId = requestedProfileId ?: settings.selectedProfileId
        val profile = profileId?.let { db.profileDao().getById(it)?.toDomain() }
            ?: db.profileDao().getAll().firstOrNull()?.toDomain()

        if (profile == null) {
            failWith("No server profile selected. Add a configuration first.")
            return
        }

        activeProfile = profile
        activeCoreType = settings.activeCore
        val adapter = CoreRegistry.get(activeCoreType)

        if (!adapter.supportsProfile(profile)) {
            failWith("${activeCoreType.displayName} does not support ${profile.protocol.label}. Switch core to sing-box.")
            return
        }

        VpnRuntimeState.updateStatus {
            VpnStatusInfo(
                state = VpnState.CONNECTING,
                activeProfile = profile,
                activeCore = activeCoreType,
                errorMessage = null
            )
        }
        VpnRuntimeState.resetTraffic()
        val initialNotif = notifications.buildNotification(
            VpnState.CONNECTING, profile.name, activeCoreType.displayName, TrafficSnapshot()
        )
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(this, NekoNotificationManager.NOTIFICATION_ID, initialNotif, fgsType)
        NekoWidgetProvider.refreshAll(applicationContext)

        try {
            val rules = db.routingRuleDao().getAll().map { it.toDomain() }
            val configJson = adapter.generateConfig(
                profile = profile,
                settings = settings,
                rules = rules,
                localSocksPort = LOCAL_SOCKS_PORT,
                localHttpPort = LOCAL_HTTP_PORT
            )
            val runtimeDir = File(filesDir, "runtime").apply { mkdirs() }
            val configFile = File(runtimeDir, "${activeCoreType.name.lowercase()}_active.json")
            configFile.writeText(configJson, Charsets.UTF_8)
            LogManager.i("VPN", "Generated ${activeCoreType.displayName} config for '${profile.name}' (${profile.protocol.label})")

            // 1. Launch network core binary (libsingbox.so / libxray.so)
            coreProcess = binaryManager.startCoreProcess(activeCoreType, configFile) { lvl, line ->
                LogManager.log(lvl, activeCoreType.displayName, line)
            }

            // Wait briefly for local SOCKS5 inbound to bind
            val socksReady = waitForLocalPort(LOCAL_SOCKS_PORT, timeoutMs = 4500)
            if (!socksReady) {
                throw IllegalStateException(
                    "${activeCoreType.displayName} did not open local SOCKS5 port $LOCAL_SOCKS_PORT. Check Logs for core errors."
                )
            }

            // 2. Establish Android VpnService TUN interface
            val tun = buildTunInterface(settings, profile)
                ?: throw IllegalStateException("Android VpnService.Builder.establish() returned null (VPN permission revoked or held by another app).")
            tunInterface = tun
            LogManager.i("VPN", "TUN established (fd=${tun.fd}, mtu=${settings.tunMtu}, ipv6=${settings.ipv6Enabled})")

            // 3. Bridge TUN fd -> local SOCKS5 proxy via libtun2socks.so
            startTun2SocksBridge(tun, settings.tunMtu)

            sessionStartMillis = System.currentTimeMillis()
            VpnRuntimeState.updateStatus {
                it.copy(
                    state = VpnState.CONNECTED,
                    connectedSinceMillis = sessionStartMillis,
                    errorMessage = null
                )
            }
            LogManager.i("VPN", "Tunnel ACTIVE via ${activeCoreType.displayName} -> ${profile.name}")

            registerNetworkWatcher(settings.autoReconnect)
            startTrafficMonitor(profile, settings.notificationsEnabled)
            NekoWidgetProvider.refreshAll(applicationContext)

            // Probe real HTTP 204 latency through the active proxy
            serviceScope.launch {
                val realLatency = ServerLatencyTester.measureActiveProxyUrlLatency(LOCAL_HTTP_PORT)
                VpnRuntimeState.updateStatus { it.copy(liveUrlPingMs = realLatency) }
                if (realLatency > 0) {
                    db.profileDao().updatePing(
                        id = profile.id,
                        tcpMs = profile.tcpPingMs,
                        urlMs = realLatency,
                        status = PingStatus.REACHABLE.name,
                        testedAt = System.currentTimeMillis()
                    )
                }
            }
        } catch (e: Exception) {
            LogManager.e("VPN", "Failed to start tunnel: ${e.message}")
            teardownProcessesAndTun(saveSession = false)
            failWith(e.message ?: "Unknown VPN startup error")
        }
    }

    private fun buildTunInterface(settings: AppSettings, profile: ProxyProfile): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession("nekoclient · ${profile.name}")
            .setMtu(settings.tunMtu.coerceIn(1280, 9000))
            .addAddress("172.19.0.1", 30)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(resolveTunDnsIp(settings))

        if (settings.ipv6Enabled) {
            builder.addAddress("fdfe:dcba:9876::1", 126)
            builder.addRoute("::", 0)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        // Prevent routing loops: our app + child core processes always bypass TUN
        when (settings.appProxyMode) {
            AppProxyMode.ALL_APPS -> {
                runCatching { builder.addDisallowedApplication(packageName) }
            }
            AppProxyMode.EXCLUDE_LIST -> {
                runCatching { builder.addDisallowedApplication(packageName) }
                settings.selectedAppPackages.forEach { pkg ->
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }
            AppProxyMode.INCLUDE_ONLY -> {
                val allowed = settings.selectedAppPackages.filter { it != packageName }
                if (allowed.isEmpty()) {
                    runCatching { builder.addDisallowedApplication(packageName) }
                } else {
                    allowed.forEach { pkg -> runCatching { builder.addAllowedApplication(pkg) } }
                }
            }
        }
        return builder.establish()
    }

    private fun startTun2SocksBridge(tun: ParcelFileDescriptor, mtu: Int) {
        val tunBin = binaryManager.getTunBridgeBinary()
        if (!tunBin.exists()) {
            throw IllegalStateException(
                "TUN bridge binary (libtun2socks.so) is not bundled in nativeLibraryDir. Build with GitHub Actions workflow to bundle official core + tun2socks binaries."
            )
        }
        val cmd = listOf(
            tunBin.absolutePath,
            "-device", "fd://${tun.fd}",
            "-proxy", "socks5://127.0.0.1:$LOCAL_SOCKS_PORT",
            "-mtu", mtu.toString(),
            "-loglevel", "warning"
        )
        LogManager.i("TUN", "Starting tun2socks bridge -> socks5://127.0.0.1:$LOCAL_SOCKS_PORT")
        val proc = ProcessBuilder(cmd).redirectErrorStream(true).start()
        tun2SocksProcess = proc
        Thread {
            runCatching {
                proc.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { LogManager.d("tun2socks", it) }
                }
            }
        }.apply {
            isDaemon = true
            name = "neko-tun2socks-log"
            start()
        }
    }

    private fun startTrafficMonitor(profile: ProxyProfile, showNotifications: Boolean) {
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val uid = android.os.Process.myUid()
            var lastRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
            var lastTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
            var totalRx = 0L
            var totalTx = 0L
            val dlHistory = ArrayDeque<Long>(40)
            val ulHistory = ArrayDeque<Long>(40)
            val startElapsed = SystemClock.elapsedRealtime()

            while (isActive && VpnRuntimeState.status.value.state == VpnState.CONNECTED) {
                delay(1000L)
                // Verify core process is still alive
                val coreAlive = coreProcess?.isAlive == true
                if (!coreAlive) {
                    LogManager.e("VPN", "${activeCoreType.displayName} process exited unexpectedly.")
                    failWith("${activeCoreType.displayName} process terminated unexpectedly.")
                    break
                }

                val curRx = TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
                val curTx = TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
                val dRx = (curRx - lastRx).coerceAtLeast(0L)
                val dTx = (curTx - lastTx).coerceAtLeast(0L)
                lastRx = curRx
                lastTx = curTx
                totalRx += dRx
                totalTx += dTx

                if (dlHistory.size >= 40) dlHistory.removeFirst()
                if (ulHistory.size >= 40) ulHistory.removeFirst()
                dlHistory.addLast(dRx)
                ulHistory.addLast(dTx)

                val durationSec = (SystemClock.elapsedRealtime() - startElapsed) / 1000L
                val snap = TrafficSnapshot(
                    downloadSpeedBps = dRx,
                    uploadSpeedBps = dTx,
                    sessionRxBytes = totalRx,
                    sessionTxBytes = totalTx,
                    sessionDurationSec = durationSec,
                    downloadHistory = dlHistory.toList(),
                    uploadHistory = ulHistory.toList()
                )
                VpnRuntimeState.updateTraffic(snap)
                if (showNotifications) {
                    notifications.update(VpnState.CONNECTED, profile.name, activeCoreType.displayName, snap)
                }
            }
        }
    }

    private fun registerNetworkWatcher(autoReconnect: Boolean) {
        unregisterNetworkWatcher()
        if (!autoReconnect) return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                LogManager.d("Network", "Underlying network available.")
            }

            override fun onLost(network: Network) {
                LogManager.w("Network", "Underlying network lost; monitoring for recovery.")
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching { cm.registerNetworkCallback(req, cb) }
        networkCallback = cb
    }

    private fun unregisterNetworkWatcher() {
        val cb = networkCallback ?: return
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(cb) }
        networkCallback = null
    }

    private suspend fun stopTunnel(userInitiated: Boolean) {
        VpnRuntimeState.updateStatus { it.copy(state = VpnState.DISCONNECTING) }
        LogManager.i("VPN", "Stopping VPN tunnel (userInitiated=$userInitiated)")
        teardownProcessesAndTun(saveSession = true)
        VpnRuntimeState.updateStatus {
            VpnStatusInfo(
                state = VpnState.DISCONNECTED,
                activeProfile = activeProfile,
                activeCore = activeCoreType,
                errorMessage = null
            )
        }
        VpnRuntimeState.resetTraffic()
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifications.cancel()
        NekoWidgetProvider.refreshAll(applicationContext)
        stopSelf()
    }

    private suspend fun teardownProcessesAndTun(saveSession: Boolean) {
        monitorJob?.cancel()
        monitorJob = null
        unregisterNetworkWatcher()

        val snap = VpnRuntimeState.traffic.value
        val prof = activeProfile
        if (saveSession && prof != null && sessionStartMillis > 0L) {
            runCatching {
                db.sessionHistoryDao().insert(
                    SessionHistoryEntity(
                        profileName = prof.name,
                        countryCode = prof.countryCode,
                        coreType = activeCoreType.name,
                        startedAt = sessionStartMillis,
                        endedAt = System.currentTimeMillis(),
                        rxBytes = snap.sessionRxBytes,
                        txBytes = snap.sessionTxBytes
                    )
                )
            }
        }
        sessionStartMillis = 0L

        runCatching { tun2SocksProcess?.destroy() }
        runCatching { tun2SocksProcess?.destroyForcibly() }
        tun2SocksProcess = null

        runCatching { coreProcess?.destroy() }
        runCatching { coreProcess?.destroyForcibly() }
        coreProcess = null

        runCatching { tunInterface?.close() }
        tunInterface = null
    }

    private fun failWith(message: String) {
        VpnRuntimeState.updateStatus {
            it.copy(state = VpnState.ERROR, errorMessage = message)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        notifications.cancel()
        NekoWidgetProvider.refreshAll(applicationContext)
        stopSelf()
    }

    private suspend fun waitForLocalPort(port: Int, timeoutMs: Long): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            if (coreProcess?.isAlive == false) return false
            val ok = runCatching {
                Socket().use { s -> s.connect(InetSocketAddress("127.0.0.1", port), 250) }
                true
            }.getOrDefault(false)
            if (ok) return true
            delay(150L)
        }
        return false
    }

    private fun resolveTunDnsIp(settings: AppSettings): String {
        val fallback = settings.fallbackDns.trim()
        return if (Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(fallback)) fallback else "1.1.1.1"
    }

    override fun onRevoke() {
        LogManager.w("VPN", "System revoked VPN permission.")
        serviceScope.launch { stopTunnel(userInitiated = false) }
        super.onRevoke()
    }

    override fun onDestroy() {
        runBlocking { teardownProcessesAndTun(saveSession = true) }
        serviceScope.cancel()
        super.onDestroy()
    }
}
