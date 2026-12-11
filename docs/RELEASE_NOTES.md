# R2 PRO — Release Notes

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
