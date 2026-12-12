package com.gyan.r2pro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.gyan.r2pro.data.AppState
import com.gyan.r2pro.data.CheckoutProviders
import com.gyan.r2pro.data.EntitlementManager
import com.gyan.r2pro.data.PaymentsConfig
import com.gyan.r2pro.data.PlanDefinition
import com.gyan.r2pro.data.PlanId
import com.gyan.r2pro.data.PlanSource
import com.gyan.r2pro.data.Plans
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Stage 9 — Membership screen.
 *
 * Honest by construction: payments are NOT CONFIGURED, so upgrade taps
 * explain the Razorpay setup instead of faking success. A clearly labelled
 * preview-plan switcher exists only to test entitlements locally.
 */
@Composable
fun MembershipScreen(state: AppState, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<String?>(null) }
    var promoInput by remember { mutableStateOf("") }
    var promoStatus by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val current = EntitlementManager.currentPlan(state)
    val expired = EntitlementManager.planExpired(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 60.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Filled.ArrowBack, "Back", onClick = onBack)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Membership", color = R2.TextPrimary,
                            fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        MetaText("YOUR CINEMA. YOUR WORLD.", color = R2.TextMuted, size = 11)
                    }
                    Icon(
                        Icons.Filled.WorkspacePremium, contentDescription = null,
                        tint = R2.TextPrimary, modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(18.dp))

                // Current plan status
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp, strong = true) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                MetaText("CURRENT PLAN", color = R2.TextMuted, size = 11)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    current.id.label, color = R2.TextPrimary,
                                    fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                                )
                            }
                            PlanBadge(
                                when {
                                    expired -> "EXPIRED"
                                    state.planSource == PlanSource.PREVIEW &&
                                        state.planId != PlanId.FREE -> "PREVIEW"
                                    state.planSource == PlanSource.PAID -> "ACTIVE"
                                    else -> "FREE"
                                }
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        MetaText(
                            when {
                                expired ->
                                    "Your ${state.planId.label} plan expired on " +
                                        "${formatDate(state.planExpiresAt)} — you are on Free now."
                                state.planId == PlanId.FREE ->
                                    "Quality up to ${current.qualityCap}. Upgrade for Full HD " +
                                        "and upcoming download / watch-party features."
                                state.planSource == PlanSource.PREVIEW ->
                                    "Preview plan for testing entitlements — not a purchase. " +
                                        "Ends ${formatDate(state.planExpiresAt)}."
                                else ->
                                    "Renews / ends ${formatDate(state.planExpiresAt)}."
                            },
                            size = 13
                        )
                        if (state.planId != PlanId.FREE && !expired) {
                            Spacer(Modifier.height(14.dp))
                            GlassButton(
                                text = if (state.planSource == PlanSource.PREVIEW) {
                                    "End Preview Plan"
                                } else {
                                    "Cancel Membership"
                                },
                                icon = Icons.Filled.Close,
                                onClick = {
                                    // Capture before cancelling: cancelPlan()
                                    // resets planSource to FREE, so checking
                                    // afterwards always took the preview
                                    // branch (paid users were told their
                                    // "preview plan ended").
                                    val wasPaid = state.planSource == PlanSource.PAID
                                    state.cancelPlan()
                                    notice = if (wasPaid) {
                                        "Cancellation recorded locally. Server-side " +
                                            "cancellation activates with Razorpay."
                                    } else {
                                        "Preview plan ended. You are back on Free."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                // Payments status — never hidden
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Lock, contentDescription = null,
                            tint = R2.TextSecondary, modifier = Modifier.size(19.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        MetaText(
                            "Razorpay payments: ${PaymentsConfig.status}. " +
                                if (PaymentsConfig.configured) {
                                    "Checkout creates orders server-side; entitlements " +
                                        "are granted only after webhook verification."
                                } else {
                                    "No charge can be made yet — upgrade buttons explain " +
                                        "the setup instead of pretending to sell."
                                },
                            size = 12
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }

        // Plan comparison cards
        Plans.definitions.forEach { plan ->
            item {
                PlanCard(
                    state = state,
                    plan = plan,
                    isCurrent = current.id == plan.id && !expired,
                    busy = busy,
                    onInfo = { notice = it },
                    onUpgrade = {
                        if (!state.isPlanEnabled(plan.id)) {
                            notice = "${plan.id.label} is currently unavailable " +
                                "(disabled by admin)."
                        } else if (!busy) {
                            busy = true
                            scope.launch {
                                // try/finally: if checkout ever throws, busy
                                // must not stay true forever (every upgrade
                                // button dead until the screen is reopened).
                                notice = try {
                                    CheckoutProviders.active().startCheckout(
                                        plan, EntitlementManager.priceFor(state, plan.id)
                                    )
                                } catch (e: Exception) {
                                    "Checkout could not start: " +
                                        "${e.message ?: "unknown error"}. No charge was made."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    }
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        item {
            Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                // Promo code
                Text("Promo Code", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val applied = state.appliedPromo
                        if (applied != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.Check, contentDescription = null,
                                    tint = Color(0xFF9AE6B4), modifier = Modifier.size(19.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                MetaText(
                                    "${applied.code}: ${applied.percentOff}% off " +
                                        "${applied.planId.label} reserved — applies at " +
                                        "checkout once payments are configured.",
                                    size = 13
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        GlassTextField(
                            value = promoInput,
                            onValueChange = { promoInput = it.uppercase(Locale.ROOT).take(24) },
                            label = "Enter promo code",
                            modifier = Modifier.fillMaxWidth()
                        )
                        promoStatus?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(it, color = R2.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        GlassButton(
                            text = "Redeem Code",
                            onClick = {
                                val error = state.redeemPromo(promoInput)
                                promoStatus = error
                                    ?: "Code redeemed. Discount is reserved for checkout."
                                if (error == null) promoInput = ""
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Payment history — honest empty state until configured
                Text("Payment History", color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                if (state.payments.isEmpty()) {
                    EmptyState(
                        "No payments yet",
                        "Payment records appear here only after a verified Razorpay " +
                            "webhook (or a labelled sandbox test). Nothing is invented."
                    )
                } else {
                    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            state.payments.forEach { payment ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${payment.planId.label} • ${payment.status}",
                                            color = R2.TextPrimary, fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        MetaText(
                                            "${payment.provider} • ${payment.providerOrderId} • " +
                                                formatDate(payment.createdAt),
                                            color = R2.TextMuted, size = 11
                                        )
                                    }
                                    Text(
                                        "₹${payment.amountInr.coerceAtLeast(0)}",
                                        color = R2.TextPrimary, fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))

                // Preview-plan switcher (testing only, clearly labelled)
                Text(
                    "Preview Plan (Testing Only)",
                    color = R2.TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                MetaText(
                    "Switch plans locally to test entitlements like the 1080p quality " +
                        "gate. This is NOT a purchase and charges nothing.",
                    size = 12
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Plans.definitions.forEach { plan ->
                        GlassChip(
                            text = plan.id.label,
                            selected = state.planId == plan.id && !expired,
                            onClick = {
                                if (state.planSource == PlanSource.PAID && !expired &&
                                    state.planId != PlanId.FREE
                                ) {
                                    // Never let the testing switcher silently
                                    // replace a real paid entitlement.
                                    notice = "You have an active paid plan. " +
                                        "Cancel it above before using the " +
                                        "preview switcher."
                                } else {
                                    state.setPreviewPlan(plan.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    notice?.let { message ->
        Dialog(onDismissRequest = { notice = null }) {
            GlassCard(cornerRadius = 20.dp, strong = true, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Info, contentDescription = null,
                            tint = R2.TextPrimary, modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "Membership", color = R2.TextPrimary,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(message, color = R2.TextSecondary, fontSize = 14.sp, lineHeight = 20.sp)
                    Spacer(Modifier.height(18.dp))
                    GlassButton(
                        text = "Got It", filled = true,
                        onClick = { notice = null },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanBadge(text: String) {
    Text(
        text = text, color = R2.OnAccent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(R2.Accent)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun PlanCard(
    state: AppState,
    plan: PlanDefinition,
    isCurrent: Boolean,
    busy: Boolean,
    onInfo: (String) -> Unit,
    onUpgrade: () -> Unit
) {
    val basePrice = (state.planPriceOverrides[plan.id.name] ?: plan.defaultPriceInr)
        .coerceAtLeast(0)
    val effectivePrice = EntitlementManager.priceFor(state, plan.id).coerceAtLeast(0)
    val enabled = state.isPlanEnabled(plan.id)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp),
        cornerRadius = 20.dp,
        strong = isCurrent
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        plan.id.label, color = R2.TextPrimary,
                        fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                    MetaText(plan.tagline, size = 13)
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (effectivePrice != basePrice) {
                        Text(
                            "₹$basePrice", color = R2.TextMuted, fontSize = 13.sp,
                            textDecoration = TextDecoration.LineThrough
                        )
                    }
                    Text(
                        // A paid plan priced 0 by admin override must not
                        // read "Free" as if it were the Free plan.
                        if (plan.id == PlanId.FREE) "Free"
                        else if (basePrice == 0) "₹0"
                        else "₹$effectivePrice",
                        color = R2.TextPrimary, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, fontFamily = R2.DisplayFont, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    if (basePrice > 0) MetaText("per month", color = R2.TextMuted, size = 11)
                }
            }
            Spacer(Modifier.height(16.dp))
            plan.features.forEach { feature ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (feature.availableNow) Icons.Filled.Check else Icons.Filled.Lock,
                        contentDescription = null,
                        tint = if (feature.availableNow) Color(0xFF9AE6B4) else R2.TextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        feature.text +
                            if (feature.availableNow) "" else " — coming soon",
                        color = if (feature.availableNow) R2.TextPrimary else R2.TextSecondary,
                        fontSize = 13.sp, lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(9.dp))
            }
            Spacer(Modifier.height(8.dp))
            when {
                isCurrent -> GlassButton(
                    text = "Current Plan",
                    icon = Icons.Filled.Check,
                    onClick = {
                        onInfo(
                            "You are on the ${plan.id.label} plan" +
                                if (state.planSource == PlanSource.PREVIEW &&
                                    plan.id != PlanId.FREE
                                ) {
                                    " (local preview for testing entitlements — not a purchase)."
                                } else {
                                    "."
                                }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                plan.id == PlanId.FREE -> GlassButton(
                    text = "Included for Everyone",
                    onClick = {
                        onInfo(
                            "Free is included for every R2 PRO account. " +
                                "Cancel a paid or preview plan above to return to it."
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                !enabled -> GlassButton(
                    text = "Currently Unavailable",
                    icon = Icons.Filled.Lock,
                    onClick = onUpgrade,
                    modifier = Modifier.fillMaxWidth()
                )
                else -> GlassButton(
                    text = if (busy) "Please wait..." else "Upgrade to ${plan.id.label}",
                    icon = Icons.Filled.WorkspacePremium,
                    filled = true,
                    enabled = !busy,
                    onClick = onUpgrade,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (plan.id != PlanId.FREE && !isCurrent) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (PaymentsConfig.configured) Color(0xFF9AE6B4) else Color(0xFFFFD479))
                    )
                    Spacer(Modifier.width(6.dp))
                    MetaText(
                        if (PaymentsConfig.configured) {
                            "Secure checkout via Razorpay"
                        } else {
                            "Preview — payments not configured"
                        },
                        color = R2.TextMuted, size = 11
                    )
                }
            }
        }
    }
}

private val dateFormatter: java.time.format.DateTimeFormatter =
    java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
        .withZone(java.time.ZoneId.systemDefault())

private fun formatDate(epochMs: Long): String {
    if (epochMs <= 0) return "—"
    return dateFormatter.format(java.time.Instant.ofEpochMilli(epochMs))
}
