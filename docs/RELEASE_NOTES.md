# R2 PRO — Release Notes

## v2.1.0 (versionCode 7) — Preview-style UI redesign

Owner installed v2.0.1 and rejected the app UI vs the approved HTML
preview ("pura bekar hai, preview ke tarah hi chahiye, over size nahi
hona chahiye"). This release rebuilds the look to match the preview;
no features removed, no logic changes, NOT CONFIGURED labels unchanged.

- **Home** rebuilt like the preview: whole screen inside one big rounded
  glass panel; serif "R2 PRO" wordmark + "YOUR CINEMA · YOUR WORLD"
  tagline, bell + avatar circles; "Good evening, {name}" greeting with
  subtitle; segmented Episodes | Seasons | Movies pill tabs that filter
  hero + rails; hero card is now full-bleed cinematic artwork with all
  text overlaid on the image (eyebrow + rating, serif title, episode
  meta line, 2-line description, round glass play button, "More Info"
  pill, page dots on the right); Continue Watching with "N IN PROGRESS".
- **Bundled artwork**: 7 WebP images in res/drawable-nodpi (preview hero,
  preview city, preview wide, orbit, tide, crown, heist) mapped to all
  24 catalog titles by theme, crop alignment varied by seed so reused
  images differ. Procedural art remains only as fallback for
  admin-added/imported titles and as the instant placeholder.
- **Dock**: 4 items (Home, Explore, My List with count badge, Profile),
  floating glass pill, selected item filled. Search moved inside
  Explore (search pill at top opens the full Search screen).
- **Details**: full-bleed 420dp hero artwork with overlay text, serif
  title, round play + pill actions, compact episode rows.
- **Global sizing pass** on every screen (Explore, Search, My List,
  Profile, Community, Downloads, Admin, Membership, Profiles, SignIn,
  Ask R2, player controls): headings 17-23sp serif display, body
  13-14sp, meta 11-12sp, buttons 44-48dp, chips 40dp, cards radius
  18-20dp, page padding 18dp, poster cards 116dp wide. Nothing oversized.
- New strings (en + hi): home_subtitle, home_tab_episodes/seasons/movies,
  home_in_progress.

NOT TESTED: on-device visual check (hero proportions, serif look, dock
badge, panel scrolling) — owner device QA decides. CI compile + 43 unit
tests to be confirmed by parent build.

## v2.0.1 (versionCode 6) — Heavy recheck pass (bug/glitch/smoothness)

Full line-by-line audit of all 19 main Kotlin files after v2.0.0, at the
owner's request ("no bug glitch, smooth hone chahiye sab ok"). No features
removed, no fake behavior added, NOT CONFIGURED labels unchanged.

**Crash / major fixes**
- Player PiP, fullscreen orientation and system-bar hide were dead
  (localized `ContextWrapper` meant `context as? Activity` was always
  null); now unwrapped properly, PiP works paused with real aspect ratio.
- Player listener captured the first episode: progress/auto-next/error
  logs targeted the wrong episode after next-episode. Now current values.
- Player Retry dead-ended on a spinner when no media item was set or a
  signed URL expired; retry now re-resolves the source. Source-resolve
  race (fast episode switch overwriting current source) fixed.
- Continue-watching: opening and instantly closing wiped the resume
  point; finished titles resumed 1s before the end. Both guarded;
  progress now checkpoints every 10s.
- Profile quality setting and Data Saver cap now actually apply in the
  player; episode next/prev handles numbering gaps.
- Navigation/search/filters/scroll survive tab switches and process
  death (`rememberSaveable`); Back from a non-Home tab goes Home instead
  of exiting; profile picker no longer lets touches fall through.
- Voice search double-start/wedged-mic fixed (busy guard + watchdog).
- Favorite Series rail was missing from My List (favorite series were
  invisible); "Popular Movies" rail was least-popular-first; duplicate-id
  LazyColumn key crash risks removed across lists.
- Persistence: saves are coalesced/async/atomic (tmp+rename) instead of
  full main-thread serialize+truncate-write on every tap; corrupt state
  file is preserved and reset cleanly instead of total data loss; one
  malformed entry no longer aborts the whole load; backup import is
  all-or-nothing with rollback; backup export no longer leaks the
  encrypted refresh token or parental PIN hash and requires permission.
- Parental: launch picker PIN bypass closed (data-layer enforcement),
  child can no longer set the first PIN or inherit admin mode, PIN
  brute-force lockout (5 tries → 30s), PIN hashing upgraded to
  PBKDF2-HMAC-SHA256 (legacy hashes still verify, transparent rehash).
- Unknown/blank age rating now fails closed (18+) instead of exposing
  unrated titles to child profiles; admin age-rating input validated.
- NaN rating could silently kill all persistence; validated everywhere.
- Downloads: thread races, parallel-writer file corruption, path
  traversal via crafted ids, resume-416 loop, HTML error pages saved as
  completed videos, Wi-Fi-only enforced during transfer.
- Search crash on huge runtime ("under 999999999 hours"); share-code
  deeply-nested JSON StackOverflow; negative plan expiry = premium
  forever; metadata cache thread-safety/collisions/unbounded growth;
  poster cache OOM/race (now bounded LRU, downsampled, https-only);
  negative artSeed composition crash.
- Admin: duplicate-title slug overwrite, silent corrupt defaults
  (year/rating/popularity), regions/trailer reset on edit, episode
  number field glitch, dead permission-gated buttons, backup import
  two-step confirm; destructive actions across Social/Downloads/
  Profiles now confirm; membership cancel notice was always wrong.

**Smoothness**
- `visibleTitles`/recommendations/rails/search results memoized instead
  of re-filtering/sorting on every recomposition; LazyColumn/LazyRow
  keys everywhere; Admin Titles/Home and Social collections are real
  lazy lists instead of one giant item.
- CinematicBackground fog/shimmer quantized (~6 redraws/sec instead of
  every frame under scrolling lists); GlassCard shadow 18dp→10dp;
  press-scale animated in draw phase; procedural poster geometry
  remembered instead of recomputed per draw.
- Player seek polling 250ms, drag state-churn throttled; dock spring
  respects reduced motion; downloads screen no longer walks storage on
  every progress tick.

**Tests** — 7 regression tests added (`RecheckRegressionTest`) pinning
the age-rating fail-closed, https-asset, huge-runtime, negative-expiry,
nested share-code and PBKDF2/legacy-PIN fixes. Compile/device
verification still comes from CI + real-device QA (NOT TESTED locally).

## v2.0.0 (versionCode 5) — Stages 1–16 final integration

**Final QA & tests (Stage 16)**
- 36 JVM unit tests cover natural-language search parsing, typo-tolerant
  matching, recommendation scoring, collection share-code round-trip and
  invalid-code rejection, entitlement expiry/quality caps, parental PIN
  hashing, availability play-guard and age/region visibility.
- CI now runs `gradle testDebugUnitTest` before assembling debug/release
  APKs and the AAB; a failing test blocks release artifacts.
- Audit fixes: unknown quality labels no longer pass entitlement checks;
  ExoPlayer track selection enforces the plan quality cap including Auto;
  locked/no-track player menu options are disabled; Razorpay UI no longer
  claims checkout readiness from a key id alone; parental PIN salt uses
  SecureRandom with constant-time verification; collection share codec no
  longer depends on Android `org.json`.
- Final documentation added: `ARCHITECTURE.md`, `DATABASE_ERD.md`,
  `API_INTEGRATION.md`, `SECURITY_CHECKLIST.md`, `FINAL_QA_REPORT.md`.

**Complete app through Stage 15**
- Liquid Glass Home/Explore/Search/Details/Player/My List/Profile,
  membership entitlements, smart discovery/Ask R2, social/collections/
  reviews/watch-party rooms, downloads, multiple profiles, parental
  controls, voice search/accessibility options, Admin Control Center,
  English/Hindi core UI and regional availability.
- Backend migrations 001–004 and Edge Function structure are ready to
  apply. Supabase, TMDB, licensed streaming, Razorpay checkout, Realtime,
  server AI and push remain **NOT CONFIGURED** until real credentials and
  integration tests exist. Sample playback remains clearly labelled.
- Release remains debug-signed until a real Play upload keystore is
  configured. On-device behavior is NOT TESTED until install confirmation.

## v1.3.0 (versionCode 4) — Stages 11–15

**Social & Community (Stage 11)**
- Community screen: social profile with username, bio, avatar choice and
  privacy controls; friends list with local requests (labelled "syncs when
  backend configured" — no fake friends or presence).
- Reviews on Details: 1–5 stars + written review, average rating, report
  reviews to moderation.
- Shareable collections: build named collections, share them with an
  encoded code through the Android share sheet, import codes from friends.
- Watch Party: Premium hosts create a room with an invite code and local
  chat; synchronized playback and remote guests activate with Supabase
  Realtime (**NOT CONFIGURED** yet) and are labelled as such.
- Notifications center: new arrivals/episodes, plan expiry, party and
  download updates with unread state. Push delivery NOT CONFIGURED (FCM).

**Offline, profiles & parental (Stage 12)**
- Real downloads to app-private storage with progress, pause/resume,
  storage management and offline playback; quality and Wi-Fi-only rules
  enforced by plan/settings. Only labelled sample/licensed assets download.
- Multiple profiles (Free 1 / Premium 3 / Ultimate 5) with independent
  My List, history and settings, plus an optional launch picker.
- Parental PIN (hashed), per-profile age caps filtering the whole catalog,
  child-profile restrictions. Device screen shows this device for real;
  other devices NOT CONFIGURED until backend sync.

**Premium UX (Stage 13)**
- Voice search, reduced-motion and high-contrast options, advanced Explore
  filters (duration/availability), data saver, subtitle size/background,
  audio-language preference, honest trailer slot (no fake trailers).

**Platform Control Center (Stage 14)**
- Admin Control tab: real local metrics, truthful CONFIGURED/NOT
  CONFIGURED status for every integration, audit log, maintenance banner,
  featured rotation, backup export/import, runnable local automation jobs.

**Global (Stage 15)**
- English + Hindi core UI with in-app language picker (more languages
  coming soon), RTL-safe layouts, regional availability + territory filter.

Backend migrations `003_social.sql` and `004_profiles_parental.sql` are
ready to apply; Supabase/TMDB/Razorpay/streaming/Realtime remain
**NOT CONFIGURED** until credentials are provided — nothing pretends
otherwise. Release remains debug-signed until a Play upload keystore is
configured.

## v1.2.0 (versionCode 3) — Stages 7–10

**Release engineering (Stage 7)**
- R8 minification + resource shrinking on release builds, conservative
  keep rules, ABI splits (arm64-v8a / x86_64), adaptive launcher icon
  (R2 monogram on black glass) with round variant.
- CI now builds debug APK + release APKs + release AAB
  (`R2Pro-v1.2.0-apk`, `R2Pro-v1.2.0-aab`). Release is debug-signed until a
  real upload keystore is configured.
- Network security config blocks cleartext; backup rules exclude the file
  holding the encrypted refresh token; auth/admin/promo input validation.

**Launch preparation (Stage 8)**
- `docs/`: deployment guide, environment/secrets checklist, Play listing
  draft, privacy policy draft (legal review required), support checklist.

**Membership (Stage 9)**
- Free / Premium / Ultimate plans with an honest feature matrix (coming-soon
  features labelled), current-plan status, upgrade/cancel flows, promo code
  redemption, payment history, and a clearly labelled preview-plan switcher
  for testing entitlements. **Payments are NOT CONFIGURED** — no charge can
  be made and no success is faked.
- Entitlement engine gates playback quality by plan today; download and
  watch-party entitlements are decided for Stages 11–12.
- Backend: `002_membership.sql` (plans/subscriptions/payments/promos + RLS),
  `create-order` and `razorpay-webhook` Edge Function structure with
  server-side pricing and signature verification.
- Admin: Plans tab (Super Admin) — plan prices, availability, promo code
  management, payment records.

**Smart discovery (Stage 10)**
- Natural-language search ("sad anime hindi dubbed", "action series 2024
  top rated") with removable interpreted-filter chips, typo-tolerant
  matching, and live suggestions.
- Score-based recommendations (favorites, likes, recency-weighted history,
  language) powering Recommended For You and a new Because You Watched row.
- Like / Not Interested on details and via long-press on poster cards;
  not-interested titles are excluded from recommendations.
- Ask R2 catalog assistant (Home/Search sparkle button): recommends and
  searches the real catalog only, never invents titles. Server AI provider
  NOT CONFIGURED; local engine is the active, labelled fallback.
- Profile Smart Discovery controls: personalization toggle, reset
  recommendation history, clear watch history.
- Admin Quality tab: metadata issue checks + suggestion review queue
  (human approval required; nothing auto-publishes).

## v1.1.0 (versionCode 2) — Stages 3–6

- Backend structure: Supabase schema + RLS, signed-playback-url Edge
  Function stub, in-app Supabase client (email auth, sync, Keystore token).
  NOT CONFIGURED until a project exists.
- Metadata: TMDB client (NOT CONFIGURED), live AniList anime metadata,
  availability badges; Play only for licensed assets or the labelled sample.
- Player hardening: PiP, previous episode, buffering/error states with
  local error log, real track selection, metadata-driven skip intro.
- Admin Panel: role-gated local preview (titles, episodes, genres, home
  sections, reports, errors, system health).

## v1.0.0 (versionCode 1) — Stages 1–2

- Complete Liquid Glass UI: Home, Explore, Search, Details, Player,
  My List, Profile; procedural fog background and poster artwork for 24
  original fictional titles; labelled sample stream (Blender open movie)
  so playback is testable before licensed content is connected.
