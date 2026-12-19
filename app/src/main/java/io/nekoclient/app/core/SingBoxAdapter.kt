package io.nekoclient.app.core

import io.nekoclient.app.model.*
import kotlinx.serialization.json.*
import java.io.File

/**
 * Official sing-box 1.10+ JSON configuration adapter.
 * Supports VLESS (including Reality/Vision), VMess, Trojan, Shadowsocks,
 * SOCKS5, Hysteria2, TUIC, and WireGuard.
 */
class SingBoxAdapter : CoreEngineAdapter {

    override val type: CoreType = CoreType.SING_BOX

    override val capabilities = CoreCapabilities(
        supportedProtocols = ProxyProtocol.entries.toSet(),
        supportsReality = true,
        supportsHysteria2 = true,
        supportsTuic = true,
        supportsWireGuard = true,
        supportsRuleRouting = true,
        supportsDoH = true,
        supportsDoT = true,
        supportsIpv6 = true
    )

    override fun buildCommand(binaryFile: File, configFile: File): List<String> =
        listOf(binaryFile.absolutePath, "run", "-c", configFile.absolutePath)

    override fun parseVersionCommand(binaryFile: File): List<String> =
        listOf(binaryFile.absolutePath, "version")

    override fun generateConfig(
        profile: ProxyProfile,
        settings: AppSettings,
        rules: List<RoutingRule>,
        localSocksPort: Int,
        localHttpPort: Int
    ): String {
        val root = buildJsonObject {
            putJsonObject("log") {
                put("level", "info")
                put("timestamp", false)
            }
            putJsonObject("dns") {
                putJsonArray("servers") {
                    addJsonObject {
                        put("tag", "dns-remote")
                        put("address", resolveDnsAddress(settings))
                        put("detour", if (settings.routingMode == RoutingMode.DIRECT) "direct" else "proxy")
                    }
                    addJsonObject {
                        put("tag", "dns-direct")
                        put("address", settings.fallbackDns.ifBlank { "8.8.8.8" })
                        put("detour", "direct")
                    }
                }
                put("strategy", if (settings.ipv6Enabled) "prefer_ipv4" else "ipv4_only")
            }
            putJsonArray("inbounds") {
                addJsonObject {
                    put("type", "socks")
                    put("tag", "socks-in")
                    put("listen", "127.0.0.1")
                    put("listen_port", localSocksPort)
                    put("sniff", true)
                }
                addJsonObject {
                    put("type", "http")
                    put("tag", "http-in")
                    put("listen", "127.0.0.1")
                    put("listen_port", localHttpPort)
                    put("sniff", true)
                }
            }
            putJsonArray("outbounds") {
                add(buildProxyOutbound(profile))
                addJsonObject {
                    put("type", "direct")
                    put("tag", "direct")
                }
                addJsonObject {
                    put("type", "block")
                    put("tag", "block")
                }
                addJsonObject {
                    put("type", "dns")
                    put("tag", "dns-out")
                }
            }
            putJsonObject("route") {
                putJsonArray("rules") {
                    addJsonObject {
                        put("protocol", "dns")
                        put("outbound", "dns-out")
                    }
                    if (settings.bypassLan) {
                        addJsonObject {
                            put("ip_is_private", true)
                            put("outbound", "direct")
                        }
                    }
                    if (settings.routingMode == RoutingMode.RULE_BASED) {
                        rules.filter { it.enabled && it.value.isNotBlank() }.forEach { rule ->
                            addJsonObject {
                                when (rule.matchType) {
                                    RuleMatchType.DOMAIN_SUFFIX -> putJsonArray("domain_suffix") { add(rule.value.trim()) }
                                    RuleMatchType.DOMAIN_KEYWORD -> putJsonArray("domain_keyword") { add(rule.value.trim()) }
                                    RuleMatchType.IP_CIDR -> putJsonArray("ip_cidr") { add(rule.value.trim()) }
                                }
                                put("outbound", when (rule.action) {
                                    RuleAction.PROXY -> "proxy"
                                    RuleAction.DIRECT -> "direct"
                                    RuleAction.BLOCK -> "block"
                                })
                            }
                        }
                    }
                }
                put("final", when (settings.routingMode) {
                    RoutingMode.GLOBAL, RoutingMode.RULE_BASED -> "proxy"
                    RoutingMode.DIRECT -> "direct"
                    RoutingMode.BLOCK -> "block"
                })
                put("auto_detect_interface", false)
            }
        }
        return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
    }

    private fun resolveDnsAddress(settings: AppSettings): String {
        val raw = settings.primaryDns.trim()
        return when (settings.dnsProtocol) {
            DnsProtocol.DOH -> if (raw.startsWith("https://")) raw else "https://1.1.1.1/dns-query"
            DnsProtocol.DOT -> if (raw.startsWith("tls://")) raw else "tls://1.1.1.1"
            DnsProtocol.UDP -> raw.removePrefix("https://").removePrefix("tls://").substringBefore("/").ifBlank { "1.1.1.1" }
        }
    }

    private fun buildProxyOutbound(p: ProxyProfile): JsonObject = buildJsonObject {
        put("tag", "proxy")
        when (p.protocol) {
            ProxyProtocol.VLESS -> {
                put("type", "vless")
                put("server", p.address)
                put("server_port", p.port)
                put("uuid", p.uuidOrPassword)
                if (p.flow.isNotBlank()) put("flow", p.flow)
                addTlsAndTransport(p)
            }
            ProxyProtocol.VMESS -> {
                put("type", "vmess")
                put("server", p.address)
                put("server_port", p.port)
                put("uuid", p.uuidOrPassword)
                put("alter_id", p.alterId)
                put("security", p.method.ifBlank { "auto" })
                addTlsAndTransport(p)
            }
            ProxyProtocol.TROJAN -> {
                put("type", "trojan")
                put("server", p.address)
                put("server_port", p.port)
                put("password", p.uuidOrPassword)
                addTlsAndTransport(p)
            }
            ProxyProtocol.SHADOWSOCKS -> {
                put("type", "shadowsocks")
                put("server", p.address)
                put("server_port", p.port)
                put("method", p.method.ifBlank { "aes-256-gcm" })
                put("password", p.uuidOrPassword)
            }
            ProxyProtocol.SOCKS5 -> {
                put("type", "socks")
                put("server", p.address)
                put("server_port", p.port)
                put("version", "5")
                if (p.username.isNotBlank()) {
                    put("username", p.username)
                    put("password", p.uuidOrPassword)
                }
            }
            ProxyProtocol.HYSTERIA2 -> {
                put("type", "hysteria2")
                put("server", p.address)
                put("server_port", p.port)
                put("password", p.uuidOrPassword)
                put("up_mbps", p.upMbps.coerceAtLeast(10))
                put("down_mbps", p.downMbps.coerceAtLeast(10))
                if (p.obfsType.isNotBlank()) {
                    putJsonObject("obfs") {
                        put("type", p.obfsType)
                        put("password", p.obfsPassword)
                    }
                }
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", p.sni.ifBlank { p.address })
                    put("insecure", p.allowInsecure)
                }
            }
            ProxyProtocol.TUIC -> {
                put("type", "tuic")
                put("server", p.address)
                put("server_port", p.port)
                put("uuid", p.username)
                put("password", p.uuidOrPassword)
                put("congestion_control", p.congestionControl.ifBlank { "bbr" })
                put("udp_relay_mode", p.udpRelayMode.ifBlank { "native" })
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", p.sni.ifBlank { p.address })
                    put("insecure", p.allowInsecure)
                    if (p.alpn.isNotBlank()) {
                        putJsonArray("alpn") { p.alpn.split(",").forEach { add(it.trim()) } }
                    }
                }
            }
            ProxyProtocol.WIREGUARD -> {
                put("type", "wireguard")
                put("server", p.address)
                put("server_port", p.port)
                put("private_key", p.wgPrivateKey)
                put("peer_public_key", p.wgPeerPublicKey)
                put("mtu", p.wgMtu.coerceIn(1200, 1500))
                putJsonArray("local_address") {
                    p.wgLocalAddress.split(",").filter { it.isNotBlank() }.forEach { add(it.trim()) }
                }
                if (p.wgReserved.isNotBlank()) {
                    val bytes = p.wgReserved.split(",").mapNotNull { it.trim().toIntOrNull() }
                    if (bytes.size == 3) putJsonArray("reserved") { bytes.forEach { add(it) } }
                }
            }
        }
    }

    private fun JsonObjectBuilder.addTlsAndTransport(p: ProxyProfile) {
        if (p.security == "tls" || p.security == "reality") {
            putJsonObject("tls") {
                put("enabled", true)
                put("server_name", p.sni.ifBlank { p.address })
                put("insecure", p.allowInsecure)
                if (p.alpn.isNotBlank()) {
                    putJsonArray("alpn") { p.alpn.split(",").filter { it.isNotBlank() }.forEach { add(it.trim()) } }
                }
                if (p.fingerprint.isNotBlank()) {
                    putJsonObject("utls") {
                        put("enabled", true)
                        put("fingerprint", p.fingerprint)
                    }
                }
                if (p.security == "reality") {
                    putJsonObject("reality") {
                        put("enabled", true)
                        put("public_key", p.realityPublicKey)
                        put("short_id", p.realityShortId)
                    }
                }
            }
        }
        when (p.network.lowercase()) {
            "ws" -> putJsonObject("transport") {
                put("type", "ws")
                put("path", p.path.ifBlank { "/" })
                if (p.host.isNotBlank()) {
                    putJsonObject("headers") { put("Host", p.host) }
                }
            }
            "grpc" -> putJsonObject("transport") {
                put("type", "grpc")
                put("service_name", p.serviceName)
            }
            "httpupgrade" -> putJsonObject("transport") {
                put("type", "httpupgrade")
                put("path", p.path.ifBlank { "/" })
                if (p.host.isNotBlank()) put("host", p.host)
            }
        }
    }
}
