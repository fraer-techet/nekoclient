package io.nekoclient.app.config

import android.util.Base64
import io.nekoclient.app.model.ProxyProfile
import io.nekoclient.app.model.ProxyProtocol
import io.nekoclient.app.utils.Formatters
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID

object UriParser {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseBulk(rawText: String, folder: String = "Default", subscriptionId: String? = null): List<ProxyProfile> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Try JSON array of ProxyProfile first (nekoclient backup format)
        if (trimmed.startsWith("[")) {
            runCatching {
                return json.decodeFromString<List<ProxyProfile>>(trimmed).map {
                    it.copy(
                        id = if (it.id.isBlank()) UUID.randomUUID().toString() else it.id,
                        folder = folder.ifBlank { it.folder },
                        subscriptionId = subscriptionId ?: it.subscriptionId
                    )
                }
            }
        }

        val content = if (!trimmed.contains("://")) {
            decodeBase64Safe(trimmed) ?: trimmed
        } else {
            trimmed
        }

        return content.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && it.contains("://") }
            .mapNotNull { line -> parseSingle(line, folder, subscriptionId) }
    }

    fun parseSingle(uriString: String, folder: String = "Default", subscriptionId: String? = null): ProxyProfile? {
        val line = uriString.trim()
        val lower = line.lowercase()
        return runCatching {
            when {
                lower.startsWith("vless://") -> parseVless(line, folder, subscriptionId)
                lower.startsWith("vmess://") -> parseVmess(line, folder, subscriptionId)
                lower.startsWith("trojan://") -> parseTrojan(line, folder, subscriptionId)
                lower.startsWith("ss://") -> parseShadowsocks(line, folder, subscriptionId)
                lower.startsWith("socks://") || lower.startsWith("socks5://") -> parseSocks5(line, folder, subscriptionId)
                lower.startsWith("hysteria2://") || lower.startsWith("hy2://") -> parseHysteria2(line, folder, subscriptionId)
                lower.startsWith("tuic://") -> parseTuic(line, folder, subscriptionId)
                lower.startsWith("wireguard://") || lower.startsWith("wg://") -> parseWireGuard(line, folder, subscriptionId)
                else -> null
            }
        }.getOrNull()
    }

    private fun parseVless(raw: String, folder: String, subId: String?): ProxyProfile? {
        val uri = URI(raw)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val uuid = uri.userInfo?.substringBefore(":") ?: return null
        val params = parseQuery(uri.rawQuery)
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.VLESS,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            uuidOrPassword = uuid,
            flow = params["flow"].orEmpty(),
            network = params["type"] ?: "tcp",
            path = params["path"].orEmpty(),
            host = params["host"].orEmpty(),
            serviceName = params["serviceName"].orEmpty(),
            security = params["security"] ?: "none",
            sni = params["sni"].orEmpty(),
            fingerprint = params["fp"] ?: "chrome",
            alpn = params["alpn"].orEmpty(),
            allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1",
            realityPublicKey = params["pbk"].orEmpty(),
            realityShortId = params["sid"].orEmpty(),
            realitySpiderX = params["spx"].orEmpty(),
            rawUri = raw
        )
    }

    private fun parseVmess(raw: String, folder: String, subId: String?): ProxyProfile? {
        val body = raw.removePrefix("vmess://").removePrefix("VMESS://").trim()
        val decoded = decodeBase64Safe(body) ?: return null
        val obj = json.parseToJsonElement(decoded) as? JsonObject ?: return null

        val host = obj["add"]?.jsonPrimitive?.contentOrNull ?: return null
        val port = obj["port"]?.jsonPrimitive?.intOrNull
            ?: obj["port"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: return null
        val uuid = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val remark = obj["ps"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "$host:$port"
        val tlsVal = obj["tls"]?.jsonPrimitive?.contentOrNull.orEmpty()

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.VMESS,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            uuidOrPassword = uuid,
            alterId = obj["aid"]?.jsonPrimitive?.intOrNull ?: 0,
            method = obj["scy"]?.jsonPrimitive?.contentOrNull ?: "auto",
            network = obj["net"]?.jsonPrimitive?.contentOrNull ?: "tcp",
            path = obj["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            host = obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            security = if (tlsVal.equals("tls", true)) "tls" else "none",
            sni = obj["sni"]?.jsonPrimitive?.contentOrNull ?: obj["host"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            fingerprint = obj["fp"]?.jsonPrimitive?.contentOrNull ?: "chrome",
            alpn = obj["alpn"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            rawUri = raw
        )
    }

    private fun parseTrojan(raw: String, folder: String, subId: String?): ProxyProfile? {
        val uri = URI(raw)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val password = uri.userInfo ?: return null
        val params = parseQuery(uri.rawQuery)
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.TROJAN,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            uuidOrPassword = URLDecoder.decode(password, "UTF-8"),
            network = params["type"] ?: "tcp",
            path = params["path"].orEmpty(),
            host = params["host"].orEmpty(),
            serviceName = params["serviceName"].orEmpty(),
            security = params["security"] ?: "tls",
            sni = params["sni"] ?: host,
            fingerprint = params["fp"] ?: "chrome",
            alpn = params["alpn"].orEmpty(),
            allowInsecure = params["allowInsecure"] == "1" || params["insecure"] == "1",
            rawUri = raw
        )
    }

    private fun parseShadowsocks(raw: String, folder: String, subId: String?): ProxyProfile? {
        val withoutScheme = raw.substringAfter("://")
        val fragment = withoutScheme.substringAfter("#", "")
        val mainPart = withoutScheme.substringBefore("#").substringBefore("?")
        val remark = decodeFragment(fragment)

        val method: String
        val password: String
        val host: String
        val port: Int

        if (mainPart.contains("@")) {
            val userInfoRaw = mainPart.substringBefore("@")
            val hostPort = mainPart.substringAfter("@")
            val decodedUser = if (userInfoRaw.contains(":")) userInfoRaw else (decodeBase64Safe(userInfoRaw) ?: userInfoRaw)
            method = decodedUser.substringBefore(":")
            password = decodedUser.substringAfter(":")
            host = hostPort.substringBeforeLast(":").trim('[', ']')
            port = hostPort.substringAfterLast(":").toIntOrNull() ?: return null
        } else {
            val decoded = decodeBase64Safe(mainPart) ?: return null
            val userPart = decoded.substringBeforeLast("@")
            val hostPort = decoded.substringAfterLast("@")
            method = userPart.substringBefore(":")
            password = userPart.substringAfter(":")
            host = hostPort.substringBeforeLast(":").trim('[', ']')
            port = hostPort.substringAfterLast(":").toIntOrNull() ?: return null
        }

        val finalName = remark.ifBlank { "$host:$port" }
        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = finalName,
            protocol = ProxyProtocol.SHADOWSOCKS,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(finalName),
            folder = folder,
            subscriptionId = subId,
            method = method,
            uuidOrPassword = password,
            rawUri = raw
        )
    }

    private fun parseSocks5(raw: String, folder: String, subId: String?): ProxyProfile? {
        val normalized = if (raw.startsWith("socks://", true)) "socks5://" + raw.substring(8) else raw
        val uri = URI(normalized)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 1080
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }
        val userInfo = uri.userInfo.orEmpty()
        val username = userInfo.substringBefore(":", "")
        val password = userInfo.substringAfter(":", "")

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.SOCKS5,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            username = username,
            uuidOrPassword = password,
            rawUri = raw
        )
    }

    private fun parseHysteria2(raw: String, folder: String, subId: String?): ProxyProfile? {
        val normalized = raw.replaceFirst(Regex("^hy2://", RegexOption.IGNORE_CASE), "hysteria2://")
        val uri = URI(normalized)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val auth = uri.userInfo?.let { URLDecoder.decode(it, "UTF-8") }.orEmpty()
        val params = parseQuery(uri.rawQuery)
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.HYSTERIA2,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            uuidOrPassword = auth,
            security = "tls",
            sni = params["sni"] ?: host,
            allowInsecure = params["insecure"] == "1" || params["insecure"] == "true",
            obfsType = params["obfs"].orEmpty(),
            obfsPassword = params["obfs-password"].orEmpty(),
            upMbps = params["upmbps"]?.toIntOrNull() ?: 50,
            downMbps = params["downmbps"]?.toIntOrNull() ?: 100,
            rawUri = raw
        )
    }

    private fun parseTuic(raw: String, folder: String, subId: String?): ProxyProfile? {
        val uri = URI(raw)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 443
        val userInfo = uri.userInfo.orEmpty()
        val uuid = userInfo.substringBefore(":")
        val password = userInfo.substringAfter(":", "")
        val params = parseQuery(uri.rawQuery)
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.TUIC,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            username = uuid,
            uuidOrPassword = password,
            security = "tls",
            sni = params["sni"] ?: host,
            alpn = params["alpn"] ?: "h3",
            congestionControl = params["congestion_control"] ?: "bbr",
            udpRelayMode = params["udp_relay_mode"] ?: "native",
            allowInsecure = params["allow_insecure"] == "1" || params["insecure"] == "1",
            rawUri = raw
        )
    }

    private fun parseWireGuard(raw: String, folder: String, subId: String?): ProxyProfile? {
        val normalized = raw.replaceFirst(Regex("^wg://", RegexOption.IGNORE_CASE), "wireguard://")
        val uri = URI(normalized)
        val host = uri.host ?: return null
        val port = if (uri.port > 0) uri.port else 51820
        val privKey = uri.userInfo?.let { URLDecoder.decode(it, "UTF-8") }.orEmpty()
        val params = parseQuery(uri.rawQuery)
        val remark = decodeFragment(uri.rawFragment).ifBlank { "$host:$port" }

        return ProxyProfile(
            id = UUID.randomUUID().toString(),
            name = remark,
            protocol = ProxyProtocol.WIREGUARD,
            address = host,
            port = port,
            countryCode = Formatters.inferCountryCode(remark),
            folder = folder,
            subscriptionId = subId,
            wgPrivateKey = privKey,
            wgPeerPublicKey = params["publickey"] ?: params["public_key"].orEmpty(),
            wgLocalAddress = params["address"] ?: "172.16.0.2/32",
            wgReserved = params["reserved"].orEmpty(),
            wgMtu = params["mtu"]?.toIntOrNull() ?: 1280,
            rawUri = raw
        )
    }

    fun toUri(p: ProxyProfile): String {
        val encodedName = URLEncoder.encode(p.name, "UTF-8").replace("+", "%20")
        return when (p.protocol) {
            ProxyProtocol.VLESS -> buildString {
                append("vless://${p.uuidOrPassword}@${p.address}:${p.port}?encryption=none")
                append("&type=${p.network}")
                append("&security=${p.security}")
                if (p.sni.isNotBlank()) append("&sni=${URLEncoder.encode(p.sni, "UTF-8")}")
                if (p.fingerprint.isNotBlank()) append("&fp=${p.fingerprint}")
                if (p.flow.isNotBlank()) append("&flow=${p.flow}")
                if (p.path.isNotBlank()) append("&path=${URLEncoder.encode(p.path, "UTF-8")}")
                if (p.host.isNotBlank()) append("&host=${URLEncoder.encode(p.host, "UTF-8")}")
                if (p.serviceName.isNotBlank()) append("&serviceName=${URLEncoder.encode(p.serviceName, "UTF-8")}")
                if (p.realityPublicKey.isNotBlank()) append("&pbk=${p.realityPublicKey}")
                if (p.realityShortId.isNotBlank()) append("&sid=${p.realityShortId}")
                if (p.realitySpiderX.isNotBlank()) append("&spx=${URLEncoder.encode(p.realitySpiderX, "UTF-8")}")
                if (p.allowInsecure) append("&allowInsecure=1")
                append("#$encodedName")
            }
            ProxyProtocol.VMESS -> {
                val payload = """{"v":"2","ps":"${p.name}","add":"${p.address}","port":"${p.port}","id":"${p.uuidOrPassword}","aid":"${p.alterId}","scy":"${p.method}","net":"${p.network}","type":"none","host":"${p.host}","path":"${p.path}","tls":"${if (p.security == "tls") "tls" else ""}","sni":"${p.sni}","fp":"${p.fingerprint}"}"""
                "vmess://" + Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            }
            ProxyProtocol.TROJAN -> buildString {
                append("trojan://${URLEncoder.encode(p.uuidOrPassword, "UTF-8")}@${p.address}:${p.port}")
                append("?security=${p.security}&type=${p.network}")
                if (p.sni.isNotBlank()) append("&sni=${URLEncoder.encode(p.sni, "UTF-8")}")
                if (p.allowInsecure) append("&allowInsecure=1")
                append("#$encodedName")
            }
            ProxyProtocol.SHADOWSOCKS -> {
                val creds = Base64.encodeToString("${p.method}:${p.uuidOrPassword}".toByteArray(), Base64.NO_WRAP or Base64.URL_SAFE)
                "ss://$creds@${p.address}:${p.port}#$encodedName"
            }
            ProxyProtocol.SOCKS5 -> {
                val auth = if (p.username.isNotBlank()) "${p.username}:${p.uuidOrPassword}@" else ""
                "socks5://$auth${p.address}:${p.port}#$encodedName"
            }
            ProxyProtocol.HYSTERIA2 -> buildString {
                append("hysteria2://${URLEncoder.encode(p.uuidOrPassword, "UTF-8")}@${p.address}:${p.port}")
                append("?sni=${URLEncoder.encode(p.sni.ifBlank { p.address }, "UTF-8")}")
                if (p.obfsType.isNotBlank()) append("&obfs=${p.obfsType}&obfs-password=${URLEncoder.encode(p.obfsPassword, "UTF-8")}")
                if (p.allowInsecure) append("&insecure=1")
                append("#$encodedName")
            }
            ProxyProtocol.TUIC -> {
                "tuic://${p.username}:${p.uuidOrPassword}@${p.address}:${p.port}?sni=${p.sni.ifBlank { p.address }}&congestion_control=${p.congestionControl}&udp_relay_mode=${p.udpRelayMode}#$encodedName"
            }
            ProxyProtocol.WIREGUARD -> {
                "wireguard://${URLEncoder.encode(p.wgPrivateKey, "UTF-8")}@${p.address}:${p.port}?publickey=${URLEncoder.encode(p.wgPeerPublicKey, "UTF-8")}&address=${URLEncoder.encode(p.wgLocalAddress, "UTF-8")}&mtu=${p.wgMtu}#$encodedName"
            }
        }
    }

    fun exportProfilesJson(profiles: List<ProxyProfile>): String =
        Json { prettyPrint = true; encodeDefaults = true }.encodeToString(profiles)

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else {
                val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
                k to v
            }
        }.toMap()
    }

    private fun decodeFragment(frag: String?): String {
        if (frag.isNullOrBlank()) return ""
        return runCatching { URLDecoder.decode(frag, "UTF-8") }.getOrDefault(frag)
    }

    private fun decodeBase64Safe(input: String): String? {
        val cleaned = input.replace("\\s".toRegex(), "")
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return runCatching {
            String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
        }.recoverCatching {
            String(Base64.decode(padded, Base64.URL_SAFE), Charsets.UTF_8)
        }.getOrNull()
    }
}
