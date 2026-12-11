-- R2 PRO — Stage 3 backend schema (Supabase / PostgreSQL)
-- Apply with: supabase db push   (or paste into the SQL editor)
--
-- Security model:
--   * Row Level Security is enabled on every table.
--   * Users can read/write ONLY their own private rows
--     (profiles, watchlist, watch_history, user_settings).
--   * Published catalog rows are publicly readable.
--   * Catalog writes require an admin role in admin_roles.
--   * The service-role key bypasses RLS and must NEVER ship in the app;
--     it lives only in Edge Function secrets.

create extension if not exists "pgcrypto";

-- ---------------------------------------------------------------------------
-- Enums
-- ---------------------------------------------------------------------------
do $$ begin
  create type public.availability_state as enum (
    'METADATA_ONLY', 'LICENSED_AVAILABLE', 'COMING_SOON', 'UNAVAILABLE'
  );
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.admin_role as enum (
    'SUPER_ADMIN', 'CONTENT_MANAGER', 'MODERATOR', 'ANALYTICS_VIEWER'
  );
exception when duplicate_object then null; end $$;

-- ---------------------------------------------------------------------------
-- Catalog tables
-- ---------------------------------------------------------------------------
create table if not exists public.genres (
  id          bigint generated always as identity primary key,
  name        text not null unique,
  created_at  timestamptz not null default now()
);

create table if not exists public.movies (
  id              uuid primary key default gen_random_uuid(),
  slug            text not null unique,
  title           text not null,
  description     text not null default '',
  release_year    int,
  runtime_min     int,
  language        text not null default 'English',
  age_rating      text not null default '13+',
  rating          numeric(3,1) not null default 0,
  popularity      int not null default 0,
  poster_url      text,
  backdrop_url    text,
  availability    public.availability_state not null default 'METADATA_ONLY',
  published       boolean not null default false,
  featured        boolean not null default false,
  tmdb_id         bigint unique,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);

create table if not exists public.anime (
  id              uuid primary key default gen_random_uuid(),
  slug            text not null unique,
  title           text not null,
  description     text not null default '',
  release_year    int,
  language        text not null default 'Japanese',
  age_rating      text not null default '13+',
  rating          numeric(3,1) not null default 0,
  popularity      int not null default 0,
  poster_url      text,
  backdrop_url    text,
  dubbed          boolean not null default false,
  subbed          boolean not null default false,
  availability    public.availability_state not null default 'METADATA_ONLY',
  published       boolean not null default false,
  featured        boolean not null default false,
  anilist_id      bigint unique,
  tmdb_id         bigint unique,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);

create table if not exists public.series (
  id              uuid primary key default gen_random_uuid(),
  slug            text not null unique,
  title           text not null,
  description     text not null default '',
  release_year    int,
  language        text not null default 'English',
  age_rating      text not null default '13+',
  rating          numeric(3,1) not null default 0,
  popularity      int not null default 0,
  poster_url      text,
  backdrop_url    text,
  availability    public.availability_state not null default 'METADATA_ONLY',
  published       boolean not null default false,
  featured        boolean not null default false,
  tmdb_id         bigint unique,
  created_at      timestamptz not null default now(),
  updated_at      timestamptz not null default now()
);

create table if not exists public.seasons (
  id              uuid primary key default gen_random_uuid(),
  series_id       uuid references public.series(id) on delete cascade,
  anime_id        uuid references public.anime(id) on delete cascade,
  season_number   int not null,
  title           text,
  created_at      timestamptz not null default now(),
  constraint seasons_one_parent check (
    (series_id is not null)::int + (anime_id is not null)::int = 1
  ),
  unique (series_id, season_number),
  unique (anime_id, season_number)
);

create table if not exists public.episodes (
  id              uuid primary key default gen_random_uuid(),
  season_id       uuid not null references public.seasons(id) on delete cascade,
  episode_number  int not null,
  title           text not null,
  description     text not null default '',
  duration_min    int,
  intro_start_sec int,
  intro_end_sec   int,
  published       boolean not null default false,
  created_at      timestamptz not null default now(),
  unique (season_id, episode_number)
);

-- Licensed video assets: references/provider ids only, never raw files.
create table if not exists public.video_assets (
  id              uuid primary key default gen_random_uuid(),
  movie_id        uuid references public.movies(id) on delete cascade,
  episode_id      uuid references public.episodes(id) on delete cascade,
  provider        text not null,            -- e.g. 'mux', 'cloudflare-stream', 's3-cloudfront'
  provider_asset_id text not null,
  playback_id     text,
  format          text not null default 'HLS',  -- HLS | DASH | MP4
  quality_max     text,
  license_territories text[] not null default '{}',
  license_starts_at timestamptz,
  license_ends_at   timestamptz,
  processing_status text not null default 'PENDING', -- PENDING|READY|FAILED
  created_at      timestamptz not null default now(),
  constraint video_assets_one_parent check (
    (movie_id is not null)::int + (episode_id is not null)::int = 1
  )
);

create table if not exists public.subtitles (
  id              uuid primary key default gen_random_uuid(),
  video_asset_id  uuid not null references public.video_assets(id) on delete cascade,
  language        text not null,
  label           text not null,
  storage_path    text not null,
  is_default      boolean not null default false,
  created_at      timestamptz not null default now()
);

-- Title <-> genre joins (one per catalog type keeps FKs honest)
create table if not exists public.movie_genres (
  movie_id  uuid not null references public.movies(id) on delete cascade,
  genre_id  bigint not null references public.genres(id) on delete cascade,
  primary key (movie_id, genre_id)
);
create table if not exists public.anime_genres (
  anime_id  uuid not null references public.anime(id) on delete cascade,
  genre_id  bigint not null references public.genres(id) on delete cascade,
  primary key (anime_id, genre_id)
);
create table if not exists public.series_genres (
  series_id uuid not null references public.series(id) on delete cascade,
  genre_id  bigint not null references public.genres(id) on delete cascade,
  primary key (series_id, genre_id)
);

-- ---------------------------------------------------------------------------
-- User tables
-- ---------------------------------------------------------------------------
create table if not exists public.profiles (
  id            uuid primary key references auth.users(id) on delete cascade,
  username      text unique,
  display_name  text,
  avatar_url    text,
  created_at    timestamptz not null default now(),
  updated_at    timestamptz not null default now()
);

-- title_ref is the app-level title slug/id (catalog ids differ per type,
-- and metadata-only titles may not exist in the catalog tables yet).
create table if not exists public.watchlist (
  user_id     uuid not null references auth.users(id) on delete cascade,
  title_ref   text not null,
  created_at  timestamptz not null default now(),
  primary key (user_id, title_ref)
);

create table if not exists public.watch_history (
  user_id         uuid not null references auth.users(id) on delete cascade,
  title_ref       text not null,
  episode_number  int not null default 0,
  position_ms     bigint not null default 0,
  duration_ms     bigint not null default 0,
  watched_at      timestamptz not null default now(),
  primary key (user_id, title_ref, episode_number)
);

create table if not exists public.user_settings (
  user_id           uuid primary key references auth.users(id) on delete cascade,
  language          text not null default 'Hindi',
  subtitle_language text not null default 'English',
  playback_quality  text not null default 'Auto',
  autoplay_next     boolean not null default true,
  notifications_on  boolean not null default true,
  updated_at        timestamptz not null default now()
);

create table if not exists public.admin_roles (
  user_id     uuid not null references auth.users(id) on delete cascade,
  role        public.admin_role not null,
  granted_at  timestamptz not null default now(),
  primary key (user_id, role)
);

create table if not exists public.content_reports (
  id          uuid primary key default gen_random_uuid(),
  reporter_id uuid references auth.users(id) on delete set null,
  title_ref   text not null,
  reason      text not null,
  resolved    boolean not null default false,
  created_at  timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- Indexes
-- ---------------------------------------------------------------------------
create index if not exists idx_movies_published_popularity
  on public.movies (published, popularity desc);
create index if not exists idx_anime_published_popularity
  on public.anime (published, popularity desc);
create index if not exists idx_series_published_popularity
  on public.series (published, popularity desc);
create index if not exists idx_episodes_season
  on public.episodes (season_id, episode_number);
create index if not exists idx_watch_history_user_recent
  on public.watch_history (user_id, watched_at desc);
create index if not exists idx_video_assets_movie on public.video_assets (movie_id);
create index if not exists idx_video_assets_episode on public.video_assets (episode_id);

-- ---------------------------------------------------------------------------
-- Helper: is the caller an admin (optionally with specific roles)?
-- SECURITY DEFINER so RLS policies can read admin_roles without recursion.
-- ---------------------------------------------------------------------------
create or replace function public.is_admin(roles public.admin_role[] default null)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1 from public.admin_roles ar
    where ar.user_id = auth.uid()
      and (roles is null or ar.role = any(roles))
  );
$$;

-- ---------------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------------
alter table public.genres          enable row level security;
alter table public.movies          enable row level security;
alter table public.anime           enable row level security;
alter table public.series          enable row level security;
alter table public.seasons         enable row level security;
alter table public.episodes        enable row level security;
alter table public.video_assets    enable row level security;
alter table public.subtitles       enable row level security;
alter table public.movie_genres    enable row level security;
alter table public.anime_genres    enable row level security;
alter table public.series_genres   enable row level security;
alter table public.profiles        enable row level security;
alter table public.watchlist       enable row level security;
alter table public.watch_history   enable row level security;
alter table public.user_settings   enable row level security;
alter table public.admin_roles     enable row level security;
alter table public.content_reports enable row level security;

-- Catalog: public read of published rows; admin write.
-- (drop-then-create keeps the migration re-runnable)
do $$
declare t text;
begin
  foreach t in array array['movies','anime','series'] loop
    execute format('drop policy if exists %I on public.%I', t || '_public_read', t);
    execute format(
      'create policy %I on public.%I for select using (published or public.is_admin())',
      t || '_public_read', t);
    execute format('drop policy if exists %I on public.%I', t || '_admin_write', t);
    execute format(
      'create policy %I on public.%I for all '
      || 'using (public.is_admin(array[''SUPER_ADMIN'',''CONTENT_MANAGER'']::public.admin_role[])) '
      || 'with check (public.is_admin(array[''SUPER_ADMIN'',''CONTENT_MANAGER'']::public.admin_role[]))',
      t || '_admin_write', t);
  end loop;

  foreach t in array array['genres','seasons','movie_genres','anime_genres','series_genres'] loop
    execute format('drop policy if exists %I on public.%I', t || '_public_read', t);
    execute format('create policy %I on public.%I for select using (true)', t || '_public_read', t);
    execute format('drop policy if exists %I on public.%I', t || '_admin_write', t);
    execute format(
      'create policy %I on public.%I for all '
      || 'using (public.is_admin(array[''SUPER_ADMIN'',''CONTENT_MANAGER'']::public.admin_role[])) '
      || 'with check (public.is_admin(array[''SUPER_ADMIN'',''CONTENT_MANAGER'']::public.admin_role[]))',
      t || '_admin_write', t);
  end loop;
end $$;

drop policy if exists episodes_public_read on public.episodes;
create policy episodes_public_read on public.episodes
  for select using (published or public.is_admin());
drop policy if exists episodes_admin_write on public.episodes;
create policy episodes_admin_write on public.episodes
  for all
  using (public.is_admin(array['SUPER_ADMIN','CONTENT_MANAGER']::public.admin_role[]))
  with check (public.is_admin(array['SUPER_ADMIN','CONTENT_MANAGER']::public.admin_role[]));

-- Video assets/subtitles: admin-only via API. Playback URLs are minted by
-- the signed-playback-url Edge Function after entitlement checks; clients
-- never read asset rows directly.
drop policy if exists video_assets_admin_only on public.video_assets;
create policy video_assets_admin_only on public.video_assets
  for all using (public.is_admin()) with check (public.is_admin());
drop policy if exists subtitles_admin_only on public.subtitles;
create policy subtitles_admin_only on public.subtitles
  for all using (public.is_admin()) with check (public.is_admin());

-- Private user rows: owner-only.
drop policy if exists profiles_own on public.profiles;
create policy profiles_own on public.profiles
  for all using (auth.uid() = id) with check (auth.uid() = id);

drop policy if exists watchlist_own on public.watchlist;
create policy watchlist_own on public.watchlist
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists watch_history_own on public.watch_history;
create policy watch_history_own on public.watch_history
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

drop policy if exists user_settings_own on public.user_settings;
create policy user_settings_own on public.user_settings
  for all using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Admin roles: readable by admins, writable only by Super Admin.
drop policy if exists admin_roles_read on public.admin_roles;
create policy admin_roles_read on public.admin_roles
  for select using (public.is_admin() or auth.uid() = user_id);
drop policy if exists admin_roles_write on public.admin_roles;
create policy admin_roles_write on public.admin_roles
  for all
  using (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]))
  with check (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]));

-- Reports: users create their own; moderators/admins read + resolve.
drop policy if exists reports_insert_own on public.content_reports;
create policy reports_insert_own on public.content_reports
  for insert with check (auth.uid() = reporter_id);
drop policy if exists reports_moderate on public.content_reports;
create policy reports_moderate on public.content_reports
  for select using (
    auth.uid() = reporter_id
    or public.is_admin(array['SUPER_ADMIN','MODERATOR']::public.admin_role[])
  );
drop policy if exists reports_resolve on public.content_reports;
create policy reports_resolve on public.content_reports
  for update
  using (public.is_admin(array['SUPER_ADMIN','MODERATOR']::public.admin_role[]))
  with check (public.is_admin(array['SUPER_ADMIN','MODERATOR']::public.admin_role[]));

-- ---------------------------------------------------------------------------
-- New-user trigger: create profile + settings rows on signup.
-- ---------------------------------------------------------------------------
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.profiles (id, display_name)
  values (new.id, split_part(new.email, '@', 1))
  on conflict (id) do nothing;
  insert into public.user_settings (user_id)
  values (new.id)
  on conflict (user_id) do nothing;
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();
