package io.nekoclient.app.logs

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val tag: String) {
    DEBUG("DBG"),
    INFO("INF"),
    WARN("WRN"),
    ERROR("ERR")
}

data class LogEntry(
    val id: Long,
    val timestamp: Long,
    val level: LogLevel,
    val source: String,
    val message: String
)

object SecretSanitizer {
    private val uuidRegex = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
    private val keyValueRegex = Regex(
        """(?i)(password|passwd|pwd|uuid|secret|token|auth|pbk|public_key|private_key|privatekey|sid|short_id|obfs-password|authorization)\s*[:=]\s*["']?([^"',\s&}]+)["']?"""
    )
    private val uriCredsRegex = Regex("""(?i)(vless|vmess|trojan|ss|hysteria2|hy2|tuic|socks5?)://([^@\s]+)@""")

    fun sanitize(input: String): String {
        var out = input
        out = uriCredsRegex.replace(out) { m -> "${m.groupValues[1]}://[REDACTED]@" }
        out = keyValueRegex.replace(out) { m -> "${m.groupValues[1]}=[REDACTED]" }
        out = uuidRegex.replace(out, "[UUID-REDACTED]")
        return out
    }
}

object LogManager {
    private const val MAX_ENTRIES = 2000
    private var seq = 0L
    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val timeFmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun log(level: LogLevel, source: String, message: String) {
        val safeMessage = SecretSanitizer.sanitize(message)
        val entry = LogEntry(
            id = ++seq,
            timestamp = System.currentTimeMillis(),
            level = level,
            source = source,
            message = safeMessage
        )
        _logs.update { current ->
            if (current.size >= MAX_ENTRIES) {
                current.drop(current.size - MAX_ENTRIES + 1) + entry
            } else {
                current + entry
            }
        }
    }

    fun d(source: String, msg: String) = log(LogLevel.DEBUG, source, msg)
    fun i(source: String, msg: String) = log(LogLevel.INFO, source, msg)
    fun w(source: String, msg: String) = log(LogLevel.WARN, source, msg)
    fun e(source: String, msg: String) = log(LogLevel.ERROR, source, msg)

    fun clear() {
        _logs.value = emptyList()
    }

    fun exportSanitizedText(entries: List<LogEntry> = _logs.value): String = buildString {
        appendLine("# nekoclient sanitized diagnostic logs")
        appendLine("# Secrets (UUIDs, passwords, keys, tokens) are automatically masked.")
        appendLine()
        entries.forEach { entry ->
            val ts = synchronized(timeFmt) { timeFmt.format(Date(entry.timestamp)) }
            appendLine("[$ts] [${entry.level.tag}] [${entry.source}] ${SecretSanitizer.sanitize(entry.message)}")
        }
    }
}
