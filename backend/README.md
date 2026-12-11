# R2 PRO Backend (Stage 3/5)

Supabase backend structure for R2 PRO. **Status: NOT CONFIGURED** — no
Supabase project exists yet, so the Android app runs fully local and says so
in the UI. Everything here is ready to apply the moment a project exists.

## Layout

```
backend/
  supabase/
    migrations/
      001_init.sql                    -- schema + RLS + signup trigger
    functions/
      signed-playback-url/
        index.ts                      -- Edge Function: entitlement + signed URL
```

## Schema (001_init.sql)

Catalog: `genres`, `movies`, `anime`, `series`, `seasons`, `episodes`,
`video_assets` (provider references only — never raw video files),
`subtitles`, and `movie_genres` / `anime_genres` / `series_genres` joins.

Users: `profiles`, `watchlist`, `watch_history`, `user_settings`,
`admin_roles` (Super Admin / Content Manager / Moderator / Analytics
Viewer), `content_reports`.

Availability is an enum on every catalog title: `METADATA_ONLY`,
`LICENSED_AVAILABLE`, `COMING_SOON`, `UNAVAILABLE`. Metadata existing never
implies streaming rights; Play enables only for licensed assets.

## Security model

- Row Level Security on **every** table.
- Users read/write only their own rows (`auth.uid() = user_id`).
- Published catalog rows are publicly readable; catalog writes require
  Super Admin or Content Manager (checked via `public.is_admin()`).
- `video_assets` / `subtitles` are admin-only through the API — clients get
  temporary signed URLs from the Edge Function, never asset rows.
- The **service-role key must never ship in the Android app**. It exists
  only as an Edge Function secret. The app uses the anon key + user JWT.

## To activate

1. Create a project at supabase.com (free tier is fine to start).
2. Apply the migration:
   ```bash
   supabase link --project-ref <your-project-ref>
   supabase db push
   ```
   (or paste `001_init.sql` into the dashboard SQL editor)
3. Deploy the Edge Function:
   ```bash
   supabase functions deploy signed-playback-url
   ```
4. Put the project URL + **anon** key into the app build config
   (`BackendConfig.SUPABASE_URL` / `SUPABASE_ANON_KEY` — inject via CI
   secrets, never commit real keys to source).
5. Make yourself admin (SQL editor, after signing up in the app):
   ```sql
   insert into public.admin_roles (user_id, role)
   values ('<your-auth-user-uuid>', 'SUPER_ADMIN');
   ```
6. For licensed streaming (Stage 5): choose a provider (Mux, Cloudflare
   Stream, or S3+CloudFront), upload only content R2 PRO owns or is
   licensed to distribute, add `video_assets` rows, and set the signing
   secrets documented at the top of the Edge Function.

## Credentials still needed from the owner

| Service | Needed | Where it goes |
| --- | --- | --- |
| Supabase | Project URL + anon key | App build config / CI secrets |
| Supabase | Service-role key | Edge Function secrets only |
| TMDB | API key (v3) | App build config / CI secrets |
| Streaming provider | Account + signing keys | Edge Function secrets only |
