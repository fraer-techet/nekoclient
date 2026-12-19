package io.nekoclient.app.storage

import android.content.Context
import androidx.room.*
import io.nekoclient.app.model.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val protocol: String,
    val address: String,
    val port: Int,
    val countryCode: String,
    val folder: String,
    val subscriptionId: String?,
    val isFavorite: Boolean,
    val sortOrder: Int,
    val uuidOrPassword: String,
    val username: String,
    val method: String,
    val flow: String,
    val alterId: Int,
    val network: String,
    val path: String,
    val host: String,
    val serviceName: String,
    val security: String,
    val sni: String,
    val fingerprint: String,
    val alpn: String,
    val allowInsecure: Boolean,
    val realityPublicKey: String,
    val realityShortId: String,
    val realitySpiderX: String,
    val obfsType: String,
    val obfsPassword: String,
    val upMbps: Int,
    val downMbps: Int,
    val congestionControl: String,
    val udpRelayMode: String,
    val wgPrivateKey: String,
    val wgPeerPublicKey: String,
    val wgLocalAddress: String,
    val wgReserved: String,
    val wgMtu: Int,
    val tcpPingMs: Int,
    val urlPingMs: Int,
    val pingStatus: String,
    val lastTestedAt: Long,
    val rawUri: String
)

fun ProfileEntity.toDomain() = ProxyProfile(
    id = id,
    name = name,
    protocol = runCatching { ProxyProtocol.valueOf(protocol) }.getOrDefault(ProxyProtocol.VLESS),
    address = address,
    port = port,
    countryCode = countryCode,
    folder = folder,
    subscriptionId = subscriptionId,
    isFavorite = isFavorite,
    sortOrder = sortOrder,
    uuidOrPassword = uuidOrPassword,
    username = username,
    method = method,
    flow = flow,
    alterId = alterId,
    network = network,
    path = path,
    host = host,
    serviceName = serviceName,
    security = security,
    sni = sni,
    fingerprint = fingerprint,
    alpn = alpn,
    allowInsecure = allowInsecure,
    realityPublicKey = realityPublicKey,
    realityShortId = realityShortId,
    realitySpiderX = realitySpiderX,
    obfsType = obfsType,
    obfsPassword = obfsPassword,
    upMbps = upMbps,
    downMbps = downMbps,
    congestionControl = congestionControl,
    udpRelayMode = udpRelayMode,
    wgPrivateKey = wgPrivateKey,
    wgPeerPublicKey = wgPeerPublicKey,
    wgLocalAddress = wgLocalAddress,
    wgReserved = wgReserved,
    wgMtu = wgMtu,
    tcpPingMs = tcpPingMs,
    urlPingMs = urlPingMs,
    pingStatus = runCatching { PingStatus.valueOf(pingStatus) }.getOrDefault(PingStatus.UNTESTED),
    lastTestedAt = lastTestedAt,
    rawUri = rawUri
)

fun ProxyProfile.toEntity() = ProfileEntity(
    id = id,
    name = name,
    protocol = protocol.name,
    address = address,
    port = port,
    countryCode = countryCode,
    folder = folder,
    subscriptionId = subscriptionId,
    isFavorite = isFavorite,
    sortOrder = sortOrder,
    uuidOrPassword = uuidOrPassword,
    username = username,
    method = method,
    flow = flow,
    alterId = alterId,
    network = network,
    path = path,
    host = host,
    serviceName = serviceName,
    security = security,
    sni = sni,
    fingerprint = fingerprint,
    alpn = alpn,
    allowInsecure = allowInsecure,
    realityPublicKey = realityPublicKey,
    realityShortId = realityShortId,
    realitySpiderX = realitySpiderX,
    obfsType = obfsType,
    obfsPassword = obfsPassword,
    upMbps = upMbps,
    downMbps = downMbps,
    congestionControl = congestionControl,
    udpRelayMode = udpRelayMode,
    wgPrivateKey = wgPrivateKey,
    wgPeerPublicKey = wgPeerPublicKey,
    wgLocalAddress = wgLocalAddress,
    wgReserved = wgReserved,
    wgMtu = wgMtu,
    tcpPingMs = tcpPingMs,
    urlPingMs = urlPingMs,
    pingStatus = pingStatus.name,
    lastTestedAt = lastTestedAt,
    rawUri = rawUri
)

@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val lastUpdated: Long,
    val autoUpdateEnabled: Boolean,
    val updateIntervalHours: Int,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val totalBytes: Long,
    val expireTimestamp: Long
)

fun SubscriptionEntity.toDomain() = SubscriptionGroup(
    id, name, url, lastUpdated, autoUpdateEnabled, updateIntervalHours,
    uploadBytes, downloadBytes, totalBytes, expireTimestamp
)

fun SubscriptionGroup.toEntity() = SubscriptionEntity(
    id, name, url, lastUpdated, autoUpdateEnabled, updateIntervalHours,
    uploadBytes, downloadBytes, totalBytes, expireTimestamp
)

@Entity(tableName = "routing_rules")
data class RoutingRuleEntity(
    @PrimaryKey val id: String,
    val matchType: String,
    val value: String,
    val action: String,
    val enabled: Boolean
)

fun RoutingRuleEntity.toDomain() = RoutingRule(
    id = id,
    matchType = runCatching { RuleMatchType.valueOf(matchType) }.getOrDefault(RuleMatchType.DOMAIN_SUFFIX),
    value = value,
    action = runCatching { RuleAction.valueOf(action) }.getOrDefault(RuleAction.DIRECT),
    enabled = enabled
)

fun RoutingRule.toEntity() = RoutingRuleEntity(id, matchType.name, value, action.name, enabled)

@Entity(tableName = "session_history")
data class SessionHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileName: String,
    val countryCode: String,
    val coreType: String,
    val startedAt: Long,
    val endedAt: Long,
    val rxBytes: Long,
    val txBytes: Long
)

fun SessionHistoryEntity.toDomain() = SessionRecord(
    id = id,
    profileName = profileName,
    countryCode = countryCode,
    coreType = runCatching { CoreType.valueOf(coreType) }.getOrDefault(CoreType.SING_BOX),
    startedAt = startedAt,
    endedAt = endedAt,
    rxBytes = rxBytes,
    txBytes = txBytes
)

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY sortOrder ASC, name ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(profiles: List<ProfileEntity>)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM profiles WHERE subscriptionId = :subId")
    suspend fun deleteBySubscriptionId(subId: String)

    @Query("UPDATE profiles SET tcpPingMs = :tcpMs, urlPingMs = :urlMs, pingStatus = :status, lastTestedAt = :testedAt WHERE id = :id")
    suspend fun updatePing(id: String, tcpMs: Int, urlMs: Int, status: String, testedAt: Long)

    @Query("UPDATE profiles SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE profiles SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)
}

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions ORDER BY name ASC")
    fun observeAll(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions")
    suspend fun getAll(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sub: SubscriptionEntity)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RoutingRuleDao {
    @Query("SELECT * FROM routing_rules")
    fun observeAll(): Flow<List<RoutingRuleEntity>>

    @Query("SELECT * FROM routing_rules")
    suspend fun getAll(): List<RoutingRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RoutingRuleEntity)

    @Query("DELETE FROM routing_rules WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE routing_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)
}

@Dao
interface SessionHistoryDao {
    @Query("SELECT * FROM session_history ORDER BY startedAt DESC LIMIT 100")
    fun observeRecent(): Flow<List<SessionHistoryEntity>>

    @Insert
    suspend fun insert(record: SessionHistoryEntity)

    @Query("DELETE FROM session_history")
    suspend fun clearAll()
}

@Database(
    entities = [
        ProfileEntity::class,
        SubscriptionEntity::class,
        RoutingRuleEntity::class,
        SessionHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class NekoDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun routingRuleDao(): RoutingRuleDao
    abstract fun sessionHistoryDao(): SessionHistoryDao

    companion object {
        @Volatile private var instance: NekoDatabase? = null
        fun getInstance(context: Context): NekoDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NekoDatabase::class.java,
                    "nekoclient.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
