package io.nekoclient.app.subscription

import android.content.Context
import android.util.Base64
import androidx.work.*
import io.nekoclient.app.config.UriParser
import io.nekoclient.app.logs.LogManager
import io.nekoclient.app.model.SubscriptionGroup
import io.nekoclient.app.storage.NekoDatabase
import io.nekoclient.app.storage.toDomain
import io.nekoclient.app.storage.toEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

class SubscriptionManager(
    private val context: Context,
    private val db: NekoDatabase
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun addOrUpdateSubscription(url: String, customName: String? = null, existingId: String? = null): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanUrl = url.trim()
                require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                    "Subscription URL must start with http:// or https://"
                }
                LogManager.i("Subscription", "Fetching subscription from ${cleanUrl.substringBefore("?")}")

                val req = Request.Builder()
                    .url(cleanUrl)
                    .header("User-Agent", "nekoclient/1.0 (Android; sing-box)")
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
                    }
                    val body = resp.body?.string().orEmpty()
                    val headerTitle = resp.header("profile-title")?.let { rawTitle ->
                        if (rawTitle.startsWith("base64:", true)) {
                            runCatching {
                                String(Base64.decode(rawTitle.removePrefix("base64:"), Base64.DEFAULT), Charsets.UTF_8)
                            }.getOrDefault(rawTitle)
                        } else rawTitle
                    }
                    val subName = customName?.takeIf { it.isNotBlank() }
                        ?: headerTitle?.takeIf { it.isNotBlank() }
                        ?: cleanUrl.substringAfter("://").substringBefore("/")

                    val userInfo = parseUserInfoHeader(resp.header("subscription-userinfo"))
                    val intervalHours = resp.header("profile-update-interval")?.toIntOrNull()?.coerceIn(1, 168) ?: 12

                    val subId = existingId ?: UUID.randomUUID().toString()
                    val parsedProfiles = UriParser.parseBulk(body, folder = subName, subscriptionId = subId)
                    if (parsedProfiles.isEmpty()) {
                        throw IllegalArgumentException("No supported proxy nodes found in subscription response.")
                    }

                    val group = SubscriptionGroup(
                        id = subId,
                        name = subName,
                        url = cleanUrl,
                        lastUpdated = System.currentTimeMillis(),
                        autoUpdateEnabled = true,
                        updateIntervalHours = intervalHours,
                        uploadBytes = userInfo.upload,
                        downloadBytes = userInfo.download,
                        totalBytes = userInfo.total,
                        expireTimestamp = userInfo.expire
                    )

                    db.subscriptionDao().upsert(group.toEntity())
                    db.profileDao().deleteBySubscriptionId(subId)
                    db.profileDao().upsertAll(parsedProfiles.mapIndexed { idx, p ->
                        p.copy(sortOrder = idx).toEntity()
                    })

                    LogManager.i("Subscription", "Updated '$subName': ${parsedProfiles.size} nodes imported.")
                    schedulePeriodicUpdates(context)
                    parsedProfiles.size
                }
            }.onFailure { err ->
                LogManager.e("Subscription", "Update failed: ${err.message}")
            }
        }

    suspend fun refreshAll(): Int {
        var totalNodes = 0
        val subs = db.subscriptionDao().getAll().map { it.toDomain() }
        for (sub in subs) {
            val res = addOrUpdateSubscription(sub.url, sub.name, sub.id)
            totalNodes += res.getOrDefault(0)
        }
        return totalNodes
    }

    private data class UserInfoStats(
        val upload: Long = 0L,
        val download: Long = 0L,
        val total: Long = 0L,
        val expire: Long = 0L
    )

    private fun parseUserInfoHeader(header: String?): UserInfoStats {
        if (header.isNullOrBlank()) return UserInfoStats()
        val map = header.split(";").mapNotNull { part ->
            val kv = part.trim().split("=")
            if (kv.size == 2) kv[0].lowercase() to (kv[1].toLongOrNull() ?: 0L) else null
        }.toMap()
        return UserInfoStats(
            upload = map["upload"] ?: 0L,
            download = map["download"] ?: 0L,
            total = map["total"] ?: 0L,
            expire = map["expire"] ?: 0L
        )
    }

    companion object {
        private const val WORK_NAME = "neko_subscription_auto_update"

        fun schedulePeriodicUpdates(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<SubscriptionUpdateWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}

class SubscriptionUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val db = NekoDatabase.getInstance(applicationContext)
        val manager = SubscriptionManager(applicationContext, db)
        val subs = db.subscriptionDao().getAll().filter { it.autoUpdateEnabled }
        subs.forEach { sub ->
            manager.addOrUpdateSubscription(sub.url, sub.name, sub.id)
        }
        return Result.success()
    }
}
