package io.nekoclient.app

import io.nekoclient.app.core.SingBoxAdapter
import io.nekoclient.app.core.XrayCoreAdapter
import io.nekoclient.app.logs.SecretSanitizer
import io.nekoclient.app.model.*
import org.junit.Assert.*
import org.junit.Test

class CoreConfigAndSanitizerTest {

    @Test
    fun secretSanitizerMasksSensitiveCredentials() {
        val raw = "Connecting vless://123e4567-e89b-12d3-a456-426614174000@example.com:443?pbk=MySecretPublicKey&sid=ab12cd34"
        val safe = SecretSanitizer.sanitize(raw)
        assertFalse(safe.contains("123e4567-e89b-12d3-a456-426614174000"))
        assertFalse(safe.contains("MySecretPublicKey"))
        assertFalse(safe.contains("ab12cd34"))
        assertTrue(safe.contains("[REDACTED]"))
    }

    @Test
    fun singBoxGeneratesValidRealityConfig() {
        val profile = ProxyProfile(
            id = "test-1",
            name = "DE Frankfurt",
            protocol = ProxyProtocol.VLESS,
            address = "de.example.com",
            port = 443,
            uuidOrPassword = "123e4567-e89b-12d3-a456-426614174000",
            security = "reality",
            sni = "www.microsoft.com",
            realityPublicKey = "pubKey123",
            realityShortId = "abcd",
            flow = "xtls-rprx-vision"
        )
        val json = SingBoxAdapter().generateConfig(
            profile = profile,
            settings = AppSettings(),
            rules = listOf(RoutingRule("r1", RuleMatchType.DOMAIN_SUFFIX, "local.lan", RuleAction.DIRECT)),
            localSocksPort = 10808,
            localHttpPort = 10809
        )
        assertTrue(json.contains("\"type\": \"vless\""))
        assertTrue(json.contains("\"reality\""))
        assertTrue(json.contains("\"local.lan\""))
    }

    @Test
    fun xrayAdapterDeclaresAccurateCapabilities() {
        val xray = XrayCoreAdapter()
        assertTrue(xray.capabilities.supportedProtocols.contains(ProxyProtocol.VLESS))
        assertFalse(xray.capabilities.supportsHysteria2)
        assertFalse(xray.capabilities.supportsTuic)
    }
}
