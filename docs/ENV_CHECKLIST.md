# R2 PRO — Environment & Secrets Checklist

Rule zero: **secrets never ship in the Android app and never get committed
to source.** Public identifiers (anon key, Razorpay key id) are injected
via CI secrets/build config; private keys live only in Supabase Edge
Function secrets.

## Android app build config (public values, inject via CI secrets)

| Name | Where it goes | Status |
|---|---|---|
| `SUPABASE_URL` | `BackendConfig.SUPABASE_URL` | NOT CONFIGURED |
| `SUPABASE_ANON_KEY` | `BackendConfig.SUPABASE_ANON_KEY` (public; RLS protects data) | NOT CONFIGURED |
| `TMDB_API_KEY` | `BackendConfig.TMDB_API_KEY` | NOT CONFIGURED |
| `RAZORPAY_KEY_ID` | `PaymentsConfig.RAZORPAY_KEY_ID` (public key id only) | NOT CONFIGURED |
| `AI_PROVIDER_ENDPOINT` | `AiDiscoveryConfig.AI_PROVIDER_ENDPOINT` (optional, Stage 10) | NOT CONFIGURED |

## Supabase Edge Function secrets (private — server only)

| Secret | Used by | Status |
|---|---|---|
| `SUPABASE_URL` | all functions (auto-injected) | — |
| `SUPABASE_ANON_KEY` | signed-playback-url, create-order (auto-injected) | — |
| `SUPABASE_SERVICE_ROLE_KEY` | all functions (auto-injected; bypasses RLS) | — |
| `STREAMING_PROVIDER` | signed-playback-url | NOT CONFIGURED |
| `STREAMING_SIGNING_KEY_ID` | signed-playback-url | NOT CONFIGURED |
| `STREAMING_SIGNING_PRIVATE_KEY` | signed-playback-url | NOT CONFIGURED |
| `RAZORPAY_KEY_ID` | create-order | NOT CONFIGURED |
| `RAZORPAY_KEY_SECRET` | create-order | NOT CONFIGURED |
| `RAZORPAY_WEBHOOK_SECRET` | razorpay-webhook | NOT CONFIGURED |

Set with: `supabase secrets set NAME=value` (values from the owner's
provider dashboards; never paste them into chat, docs or source).

## CI secrets (GitHub Actions)

| Secret | Purpose | Status |
|---|---|---|
| `ANDROID_KEYSTORE_BASE64` | Play upload keystore (base64) | NOT CONFIGURED — debug signing fallback in use |
| `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD` | release signing | NOT CONFIGURED |
| App public config values above | injected at build time | NOT CONFIGURED |

## Accounts the owner must create (cannot be delegated)

1. Supabase project (backend + auth + database)
2. TMDB API key (movie/TV metadata; respect TMDB terms + attribution)
3. Licensed streaming provider account + content licenses
4. Razorpay account with KYC (payments; test mode first)
5. Google Play Console developer account (publishing)
6. Upload keystore (generated locally, backed up offline)

## Rotation

- Leaked anon key: rotate in Supabase dashboard, rebuild app. RLS limits
  damage; still rotate.
- Leaked service-role/Razorpay secret: rotate immediately in the provider
  dashboard and update Edge Function secrets; audit `payments` and
  `subscriptions` for grants you did not expect.
- Lost upload keystore: contact Play support for upload-key reset (only
  possible with Play App Signing enrolled).
