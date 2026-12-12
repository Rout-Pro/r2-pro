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

## Stage 11 — Social & Community (v1.3.0)
- Community screen (Profile/My List entry): social profile (username, bio,
  6 avatar palettes, public/friends/private visibility, show
  watchlist/history toggles) persisted locally; edit dialog with validation.
- Reviews & ratings on Details: 1–5 stars + text, one review per title per
  user (post/update/delete), average + count, report other reviews into the
  admin moderation queue. Local-first; server table in 003_social.sql.
- Shareable collections: create from My List or title picker, add/remove
  titles (Details + collection rows), share code = versioned encoded JSON
  (`R2PRO-COLLECTION-v1:` + URL-safe Base64) via Android share sheet, import
  validates app/version/name/title cap; add-all-to-My-List.
- Friends: add by username creates a local pending entry clearly labelled
  "syncs when backend configured"; accept/block/unblock/remove work locally.
  No fake friends, requests or presence.
- Watch Party: Premium entitlement gate (EntitlementManager.canWatchParty)
  enforced in UI and AppState; create room with invite code, host controls
  (play/pause local), local party chat. Synchronized playback and remote
  participants are NOT CONFIGURED (needs Supabase Realtime) and labelled;
  joining a code from another device explains the backend requirement
  instead of faking a join.
- Notifications center upgraded: real local notifications (new arrivals,
  new episodes, plan expiry within 3 days, party created, download
  complete) with unread badge/dot, mark read/all, dismiss, clear; dismissed
  items stay dismissed. Push (FCM) NOT CONFIGURED.
- Backend: `003_social.sql` (profile social fields, friendships, reviews,
  review_reports, collections + items, watch_parties, participants,
  party_messages, full RLS, server-enforcement notes).
- Status: PASS (static) local-first; realtime/sync NOT CONFIGURED —
  unblocker: Supabase project + Realtime + apply 003_social.sql.

## Stage 12 — Offline, Multi-Device, Parental (v1.3.0)
- Downloads: real HttpURLConnection downloads of the labelled sample asset
  (and licensed URLs when configured) to app-private storage, progress %,
  pause (disconnects socket), resume via HTTP Range when the server returns
  206 (honest restart otherwise), cancel/delete/delete-all, storage screen
  with real bytes. Gates: Premium entitlement, playable-asset check,
  age-cap check, download-quality entitlement, Wi-Fi-only setting enforced.
  Interrupted downloads restore as PAUSED, never fake-completed. Offline
  playback in the player from the local file ("Downloaded • Offline").
- Multiple profiles: create/switch/edit/delete with plan-count entitlement
  (Free 1 / Premium 3 / Ultimate 5) enforced with an honest upgrade route;
  per-profile snapshots of My List, favorites, searches, likes/hidden,
  progress/history and settings; optional "Who is watching?" launch picker.
- Parental controls: PIN stored only as salted SHA-256; PIN required to
  leave a child profile and to change profiles/parental settings; per-
  profile age cap (7+/13+/16+/18+/All) filters Home, Explore, Search,
  recommendations, Ask R2 and similar titles via `visibleTitles`; child
  profile hides Community and restricts Membership/Admin actions.
- Devices screen: this device real (manufacturer/model/Android/API/active
  profile); other devices + sync NOT CONFIGURED until backend.
- Backend: `004_profiles_parental.sql` (user_profiles, per-profile
  watchlist/history, parental_settings, devices, downloads, regions +
  trailer_url columns, owner-scoped RLS, server-enforcement notes for
  profile-count and age-cap-at-signed-URL).
- Status: PASS (static); cross-device sync NOT CONFIGURED — unblocker:
  Supabase project + apply 004_profiles_parental.sql.

## Stage 13 — Premium UX Polish (v1.3.0)
- Voice search via Android SpeechRecognizer: RECORD_AUDIO runtime
  permission, listening state, graceful unavailable/no-match/network
  messages, spoken query feeds the same NL parser; language follows the
  app language.
- Accessibility: content descriptions on poster cards and icon buttons,
  system font scaling respected (sp everywhere), reduced-motion setting
  (static fog/shimmer, fade-only screen transitions, no featured
  auto-rotation), high-contrast text option (brighter secondary text,
  stronger glass borders).
- Explore advanced filters: duration (Under 30m / 30–90m / 90m+),
  availability, playable-only, plus existing type/genre/year/language/
  rating/dubbed/subbed; region + age-cap context line. Personalized home
  verified engine-driven over visibleTitles.
- Trailer slot on Details: structure only — shows a licensed-trailer note
  when `trailerUrl` is attached, otherwise an honest "no trailer yet";
  no fake trailers.
- Data saver (skips remote poster/backdrop downloads, procedural art
  remains), Wi-Fi-only downloads enforced, subtitle size/background applied
  via ExoPlayer CaptionStyleCompat, audio/subtitle language preferences
  applied to track selection.
- Loading/empty/error audit: shimmer loading, empty states (downloads,
  collections, friends, reviews, notifications, audit log), error notices
  (voice, downloads, imports, PIN, plan gates) across new screens.
- Status: PASS (static); on-device voice/subtitle behavior NOT TESTED.

## Stage 14 — Platform Control Center (v1.3.0)
- Admin gains a Control tab (new MANAGE_PLATFORM permission, Super Admin
  only in the local role model): real local metrics (catalog, published/
  playable, profiles, friends, reviews, collections, downloads + bytes,
  playback errors, open reports, unread notifications, storage).
- Integration status board: Supabase / TMDB / AniList / Razorpay /
  licensed streaming / Realtime / server AI / push — each truthfully
  CONFIGURED or NOT CONFIGURED with unblockers listed.
- Audit log: admin mutations (titles, genres, home, reports, errors,
  plans, promos, banner, rotation, backup, jobs, catalog reset) recorded
  with timestamp + actor, viewable and clearable.
- Global config: maintenance banner message + on/off shown on Home;
  featured-rotation toggle driving the Home hero.
- Backup/export: full local data JSON via share sheet; import validates
  app/version before restoring, with rollback attempt on failure.
- Automation jobs: metadata quality scan, catalog integrity check and
  storage check — manually runnable with real results and last-run state;
  scheduled/server jobs NOT CONFIGURED.
- Status: PASS (static) local; server metrics/jobs NOT CONFIGURED —
  unblocker: Supabase project + Edge Functions/cron.

## Stage 15 — Global Infrastructure (v1.3.0)
- i18n: `values/strings.xml` (English) + `values-hi/strings.xml` (Hindi)
  with matching core keys (nav, home, explore/search, my list, profile,
  settings, membership, details, community/downloads/profiles); core UI
  reads stringResource. In-app language picker applies English/Hindi via a
  locale-wrapped context (no AppCompat dependency); Spanish/French/
  Japanese/Korean/Arabic structured as coming soon (Arabic flagged RTL).
- RTL-safe: start/end padding audit — layouts use symmetric/start-end
  padding; manifest supportsRtl stays true; locale wrapper sets layout
  direction.
- Regional availability: `regions` field on titles (GLOBAL default, one
  bundled title region-limited as a concrete example), territory filter in
  `visibleTitles`, region picker in Profile, region detail + unavailable
  note on Details; SQL columns in 004.
- Performance: artwork cache audit (remote art cached on disk, skipped
  under data saver, procedural fallback), lazy lists/grids throughout,
  startup path unchanged (single JSON load, no new blocking work).
- Status: PASS (static); full-string Hindi coverage is core UI only —
  remaining screens fall back to English until translated.

## Verification (Stages 11–15 chunk)
- Version 1.3.0 / code 4; workflow artifacts R2Pro-v1.3.0-apk /
  R2Pro-v1.3.0-aab. Manifest adds RECORD_AUDIO + speech-recognition query;
  icon/PiP unchanged.
- Static checks (brace balance, icon imports, XML validity, no gradlew,
  no unicode glyph icons, no hardcoded keys) run before handoff; results
  in the parent report.
- Compilation NOT claimed — parent runs CI next (debug + R8 release + AAB).


## Stage 16 — Final integration, QA & documentation (v2.0.0)
- Version bumped to 2.0.0 / code 5; workflow artifacts
  `R2Pro-v2.0.0-apk` / `R2Pro-v2.0.0-aab`; in-app Admin/About version
  displays and README updated.
- Added 36 JVM unit tests under `app/src/test/java/com/gyan/r2pro/`:
  NL search parser (type/genre/mood/language/dub/year/rating/runtime/
  recency/chip removal), typo-tolerant matching + smart search,
  recommendation scoring (favorite boost, not-interested exclusion,
  personalization-off order, reset), collection share-code round-trip +
  invalid rejection, entitlement expiry/quality caps/profile limits,
  parental PIN hash/verify/salt, availability play-guard, age/region
  visibility. Pure overloads extracted for recommendations, entitlements
  and catalog visibility; share codec no longer uses Android `org.json`.
- CI workflow now runs `gradle testDebugUnitTest` before
  `assembleDebug assembleRelease bundleRelease`; test failure blocks
  APK/AAB artifacts. Test/build execution NOT TESTED until parent CI run.
- Audit fixes: unknown quality labels denied by entitlement gate; player
  track selection enforces plan quality cap including Auto and disables
  locked/no-track menu options; Razorpay readiness no longer claimed from
  key id alone; unused sample-for-any-title helper removed; PIN salt uses
  SecureRandom + constant-time verify; unused imports removed. Static scan
  found no empty click handlers, duplicate top-level declarations,
  cleartext allowance, extra exported components or hardcoded secrets.
- Documentation added in `docs/`: `ARCHITECTURE.md`, `DATABASE_ERD.md`,
  `API_INTEGRATION.md`, `SECURITY_CHECKLIST.md`, `FINAL_QA_REPORT.md`;
  `RELEASE_NOTES.md` gained the v2.0.0 Stages 1–16 entry.
- Status: FIXED (audit issues) + PASS (docs/static checks); compilation
  and unit-test execution NOT TESTED until CI; on-device behavior NOT
  TESTED; live backend/payments/licensed streaming/Realtime/push/Play
  release remain BLOCKED on owner credentials/accounts and device QA.

## Final summary — Stages 1–16

| Stage | Area | Final status |
|---|---|---|
| 1 | Architecture, screens, navigation | PASS (CI build) / NOT TESTED (device) |
| 2 | Liquid Glass UI | PASS (preview + CI build) / NOT TESTED (device) |
| 3 | Supabase backend/database | BLOCKED — project/credentials/RLS live tests |
| 4 | TMDB/AniList metadata | BLOCKED (TMDB key) / NOT TESTED (AniList device) |
| 5 | ExoPlayer streaming | PASS (sample/build) / BLOCKED (licensed provider/assets) |
| 6 | Admin dashboard | PASS (local preview) / BLOCKED (server admin) |
| 7 | Release/security | FIXED/PASS (R8/AAB/config) / BLOCKED (upload keystore) |
| 8 | Launch preparation | PASS (docs) / BLOCKED (legal/Play accounts) |
| 9 | Membership/Razorpay | BLOCKED — account/KYC/SDK/secrets/sandbox |
| 10 | AI discovery | PASS (local unit tests added) / NOT TESTED (device) |
| 11 | Social/community | PASS (local) / BLOCKED (Realtime/push) |
| 12 | Offline/profiles/parental | PASS (local/unit tests) / NOT TESTED (device/sync) |
| 13 | Premium UX | PASS (build) / NOT TESTED (device) |
| 14 | Control center | PASS (local) / BLOCKED (server metrics/jobs) |
| 15 | Global infrastructure | PASS (partial EN/HI/region) / NOT TESTED (device) |
| 16 | Final QA/docs | FIXED + docs PASS / NOT TESTED until CI + device QA |

## Heavy Recheck Pass — v2.0.1 (versionCode 6), 2026-12-11

Owner demand after final delivery: "Jab final app ban jayega to fir recheck
krna or heavy kam krna, no bug glitch, smooth hone chahiye sab ok."
All 19 main Kotlin files audited line-by-line in three parallel passes
(data layer / main UI / secondary UI + design system). Every finding below
was FIXED in source; compile + device verification is CI/device work
(NOT TESTED locally — no local Gradle, per project constraints).

| # | Bug / glitch | Severity | Fix |
|---|---|---|---|
| 1 | PiP/fullscreen/system-bar dead (ContextWrapper cast always null) | major | findActivity() unwrap; PiP paused + real aspect + mode listener |
| 2 | Player listener stale episode (progress/auto-next wrong episode) | major | rememberUpdatedState refs |
| 3 | Player Retry infinite spinner (no media item / expired URL) | major | retry re-resolves source |
| 4 | Source-resolve race on fast episode switch | major | CancellationException rethrow + isActive |
| 5 | Resume point wiped on instant close; finished title resumes at end | major | near-zero guard, near-end restart, 10s checkpoint |
| 6 | Profile quality + Data Saver cap never applied in player | major | apply on tracks-available, 480p data-saver cap |
| 7 | Nav/search/filter/scroll lost on tab switch + process death | major | rememberSaveable + ScreenSaver + LazyListState.Saver |
| 8 | Back from non-Home tab exited app; picker touch fall-through | major | back→Home; overlay consumes touches |
| 9 | Voice search double-start / wedged mic | major | busy guard, 20s watchdog, app context |
| 10 | Favorite Series invisible (no rail); Popular rail reversed | major | rail added; sort fixed |
| 11 | Duplicate-id LazyColumn key crash risk (imported data) | crash | distinctBy id + stable keys everywhere |
| 12 | Every tap = main-thread full serialize+write; kill-mid-save = total loss | major/perf | coalesced async atomic save (tmp+fsync+rename) |
| 13 | One malformed JSON entry aborted load; corrupt file → seed overwrite | major | tolerant load, corrupt file preserved + clean reset |
| 14 | Backup import Frankenstein merge + false success; export leaked token/PIN hash | major | all-or-nothing import + rollback; secrets stripped + permission |
| 15 | Parental PIN bypass via launch picker; child inherits admin; child sets first PIN | major | data-layer PIN enforcement, can() child check |
| 16 | PIN brute-force unlimited; single-round SHA-256 | major | 5-try/30s lockout; PBKDF2 50k + legacy verify/rehash |
| 17 | Unknown age rating = 0 = visible to children | major | fail-closed 18+; admin input validated |
| 18 | NaN rating silently killed all persistence | major | isFinite validation + sanitize |
| 19 | Downloads races/parallel writers/path traversal/416 loop/HTML-as-mp4 | major | tokens+locks, safeFile canonical check, fresh retry, content-type guard |
| 20 | Search crash "under 999999999 hours"; share-code nested-JSON StackOverflow | crash | toLongOrNull+clamp; depth/input caps |
| 21 | Negative plan expiry = premium forever; price overflow | minor | clamp/normalize |
| 22 | MetadataCache unsafe/unbounded/colliding; poster cache OOM/race; negative artSeed crash | major/crash | LRU+SHA-256 names+atomic; bounded LRU downsample; mod() |
| 23 | Admin slug overwrite, silent corrupt defaults, regions/trailer reset, episode field glitch | major | validation + duplicate check + preserve fields + local text state |
| 24 | Dead buttons (blocked Play, sort-only Explore, share failure silent, permission-gated admin) | major/minor | notices, sorted grid, Boolean share result, hide/disable |
| 25 | Destructive one-tap actions (delete all, block, end party, profile delete…) | major | confirmation dialogs |
| 26 | Membership cancel notice always wrong; checkout busy stuck | major | capture before cancel; try/finally |
| 27 | visibleTitles/rails/search recomputed every recomposition | perf | memoized on inputs; identity caches in data layer |
| 28 | Admin/Social giant single-item LazyColumn | perf | real lazy lists with keys |
| 29 | Fog/shimmer full-screen redraw every frame; 18dp card shadows; poster geometry per draw | perf | quantized animation, 10dp shadow, remembered geometry |
| 30 | Player seek polling/drag churn; dock spring ignores reduced motion; storage walk per tick | perf | 250ms poll, throttled poke, snap, cached storageBytes |

Tests: +7 regression tests (RecheckRegressionTest) — total 43.
Static verification: Kotlin compiler parse of all 28 files = 0 syntax
errors (unresolved Android/Compose refs expected without classpath);
R.string refs all resolve; manifest + res XML parse; no duplicate
top-level declarations; no unused imports found by scan.
NOT TESTED: CI compile/test run, on-device PiP/voice/downloads/PIN
lockout/smoothness — parent CI + owner device QA decide.

## UI Redesign Pass — v2.1.0 (versionCode 7), 2026-12-12

Owner feedback on installed v2.0.1: app UI rejected vs approved HTML
preview; wanted preview look, nothing oversized. Done:
- Home rebuilt to preview: glass panel container, serif logo + tagline,
  greeting + subtitle, functional Episodes/Seasons/Movies segmented tabs
  filtering hero + rails, full-bleed hero artwork with overlay text,
  round play + More Info pill + dots, Continue Watching + count.
- 7 bundled WebP artworks (res/drawable-nodpi) mapped to all 24 catalog
  titles by theme with seed-varied crop alignment; procedural art is
  fallback only (admin/imported titles) + placeholder under images.
- Dock 5 -> 4 items (Home/Explore/My List badge/Profile); Search now
  opens from a search pill inside Explore (Screen.Search, back -> Explore,
  old saved SEARCH tab state falls back to Home).
- Details hero full-bleed 420dp overlay style; player controls resized
  only (logic untouched).
- Global sizing pass all screens: serif display headings (R2.DisplayFont),
  body 13-14sp, meta 11-12sp, buttons 44-48dp, chips 40dp, radius 18-20dp,
  page padding 18dp, posters 116dp. No feature/logic/NOT CONFIGURED change.
- Version 2.1.0/code 7; workflow artifacts R2Pro-v2.1.0-apk/aab; About
  version updated; new en+hi strings for home tabs/subtitle/count.
NOT TESTED: CI compile/tests (parent), on-device visuals/smoothness.
