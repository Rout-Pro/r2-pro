// R2 PRO — signed-playback-url Edge Function (Stage 5 structure)
//
// Purpose: verify the caller's entitlement server-side and return a
// temporary signed playback URL for a LICENSED asset. The Android app calls
// POST /functions/v1/signed-playback-url with { titleId, episode } and the
// user's JWT; it never holds provider credentials.
//
// STATUS: NOT CONFIGURED. To activate:
//   1. Create the Supabase project and apply ../migrations/001_init.sql
//   2. supabase functions deploy signed-playback-url
//   3. Set secrets (never commit real values):
//        supabase secrets set STREAMING_PROVIDER=mux
//        supabase secrets set STREAMING_SIGNING_KEY_ID=...
//        supabase secrets set STREAMING_SIGNING_PRIVATE_KEY=...
//      (SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY are injected automatically;
//       the service-role key must only ever exist here, server-side.)
//   4. Add licensed rows to video_assets with processing_status='READY'.
//
// Until a licensed asset exists for a title this function returns 404 —
// it must never invent or scrape a stream.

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
  const provider = Deno.env.get("STREAMING_PROVIDER");
  if (!supabaseUrl || !serviceRoleKey) {
    return json(503, { message: "Backend NOT CONFIGURED" });
  }

  // Authenticate the caller with their JWT.
  const authHeader = req.headers.get("Authorization") ?? "";
  const userClient = createClient(supabaseUrl, Deno.env.get("SUPABASE_ANON_KEY") ?? "", {
    global: { headers: { Authorization: authHeader } },
  });
  const { data: userData, error: userError } = await userClient.auth.getUser();
  if (userError || !userData.user) return json(401, { message: "Sign in required" });

  let titleId = "";
  let episode = 0;
  try {
    const body = await req.json();
    titleId = String(body.titleId ?? "");
    episode = Number(body.episode ?? 0);
  } catch {
    return json(400, { message: "Invalid JSON body" });
  }
  if (!titleId) return json(400, { message: "titleId is required" });

  // Service-role client for asset lookup (RLS bypass stays server-side).
  const admin = createClient(supabaseUrl, serviceRoleKey);

  // TODO(Stage 9): verify membership entitlement for userData.user.id here
  // (subscriptions table) before minting a URL.

  // Find the catalog row by slug across movies/anime/series, then its asset.
  // Episode assets resolve through seasons/episodes; movie assets directly.
  const { data: movie } = await admin
    .from("movies")
    .select("id, availability, published")
    .eq("slug", titleId)
    .maybeSingle();

  let assetQuery = admin
    .from("video_assets")
    .select("provider, provider_asset_id, playback_id, format, processing_status, license_ends_at")
    .eq("processing_status", "READY")
    .limit(1);

  if (movie) {
    if (!movie.published || movie.availability !== "LICENSED_AVAILABLE") {
      return json(404, { message: "No licensed playback asset for this title" });
    }
    assetQuery = assetQuery.eq("movie_id", movie.id);
  } else {
    // Series/anime episode path.
    const { data: ep } = await admin
      .from("episodes")
      .select("id, published, seasons!inner(series_id, anime_id)")
      .eq("episode_number", episode)
      .limit(1)
      .maybeSingle();
    if (!ep || !ep.published) {
      return json(404, { message: "No licensed playback asset for this episode" });
    }
    assetQuery = assetQuery.eq("episode_id", ep.id);
  }

  const { data: assets, error: assetError } = await assetQuery;
  if (assetError) return json(500, { message: "Asset lookup failed" });
  const asset = assets?.[0];
  if (!asset) return json(404, { message: "No licensed playback asset for this title" });

  if (asset.license_ends_at && new Date(asset.license_ends_at) < new Date()) {
    return json(410, { message: "License for this title has expired" });
  }

  if (!provider) {
    return json(503, {
      message:
        "Streaming provider NOT CONFIGURED — set STREAMING_PROVIDER and signing secrets",
    });
  }

  // TODO(Stage 5): mint the provider signed URL here, e.g. for Mux:
  //   const token = await signMuxPlaybackToken(asset.playback_id, signingKeyId, privateKey);
  //   return json(200, { url: `https://stream.mux.com/${asset.playback_id}.m3u8?token=${token}` });
  // For Cloudflare Stream / S3+CloudFront, sign per provider docs.
  // Expiry should be short (e.g. 2 hours) and bound to this user/session.
  return json(503, {
    message: `Signed URL minting for provider '${provider}' is not implemented yet`,
  });
});
