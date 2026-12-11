// R2 PRO — create-order Edge Function (Stage 9 structure)
//
// Purpose: create a Razorpay order SERVER-SIDE for a membership purchase.
// The Android app calls POST /functions/v1/create-order with
// { planId, promoCode? } and the user's JWT. Price is read from the plans
// table (never trusted from the client), promo discount is validated and
// applied here, and only { orderId, keyId, amount } go back to the client.
// Entitlement is granted later, exclusively by razorpay-webhook after
// signature verification — never by the client claiming success.
//
// STATUS: NOT CONFIGURED. To activate:
//   1. Create the Supabase project, apply migrations 001 + 002.
//   2. Create a Razorpay account (test mode first), get key id + secret.
//   3. supabase functions deploy create-order
//   4. Set secrets (never commit real values):
//        supabase secrets set RAZORPAY_KEY_ID=rzp_test_...
//        supabase secrets set RAZORPAY_KEY_SECRET=...
//      (SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY are injected automatically;
//       the service-role key and Razorpay secret must only ever exist here.)
//   5. Put the PUBLIC key id into the app build config
//      (PaymentsConfig.RAZORPAY_KEY_ID via CI secrets).
//
// Until secrets exist this returns 503 NOT CONFIGURED and creates nothing.

import { createClient } from "jsr:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json(405, { message: "Method not allowed" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const razorpayKeyId = Deno.env.get("RAZORPAY_KEY_ID");
  const razorpaySecret = Deno.env.get("RAZORPAY_KEY_SECRET");
  if (!supabaseUrl || !serviceRoleKey || !razorpayKeyId || !razorpaySecret) {
    return json(503, { message: "Payments NOT CONFIGURED" });
  }

  // Authenticate the caller with their JWT.
  const authHeader = req.headers.get("Authorization") ?? "";
  const userClient = createClient(supabaseUrl, Deno.env.get("SUPABASE_ANON_KEY") ?? "", {
    global: { headers: { Authorization: authHeader } },
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) return json(401, { message: "Unauthorized" });
  const userId = userData.user.id;

  let planId = "";
  let promoCode: string | null = null;
  try {
    const body = await req.json();
    planId = String(body.planId ?? "");
    promoCode = body.promoCode ? String(body.promoCode).toUpperCase() : null;
  } catch {
    return json(400, { message: "Invalid JSON body" });
  }
  if (!["PREMIUM", "ULTIMATE"].includes(planId)) {
    return json(400, { message: "planId must be PREMIUM or ULTIMATE" });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey);

  // Price comes from the database, never from the client.
  const { data: plan, error: planError } = await admin
    .from("plans").select("*").eq("id", planId).single();
  if (planError || !plan) return json(404, { message: "Plan not found" });
  if (!plan.enabled) return json(409, { message: "Plan is currently unavailable" });

  let amountInr: number = plan.price_inr;

  // Validate + apply promo server-side.
  if (promoCode) {
    const { data: promo } = await admin
      .from("promo_codes").select("*").eq("code", promoCode).single();
    if (!promo || !promo.active) return json(400, { message: "Promo code invalid" });
    if (promo.plan_id !== planId) return json(400, { message: "Promo is for another plan" });
    if (new Date(promo.expires_at).getTime() <= Date.now()) {
      return json(400, { message: "Promo code expired" });
    }
    const { count } = await admin
      .from("promo_redemptions").select("*", { count: "exact", head: true })
      .eq("code", promoCode);
    if ((count ?? 0) >= promo.max_redemptions) {
      return json(400, { message: "Promo code fully redeemed" });
    }
    amountInr = Math.max(0, Math.floor(amountInr * (100 - promo.percent_off) / 100));
  }

  // Create the Razorpay order (amount in paise).
  const auth = btoa(`${razorpayKeyId}:${razorpaySecret}`);
  const orderRes = await fetch("https://api.razorpay.com/v1/orders", {
    method: "POST",
    headers: {
      "Authorization": `Basic ${auth}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      amount: amountInr * 100,
      currency: "INR",
      receipt: `r2pro_${userId.slice(0, 8)}_${Date.now()}`,
      notes: { user_id: userId, plan_id: planId, promo_code: promoCode ?? "" },
    }),
  });
  if (!orderRes.ok) {
    return json(502, { message: "Payment provider order failed" });
  }
  const order = await orderRes.json();

  // Record the pending payment; webhook flips it to PAID.
  await admin.from("payments").insert({
    user_id: userId,
    plan_id: planId,
    amount_inr: amountInr,
    status: "CREATED",
    provider: "razorpay",
    provider_order_id: order.id,
    promo_code: promoCode,
  });

  // Only public values return to the client.
  return json(200, { orderId: order.id, keyId: razorpayKeyId, amountInr, currency: "INR" });
});
