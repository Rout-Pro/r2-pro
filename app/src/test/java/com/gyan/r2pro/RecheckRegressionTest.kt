package com.gyan.r2pro

import com.gyan.r2pro.data.Availability
import com.gyan.r2pro.data.CollectionShareCodec
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.PinHasher
import com.gyan.r2pro.data.PlanId
import com.gyan.r2pro.data.QueryParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.util.Base64

/**
 * Regression tests for the v2.0.1 heavy recheck pass: each test pins a
 * bug that was found and fixed so it cannot silently come back.
 */
class RecheckRegressionTest {

    // Unknown/blank age rating used to parse to 0, exposing unrated
    // titles to every child profile. It must fail closed (18+).
    @Test
    fun unknownAgeRatingFailsClosedForChildren() {
        assertEquals(18, testTitle("a", ageRating = "").ageValue)
        assertEquals(18, testTitle("b", ageRating = "abc").ageValue)
        assertEquals(18, testTitle("c", ageRating = "18+").ageValue)
        assertEquals(7, testTitle("d", ageRating = "7+").ageValue)
        assertEquals(0, testTitle("e", ageRating = "All Ages").ageValue)
    }

    // Licensed title with a cleartext http asset could never play
    // (cleartext blocked) yet reported playable.
    @Test
    fun licensedPlayableRequiresHttpsAsset() {
        val http = testTitle(
            "http", availability = Availability.LICENSED_AVAILABLE,
            videoAssetUrl = "http://example.com/movie.mp4"
        )
        val https = testTitle(
            "https", availability = Availability.LICENSED_AVAILABLE,
            videoAssetUrl = "https://example.com/movie.mp4"
        )
        assertFalse(http.playable)
        assertTrue(https.playable)
    }

    // "under 999999999 hours" crashed search with NumberFormatException.
    @Test
    fun hugeRuntimeQueryDoesNotCrash() {
        val parsed = QueryParser.parse("action movies under 999999999 hours", listOf("Action"))
        // Either clamped to a sane cap or ignored — never a crash, never negative.
        val cap = parsed.maxRuntimeMin
        assertTrue(cap == null || cap in 1..100_000)
    }

    // Negative planExpiresAt (corrupt state) meant premium forever.
    @Test
    fun negativePlanExpiryIsExpiredNotForever() {
        val now = 1_700_000_000_000L
        assertTrue(EntitlementManager.isExpired(PlanId.PREMIUM, -1L, now))
        assertEquals(
            PlanId.FREE,
            EntitlementManager.resolvePlan(PlanId.PREMIUM, -5L, now).id
        )
        // 0 = non-expiring (documented behavior) still holds.
        assertFalse(EntitlementManager.isExpired(PlanId.PREMIUM, 0L, now))
    }

    // Deeply nested JSON in a share code overflowed the parser stack
    // (StackOverflowError is not caught by runCatching).
    @Test
    fun deeplyNestedShareCodeIsRejectedNotCrash() {
        val nested = "[".repeat(5_000) + "]".repeat(5_000)
        val encoded = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(nested.toByteArray(Charsets.UTF_8))
        assertNull(CollectionShareCodec.decode("R2PRO-COLLECTION-v1:$encoded"))
        // Oversized input is rejected before parsing.
        assertNull(CollectionShareCodec.decode("R2PRO-COLLECTION-v1:" + "A".repeat(200_000)))
    }

    // New PIN hashes are PBKDF2; legacy SHA-256 hashes still verify so
    // existing users are not locked out after the upgrade.
    @Test
    fun pinHashIsPbkdf2AndLegacyHashStillVerifies() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("2468", salt)
        assertTrue(hash.startsWith("pbkdf2:"))
        assertFalse(PinHasher.isLegacyHash(hash))
        assertTrue(PinHasher.verify("2468", salt, hash))
        assertFalse(PinHasher.verify("9999", salt, hash))

        val legacy = MessageDigest.getInstance("SHA-256")
            .digest("$salt:2468".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(PinHasher.isLegacyHash(legacy))
        assertTrue(PinHasher.verify("2468", salt, legacy))
        assertFalse(PinHasher.verify("0000", salt, legacy))
    }

    // A tampered stored hash with absurd iterations must not hang verify.
    @Test
    fun tamperedPbkdf2IterationsRejected() {
        val salt = PinHasher.newSalt()
        assertFalse(PinHasher.verify("2468", salt, "pbkdf2:999999999:abcd"))
        assertFalse(PinHasher.verify("2468", salt, "pbkdf2:notanumber:abcd"))
        assertFalse(PinHasher.verify("2468", salt, "pbkdf2:50000"))
    }
}
