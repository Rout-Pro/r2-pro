package com.gyan.r2pro.data

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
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
        val payload = JSONObject().apply {
            put("app", "R2PRO")
            put("v", 1)
            put("name", collection.name)
            put("owner", ownerUsername)
            put("titles", JSONArray(collection.titleIds))
        }
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
        return PREFIX + encoded
    }

    /** Returns (name, owner, titleIds) or null when the code is invalid. */
    fun decode(code: String): Triple<String, String, List<String>>? = runCatching {
        val trimmed = code.trim()
        val body = when {
            trimmed.startsWith(PREFIX) -> trimmed.removePrefix(PREFIX)
            else -> trimmed.substringAfter(PREFIX, "")
        }.trim()
        if (body.isEmpty()) return null
        val json = String(Base64.getUrlDecoder().decode(body), Charsets.UTF_8)
        val o = JSONObject(json)
        if (o.optString("app") != "R2PRO" || o.optInt("v") != 1) return null
        val name = o.optString("name").take(60)
        if (name.isBlank()) return null
        val arr = o.optJSONArray("titles") ?: return null
        val ids = (0 until arr.length()).map { arr.optString(it) }
            .filter { it.isNotBlank() }.distinct().take(200)
        if (ids.isEmpty()) return null
        Triple(name, o.optString("owner").take(40), ids)
    }.getOrNull()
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

/** Salted SHA-256 for the parental PIN. The raw PIN is never stored. */
object PinHasher {
    fun hash(pin: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun newSalt(): String =
        (1..16).map { "abcdef0123456789".random() }.joinToString("")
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
