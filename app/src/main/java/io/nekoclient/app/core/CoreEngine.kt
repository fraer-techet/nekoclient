package io.nekoclient.app.core

import android.content.Context
import android.os.Build
import io.nekoclient.app.logs.LogLevel
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class CoreCapabilities(
    val supportedProtocols: Set<ProxyProtocol>,
    val supportsReality: Boolean,
    val supportsHysteria2: Boolean,
    val supportsTuic: Boolean,
    val supportsWireGuard: Boolean,
    val supportsRuleRouting: Boolean,
    val supportsDoH: Boolean,
    val supportsDoT: Boolean,
    val supportsIpv6: Boolean
)

data class CoreBinaryStatus(
    val coreType: CoreType,
    val installed: Boolean,
    val binaryPath: String,
    val installedVersion: String,
    val deviceAbi: String,
    val tunBridgeInstalled: Boolean
)

data class CoreReleaseInfo(
    val coreType: CoreType,
    val latestTag: String,
    val htmlUrl: String,
    val publishedAt: String
)

interface CoreEngineAdapter {
    val type: CoreType
    val capabilities: CoreCapabilities

    fun supportsProfile(profile: ProxyProfile): Boolean =
        capabilities.supportedProtocols.contains(profile.protocol)

    fun generateConfig(
        profile: ProxyProfile,
        settings: AppSettings,
        rules: List<RoutingRule>,
        localSocksPort: Int,
        localHttpPort: Int
    ): String

    fun buildCommand(binaryFile: File, configFile: File): List<String>

    fun parseVersionCommand(binaryFile: File): List<String>
}

object CoreRegistry {
    private val adapters: Map<CoreType, CoreEngineAdapter> = mapOf(
        CoreType.SING_BOX to SingBoxAdapter(),
        CoreType.XRAY_CORE to XrayCoreAdapter()
    )

    fun get(type: CoreType): CoreEngineAdapter =
        adapters[type] ?: error("Unsupported core adapter: $type")

    fun all(): List<CoreEngineAdapter> = adapters.values.toList()
}

class CoreBinaryManager(private val context: Context) {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    fun getBinaryFile(type: CoreType): File =
        File(context.applicationInfo.nativeLibraryDir, type.binaryName)

    fun getTunBridgeBinary(): File =
        File(context.applicationInfo.nativeLibraryDir, "libtun2socks.so")

    suspend fun inspectStatus(type: CoreType): CoreBinaryStatus = withContext(Dispatchers.IO) {
        val bin = getBinaryFile(type)
        val tunBin = getTunBridgeBinary()
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        val exists = bin.exists() && bin.canExecute()
        val version = if (exists) queryVersion(type, bin) else "Not bundled"
        CoreBinaryStatus(
            coreType = type,
            installed = exists,
            binaryPath = bin.absolutePath,
            installedVersion = version,
            deviceAbi = abi,
            tunBridgeInstalled = tunBin.exists() && tunBin.canExecute()
        )
    }

    private fun queryVersion(type: CoreType, bin: File): String {
        return runCatching {
            val adapter = CoreRegistry.get(type)
            val proc = ProcessBuilder(adapter.parseVersionCommand(bin))
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readLines().firstOrNull().orEmpty()
            proc.waitFor(2, TimeUnit.SECONDS)
            proc.destroyForcibly()
            out.trim().ifBlank { "Installed" }
        }.getOrDefault("Installed")
    }

    /**
     * Checks official GitHub releases API for sing-box / Xray-core.
     * Never downloads or executes unverified third-party binaries automatically.
     */
    suspend fun checkLatestOfficialRelease(type: CoreType): Result<CoreReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.github.com/repos/${type.repo}/releases/latest"
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "nekoclient-android")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("GitHub API HTTP ${resp.code}")
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                CoreReleaseInfo(
                    coreType = type,
                    latestTag = root["tag_name"]?.jsonPrimitive?.content ?: "unknown",
                    htmlUrl = root["html_url"]?.jsonPrimitive?.content ?: "https://github.com/${type.repo}/releases",
                    publishedAt = root["published_at"]?.jsonPrimitive?.content?.substringBefore("T").orEmpty()
                )
            }
        }
    }

    fun startCoreProcess(
        type: CoreType,
        configFile: File,
        onLogLine: (LogLevel, String) -> Unit
    ): Process {
        val bin = getBinaryFile(type)
        require(bin.exists()) {
            "${type.displayName} native binary (${type.binaryName}) not found in ${bin.parent}. Build via GitHub Actions to bundle official cores."
        }
        val adapter = CoreRegistry.get(type)
        val cmd = adapter.buildCommand(bin, configFile)
        LogManager.i(type.displayName, "Launching core process: ${cmd.joinToString(" ")}")
        val process = ProcessBuilder(cmd)
            .directory(configFile.parentFile)
            .redirectErrorStream(true)
            .start()

        Thread {
            runCatching {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        val lvl = when {
                            line.contains("ERROR", true) || line.contains("FATAL", true) -> LogLevel.ERROR
                            line.contains("WARN", true) -> LogLevel.WARN
                            line.contains("DEBUG", true) -> LogLevel.DEBUG
                            else -> LogLevel.INFO
                        }
                        onLogLine(lvl, line)
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "neko-core-log-${type.name}"
            start()
        }
        return process
    }
}
