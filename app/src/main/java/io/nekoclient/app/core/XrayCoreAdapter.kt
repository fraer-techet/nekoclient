package io.nekoclient.app.core

import io.nekoclient.app.model.*
import kotlinx.serialization.json.*
import java.io.File

/**
 * Official Xray-core JSON configuration adapter.
 * Supports VLESS (+Reality/Vision), VMess, Trojan, Shadowsocks, SOCKS5, and WireGuard.
 * Explicitly omits Hysteria2 and TUIC from capabilities so UI reflects real engine support.
 */
class XrayCoreAdapter : CoreEngineAdapter {

    override val type: CoreType = CoreType.XRAY_CORE

    override val capabilities = CoreCapabilities(
        supportedProtocols = setOf(
            ProxyProtocol.VLESS,
            ProxyProtocol.VMESS,
            ProxyProtocol.TROJAN,
            ProxyProtocol.SHADOWSOCKS,
            ProxyProtocol.SOCKS5,
            ProxyProtocol.WIREGUARD
        ),
        supportsReality = true,
        supportsHysteria2 = false,
        supportsTuic = false,
        supportsWireGuard = true,
        supportsRuleRouting = true,
        supportsDoH = true,
        supportsDoT = false,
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
                put("loglevel", "info")
            }
            putJsonObject("dns") {
                putJsonArray("servers") {
                    val primary = when (settings.dnsProtocol) {
                        DnsProtocol.DOH -> if (settings.primaryDns.startsWith("https://")) settings.primaryDns else "https://1.1.1.1/dns-query"
                        else -> settings.fallbackDns.ifBlank { "1.1.1.1" }
                    }
                    add(primary)
                    add(settings.fallbackDns.ifBlank { "8.8.8.8" })
                }
                put("queryStrategy", if (settings.ipv6Enabled) "UseIP" else "UseIPv4")
            }
            putJsonArray("inbounds") {
                addJsonObject {
                    put("tag", "socks-in")
                    put("port", localSocksPort)
                    put("listen", "127.0.0.1")
                    put("protocol", "socks")
                    putJsonObject("settings") {
                        put("udp", true)
                        put("auth", "noauth")
                    }
                    putJsonObject("sniffing") {
                        put("enabled", true)
                        putJsonArray("destOverride") { add("http"); add("tls"); add("quic") }
                    }
                }
                addJsonObject {
                    put("tag", "http-in")
                    put("port", localHttpPort)
                    put("listen", "127.0.0.1")
                    put("protocol", "http")
                }
            }
            putJsonArray("outbounds") {
                when (settings.routingMode) {
                    RoutingMode.DIRECT -> {
                        addJsonObject { put("tag", "direct"); put("protocol", "freedom") }
                        add(buildProxyOutbound(profile))
                        addJsonObject { put("tag", "block"); put("protocol", "blackhole") }
                    }
                    RoutingMode.BLOCK -> {
                        addJsonObject { put("tag", "block"); put("protocol", "blackhole") }
                        add(buildProxyOutbound(profile))
                        addJsonObject { put("tag", "direct"); put("protocol", "freedom") }
                    }
                    else -> {
                        add(buildProxyOutbound(profile))
                        addJsonObject { put("tag", "direct"); put("protocol", "freedom") }
                        addJsonObject { put("tag", "block"); put("protocol", "blackhole") }
                    }
                }
            }
            putJsonObject("routing") {
                put("domainStrategy", "IPIfNonMatch")
                putJsonArray("rules") {
                    if (settings.bypassLan) {
                        addJsonObject {
                            put("type", "field")
                            putJsonArray("ip") {
                                add("10.0.0.0/8")
                                add("172.16.0.0/12")
                                add("192.168.0.0/16")
                                add("127.0.0.0/8")
                            }
                            put("outboundTag", "direct")
                        }
                    }
                    if (settings.routingMode == RoutingMode.RULE_BASED) {
                        rules.filter { it.enabled && it.value.isNotBlank() }.forEach { rule ->
                            addJsonObject {
                                put("type", "field")
                                when (rule.matchType) {
                                    RuleMatchType.DOMAIN_SUFFIX -> putJsonArray("domain") { add("domain:${rule.value.trim()}") }
                                    RuleMatchType.DOMAIN_KEYWORD -> putJsonArray("domain") { add("keyword:${rule.value.trim()}") }
                                    RuleMatchType.IP_CIDR -> putJsonArray("ip") { add(rule.value.trim()) }
                                }
                                put("outboundTag", when (rule.action) {
                                    RuleAction.PROXY -> "proxy"
                                    RuleAction.DIRECT -> "direct"
                                    RuleAction.BLOCK -> "block"
                                })
                            }
                        }
                    }
                }
            }
        }
        return Json { prettyPrint = true }.encodeToString(JsonObject.serializer(), root)
    }

    private fun buildProxyOutbound(p: ProxyProfile): JsonObject = buildJsonObject {
        put("tag", "proxy")
        when (p.protocol) {
            ProxyProtocol.VLESS -> {
                put("protocol", "vless")
                putJsonObject("settings") {
                    putJsonArray("vnext") {
                        addJsonObject {
                            put("address", p.address)
                            put("port", p.port)
                            putJsonArray("users") {
                                addJsonObject {
                                    put("id", p.uuidOrPassword)
                                    put("encryption", "none")
                                    if (p.flow.isNotBlank()) put("flow", p.flow)
                                }
                            }
                        }
                    }
                }
                put("streamSettings", buildStreamSettings(p))
            }
            ProxyProtocol.VMESS -> {
                put("protocol", "vmess")
                putJsonObject("settings") {
                    putJsonArray("vnext") {
                        addJsonObject {
                            put("address", p.address)
                            put("port", p.port)
                            putJsonArray("users") {
                                addJsonObject {
                                    put("id", p.uuidOrPassword)
                                    put("alterId", p.alterId)
                                    put("security", p.method.ifBlank { "auto" })
                                }
                            }
                        }
                    }
                }
                put("streamSettings", buildStreamSettings(p))
            }
            ProxyProtocol.TROJAN -> {
                put("protocol", "trojan")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", p.address)
                            put("port", p.port)
                            put("password", p.uuidOrPassword)
                        }
                    }
                }
                put("streamSettings", buildStreamSettings(p))
            }
            ProxyProtocol.SHADOWSOCKS -> {
                put("protocol", "shadowsocks")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", p.address)
                            put("port", p.port)
                            put("method", p.method.ifBlank { "aes-256-gcm" })
                            put("password", p.uuidOrPassword)
                        }
                    }
                }
            }
            ProxyProtocol.SOCKS5 -> {
                put("protocol", "socks")
                putJsonObject("settings") {
                    putJsonArray("servers") {
                        addJsonObject {
                            put("address", p.address)
                            put("port", p.port)
                            if (p.username.isNotBlank()) {
                                putJsonArray("users") {
                                    addJsonObject {
                                        put("user", p.username)
                                        put("pass", p.uuidOrPassword)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            ProxyProtocol.WIREGUARD -> {
                put("protocol", "wireguard")
                putJsonObject("settings") {
                    put("secretKey", p.wgPrivateKey)
                    putJsonArray("address") {
                        p.wgLocalAddress.split(",").filter { it.isNotBlank() }.forEach { add(it.trim()) }
                    }
                    putJsonArray("peers") {
                        addJsonObject {
                            put("publicKey", p.wgPeerPublicKey)
                            put("endpoint", "${p.address}:${p.port}")
                        }
                    }
                    put("mtu", p.wgMtu.coerceIn(1200, 1500))
                }
            }
            else -> throw UnsupportedOperationException("Xray-core does not support ${p.protocol.label}. Switch active core to sing-box.")
        }
    }

    private fun buildStreamSettings(p: ProxyProfile): JsonObject = buildJsonObject {
        val net = p.network.lowercase().ifBlank { "tcp" }
        put("network", net)
        put("security", p.security.ifBlank { "none" })
        if (p.security == "tls") {
            putJsonObject("tlsSettings") {
                put("serverName", p.sni.ifBlank { p.address })
                put("allowInsecure", p.allowInsecure)
                if (p.fingerprint.isNotBlank()) put("fingerprint", p.fingerprint)
                if (p.alpn.isNotBlank()) {
                    putJsonArray("alpn") { p.alpn.split(",").filter { it.isNotBlank() }.forEach { add(it.trim()) } }
                }
            }
        } else if (p.security == "reality") {
            putJsonObject("realitySettings") {
                put("serverName", p.sni.ifBlank { p.address })
                put("fingerprint", p.fingerprint.ifBlank { "chrome" })
                put("publicKey", p.realityPublicKey)
                put("shortId", p.realityShortId)
                put("spiderX", p.realitySpiderX.ifBlank { "/" })
            }
        }
        when (net) {
            "ws" -> putJsonObject("wsSettings") {
                put("path", p.path.ifBlank { "/" })
                if (p.host.isNotBlank()) putJsonObject("headers") { put("Host", p.host) }
            }
            "grpc" -> putJsonObject("grpcSettings") {
                put("serviceName", p.serviceName)
            }
            "httpupgrade" -> putJsonObject("httpupgradeSettings") {
                put("path", p.path.ifBlank { "/" })
                if (p.host.isNotBlank()) put("host", p.host)
            }
        }
    }
}
