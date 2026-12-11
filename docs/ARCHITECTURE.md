# R2 PRO — Architecture

Version documented: **2.0.0 (versionCode 5)**  
Application ID: `com.gyan.r2pro`  
Platform: native Android, Kotlin + Jetpack Compose, Media3 ExoPlayer 1.4.1  
SDK: minSdk 26, target/compileSdk 34; AGP 8.5.2, Kotlin 2.0.21,
Compose BOM 2024.09.00.

## Design principle

R2 PRO is local-first today and backend-ready by structure. The bundled
catalog, library, profiles, membership entitlements, social state,
downloads, discovery and admin preview all work on-device. Supabase, TMDB,
licensed streaming, Razorpay checkout, Realtime, server AI and push remain
**NOT CONFIGURED** until the owner supplies real accounts/credentials and
the corresponding integration work is completed and tested. The UI labels
those states instead of faking success.

## Module map

There is one Android application module (`source-native/app`). Code is
organized by package rather than Gradle submodules:

| Area | Files | Responsibility |
|---|---|---|
| App shell | `MainActivity.kt` | Single activity, navigation state, floating glass dock, notifications entry, locale wrapper, PiP session hooks |
| Catalog model | `data/Catalog.kt` | `TitleItem`, episodes, availability/play guard, region + age visibility, bundled original catalog, backend config switches, catalog repository boundary |
| App state | `data/AppState.kt` | Compose-observable local state, JSON persistence, profiles/parental controls, admin catalog edits, sync orchestration, notifications, audit/jobs state |
| Discovery | `data/Discovery.kt`, `ui/Discovery.kt` | NL query parser, typo matching, smart search, recommendations, Ask R2 local assistant, metadata-quality checks |
| Membership | `data/Membership.kt`, `ui/Membership.kt` | Plans, promo/payment records, entitlement resolution, quality/download/watch-party/profile gates, checkout boundary |
| Social/profiles | `data/Social.kt`, `ui/Social.kt`, `ui/Profiles.kt` | Reviews, collections/share codec, friends, watch-party rooms/chat, notifications, local profiles, parental PIN hashing, languages/regions |
| Downloads | `data/Downloads.kt`, `ui/Downloads.kt` | HTTP downloads to app-private storage, pause/resume/cancel, storage accounting, offline playback source |
| Remote clients | `data/RemoteClients.kt` | Supabase Auth/PostgREST/Edge Function client, TMDB client, AniList GraphQL client, metadata cache, Keystore-backed token encryption, playback-source providers |
| UI | `ui/Glass.kt`, `ui/Artwork.kt`, `ui/HomeExplore.kt`, `ui/DetailsPlayer.kt`, `ui/LibraryProfile.kt`, `ui/Admin.kt` | Liquid Glass design system, procedural artwork, Home/Explore/Search, Details/ExoPlayer, My List/Profile/Settings, Admin/Control Center |
| Backend | `backend/supabase/migrations/001`–`004`, `backend/supabase/functions/*` | PostgreSQL schema + RLS, signed-playback-url, create-order and razorpay-webhook Edge Function structure |
| Tests | `app/src/test/java/com/gyan/r2pro/` | Pure JVM unit tests for parser, fuzzy search, recommendations, share codec, entitlements, PIN hashing, availability and visibility |

## Data flow

### Local catalog and library

1. `Catalog.titles` provides 24 original fictional titles.
2. `AppState.catalogTitles` starts from that catalog and can be modified by
   the local Admin preview; edits persist in `r2pro_library.json`.
3. `CatalogVisibility.visible(...)` applies published + age-cap + territory
   rules. Home, Explore, Search, recommendations, Ask R2 and Similar use
   `AppState.visibleTitles`.
4. My List, favorites, likes/not-interested, progress, history, searches,
   settings, profiles, social state, membership state and admin state are
   held as Compose state in `AppState` and saved to private JSON storage.
5. Downloads write media files to app-private storage; records persist with
   the library JSON. Interrupted downloads restore as paused.

### Metadata

- AniList is a public GraphQL metadata source and needs no key. Results are
  mapped to `TitleItem` with `Availability.METADATA_ONLY`.
- TMDB uses the same mapping when `BackendConfig.TMDB_API_KEY` is supplied.
- Metadata responses use `MetadataCache` (memory + disk, six-hour TTL).
- Metadata never enables Play. Only `SAMPLE_PREVIEW` or
  `LICENSED_AVAILABLE` with an asset can play.

### Playback

1. Player first checks for a completed offline download.
2. Otherwise `PlaybackProviders.current()` selects:
   - `LocalPlaybackProvider` when Supabase is not configured: labelled
     sample for sample titles, direct licensed URL only when a licensed
     asset reference exists, otherwise `null` with a blocked reason.
   - `SignedUrlPlaybackProvider` when Supabase is configured: licensed
     titles request a temporary URL from the `signed-playback-url` Edge
     Function; sample titles still use the labelled sample.
3. ExoPlayer track selection enforces the plan quality cap with
   `setMaxVideoSize`, including Auto. Locked quality options are disabled
   in the player menu.
4. Progress/history are saved locally and sync best-effort when Supabase is
   configured and the user is signed in.

### Auth and sync

- `SupabaseClient` implements email sign-up/sign-in/refresh/sign-out,
  PostgREST upsert/delete/select and signed-playback-url calls.
- Refresh tokens are encrypted with Android Keystore (`SecureStore`) before
  being written into the library JSON. Backup rules exclude that file.
- Local state remains the source of truth; sync is best-effort and RLS is
  the server-side authorization boundary.
- Without `SUPABASE_URL` + `SUPABASE_ANON_KEY`, auth/sync calls fail with a
  clear NOT CONFIGURED error and the local profile continues.

### Membership and payments

- `EntitlementManager` resolves the effective plan from plan id + expiry.
  Expired paid/preview plans fall back to Free.
- Quality, downloads, Watch Party hosting and profile count read the same
  entitlement resolution.
- Preview-plan switching is labelled testing-only and is not a purchase.
- `CheckoutProvider` is the Razorpay boundary. Until the Razorpay Android
  SDK checkout is integrated, `PaymentsConfig.configured` stays false even
  if a public key id is present, so the UI cannot claim checkout is ready.
- Server-side order creation and webhook-verified entitlement grants are
  structured in Edge Functions; the client never grants itself a plan.

### Admin and control center

- Admin is an in-app local preview with role/permission checks in code.
- It can edit the local catalog, genres, home sections, plans/promos,
  reports, errors, featured/banner config, audit log, backup export/import
  and local automation jobs.
- Server-side admin requires Supabase `admin_roles` rows and RLS. Local
  preview mode is labelled and must not be treated as production admin
  security.

## Configuration switches

| Switch | Location | Current state | Effect when configured |
|---|---|---|---|
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | `BackendConfig` | NOT CONFIGURED | Enables Supabase auth, PostgREST sync, signed-url provider selection, Realtime readiness flag |
| `TMDB_API_KEY` | `BackendConfig` | NOT CONFIGURED | Enables TMDB metadata client |
| `ANILIST_ENDPOINT` | `BackendConfig` | Public endpoint set | AniList metadata reads |
| `SIGNED_URL_FUNCTION` | `BackendConfig` | `signed-playback-url` | Edge Function name for licensed playback URLs |
| `RAZORPAY_KEY_ID` | `PaymentsConfig` | NOT CONFIGURED | Public key id only; checkout still requires SDK integration (`checkoutReady=false`) |
| `AI_PROVIDER_ENDPOINT` | `AiDiscoveryConfig` | NOT CONFIGURED | Optional server AI; local catalog engine is active fallback |
| Streaming provider secrets | Edge Function secrets | NOT CONFIGURED | Required before signed licensed URLs can be minted |
| Play upload keystore | CI secrets | NOT CONFIGURED | Required before Play submission; release is debug-signed for testing |

Public values should be injected through build config/CI secrets. Private
keys (Supabase service role, Razorpay secret/webhook secret, streaming
signing keys) must only live in Edge Function secrets.

## Build and release flow

GitHub Actions workflow `source-native/.github/workflows/build-apk.yml`:

1. JDK 17 + Gradle 8.7.
2. `gradle testDebugUnitTest` — failure blocks artifacts.
3. `gradle assembleDebug assembleRelease bundleRelease`.
4. Upload `R2Pro-v2.0.0-apk` (debug APK + arm64-v8a/x86_64 release APKs)
   and `R2Pro-v2.0.0-aab`.

No Gradle wrapper is bundled. Release uses R8 + resource shrinking and ABI
splits. Release signing is a debug fallback until a real upload keystore is
configured; that is installable for testing, not Play-publishable.

## Known architectural limits

- Single-module app; `AppState` is large and owns many local domains.
- Local JSON persistence is not a transactional database.
- Admin preview permissions are client-side until Supabase RLS is live.
- Social/watch-party/multi-device behavior is local-first; realtime sync is
  not implemented.
- Full Hindi string coverage is core UI only; other listed languages are
  structured as coming soon.
- On-device behavior is NOT TESTED until install confirmation and device QA.
