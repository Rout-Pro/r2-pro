# R2 PRO — Premium Cinematic Movie & Anime Streaming

**YOUR CINEMA. YOUR WORLD.**

Native Android app (Kotlin + Jetpack Compose), black cinematic atmosphere with
iOS-inspired Liquid Glass. Package `com.gyan.r2pro`, version 1.0.0.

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
  `StreamingConfig.sourceFor()` is the single plug-in point for licensed
  HLS/DASH URLs. Unauthorized/scraped sources are never used.

**Data layer**
- Repository interfaces (`CatalogRepository`, `UserLibraryRepository`) with
  local implementations. My List, favorites, continue-watching progress,
  watch history, recent searches and settings persist in a JSON file in
  private storage and survive restarts.

## What needs configuration (later stages)

- **Stage 3 — Supabase:** set `SUPABASE_URL` and `SUPABASE_ANON_KEY` in
  `BackendConfig` (inject via build config / CI secrets, never hardcode real
  keys). Then swap the local repository implementations for Supabase Auth +
  PostgreSQL sync (tables: profiles, movies, anime, series, seasons,
  episodes, video_assets, subtitles, genres, watch_history, watchlist,
  user_settings, admin_roles) with row-level security policies.
- **Stage 4 — TMDB:** set `TMDB_API_KEY` in `BackendConfig` for real
  metadata (titles, posters, backdrops, cast, ratings). TMDB provides
  metadata only — it does not grant streaming rights or video files.
  Follow TMDB's licensing/attribution requirements.
- **Stage 5 — Licensed streaming:** connect a licensed video hosting/streaming
  provider (upload, encoding, HLS/DASH adaptive playback, signed URLs,
  subtitle tracks, multiple audio tracks) and return per-title sources from
  `StreamingConfig.sourceFor()`. Only stream content R2 PRO owns or is
  licensed to distribute.
- **Stage 6 — Admin Panel:** separate secure panel (add/edit/publish content,
  seasons/episodes, posters, licensed video assets, subtitles, genres,
  users) in the same dark Liquid Glass style, admin-role gated.
- **Stage 7 — Test & polish** on real devices (including 6 GB RAM phones).

## Build

GitHub Actions (`.github/workflows/build-apk.yml`) installs JDK 17 + Gradle
8.7 and runs `gradle assembleDebug`, uploading artifact `R2Pro-v1.0.0-apk`.
No Gradle wrapper is bundled, matching the project's CI setup.

Stack: Kotlin 2.0.21, AGP 8.5.2, Compose BOM 2024.09.00, Material 3,
Media3 1.4.1, minSdk 26, targetSdk/compileSdk 34.
