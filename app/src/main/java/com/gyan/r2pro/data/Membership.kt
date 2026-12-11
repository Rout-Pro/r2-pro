package com.gyan.r2pro.data

/**
 * Stage 9 — Membership & monetization structure.
 *
 * Plans, entitlements, promo codes and payment records are real local state.
 * Actual charging is NOT CONFIGURED: no Razorpay credentials exist yet, so
 * the app must never fake a payment success. Upgrades explain exactly what
 * has to be configured, and a clearly labelled preview-plan switcher lets
 * entitlements be tested locally without pretending a purchase happened.
 *
 * Server side (backend/supabase/):
 *  - migrations/002_membership.sql — plans/subscriptions/payments/promos + RLS
 *  - functions/create-order — creates a Razorpay order server-side
 *  - functions/razorpay-webhook — verifies webhook signature, grants plan
 * The Android client only ever receives a public key id + order id; order
 * creation, signature verification and entitlement grants happen server-side.
 */

enum class PlanId(val label: String) {
    FREE("Free"),
    PREMIUM("Premium"),
    ULTIMATE("Ultimate")
}

/** How the current plan was obtained. PREVIEW is local testing, never a sale. */
enum class PlanSource { FREE, PREVIEW, PAID }

data class PlanDefinition(
    val id: PlanId,
    val tagline: String,
    /** Default monthly price in INR; admin can override locally. */
    val defaultPriceInr: Int,
    /** Highest playback quality this plan may select. */
    val qualityCap: String,
    /** Profile limit once multi-profile ships (Stage 12). */
    val profilesLimit: Int,
    val features: List<PlanFeature>
)

data class PlanFeature(
    val text: String,
    /** True when the feature exists in the app today; false = coming soon. */
    val availableNow: Boolean
)

object Plans {
    val definitions: List<PlanDefinition> = listOf(
        PlanDefinition(
            id = PlanId.FREE,
            tagline = "Start watching, no card needed",
            defaultPriceInr = 0,
            qualityCap = "720p",
            profilesLimit = 1,
            features = listOf(
                PlanFeature("Full catalog browsing, search and Ask R2", true),
                PlanFeature("Playback quality up to 720p", true),
                PlanFeature("My List, favorites and Continue Watching", true),
                PlanFeature("1 profile", true),
                PlanFeature("Offline downloads", false),
                PlanFeature("Watch Party with friends", false)
            )
        ),
        PlanDefinition(
            id = PlanId.PREMIUM,
            tagline = "Full HD cinema for one screen",
            defaultPriceInr = 149,
            qualityCap = "1080p",
            profilesLimit = 3,
            features = listOf(
                PlanFeature("Everything in Free", true),
                PlanFeature("Playback quality up to 1080p Full HD", true),
                PlanFeature("Offline downloads (licensed/sample titles)", true),
                PlanFeature("Watch Party hosting (realtime sync needs backend)", true),
                PlanFeature("Up to 3 profiles", true)
            )
        ),
        PlanDefinition(
            id = PlanId.ULTIMATE,
            tagline = "The complete R2 PRO experience",
            defaultPriceInr = 299,
            qualityCap = "1080p",
            profilesLimit = 5,
            features = listOf(
                PlanFeature("Everything in Premium", true),
                PlanFeature("Highest available quality (4K when licensed assets land)", false),
                PlanFeature("Offline downloads at highest quality", true),
                PlanFeature("Watch Party hosting (realtime sync needs backend)", true),
                PlanFeature("Up to 5 profiles", true),
                PlanFeature("Priority support", false)
            )
        )
    )

    fun definition(id: PlanId): PlanDefinition = definitions.first { it.id == id }

    /** Quality ladder, lowest to highest. "Auto" is allowed on every plan. */
    val qualityLadder = listOf("360p", "480p", "720p", "1080p")

    fun qualityRank(quality: String): Int =
        if (quality == "Auto") -1 else qualityLadder.indexOf(quality)
}

/** A promo code defined by admin. Redemption is recorded; discount applies
 *  at checkout once payments are configured — it never grants a plan alone. */
data class PromoCode(
    val code: String,
    val percentOff: Int,
    val planId: PlanId,
    val expiresAt: Long,
    val maxRedemptions: Int,
    val active: Boolean = true
)

data class PromoRedemption(
    val code: String,
    val planId: PlanId,
    val percentOff: Int,
    val redeemedAt: Long
)

/** One payment record. Only ever created from a verified server webhook
 *  (or a clearly labelled sandbox test); the client never invents one. */
data class PaymentRecord(
    val id: String,
    val planId: PlanId,
    val amountInr: Int,
    val status: String, // PAID / FAILED / REFUNDED / SANDBOX
    val provider: String,
    val providerOrderId: String,
    val createdAt: Long
)

/**
 * Razorpay configuration. NOT CONFIGURED — the key id is public and safe to
 * ship once an account exists, but the key secret must only ever live in
 * Edge Function secrets. Until then checkout explains itself honestly.
 */
object PaymentsConfig {
    const val RAZORPAY_KEY_ID = "" // NOT CONFIGURED — Stage 9
    const val CREATE_ORDER_FUNCTION = "create-order"

    val configured: Boolean get() = RAZORPAY_KEY_ID.isNotBlank()
    val status: String get() = if (configured) "Configured" else "NOT CONFIGURED"
}

/** Checkout boundary: real Razorpay SDK implementation plugs in here. */
interface CheckoutProvider {
    val configured: Boolean
    /** Returns a user-facing explanation/result. Never fakes success. */
    suspend fun startCheckout(plan: PlanDefinition, priceInr: Int): String
}

object NotConfiguredCheckout : CheckoutProvider {
    override val configured: Boolean = false
    override suspend fun startCheckout(plan: PlanDefinition, priceInr: Int): String =
        "Payments are NOT CONFIGURED yet. To enable real ${plan.id.label} purchases: " +
            "create a Razorpay account, set RAZORPAY_KEY_ID in the app build config, " +
            "and deploy the create-order + razorpay-webhook Edge Functions with the " +
            "key secret in Supabase secrets. No charge was made."
}

object CheckoutProviders {
    fun active(): CheckoutProvider =
        if (PaymentsConfig.configured) NotConfiguredCheckout else NotConfiguredCheckout
}

/**
 * Entitlement checks. Reads plan state from [AppState]; an expired plan
 * (preview or paid) falls back to Free automatically.
 */
object EntitlementManager {

    fun currentPlan(state: AppState, now: Long = System.currentTimeMillis()): PlanDefinition {
        val expired = state.planExpiresAt in 1..now
        val effective = if (expired) PlanId.FREE else state.planId
        return Plans.definition(effective)
    }

    fun isPreviewPlan(state: AppState): Boolean =
        state.planSource == PlanSource.PREVIEW && state.planId != PlanId.FREE

    fun planExpired(state: AppState, now: Long = System.currentTimeMillis()): Boolean =
        state.planId != PlanId.FREE && state.planExpiresAt in 1..now

    /** Real gate used by the quality picker today. */
    fun canUseQuality(state: AppState, quality: String): Boolean {
        if (quality == "Auto") return true
        val cap = currentPlan(state).qualityCap
        return Plans.qualityRank(quality) <= Plans.qualityRank(cap)
    }

    fun qualityGateMessage(state: AppState, quality: String): String =
        "$quality needs Premium or Ultimate. Your ${currentPlan(state).id.label} plan " +
            "allows up to ${currentPlan(state).qualityCap}. See Membership in Profile."

    /** Downloads ship in Stage 12; entitlement is already decided here. */
    fun canDownload(state: AppState): Boolean =
        currentPlan(state).id != PlanId.FREE

    /** Watch Party ships in Stage 11; entitlement is already decided here. */
    fun canWatchParty(state: AppState): Boolean =
        currentPlan(state).id != PlanId.FREE

    fun profilesLimit(state: AppState): Int = currentPlan(state).profilesLimit

    /** Effective price after admin override and an applied promo discount. */
    fun priceFor(state: AppState, planId: PlanId): Int {
        val base = state.planPriceOverrides[planId.name]
            ?: Plans.definition(planId).defaultPriceInr
        val promo = state.appliedPromo?.takeIf { it.planId == planId } ?: return base
        return (base * (100 - promo.percentOff) / 100).coerceAtLeast(0)
    }
}
