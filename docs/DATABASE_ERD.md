# R2 PRO — Database ERD and RLS Summary

Source: `backend/supabase/migrations/001_init.sql` through
`004_profiles_parental.sql`.

Status: **written, not applied**. No Supabase project is configured, so this
schema has not been executed against a live database and RLS behavior is
NOT TESTED live.

## Entity map

```text
auth.users
  ├─ profiles (1:1)
  ├─ user_settings (1:1)
  ├─ admin_roles (1:N)
  ├─ watchlist (1:N)
  ├─ watch_history (1:N)
  ├─ content_reports (1:N, reporter)
  ├─ subscriptions (1:N) ── plans
  ├─ payments (1:N) ─────── plans
  ├─ promo_redemptions (1:N) ── promo_codes ── plans
  ├─ friendships (requester/addressee)
  ├─ reviews (1:N) ── review_reports
  ├─ collections (1:N) ── collection_items
  ├─ watch_parties (host) ── party_participants / party_messages
  ├─ user_profiles (1:N) ── profile_watchlist / profile_history / downloads
  ├─ parental_settings (1:1)
  ├─ devices (1:N) ── downloads
  └─ downloads (1:N)

genres ── movie_genres ── movies
       ── anime_genres ── anime
       ── series_genres ─ series

series ─┐
        ├─ seasons ── episodes ── video_assets ── subtitles
anime ──┘                         │
movies ───────────────────────────┘
```

`title_ref` columns are text references to app catalog ids (for example a
bundled slug or metadata id), not foreign keys to one catalog table. That
keeps watchlist/history/reviews/collections usable across movies, anime,
series and metadata-only titles, but the database cannot enforce title
existence for those rows.

## Migration 001 — catalog, users, admin

| Table | Key / relations | Purpose |
|---|---|---|
| `genres` | identity PK, unique `name` | Genre dictionary |
| `movies` | UUID PK, unique `slug`, unique `tmdb_id` | Movie catalog + availability/published/featured |
| `anime` | UUID PK, unique `slug`, unique `anilist_id`/`tmdb_id` | Anime catalog + dubbed/subbed flags |
| `series` | UUID PK, unique `slug`, unique `tmdb_id` | Series catalog |
| `seasons` | UUID PK; FK to `series` XOR `anime`; unique parent + season number | Season structure |
| `episodes` | UUID PK; FK `season_id`; unique season + episode number | Episode metadata + intro timing |
| `video_assets` | UUID PK; FK to `movies` XOR `episodes` | Provider asset references only; format, quality, territories, license window, processing status |
| `subtitles` | UUID PK; FK `video_asset_id` | Subtitle storage paths by language |
| `movie_genres`, `anime_genres`, `series_genres` | composite PKs; FKs to title + genre | Many-to-many genres |
| `profiles` | PK/FK `auth.users.id` | Username/display/avatar |
| `watchlist` | PK `(user_id, title_ref)` | Account watchlist |
| `watch_history` | PK `(user_id, title_ref, episode_number)` | Progress + watched time |
| `user_settings` | PK/FK `auth.users.id` | Language/subtitle/quality/autoplay/notifications |
| `admin_roles` | PK `(user_id, role)` | Super Admin/Content Manager/Moderator/Analytics Viewer |
| `content_reports` | UUID PK; reporter FK nullable on delete | Moderation queue |

Enums: `availability_state`
(`METADATA_ONLY`, `LICENSED_AVAILABLE`, `COMING_SOON`, `UNAVAILABLE`) and
`admin_role`.

Functions/triggers:

- `public.is_admin(roles)` checks `admin_roles` for `auth.uid()`.
- `public.handle_new_user()` + `on_auth_user_created` trigger create
  `profiles` and `user_settings` rows after Supabase Auth signup.

Indexes cover published/popularity catalog reads, episodes by season,
recent watch history, and video assets by movie/episode.

## Migration 002 — membership

| Table | Key / relations | Purpose |
|---|---|---|
| `plans` | PK `plan_id` enum | Free/Premium/Ultimate price, quality cap, profile limit, enabled |
| `subscriptions` | UUID PK; FK user + plan | Provider subscription state and current period |
| `payments` | UUID PK; FK user + plan; unique provider order/payment ids | Payment records created/updated server-side |
| `promo_codes` | PK `code`; FK plan | Discount, expiry, redemption cap, active flag |
| `promo_redemptions` | UUID PK; FK user + promo code; unique `(user_id, code)` | One redemption per user/code |

`public.active_plan(p_user)` resolves the current entitlement server-side.
Clients can read their own subscriptions/payments/redemptions but cannot
write subscriptions or payments; Edge Functions using the service role are
the writers after webhook verification.

## Migration 003 — social

Profile columns added: `bio`, `avatar_seed`, `visibility`,
`show_watchlist`, `show_history`.

| Table | Key / relations | Purpose |
|---|---|---|
| `friendships` | PK `(requester_id, addressee_id)`; no self-friend check | Friend requests/status |
| `reviews` | UUID PK; FK user; unique `(user_id, title_ref)`; stars 1–5 | One review per user/title |
| `review_reports` | UUID PK; FK review + reporter; unique pair | Review moderation |
| `collections` | UUID PK; FK owner; optional unique `share_code` | Shareable collections |
| `collection_items` | PK `(collection_id, title_ref)` | Collection membership |
| `watch_parties` | UUID PK; FK host; unique invite code | Party rooms |
| `party_participants` | PK `(party_id, user_id)` | Party membership |
| `party_messages` | UUID PK; FK party + sender; body 1–500 chars | Party chat |

## Migration 004 — profiles, parental, devices, downloads

| Table | Key / relations | Purpose |
|---|---|---|
| `user_profiles` | UUID PK; FK account | Named profiles, child flag, age cap, language, region |
| `profile_watchlist` | PK `(profile_id, title_ref)` | Per-profile watchlist |
| `profile_history` | PK `(profile_id, title_ref, episode_number)` | Per-profile progress/history |
| `parental_settings` | PK/FK account | Salted PIN hash/salt only; profile-switch PIN rule |
| `devices` | UUID PK; FK account | Device registry/last seen |
| `downloads` | UUID PK; FK account, optional profile/device | Download state/quality/bytes/expiry |

Migration 004 also adds `regions text[]` and `trailer_url` to `movies`,
`anime` and `series`.

## RLS summary

RLS is enabled on every table created by the four migrations.

- Published catalog rows are publicly readable; unpublished catalog rows
  require admin. Catalog writes require Super Admin or Content Manager.
- `video_assets` and `subtitles` are admin-only through the API. Clients
  must receive temporary signed URLs from the Edge Function, never asset
  rows or provider credentials.
- `profiles`, `watchlist`, `watch_history`, `user_settings`,
  `parental_settings`, `devices`, `downloads`, subscriptions, payments and
  promo redemptions are owner-scoped with `auth.uid()`.
- `admin_roles` are readable by the owner/admin and writable only by Super
  Admin.
- Content reports can be inserted by the reporter and moderated/resolved
  by Super Admin/Moderator policies.
- Plans are publicly readable and Super Admin writable. Promo codes are
  Super Admin managed.
- Friendships are visible/mutable only to requester/addressee under the
  written policies. Reviews are publicly readable and owner-writable.
  Collections are public-or-owner readable and owner-writable; collection
  items follow collection access.
- Watch parties/participants/messages are restricted to host/participants
  under the written policies.
- Profile watchlist/history policies check that the profile belongs to the
  authenticated account.

## Enforcement gaps to close before production

- Migrations have not been applied or integration-tested.
- `title_ref` has no FK, so orphaned references are possible.
- Profile-count limits, age-cap checks at signed-URL time, watch-party
  entitlement checks and download license checks must be enforced in Edge
  Functions/database logic, not only in the Android UI.
- `signed-playback-url` still contains entitlement/provider-signing TODOs.
- Backup/restore, migration rollback and RLS penetration tests are NOT
  TESTED.
