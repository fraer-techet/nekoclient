package io.nekoclient.app.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var idx = 0
        while (value >= 1024.0 && idx < units.lastIndex) {
            value /= 1024.0
            idx++
        }
        return if (idx == 0) "${value.toLong()} B" else String.format(Locale.US, "%.2f %s", value, units[idx])
    }

    fun formatSpeed(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

    fun formatDuration(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "—"
        val fmt = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    private val countryHints = mapOf(
        "NL" to listOf("netherlands", "amsterdam", "нидерланд", "nl"),
        "DE" to listOf("germany", "frankfurt", "berlin", "герман", "de"),
        "US" to listOf("united states", "usa", "new york", "dallas", "miami", "los angeles", "сша", "us"),
        "GB" to listOf("united kingdom", "london", "britain", "великобр", "uk", "gb"),
        "FI" to listOf("finland", "helsinki", "финлянд", "fi"),
        "SE" to listOf("sweden", "stockholm", "швец", "se"),
        "CH" to listOf("switzerland", "zurich", "швейцар", "ch"),
        "FR" to listOf("france", "paris", "франц", "fr"),
        "JP" to listOf("japan", "tokyo", "япон", "jp"),
        "SG" to listOf("singapore", "сингапур", "sg"),
        "TR" to listOf("turkey", "istanbul", "турц", "tr"),
        "PL" to listOf("poland", "warsaw", "польш", "pl"),
        "LV" to listOf("latvia", "riga", "латв", "lv"),
        "EE" to listOf("estonia", "tallinn", "эстон", "ee"),
        "CA" to listOf("canada", "toronto", "канад", "ca"),
        "KZ" to listOf("kazakhstan", "almaty", "казахст", "kz"),
        "RU" to listOf("russia", "moscow", "росс", "ru"),
        "HK" to listOf("hong kong", "гонконг", "hk"),
        "KR" to listOf("korea", "seoul", "коре", "kr"),
        "AT" to listOf("austria", "vienna", "австр", "at"),
        "NO" to listOf("norway", "oslo", "норвег", "no")
    )

    fun inferCountryCode(name: String): String {
        // Extract regional indicator flag emojis if present in imported server names
        val codePoints = name.codePoints().toArray()
        for (i in 0 until codePoints.size - 1) {
            val a = codePoints[i]
            val b = codePoints[i + 1]
            if (a in 0x1F1E6..0x1F1FF && b in 0x1F1E6..0x1F1FF) {
                val c1 = ('A'.code + (a - 0x1F1E6)).toChar()
                val c2 = ('A'.code + (b - 0x1F1E6)).toChar()
                return "$c1$c2"
            }
        }
        val lower = name.lowercase(Locale.ROOT)
        for ((iso, hints) in countryHints) {
            if (hints.any { hint ->
                    if (hint.length <= 2) {
                        Regex("""(^|[^a-z])$hint([^a-z]|$)""").containsMatchIn(lower)
                    } else {
                        lower.contains(hint)
                    }
                }) {
                return iso
            }
        }
        return "UN"
    }

    fun countryName(code: String): String = when (code.uppercase(Locale.ROOT)) {
        "NL" -> "Netherlands"
        "DE" -> "Germany"
        "US" -> "United States"
        "GB" -> "United Kingdom"
        "FI" -> "Finland"
        "SE" -> "Sweden"
        "CH" -> "Switzerland"
        "FR" -> "France"
        "JP" -> "Japan"
        "SG" -> "Singapore"
        "TR" -> "Turkey"
        "PL" -> "Poland"
        "LV" -> "Latvia"
        "EE" -> "Estonia"
        "CA" -> "Canada"
        "KZ" -> "Kazakhstan"
        "RU" -> "Russia"
        "HK" -> "Hong Kong"
        "KR" -> "South Korea"
        "AT" -> "Austria"
        "NO" -> "Norway"
        else -> "Global"
    }
}
