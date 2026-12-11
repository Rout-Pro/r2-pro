# R2 PRO — API Integration

Status at v2.0.0: AniList public metadata is implemented without a key.
Supabase, TMDB, licensed streaming, Razorpay checkout, Realtime, server AI
and push are **NOT CONFIGURED** unless explicitly stated otherwise below.

## Supabase Auth

Client: `SupabaseClient` in `data/RemoteClients.kt`  
Base: `BackendConfig.SUPABASE_URL` (empty today)  
Headers: `apikey: <anon key>`, `Authorization: Bearer <access token or anon key>`

| Operation | Endpoint | Notes |
|---|---|---|
| Sign up | `POST /auth/v1/signup` | Email/password JSON |
| Sign in | `POST /auth/v1/token?grant_type=password` | Email/password JSON |
| Refresh | `POST /auth/v1/token?grant_type=refresh_token` | Refresh token JSON |
| Sign out | `POST /auth/v1/logout` | Best-effort |

Activation: create a Supabase project, apply migrations 001–004, inject
project URL + anon key through build config/CI secrets, configure email
auth/redirects in Supabase, then test signup/sign-in/refresh/sign-out on a
device. The service-role key must never ship in the app.

## Supabase PostgREST

| Operation | Endpoint pattern | Notes |
|---|---|---|
| Upsert | `POST /rest/v1/{table}?on_conflict={columns}` | `Prefer: resolution=merge-duplicates,return=minimal` |
| Delete | `DELETE /rest/v1/{table}?{filter}` | Caller supplies PostgREST filter query |
| Select | `GET /rest/v1/{table}?{query}` | Returns JSON array |

RLS is the authorization boundary. Client code must only request rows the
signed-in user is allowed to access. Live RLS behavior is NOT TESTED until
a project exists and migrations are applied.

## Supabase Edge Functions

| Function | Client call | Server responsibility | Status |
|---|---|---|---|
| `signed-playback-url` | `POST /functions/v1/signed-playback-url` with `{titleId, episode}` | Verify JWT, entitlement, asset readiness, license window/territory; mint temporary provider URL | Structure only; entitlement + provider signing TODO |
| `create-order` | Intended `POST /functions/v1/create-order` with user JWT | Server-side plan/promo pricing; create Razorpay order; record pending payment | Structure only; not called by Android checkout yet |
| `razorpay-webhook` | Razorpay server webhook, `--no-verify-jwt` | HMAC signature verification; idempotent payment/subscription grants | Structure only; refund-expiry TODO |

Secrets belong in Supabase Edge Function secrets: service-role key,
streaming provider/signing secrets, Razorpay key secret and webhook secret.

## TMDB metadata

Client: `TmdbClient`  
Base: `https://api.themoviedb.org/3`  
Images: `https://image.tmdb.org/t/p` (`w500` posters, `w780` backdrops)  
Auth: `api_key` query parameter from `BackendConfig.TMDB_API_KEY` (empty)

Implemented reads:

- `GET /trending/all/week`
- `GET /movie/popular`, `GET /tv/popular`
- `GET /discover/movie` with optional `with_genres`
- `GET /search/multi?query=...&include_adult=false`
- `GET /movie/{id}?append_to_response=credits`
- `GET /tv/{id}?append_to_response=credits`
- `GET /tv/{id}/season/{season}` for up to five seasons
- `GET /movie/{id}/similar`, `GET /tv/{id}/similar`

Responses are cached for six hours. Mapped titles are always
`METADATA_ONLY`; TMDB metadata does not grant streaming rights. Activation
requires the owner's TMDB API key and compliance with TMDB attribution and
terms. Moving the key behind a server proxy should be evaluated before a
commercial launch.

## AniList metadata

Client: `AniListClient`  
Endpoint: `POST https://graphql.anilist.co`  
Auth: none for public reads.

Implemented GraphQL `Page.media(type: ANIME, sort: TRENDING_DESC, search:)`
query returning id, romaji/english title, description, cover/banner,
average score, season year, genres, episode count/duration and adult flag.
Results map to `METADATA_ONLY` anime titles and use the metadata cache.
Live device behavior is NOT TESTED until install confirmation.

## Licensed streaming

Current playable source:

- Bundled original titles use a clearly labelled sample preview stream:
  `https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4`
  (Blender open movie). This is for player testing only.
- `LICENSED_AVAILABLE` titles with a direct HTTPS asset reference can play
  through `LocalPlaybackProvider`.
- When Supabase is configured, licensed titles should use
  `SignedUrlPlaybackProvider` and the `signed-playback-url` Edge Function.

Activation requires all of the following:

1. A licensed video hosting/streaming provider account.
2. Content R2 PRO owns or has written permission to stream.
3. `video_assets` rows with provider asset/playback ids, format
   (HLS/DASH/MP4), territories, license window and `READY` status.
4. Provider signing implementation in `signed-playback-url`.
5. Entitlement, age-cap, territory and license-expiry checks server-side.
6. Device playback tests for HLS/DASH/MP4, subtitles, audio tracks,
   quality caps, PiP, resume, errors and signed-URL expiry.

Never use scraped or unauthorized streaming URLs.

## Razorpay payments

Current Android state:

- `PaymentsConfig.RAZORPAY_KEY_ID` is empty.
- Razorpay Android SDK checkout is not integrated.
- `PaymentsConfig.configured` is false until both a key id exists and
  checkout is actually integrated (`checkoutReady=false` today).
- Upgrade taps explain setup and never fake payment success.
- Preview plans are labelled testing-only.

Server structure:

- `create-order` creates orders at `https://api.razorpay.com/v1/orders`
  using server-side pricing/promo validation and records a pending payment.
- `razorpay-webhook` verifies `x-razorpay-signature` with HMAC-SHA256 and
  grants entitlements idempotently after verified payment events.

Activation requires Razorpay account/KYC, test-mode keys, Edge Function
secrets, webhook registration, Android SDK checkout behind
`CheckoutProvider`, and sandbox tests for success/failure/refund/replay
before live keys.

## AI discovery

Current state: local catalog engine is live in code.

- NL parser, typo matching, recommendations and Ask R2 run on-device over
  the real catalog and never invent titles.
- `AiDiscoveryConfig.AI_PROVIDER_ENDPOINT` is empty; server AI is NOT
  CONFIGURED.
- If a server provider is added, it should sit behind an authenticated
  Edge Function proxy, return catalog ids only, and require human review
  for admin metadata suggestions before publishing.

## Realtime, push and other services

- Watch Party realtime sync/remote participants: NOT CONFIGURED; needs
  Supabase Realtime channels, presence, playback-state authorization and
  multi-device tests.
- Push notifications: NOT CONFIGURED; needs FCM project, token storage,
  server send path and notification permission QA.
- Crash/analytics monitoring: not integrated; decide provider and privacy
  disclosure before launch.
