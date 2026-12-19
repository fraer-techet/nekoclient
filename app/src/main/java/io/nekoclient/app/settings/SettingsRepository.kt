package io.nekoclient.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import io.nekoclient.app.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.nekoDataStore: DataStore<Preferences> by preferencesDataStore(name = "nekoclient_settings")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    private object Keys {
        val DESIGN_SYSTEM = stringPreferencesKey("design_system")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val EFFECT_INTENSITY = stringPreferencesKey("effect_intensity")
        val ANIMATIONS = booleanPreferencesKey("animations")
        val SEASONAL_WINTER = booleanPreferencesKey("seasonal_winter")
        val SNOW_INTENSITY = stringPreferencesKey("snow_intensity")
        val ACTIVE_CORE = stringPreferencesKey("active_core")
        val SELECTED_PROFILE = stringPreferencesKey("selected_profile")
        val ROUTING_MODE = stringPreferencesKey("routing_mode")
        val APP_PROXY_MODE = stringPreferencesKey("app_proxy_mode")
        val SELECTED_APPS = stringSetPreferencesKey("selected_apps")
        val DNS_PROTOCOL = stringPreferencesKey("dns_protocol")
        val PRIMARY_DNS = stringPreferencesKey("primary_dns")
        val FALLBACK_DNS = stringPreferencesKey("fallback_dns")
        val IPV6 = booleanPreferencesKey("ipv6")
        val TUN_MTU = intPreferencesKey("tun_mtu")
        val BYPASS_LAN = booleanPreferencesKey("bypass_lan")
        val AUTO_LAUNCH = booleanPreferencesKey("auto_launch")
        val AUTO_BOOT = booleanPreferencesKey("auto_boot")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val LANGUAGE = stringPreferencesKey("language")
        val NOTIFICATIONS = booleanPreferencesKey("notifications")
    }

    val settingsFlow: Flow<AppSettings> = context.nekoDataStore.data
        .catch { e ->
            if (e is IOException) emit(emptyPreferences()) else throw e
        }
        .map { p ->
            AppSettings(
                designSystem = p[Keys.DESIGN_SYSTEM]?.let { runCatching { DesignSystem.valueOf(it) }.getOrNull() }
                    ?: DesignSystem.LIQUID_GLASS,
                themeMode = p[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.DARK,
                dynamicColorEnabled = p[Keys.DYNAMIC_COLOR] ?: false,
                effectIntensity = p[Keys.EFFECT_INTENSITY]?.let { runCatching { EffectIntensity.valueOf(it) }.getOrNull() }
                    ?: EffectIntensity.HIGH,
                animationsEnabled = p[Keys.ANIMATIONS] ?: true,
                seasonalWinterEnabled = p[Keys.SEASONAL_WINTER] ?: true,
                snowIntensity = p[Keys.SNOW_INTENSITY]?.let { runCatching { SnowIntensity.valueOf(it) }.getOrNull() }
                    ?: SnowIntensity.NORMAL,
                activeCore = p[Keys.ACTIVE_CORE]?.let { runCatching { CoreType.valueOf(it) }.getOrNull() }
                    ?: CoreType.SING_BOX,
                selectedProfileId = p[Keys.SELECTED_PROFILE]?.takeIf { it.isNotBlank() },
                routingMode = p[Keys.ROUTING_MODE]?.let { runCatching { RoutingMode.valueOf(it) }.getOrNull() }
                    ?: RoutingMode.RULE_BASED,
                appProxyMode = p[Keys.APP_PROXY_MODE]?.let { runCatching { AppProxyMode.valueOf(it) }.getOrNull() }
                    ?: AppProxyMode.ALL_APPS,
                selectedAppPackages = p[Keys.SELECTED_APPS] ?: emptySet(),
                dnsProtocol = p[Keys.DNS_PROTOCOL]?.let { runCatching { DnsProtocol.valueOf(it) }.getOrNull() }
                    ?: DnsProtocol.DOH,
                primaryDns = p[Keys.PRIMARY_DNS] ?: "https://1.1.1.1/dns-query",
                fallbackDns = p[Keys.FALLBACK_DNS] ?: "8.8.8.8",
                ipv6Enabled = p[Keys.IPV6] ?: false,
                tunMtu = p[Keys.TUN_MTU] ?: 1500,
                bypassLan = p[Keys.BYPASS_LAN] ?: true,
                autoConnectOnLaunch = p[Keys.AUTO_LAUNCH] ?: false,
                autoConnectOnBoot = p[Keys.AUTO_BOOT] ?: false,
                autoReconnect = p[Keys.AUTO_RECONNECT] ?: true,
                language = p[Keys.LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
                    ?: AppLanguage.SYSTEM,
                notificationsEnabled = p[Keys.NOTIFICATIONS] ?: true
            )
        }

    suspend fun current(): AppSettings = settingsFlow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(current())
        writeSettings(next)
    }

    suspend fun writeSettings(s: AppSettings) {
        context.nekoDataStore.edit { p ->
            p[Keys.DESIGN_SYSTEM] = s.designSystem.name
            p[Keys.THEME_MODE] = s.themeMode.name
            p[Keys.DYNAMIC_COLOR] = s.dynamicColorEnabled
            p[Keys.EFFECT_INTENSITY] = s.effectIntensity.name
            p[Keys.ANIMATIONS] = s.animationsEnabled
            p[Keys.SEASONAL_WINTER] = s.seasonalWinterEnabled
            p[Keys.SNOW_INTENSITY] = s.snowIntensity.name
            p[Keys.ACTIVE_CORE] = s.activeCore.name
            p[Keys.SELECTED_PROFILE] = s.selectedProfileId ?: ""
            p[Keys.ROUTING_MODE] = s.routingMode.name
            p[Keys.APP_PROXY_MODE] = s.appProxyMode.name
            p[Keys.SELECTED_APPS] = s.selectedAppPackages
            p[Keys.DNS_PROTOCOL] = s.dnsProtocol.name
            p[Keys.PRIMARY_DNS] = s.primaryDns
            p[Keys.FALLBACK_DNS] = s.fallbackDns
            p[Keys.IPV6] = s.ipv6Enabled
            p[Keys.TUN_MTU] = s.tunMtu
            p[Keys.BYPASS_LAN] = s.bypassLan
            p[Keys.AUTO_LAUNCH] = s.autoConnectOnLaunch
            p[Keys.AUTO_BOOT] = s.autoConnectOnBoot
            p[Keys.AUTO_RECONNECT] = s.autoReconnect
            p[Keys.LANGUAGE] = s.language.name
            p[Keys.NOTIFICATIONS] = s.notificationsEnabled
        }
    }

    suspend fun resetToDefaults() {
        writeSettings(AppSettings())
    }

    suspend fun exportSettingsJson(): String = json.encodeToString(current())

    suspend fun importSettingsJson(raw: String): Result<Unit> = runCatching {
        val parsed = json.decodeFromString<AppSettings>(raw)
        writeSettings(parsed)
    }
}
