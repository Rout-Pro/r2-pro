-- R2 PRO — Stage 12: Multiple profiles, parental controls, devices, downloads
-- ============================================================================
-- STATUS: NOT CONFIGURED. Ready to apply once a Supabase project exists.
-- The app implements profiles/parental/downloads local-first today:
--   * per-profile watchlist/history/settings snapshots on-device,
--   * parental PIN stored as a salted SHA-256 hash (never the raw PIN),
--   * age-rating filter applied to every catalog surface per profile,
--   * downloads to app-private storage with Range resume.
--
-- Server-side enforcement notes (when backend lands):
--   * Profile-count entitlement (Free 1 / Premium 3 / Ultimate 5) must be
--     enforced server-side: BEFORE INSERT trigger on user_profiles counting
--     rows vs the owner's active subscription plan. Client checks alone are
--     not enforcement.
--   * Age caps must ALSO be enforced when minting signed playback URLs
--     (signed-playback-url Edge Function): compare the title's age rating
--     with the requesting profile's age_cap and refuse above-cap titles.
--   * The parental PIN hash must never be readable by child sessions; keep
--     parental_settings owner-only via RLS (below) and verify PIN changes
--     in an Edge Function.
--   * Download licenses: offline playback rights come from the streaming
--     provider's DRM/license terms; the downloads table only records state.
-- ============================================================================

-- ---------------------------------------------------------------------------
-- Per-account viewing profiles (Netflix-style), distinct from public.profiles
-- (the account/social identity from 001_init.sql).
-- ---------------------------------------------------------------------------
create table if not exists public.user_profiles (
  id          uuid primary key default gen_random_uuid(),
  account_id  uuid not null references auth.users(id) on delete cascade,
  name        text not null check (char_length(name) between 1 and 30),
  avatar_seed int not null default 0,
  is_child    boolean not null default false,
  age_cap     int check (age_cap in (7, 13, 16, 18)),  -- null = no cap
  language    text not null default 'en',
  region      text not null default 'IN',
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);
create index if not exists user_profiles_account_idx
  on public.user_profiles (account_id);

-- Per-profile library/settings (server mirror of the app's local snapshots).
create table if not exists public.profile_watchlist (
  profile_id uuid not null references public.user_profiles(id) on delete cascade,
  title_ref  text not null,
  created_at timestamptz not null default now(),
  primary key (profile_id, title_ref)
);

create table if not exists public.profile_history (
  profile_id     uuid not null references public.user_profiles(id) on delete cascade,
  title_ref      text not null,
  episode_number int not null default 0,
  position_ms    bigint not null default 0,
  duration_ms    bigint not null default 0,
  watched_at     timestamptz not null default now(),
  primary key (profile_id, title_ref, episode_number)
);

-- ---------------------------------------------------------------------------
-- Parental controls (one row per account)
-- ---------------------------------------------------------------------------
create table if not exists public.parental_settings (
  account_id   uuid primary key references auth.users(id) on delete cascade,
  pin_hash     text,           -- salted hash only; raw PIN never stored
  pin_salt     text,
  require_pin_for_profile_switch boolean not null default true,
  updated_at   timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- Devices (multi-device management; app shows this device for real today,
-- other devices activate with this table + session tracking)
-- ---------------------------------------------------------------------------
create table if not exists public.devices (
  id           uuid primary key default gen_random_uuid(),
  account_id   uuid not null references auth.users(id) on delete cascade,
  device_name  text not null,
  platform     text not null default 'android',
  os_version   text,
  app_version  text,
  last_seen_at timestamptz not null default now(),
  created_at   timestamptz not null default now()
);
create index if not exists devices_account_idx on public.devices (account_id);

-- ---------------------------------------------------------------------------
-- Downloads (state mirror; files stay on-device in app-private storage)
-- ---------------------------------------------------------------------------
create table if not exists public.downloads (
  id             uuid primary key default gen_random_uuid(),
  account_id     uuid not null references auth.users(id) on delete cascade,
  profile_id     uuid references public.user_profiles(id) on delete set null,
  device_id      uuid references public.devices(id) on delete set null,
  title_ref      text not null,
  episode_number int not null default 0,
  quality        text not null,
  status         text not null default 'downloading'
                 check (status in ('downloading', 'paused', 'completed',
                                   'failed', 'expired')),
  bytes          bigint not null default 0,
  expires_at     timestamptz,
  created_at     timestamptz not null default now(),
  updated_at     timestamptz not null default now()
);
create index if not exists downloads_account_idx on public.downloads (account_id);

-- Regional availability on catalog tables (Stage 15 territory filter).
-- Empty/'GLOBAL' = available everywhere; otherwise ISO country codes.
alter table public.movies add column if not exists regions text[] not null default '{GLOBAL}';
alter table public.anime  add column if not exists regions text[] not null default '{GLOBAL}';
alter table public.series add column if not exists regions text[] not null default '{GLOBAL}';
alter table public.movies add column if not exists trailer_url text;
alter table public.anime  add column if not exists trailer_url text;
alter table public.series add column if not exists trailer_url text;

-- ---------------------------------------------------------------------------
-- Row Level Security: everything is owner-scoped.
-- ---------------------------------------------------------------------------
alter table public.user_profiles enable row level security;
alter table public.profile_watchlist enable row level security;
alter table public.profile_history enable row level security;
alter table public.parental_settings enable row level security;
alter table public.devices enable row level security;
alter table public.downloads enable row level security;

create policy user_profiles_owner on public.user_profiles
  for all using (auth.uid() = account_id)
  with check (auth.uid() = account_id);

create policy profile_watchlist_owner on public.profile_watchlist
  for all using (exists (
    select 1 from public.user_profiles p
    where p.id = profile_id and p.account_id = auth.uid()
  ));

create policy profile_history_owner on public.profile_history
  for all using (exists (
    select 1 from public.user_profiles p
    where p.id = profile_id and p.account_id = auth.uid()
  ));

-- PIN hash is owner-only; never expose to other sessions.
create policy parental_settings_owner on public.parental_settings
  for all using (auth.uid() = account_id)
  with check (auth.uid() = account_id);

create policy devices_owner on public.devices
  for all using (auth.uid() = account_id)
  with check (auth.uid() = account_id);

create policy downloads_owner on public.downloads
  for all using (auth.uid() = account_id)
  with check (auth.uid() = account_id);
