package io.nekoclient.app.network

import android.os.SystemClock
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.PingStatus
import io.nekoclient.app.model.ProxyProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.util.concurrent.TimeUnit

data class LatencyResult(
    val profileId: String,
    val tcpPingMs: Int,
    val urlPingMs: Int,
    val status: PingStatus
)

object ServerLatencyTester {

    private const val TCP_TIMEOUT_MS = 3500
    private const val URL_TEST_ENDPOINT = "https://www.gstatic.com/generate_204"

    /**
     * Performs a real TCP handshake connect probe against host:port.
     * Never returns synthetic or randomized ping values.
     */
    suspend fun measureTcpLatency(profile: ProxyProfile): LatencyResult = withContext(Dispatchers.IO) {
        val start = SystemClock.elapsedRealtime()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(profile.address, profile.port), TCP_TIMEOUT_MS)
            }
            val elapsed = (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
            LatencyResult(profile.id, tcpPingMs = elapsed, urlPingMs = -1, status = PingStatus.REACHABLE)
        } catch (e: java.net.SocketTimeoutException) {
            LatencyResult(profile.id, tcpPingMs = -1, urlPingMs = -1, status = PingStatus.TIMEOUT)
        } catch (e: Exception) {
            LogManager.d("Ping", "TCP probe failed for ${profile.name}: ${e.javaClass.simpleName}")
            LatencyResult(profile.id, tcpPingMs = -1, urlPingMs = -1, status = PingStatus.ERROR)
        }
    }

    /**
     * Performs a real HTTP 204 latency probe through the currently active local SOCKS5/HTTP proxy.
     */
    suspend fun measureActiveProxyUrlLatency(localHttpPort: Int = 10809): Int = withContext(Dispatchers.IO) {
        val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", localHttpPort))
        val client = OkHttpClient.Builder()
            .proxy(proxy)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        val start = SystemClock.elapsedRealtime()
        runCatching {
            val req = Request.Builder().url(URL_TEST_ENDPOINT).get().build()
            client.newCall(req).execute().use { resp ->
                if (resp.code in 200..299) {
                    (SystemClock.elapsedRealtime() - start).toInt().coerceAtLeast(1)
                } else -1
            }
        }.getOrDefault(-1)
    }

    suspend fun testAllAsync(
        profiles: List<ProxyProfile>,
        concurrency: Int = 8,
        onSingleResult: suspend (LatencyResult) -> Unit
    ) = coroutineScope {
        val gate = Semaphore(concurrency)
        profiles.map { profile ->
            async(Dispatchers.IO) {
                gate.withPermit {
                    val res = measureTcpLatency(profile)
                    onSingleResult(res)
                }
            }
        }.awaitAll()
    }
}
