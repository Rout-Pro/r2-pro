# R2 PRO — Premium Cinematic Movie & Anime Streaming

**YOUR CINEMA. YOUR WORLD.**

Native Android app (Kotlin + Jetpack Compose), black cinematic atmosphere with
iOS-inspired Liquid Glass. Package `com.gyan.r2pro`, version 2.1.0.

## What is built

**Stage 1 — Complete UI & navigation**
- Home: header with greeting/notifications/avatar, floating glass featured
  panel (rotating top titles, circular play, More Info), Continue Watching
  with progress, and rails for Trending Movies, Popular Anime, Recently
  Added, Popular Series, Top Rated, Recommended For You, Recently Watched.
- Explore: Movies and Anime sections (Latest/Trending/Popular/Top Rated,
  genre rows, Dubbed/Subbed) with working glass filters — type, genre, year,
  language, minimum rating, sort by popularity/rating/year.
- Search: large glass search field, live results over the real catalog,
  persisted recent searches, trending searches, genre filters.
- Details: backdrop blending into black, poster, meta, genre tags, age
  classification, Play/Continue, Add to My List, Favorite, cast row,
  seasons + episode list (duration, audio, subtitles, progress), More
  Details, Similar Titles.
- My List: Watchlist, Favorite Movies, Favorite Anime, Saved Series,
  Continue Watching — add/remove everywhere, persisted.
- Profile/Settings: account card, real watch history, language, subtitle
  language, playback quality, notification and privacy toggles, About,
  Sign Out to a local sign-in screen.

**Stage 2 — Liquid Glass components & animations**
- Reusable `GlassCard`, `GlassButton`, `GlassIconButton`, `GlassChip`,
  glass search field, glass dialogs/menus, glass player controls, floating
  glass bottom dock with animated active pill.
- Procedural cinematic cloudy/fog background (drifting fog, moon glow,
  vignette) visible through translucent panels; spring page transitions,
  poster press scale, shimmer placeholders.
- Poster/backdrop artwork is drawn procedurally in Compose from a per-title
  seed (night sky, moon, fog, silhouette scene, title typography). All 24
  catalog titles are original fictional works — no real titles, no
  copyrighted artwork, zero bundled image bytes.

**Player (Media3 ExoPlayer, HLS/DASH dependencies included)**
- Full-screen, pure black, translucent glass controls with auto-hide:
  play/pause, ±10s seek, seek bar with buffered indicator, time labels,
  playback speed, quality menu, audio language menu, subtitles toggle,
  Skip Intro (first 90s), Next Episode, auto-play-next toggle,
  fullscreen/orientation toggle, resume from saved position, progress saved
  on pause/exit, watch history recorded.
- Stream source is a clearly labelled **sample preview stream** (public
  Blender open movie, Big Buck Bunny) so playback is fully testable before
  licensed content is connected. It is labelled as a sample in the player UI.
  `PlaybackProviders` is the plug-in point for licensed HLS/DASH URLs
  (signed URLs via Supabase when configured). Unauthorized/scraped
  sources are never used.

**Data layer**
- Repository interfaces (`CatalogRepository`, `UserLibraryRepository`) with
  local implementations. My List, favorites, continue-watching progress,
  watch history, recent searches and settings persist in a JSON file in
  private storage and survive restarts.

## Stages 3-6 (v1.1.0)

- **Stage 3 — Backend structure:** SQL migrations with full schema + RLS in
  `../backend/supabase/migrations/`, signed-URL Edge Function stub, and a
  real Supabase client in the app (email auth, PostgREST sync of watchlist /
  progress / settings, Keystore-encrypted refresh token). **NOT CONFIGURED**
  until a Supabase project URL + anon key are supplied (inject via build
  config / CI secrets, never hardcode real keys; service-role key only in
  Edge Function secrets). Local profile keeps working meanwhile.
- **Stage 4 — Metadata:** TMDB client (trending/popular/discover/search/
  details/credits/seasons/similar, cached) — **NOT CONFIGURED** until a TMDB
  API key is supplied. AniList anime metadata is live (public GraphQL, no
  key) from Explore → Metadata Sources. Every title carries an availability
  state (Metadata Only / Licensed Available / Coming Soon / Unavailable /
  Sample Preview) shown as a badge; Play enables only for a licensed asset
  or the labelled sample. TMDB/AniList metadata never grants streaming rights.
- **Stage 5 — Player hardening:** Picture-in-Picture, previous episode,
  buffering + error/retry states with a local error log, quality/audio/
  subtitle selection from real ExoPlayer tracks, metadata-driven Skip Intro,
  signed-URL provider interface. Licensed streaming itself is **BLOCKED**
  until a licensed provider + signing secrets + licensed assets exist.
- **Stage 6 — Admin Panel:** in-app, from Profile. Local preview mode with
  role-based permission checks (Super Admin / Content Manager / Moderator /
  Analytics Viewer): add/edit/delete titles, seasons/episodes, publish/
  unpublish, featured selection, genres, Home section config, local stats,
  content reports, playback error log, system health. Changes persist and
  reflect immediately. Server-side admin activates with Supabase RLS.
## Stages 7-10 (v1.2.0)

- **Stage 7 — Release configuration:** R8 minify + resource shrinking with
  conservative keep rules, ABI splits (arm64-v8a/x86_64), adaptive R2 icon,
  cleartext blocked by network security config, backup rules excluding the
  encrypted-token file, input validation on auth/admin/promo forms. Release
  is debug-signed until a real Play upload keystore is configured.
- **Stage 8 — Launch docs:** `../docs/` — deployment guide, env/secrets
  checklist, Play listing draft, privacy policy draft (legal review
  required), release notes, support checklist.
- **Stage 9 — Membership:** Free/Premium/Ultimate plans, honest feature
  matrix, entitlement engine gating playback quality by plan, promo codes,
  payment history, labelled preview-plan switcher for testing. Razorpay is
  **NOT CONFIGURED** — upgrade taps explain the setup; nothing fakes a
  payment. Server structure: `002_membership.sql` + `create-order` /
  `razorpay-webhook` Edge Functions (server-side pricing, HMAC-verified
  grants). Admin Plans tab manages prices/promos.
- **Stage 10 — Smart discovery:** natural-language search with removable
  interpreted-filter chips, typo-tolerant matching, live suggestions,
  score-based recommendations + Because You Watched rail, Like/Not
  Interested (details + long-press cards), Ask R2 catalog assistant that
  never invents titles, personalization controls in Profile, and an Admin
  Quality tab with metadata checks + suggestion review queue. Server AI is
  NOT CONFIGURED; the local catalog engine is the labelled fallback.

## Stages 11-15 (v1.3.0)

- **Stage 11 — Social & Community:** social profile (username/bio/avatar/
  privacy), 1–5 star reviews with averages + reporting on Details,
  shareable collections via encoded share codes + Android share sheet,
  local friends/requests labelled "syncs when backend configured", Watch
  Party rooms with invite codes + local chat (Premium-gated; synchronized
  playback/realtime NOT CONFIGURED until Supabase Realtime), notifications
  center with unread state. Backend: `003_social.sql`.
- **Stage 12 — Offline / profiles / parental:** real downloads (progress,
  pause/resume via HTTP Range, storage management, offline playback,
  entitlement + Wi-Fi-only gates), multiple local profiles with independent
  library/settings and plan-count limits, optional launch picker, parental
  PIN (salted hash) + per-profile age caps + child restrictions, device
  screen (this device real; others NOT CONFIGURED). Backend:
  `004_profiles_parental.sql`.
- **Stage 13 — Premium UX:** voice search (SpeechRecognizer + permission),
  accessibility (content descriptions, reduced motion, high contrast),
  advanced Explore filters (duration/availability/playable), trailer slot
  structure (no fake trailers), data saver, subtitle appearance, audio
  language track preference.
- **Stage 14 — Platform Control Center:** Admin Control tab with real local
  metrics, truthful integration status board, audit log, maintenance
  banner + featured-rotation global config, backup export/import JSON,
  manually runnable local automation jobs.
- **Stage 15 — Global:** English + Hindi string resources for core UI with
  in-app language picker (Spanish/French/Japanese/Korean/Arabic coming
  soon), RTL-safe layouts, regional availability + territory filter,
  artwork/data-saver performance audit.

## Stage 16 — Final integration, QA & documentation (v2.0.0)

- JVM unit tests (`app/src/test/`) cover NL search parsing, typo matching,
  recommendation scoring, collection share-code round-trip/rejection,
  entitlement expiry/quality caps, parental PIN hashing, availability
  play-guard and age/region visibility. CI runs `testDebugUnitTest`
  before assembling APK/AAB artifacts; a test failure blocks the build.
- Audit fixes: unknown quality labels no longer pass the entitlement gate;
  player track selection enforces the plan quality cap (including Auto);
  Razorpay UI no longer claims checkout readiness from a key id alone;
  parental PIN salt uses SecureRandom and constant-time verification;
  share-code codec no longer depends on Android `org.json`.
- Final docs in `../docs/`: ARCHITECTURE.md, DATABASE_ERD.md,
  API_INTEGRATION.md, SECURITY_CHECKLIST.md, FINAL_QA_REPORT.md.
  On-device behavior remains NOT TESTED until install confirmation.

See `../PROGRESS.md` for the stage-by-stage status report,
`../backend/README.md` for backend activation steps, and `../docs/` for
deployment, secrets, listing and support preparation.

## Build

GitHub Actions (`.github/workflows/build-apk.yml`) installs JDK 17 + Gradle
8.7 and runs `gradle testDebugUnitTest` first, then
`gradle assembleDebug assembleRelease bundleRelease`, uploading
artifacts `R2Pro-v2.0.0-apk` (debug + release APKs) and
`R2Pro-v2.0.0-aab`. No Gradle wrapper is bundled, matching the project's
CI setup.

Stack: Kotlin 2.0.21, AGP 8.5.2, Compose BOM 2024.09.00, Material 3,
Media3 1.4.1, minSdk 26, targetSdk/compileSdk 34.
