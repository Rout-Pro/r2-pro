// R2 PRO — razorpay-webhook Edge Function (Stage 9 structure)
//
// Purpose: receive Razorpay webhooks, VERIFY the signature with the webhook
// secret, and only then mark payments PAID and grant/extend subscriptions.
// This is the single place entitlements are granted — the Android client
// can never grant itself a plan.
//
// STATUS: NOT CONFIGURED. To activate:
//   1. Deploy: supabase functions deploy razorpay-webhook --no-verify-jwt
//      (Razorpay cannot send a Supabase JWT; signature verification below
//       is the authentication.)
//   2. In the Razorpay dashboard add a webhook pointing at
//      https://<project-ref>.supabase.co/functions/v1/razorpay-webhook
//      with events: payment.captured, payment.failed, refund.processed.
//   3. Set secrets (never commit real values):
//        supabase secrets set RAZORPAY_WEBHOOK_SECRET=...
//      (SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY are injected automatically.)
//   4. Test in Razorpay test mode end-to-end before enabling live keys.
//
// Until the secret exists this returns 503 and grants nothing.

import { createClient } from "jsr:@supabase/supabase-js@2";

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

/** Constant-time hex comparison for signature checks. */
function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function hmacSha256Hex(secret: string, payload: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const sig = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(payload));
  return Array.from(new Uint8Array(sig))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json(405, { message: "Method not allowed" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const webhookSecret = Deno.env.get("RAZORPAY_WEBHOOK_SECRET");
  if (!supabaseUrl || !serviceRoleKey || !webhookSecret) {
    return json(503, { message: "Payments NOT CONFIGURED" });
  }

  const rawBody = await req.text();
  const signature = req.headers.get("x-razorpay-signature") ?? "";
  const expected = await hmacSha256Hex(webhookSecret, rawBody);
  if (!timingSafeEqual(signature, expected)) {
    return json(400, { message: "Invalid webhook signature" });
  }

  let event: any;
  try {
    event = JSON.parse(rawBody);
  } catch {
    return json(400, { message: "Invalid JSON" });
  }

  const admin = createClient(supabaseUrl, serviceRoleKey);
  const payment = event?.payload?.payment?.entity;
  const orderId: string | undefined = payment?.order_id;
  if (!orderId) return json(200, { received: true, ignored: "no order id" });

  const { data: record } = await admin
    .from("payments").select("*").eq("provider_order_id", orderId).single();
  if (!record) return json(200, { received: true, ignored: "unknown order" });

  if (event.event === "payment.captured") {
    // Idempotent: a replayed webhook must not double-grant.
    if (record.status === "PAID") return json(200, { received: true, duplicate: true });

    await admin.from("payments")
      .update({
        status: "PAID",
        provider_payment_id: payment.id,
        updated_at: new Date().toISOString(),
      })
      .eq("id", record.id);

    const periodEnd = new Date(Date.now() + 30 * 24 * 60 * 60 * 1000);
    await admin.from("subscriptions").insert({
      user_id: record.user_id,
      plan_id: record.plan_id,
      status: "ACTIVE",
      provider: "razorpay",
      current_period_end: periodEnd.toISOString(),
    });

    if (record.promo_code) {
      const { data: promo } = await admin
        .from("promo_codes").select("*").eq("code", record.promo_code).single();
      if (promo) {
        await admin.from("promo_redemptions").upsert({
          user_id: record.user_id,
          code: record.promo_code,
          plan_id: record.plan_id,
          percent_off: promo.percent_off,
        }, { onConflict: "user_id,code" });
      }
    }
    return json(200, { received: true, granted: record.plan_id });
  }

  if (event.event === "payment.failed") {
    await admin.from("payments")
      .update({ status: "FAILED", updated_at: new Date().toISOString() })
      .eq("id", record.id);
    return json(200, { received: true });
  }

  if (event.event === "refund.processed") {
    await admin.from("payments")
      .update({ status: "REFUNDED", updated_at: new Date().toISOString() })
      .eq("id", record.id);
    // TODO(Stage 9 live): expire the matching subscription on full refund.
    return json(200, { received: true });
  }

  return json(200, { received: true, ignored: event.event });
});
