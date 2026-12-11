package com.gyan.r2pro.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Stage 11–12 local-first social, profile and notification models.
 *
 * Everything here is real on-device state. Cross-device social (friend
 * requests arriving, Watch Party sync, shared collections resolving on
 * another phone) needs Supabase + Realtime and is labelled NOT CONFIGURED
 * in the UI — this layer never invents other people or fake sync.
 * Backend structure: backend/supabase/migrations/003_social.sql and
 * 004_profiles_parental.sql.
 */

// ---------------------------------------------------------------------------
// Reviews & ratings (Stage 11)
// ---------------------------------------------------------------------------

data class Review(
    val id: String,
    val titleId: String,
    val author: String,
    val stars: Int,               // 1..5
    val text: String,
    val createdAt: Long,
    val reported: Boolean = false
)

// ---------------------------------------------------------------------------
// Shareable collections (Stage 11)
// ---------------------------------------------------------------------------

data class TitleCollection(
    val id: String,
    val name: String,
    val titleIds: List<String>,
    val createdAt: Long,
    /** Username the collection was imported from, when shared by someone. */
    val importedFrom: String? = null
)

/**
 * Collection share codes: a self-contained, versioned JSON payload encoded
 * as URL-safe Base64 so it can travel through any share sheet / chat app.
 * Importing validates the envelope before touching local state.
 */
object CollectionShareCodec {
    private const val PREFIX = "R2PRO-COLLECTION-v1:"

    fun encode(collection: TitleCollection, ownerUsername: String): String {
        val payload = buildString {
            append("{\"app\":\"R2PRO\",\"v\":1,\"name\":")
            append(jsonString(collection.name))
            append(",\"owner\":")
            append(jsonString(ownerUsername))
            append(",\"titles\":[")
            append(collection.titleIds.joinToString(",") { jsonString(it) })
            append("]}")
        }
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toByteArray(Charsets.UTF_8))
        return PREFIX + encoded
    }

    /** Returns (name, owner, titleIds) or null when the code is invalid. */
    fun decode(code: String): Triple<String, String, List<String>>? = runCatching {
        // Cap input: a pasted mega-string must not OOM / hang the parser.
        if (code.length > 100_000) return null
        val trimmed = code.trim()
        val body = when {
            trimmed.startsWith(PREFIX) -> trimmed.removePrefix(PREFIX)
            else -> trimmed.substringAfter(PREFIX, "")
        }.trim()
        if (body.isEmpty()) return null
        val json = String(Base64.getUrlDecoder().decode(body), Charsets.UTF_8)
        val fields = MiniJson.parseObject(json) ?: return null
        if (fields["app"] != "R2PRO" || fields["v"] != 1.0) return null
        val name = (fields["name"] as? String)?.take(60).orEmpty()
        if (name.isBlank()) return null
        val rawTitles = fields["titles"] as? List<*> ?: return null
        val ids = rawTitles.mapNotNull { it as? String }
            .filter { it.isNotBlank() && it.length <= 128 }.distinct().take(200)
        if (ids.isEmpty()) return null
        Triple(name, (fields["owner"] as? String)?.take(40).orEmpty(), ids)
    }.getOrNull()

    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (ch.code < 0x20) append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }
}

/**
 * Minimal JSON object parser for the share-code envelope only. Keeping this
 * pure Kotlin (instead of Android's org.json) makes the codec JVM-testable
 * and avoids accepting arbitrary nested payloads.
 */
private object MiniJson {
    fun parseObject(text: String): Map<String, Any?>? {
        val parser = Parser(text)
        val value = parser.parseValue() ?: return null
        parser.skipWhitespace()
        if (!parser.atEnd()) return null
        @Suppress("UNCHECKED_CAST")
        return value as? Map<String, Any?>
    }

    private class Parser(private val text: String) {
        private var index = 0
        fun atEnd(): Boolean = index >= text.length
        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun parseValue(depth: Int = 0): Any? {
            // Deeply nested input ([[[[...]]]]) previously recursed until
            // StackOverflowError, which runCatching does not catch -> crash.
            if (depth > 32) return null
            lastWasNull = false
            skipWhitespace()
            if (atEnd()) return null
            return when (text[index]) {
                '{' -> parseObject(depth)
                '[' -> parseArray(depth)
                '"' -> parseString()
                't' -> parseLiteral("true", true)
                'f' -> parseLiteral("false", false)
                'n' -> parseLiteral("null", null)
                else -> parseNumber()
            }
        }

        private fun parseObject(depth: Int): Map<String, Any?>? {
            if (!consume('{')) return null
            val out = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (consume('}')) return out
            while (true) {
                skipWhitespace()
                val key = parseString() ?: return null
                skipWhitespace()
                if (!consume(':')) return null
                val value = parseValue(depth + 1)
                // JSON null is a valid value; distinguish it from parse failure
                // by checking whether the literal was actually consumed.
                if (value == null && !lastWasNull) return null
                out[key] = value
                skipWhitespace()
                if (consume('}')) return out
                if (!consume(',')) return null
            }
        }

        private fun parseArray(depth: Int): List<Any?>? {
            if (!consume('[')) return null
            val out = mutableListOf<Any?>()
            skipWhitespace()
            if (consume(']')) return out
            while (true) {
                val value = parseValue(depth + 1)
                if (value == null && !lastWasNull) return null
                out += value
                skipWhitespace()
                if (consume(']')) return out
                if (!consume(',')) return null
            }
        }

        private var lastWasNull = false

        private fun parseLiteral(word: String, value: Any?): Any? {
            if (!text.startsWith(word, index)) return null
            index += word.length
            lastWasNull = value == null
            return value
        }

        private fun parseNumber(): Double? {
            val start = index
            if (!atEnd() && text[index] == '-') index++
            while (!atEnd() && (text[index].isDigit() || text[index] in ".eE+-")) index++
            if (start == index) return null
            lastWasNull = false
            return text.substring(start, index).toDoubleOrNull()
        }

        private fun parseString(): String? {
            if (!consume('"')) return null
            val out = StringBuilder()
            while (!atEnd()) {
                val ch = text[index++]
                when (ch) {
                    '"' -> {
                        lastWasNull = false
                        return out.toString()
                    }
                    '\\' -> {
                        if (atEnd()) return null
                        when (val esc = text[index++]) {
                            '"', '\\', '/' -> out.append(esc)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) return null
                                val code = text.substring(index, index + 4).toIntOrNull(16)
                                    ?: return null
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> return null
                        }
                    }
                    else -> out.append(ch)
                }
            }
            return null
        }

        private fun consume(ch: Char): Boolean {
            skipWhitespace()
            if (!atEnd() && text[index] == ch) {
                index++
                return true
            }
            return false
        }
    }
}

// ---------------------------------------------------------------------------
// Friends & Watch Party (Stage 11 structure; realtime NOT CONFIGURED)
// ---------------------------------------------------------------------------

enum class FriendStatus { PENDING_OUTGOING, ACCEPTED_LOCAL, BLOCKED }

data class FriendEntry(
    val username: String,
    val status: FriendStatus,
    val addedAt: Long
)

data class WatchParty(
    val id: String,
    val inviteCode: String,
    val titleId: String,
    val titleName: String,
    val episode: Int,
    val hostUsername: String,
    val createdAt: Long,
    val active: Boolean = true
)

data class PartyMessage(
    val id: String,
    val partyId: String,
    val author: String,
    val text: String,
    val createdAt: Long
)

object RealtimeConfig {
    /** Supabase Realtime channel config. NOT CONFIGURED — Stage 11. */
    val configured: Boolean get() = BackendConfig.supabaseConfigured
    val status: String
        get() = if (configured) "Configured" else "NOT CONFIGURED"
}

// ---------------------------------------------------------------------------
// Notifications center (Stage 11 upgrade)
// ---------------------------------------------------------------------------

enum class NotificationKind { NEW_ARRIVAL, NEW_EPISODE, PLAN_EXPIRY, PARTY, DOWNLOAD, SYSTEM }

data class AppNotification(
    val id: String,
    val kind: NotificationKind,
    val title: String,
    val body: String,
    val titleId: String? = null,
    val createdAt: Long,
    val read: Boolean = false
)

// ---------------------------------------------------------------------------
// Multiple local profiles + parental controls (Stage 12)
// ---------------------------------------------------------------------------

data class LocalProfile(
    val id: String,
    val name: String,
    val avatarSeed: Int = 0,
    val isChild: Boolean = false,
    /** Highest age rating this profile may browse. 99 = unrestricted. */
    val maxAge: Int = 99,
    val createdAt: Long = System.currentTimeMillis()
) {
    val ageCapLabel: String get() = if (maxAge >= 99) "All ratings" else "Up to $maxAge+"
}

/**
 * Salted PBKDF2-HMAC-SHA256 for the parental PIN. The raw PIN is never
 * stored. A 4-8 digit PIN has tiny entropy, so a single fast SHA-256 (the
 * old format) is brute-forced instantly if the state file ever leaks;
 * PBKDF2 makes each guess expensive. Legacy SHA-256 hashes still verify
 * (AppState rehashes them to PBKDF2 after a successful verify).
 */
object PinHasher {
    private const val ITERATIONS = 50_000
    private const val PREFIX = "pbkdf2"

    fun hash(pin: String, salt: String): String =
        "$PREFIX:$ITERATIONS:${pbkdf2(pin, salt, ITERATIONS)}"

    fun isLegacyHash(stored: String): Boolean = !stored.startsWith("$PREFIX:")

    private fun pbkdf2(pin: String, salt: String, iterations: Int): String {
        val spec = javax.crypto.spec.PBEKeySpec(
            pin.toCharArray(), salt.toByteArray(Charsets.UTF_8), iterations, 256
        )
        val key = javax.crypto.SecretKeyFactory
            .getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        spec.clearPassword()
        return key.encoded.joinToString("") { "%02x".format(it) }
    }

    fun verify(pin: String, salt: String, expectedHash: String): Boolean {
        val expected = expectedHash.trim().lowercase()
        val actual = if (expected.startsWith("$PREFIX:")) {
            val parts = expected.split(":")
            if (parts.size != 3) return false
            // Cap iterations from stored data so a tampered hash cannot hang verify.
            val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..500_000 }
                ?: return false
            "$PREFIX:$iterations:${pbkdf2(pin, salt, iterations)}"
        } else {
            // Legacy single-round SHA-256 (pre-upgrade stored hashes).
            MessageDigest.getInstance("SHA-256")
                .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    fun newSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

// ---------------------------------------------------------------------------
// Audit log + automation jobs (Stage 14)
// ---------------------------------------------------------------------------

data class AuditEntry(
    val id: String,
    val action: String,
    val detail: String,
    val role: String,
    val at: Long
)

data class AutomationJob(
    val id: String,
    val name: String,
    val description: String,
    val lastRunAt: Long = 0L,
    val lastResult: String = "Never run",
    val runCount: Int = 0
)

// ---------------------------------------------------------------------------
// App languages (Stage 15)
// ---------------------------------------------------------------------------

data class AppLanguage(
    val code: String,
    val label: String,
    val nativeLabel: String,
    /** True when translations ship in this build. */
    val available: Boolean,
    val rtl: Boolean = false
)

object AppLanguages {
    val all = listOf(
        AppLanguage("en", "English", "English", available = true),
        AppLanguage("hi", "Hindi", "हिन्दी", available = true),
        AppLanguage("es", "Spanish", "Español", available = false),
        AppLanguage("fr", "French", "Français", available = false),
        AppLanguage("ja", "Japanese", "日本語", available = false),
        AppLanguage("ko", "Korean", "한국어", available = false),
        AppLanguage("ar", "Arabic", "العربية", available = false, rtl = true)
    )

    fun byCode(code: String): AppLanguage =
        all.firstOrNull { it.code == code } ?: all.first()
}

/** Regions offered by the territory filter (Stage 15 structure). */
object Regions {
    val all = listOf(
        "IN" to "India", "US" to "United States", "GB" to "United Kingdom",
        "AE" to "UAE", "JP" to "Japan", "KR" to "South Korea",
        "ES" to "Spain", "FR" to "France"
    )

    fun label(code: String): String =
        all.firstOrNull { it.first == code }?.second ?: code
}
