package io.nekoclient.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class DesignSystem {
    MATERIAL_YOU,
    LIQUID_GLASS
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

@Serializable
enum class SnowIntensity {
    OFF,
    MINIMAL,
    NORMAL,
    HEAVY
}

@Serializable
enum class EffectIntensity {
    LOW,
    MEDIUM,
    HIGH
}

@Serializable
enum class CoreType(val displayName: String, val binaryName: String, val license: String, val repo: String) {
    SING_BOX("sing-box", "libsingbox.so", "GPL-3.0", "SagerNet/sing-box"),
    XRAY_CORE("Xray-core", "libxray.so", "MPL-2.0", "XTLS/Xray-core")
}

@Serializable
enum class ProxyProtocol(val label: String, val scheme: String) {
    VLESS("VLESS", "vless"),
    VMESS("VMess", "vmess"),
    TROJAN("Trojan", "trojan"),
    SHADOWSOCKS("Shadowsocks", "ss"),
    SOCKS5("SOCKS5", "socks5"),
    HYSTERIA2("Hysteria2", "hysteria2"),
    TUIC("TUIC", "tuic"),
    WIREGUARD("WireGuard", "wireguard")
}

@Serializable
enum class RoutingMode(val labelEn: String, val labelRu: String) {
    GLOBAL("Global", "Глобальный"),
    RULE_BASED("Rule-Based", "По правилам"),
    DIRECT("Direct", "Напрямую"),
    BLOCK("Block", "Блокировка")
}

@Serializable
enum class AppProxyMode {
    ALL_APPS,
    INCLUDE_ONLY,
    EXCLUDE_LIST
}

@Serializable
enum class RuleMatchType {
    DOMAIN_SUFFIX,
    DOMAIN_KEYWORD,
    IP_CIDR
}

@Serializable
enum class RuleAction {
    PROXY,
    DIRECT,
    BLOCK
}

@Serializable
enum class DnsProtocol(val label: String) {
    DOH("DNS over HTTPS (DoH)"),
    DOT("DNS over TLS (DoT)"),
    UDP("Standard UDP")
}

@Serializable
enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR
}

@Serializable
enum class PingStatus {
    UNTESTED,
    TESTING,
    REACHABLE,
    TIMEOUT,
    ERROR
}

@Serializable
enum class AppLanguage(val code: String, val label: String) {
    SYSTEM("system", "System"),
    RU("ru", "Русский"),
    EN("en", "English")
}

@Serializable
enum class SortOption {
    MANUAL,
    NAME,
    LATENCY,
    PROTOCOL
}

@Serializable
data class ProxyProfile(
    val id: String,
    val name: String,
    val protocol: ProxyProtocol,
    val address: String,
    val port: Int,
    val countryCode: String = "UN",
    val folder: String = "Default",
    val subscriptionId: String? = null,
    val isFavorite: Boolean = false,
    val sortOrder: Int = 0,
    val uuidOrPassword: String = "",
    val username: String = "",
    val method: String = "aes-256-gcm",
    val flow: String = "",
    val alterId: Int = 0,
    val network: String = "tcp",
    val path: String = "",
    val host: String = "",
    val serviceName: String = "",
    val security: String = "none",
    val sni: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val allowInsecure: Boolean = false,
    val realityPublicKey: String = "",
    val realityShortId: String = "",
    val realitySpiderX: String = "",
    val obfsType: String = "",
    val obfsPassword: String = "",
    val upMbps: Int = 50,
    val downMbps: Int = 100,
    val congestionControl: String = "bbr",
    val udpRelayMode: String = "native",
    val wgPrivateKey: String = "",
    val wgPeerPublicKey: String = "",
    val wgLocalAddress: String = "172.16.0.2/32",
    val wgReserved: String = "",
    val wgMtu: Int = 1280,
    val tcpPingMs: Int = -1,
    val urlPingMs: Int = -1,
    val pingStatus: PingStatus = PingStatus.UNTESTED,
    val lastTestedAt: Long = 0L,
    val rawUri: String = ""
)

@Serializable
data class SubscriptionGroup(
    val id: String,
    val name: String,
    val url: String,
    val lastUpdated: Long = 0L,
    val autoUpdateEnabled: Boolean = true,
    val updateIntervalHours: Int = 12,
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val expireTimestamp: Long = 0L
)

@Serializable
data class RoutingRule(
    val id: String,
    val matchType: RuleMatchType,
    val value: String,
    val action: RuleAction,
    val enabled: Boolean = true
)

@Serializable
data class SessionRecord(
    val id: Long = 0,
    val profileName: String,
    val countryCode: String,
    val coreType: CoreType,
    val startedAt: Long,
    val endedAt: Long,
    val rxBytes: Long,
    val txBytes: Long
)

data class TrafficSnapshot(
    val downloadSpeedBps: Long = 0L,
    val uploadSpeedBps: Long = 0L,
    val sessionRxBytes: Long = 0L,
    val sessionTxBytes: Long = 0L,
    val sessionDurationSec: Long = 0L,
    val downloadHistory: List<Long> = emptyList(),
    val uploadHistory: List<Long> = emptyList()
)

@Serializable
data class AppSettings(
    val designSystem: DesignSystem = DesignSystem.LIQUID_GLASS,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColorEnabled: Boolean = false,
    val effectIntensity: EffectIntensity = EffectIntensity.HIGH,
    val animationsEnabled: Boolean = true,
    val seasonalWinterEnabled: Boolean = true,
    val snowIntensity: SnowIntensity = SnowIntensity.NORMAL,
    val activeCore: CoreType = CoreType.SING_BOX,
    val selectedProfileId: String? = null,
    val routingMode: RoutingMode = RoutingMode.RULE_BASED,
    val appProxyMode: AppProxyMode = AppProxyMode.ALL_APPS,
    val selectedAppPackages: Set<String> = emptySet(),
    val dnsProtocol: DnsProtocol = DnsProtocol.DOH,
    val primaryDns: String = "https://1.1.1.1/dns-query",
    val fallbackDns: String = "8.8.8.8",
    val ipv6Enabled: Boolean = false,
    val tunMtu: Int = 1500,
    val bypassLan: Boolean = true,
    val autoConnectOnLaunch: Boolean = false,
    val autoConnectOnBoot: Boolean = false,
    val autoReconnect: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val notificationsEnabled: Boolean = true
)
