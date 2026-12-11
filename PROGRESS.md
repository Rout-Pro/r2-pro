# R2 PRO — Master Build Progress

Target: 2026-12-12 06:00 IST. Status values: PASS / FIXED / BLOCKED /
NOT CONFIGURED / NOT TESTED. Nothing is marked PASS without evidence.
CI (GitHub Actions) is the compile proof; on-device testing is pending
install confirmation from Gyan.

## Stage 1 — Complete application architecture
- Status: PASS (v1.0.0 built on CI, APK verified with aapt, delivered)
- Home, Explore (Movies/Anime/Series), Search, Details, Player, My List,
  Watch History, Continue Watching, Profile, Settings, Notifications.
- Subscription/membership: Stage 9 (not in this chunk).
- Admin interface: Stage 6 (below).

## Stage 2 — Premium Liquid Glass UI
- Status: PASS (v1.0.0; approved via HTML preview "op hai")
- GlassCard/Button/IconButton/Chip, glass search, dialogs, floating dock,
  procedural fog background + poster art, spring transitions, shimmer.

## Stage 3 — Backend & database (this chunk, v1.1.0)
- SQL migrations: `backend/supabase/migrations/001_init.sql` — profiles,
  movies, anime, series, seasons, episodes, video_assets, subtitles,
  genres + joins, watch_history, watchlist, user_settings, admin_roles,
  content_reports; FKs, indexes, RLS on every table (owner-only private
  rows, public read of published catalog, admin-gated catalog writes,
  admin-only video_assets), signup trigger, is_admin() helper.
  Evidence: file written and reviewed; NOT applied (no project exists).
- Edge Function stub: `backend/supabase/functions/signed-playback-url/`
  (auth check, entitlement TODO, asset lookup, license expiry check,
  provider signing TODO). NOT deployed.
- Android client: `data/RemoteClients.kt` SupabaseClient (email sign
  up/in/refresh/sign out, PostgREST upsert/delete/select) over
  HttpURLConnection; session refresh token encrypted with Android
  Keystore; watchlist/progress/settings sync when configured.
- Email auth UI wired in SignInScreen; when unconfigured it says
  NOT CONFIGURED and local profile continues.
- Status: structure PASS (static), live backend BLOCKED / NOT CONFIGURED —
  needs Supabase project URL + anon key (app) and service-role key
  (Edge Function secrets only).

## Stage 4 — Metadata (this chunk, v1.1.0)
- TMDB client: trending, popular movies/series, discover, search,
  details+credits, TV seasons/episodes, similar; disk+memory cache.
  NOT CONFIGURED — needs TMDB API key.
- AniList GraphQL client: trending + search anime, no key required;
  wired into Explore "Metadata Sources" panel with real network calls.
  NOT TESTED on device (no install confirmation yet).
- Availability model on every title: METADATA_ONLY / LICENSED_AVAILABLE /
  COMING_SOON / UNAVAILABLE (+ SAMPLE_PREVIEW for bundled originals).
  Badge on details + poster cards; Play enabled only for licensed asset
  or labelled sample; blocked reason shown honestly.
- Remote poster/backdrop loading for metadata titles; procedural art
  remains fallback.
- Status: structure PASS (static); TMDB BLOCKED on API key; AniList
  implemented, NOT TESTED on device.

## Stage 5 — Video streaming engine (this chunk, v1.1.0)
- Player hardening: Picture-in-Picture (manifest flag, Home-press entry,
  PiP play/pause RemoteAction), previous episode, buffering indicator,
  error state with retry + local error log, quality/audio/subtitle
  selection from real ExoPlayer tracks (sample = single quality, labelled;
  no fake caption line), skip intro only from episode timing metadata,
  autoplay-next preference, resume + progress sync via repository layer.
- Signed-URL provider interface: LocalPlaybackProvider now,
  SignedUrlPlaybackProvider when Supabase configured (Edge Function).
- Status: PASS (static) for player; licensed streaming BLOCKED — needs a
  licensed provider account + signing secrets + licensed assets.
  Sample stream remains the clearly labelled Blender open movie.

## Stage 6 — Admin dashboard (this chunk, v1.1.0)
- In-app Admin Panel from Profile: local preview mode toggle (labelled),
  role selector (Super Admin / Content Manager / Moderator / Analytics
  Viewer) with permission checks in code gating every tab/action.
- Working on local catalog: add/edit/delete title (all metadata fields,
  availability, licensed asset reference), seasons/episodes editor
  (incl. intro timing), publish/unpublish, featured/banner selection,
  genre management, Home section toggle + reorder, local stats overview,
  content reports queue (Report action on Details), playback error log,
  system health (storage, catalog size, backend/TMDB config status),
  reset-to-bundled. Changes persist and reflect immediately app-wide.
- Status: PASS (static) local; server-side admin BLOCKED on Supabase
  project + admin_roles rows (RLS policies already written).

## Verification (this chunk)
- Brace/paren/bracket balance 0 in all 10 Kotlin files (6,505 lines).
- Icon import coverage checked; all Material vector icons; zero unicode
  glyph/emoji icons; no gradlew files; manifest has PiP flag +
  INTERNET/ACCESS_NETWORK_STATE; version 1.1.0 / code 2.
- No hardcoded keys (scan clean); no unauthorized streaming sources
  (only URL in codebase is the labelled sample + public metadata APIs).
- Compilation NOT claimed — parent runs CI next.

## Blocked / credentials needed
1. Supabase project URL + anon key → activates auth + sync + server admin.
2. Supabase service-role key → Edge Function secrets only, never in app.
3. TMDB API key → activates movie/TV metadata.
4. Licensed streaming provider + signing keys + licensed assets →
   activates real playback + signed URLs.
5. Razorpay account + keys (Stage 9 structure done in v1.2.0; charging
   NOT CONFIGURED), Play upload keystore (Stage 7 release is debug-signed
   until configured).


## Stage 7 — Release configuration (this chunk, v1.2.0)
- Release build type: R8 minify + resource shrinking, conservative
  proguard-rules.pro (app package, Compose, Media3, DataStore, enums
  persisted by name, framework callbacks), debug signing fallback with
  explicit comments (NO invented keystore; real upload key required for
  Play — steps in docs/DEPLOYMENT.md).
- ABI splits arm64-v8a + x86_64, no universal APK; AAB via bundleRelease.
- Adaptive icon (vector R2 monogram on black glass gradient) + round icon
  wired in manifest; minSdk 26 so anydpi-v26 covers all installs.
- Workflow builds debug APK + release APKs + release AAB in one run;
  artifacts R2Pro-v1.2.0-apk and R2Pro-v1.2.0-aab (if-no-files-found: error).
- Security pass: network_security_config blocks cleartext everywhere;
  backup/data-extraction rules exclude r2pro_library.json (holds the
  Keystore-encrypted refresh token); input validation on auth forms
  (email format, password length), admin title editor (title/description
  length, year/rating/popularity ranges, https-only asset URLs), plan
  prices and promo codes; metadata panel already surfaces network errors.
- Status: structure PASS (static). R8 release compile NOT TESTED until CI
  runs assembleRelease/bundleRelease — riskiest step, keeps are conservative.
  Play submission BLOCKED on real upload keystore + Play Console account.

## Stage 8 — Launch preparation docs (this chunk, v1.2.0)
- docs/DEPLOYMENT.md, ENV_CHECKLIST.md, PLAY_LISTING.md,
  PRIVACY_POLICY.md (marked DRAFT, legal review required),
  RELEASE_NOTES.md (v1.0.0–v1.2.0), SUPPORT_CHECKLIST.md.
- Honest placeholders only ([SUPPORT EMAIL] etc.); no invented company
  details, no claims about unconfigured services.
- Status: PASS (docs written). Publishing BLOCKED on owner accounts +
  legal review of the privacy policy.

## Stage 9 — Membership & monetization (this chunk, v1.2.0)
- Free/Premium/Ultimate plans with honest feature matrix (coming-soon
  features labelled), Membership screen from Profile: current plan +
  expiry state, upgrade/cancel flows, promo redemption, payment history
  (honest empty state), clearly labelled preview-plan switcher for
  entitlement testing (never presented as a purchase).
- EntitlementManager: plan + expiry resolution (expired falls back to
  Free), real quality-cap gate wired into Profile playback-quality picker
  (Free 720p / Premium+ 1080p), download + watch-party entitlements
  decided for Stages 11–12.
- Razorpay structure: PaymentsConfig NOT CONFIGURED; CheckoutProvider
  boundary returns setup explanation, never fake success;
  backend create-order (server-side pricing + promo validation) and
  razorpay-webhook (HMAC signature verification, idempotent plan grants)
  Edge Functions; 002_membership.sql (plans/subscriptions/payments/
  promo_codes/promo_redemptions + RLS; clients cannot write subscriptions
  or payments).
- Admin Plans tab (Super Admin via new MANAGE_PLANS permission): plan
  prices + availability, promo code CRUD, redemption counts, payment
  records. Promo redemption records locally and reserves the discount;
  it never grants a plan by itself.
- Status: structure + local entitlements PASS (static); charging BLOCKED /
  NOT CONFIGURED — needs Razorpay account (KYC), key id in build config,
  key secret + webhook secret in Edge Function secrets, webhook registered,
  Razorpay Android SDK checkout behind CheckoutProvider, sandbox test pass.

## Stage 10 — AI personalization & smart discovery (this chunk, v1.2.0)
- Natural-language search parser (type/genre/mood/language/dub-sub/year/
  top-rated/runtime/recency) with removable interpreted-filter chips,
  typo-tolerant matching (edit distance) over titles/genres/cast, and
  live suggestions. Works over the real catalog only.
- RecommendationEngine: score-based (favorites, likes, recency-weighted
  history, genre/type affinity, language, popularity, freshness);
  not-interested always excluded; powers Recommended For You + new
  Because You Watched home rail (admin-configurable section).
- Like / Not Interested on Details and via long-press card action sheet
  (Home, Explore grid, Search). Profile Smart Discovery controls:
  personalization toggle, reset recommendation history, clear watch history.
- Ask R2 catalog assistant sheet (Home/Search): recommend / similar-to /
  NL search intents answered from the real catalog only, never invents
  titles; server AI provider NOT CONFIGURED, local engine labelled active.
- Admin Quality tab: metadata issue checks (description/cast/genres/
  rating/year/episodes/licensed-without-asset/poster/duplicates) with
  approve/dismiss review queue persisted per suggestion; human review
  required, nothing auto-publishes.
- Status: PASS (static) for local engine; server AI NOT CONFIGURED
  (optional endpoint placeholder); on-device behavior NOT TESTED.

## Verification (Stages 7–10 chunk)
- Brace/paren/bracket balance 0 in all 14 Kotlin files (~9,180 lines).
- Per-file Material icon import coverage checked (46 icons, all standard
  material-icons-extended); zero unicode glyph/emoji icons (currency ₹ and
  typographic punctuation only); duplicate imports removed.
- Manifest: adaptive icon + round icon, PiP, INTERNET/ACCESS_NETWORK_STATE,
  network security config, backup + data-extraction rules; all res XML
  parses; workflow YAML parses with expected steps/artifacts.
- No hardcoded keys (scan clean); no gradlew; version 1.2.0 / code 3.
- Compilation NOT claimed — parent runs CI next (debug + R8 release + AAB).
