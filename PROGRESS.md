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
5. Razorpay (Stage 9), signing keystore (Stage 7) — later chunks.
