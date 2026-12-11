-- R2 PRO — Stage 11: Social & Community schema
-- ============================================================================
-- STATUS: NOT CONFIGURED. This migration is ready to apply, but no Supabase
-- project is connected yet. The app runs the same features local-first
-- (friends, reviews, collections, watch parties on-device) and labels
-- sync/realtime as NOT CONFIGURED until this schema + Supabase Realtime are
-- live. Apply with: supabase db push (after `supabase link`).
--
-- Server-side enforcement notes:
--   * Watch Party hosting requires an active Premium/Ultimate subscription:
--     enforce in an Edge Function (or a BEFORE INSERT trigger checking
--     public.subscriptions) — never trust the client entitlement alone.
--   * Review/party-message rate limits and profanity filtering belong in
--     Edge Functions or triggers; RLS below only scopes ownership.
--   * Synchronized playback uses Supabase Realtime broadcast on
--     party:{id} channels; party_messages rows are the durable chat log.
-- ============================================================================

-- Social fields on the existing profile row (001_init.sql).
alter table public.profiles
  add column if not exists bio text check (char_length(bio) <= 160),
  add column if not exists avatar_seed int not null default 0,
  add column if not exists visibility text not null default 'friends'
    check (visibility in ('public', 'friends', 'private')),
  add column if not exists show_watchlist boolean not null default true,
  add column if not exists show_history boolean not null default false;

-- ---------------------------------------------------------------------------
-- Friendships (one row per pair; requester -> addressee)
-- ---------------------------------------------------------------------------
create table if not exists public.friendships (
  requester_id uuid not null references auth.users(id) on delete cascade,
  addressee_id uuid not null references auth.users(id) on delete cascade,
  status       text not null default 'pending'
               check (status in ('pending', 'accepted', 'blocked')),
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now(),
  primary key (requester_id, addressee_id),
  check (requester_id <> addressee_id)
);
create index if not exists friendships_addressee_idx
  on public.friendships (addressee_id, status);

-- ---------------------------------------------------------------------------
-- Reviews & ratings (title_ref = app-level title slug, as in watchlist)
-- ---------------------------------------------------------------------------
create table if not exists public.reviews (
  id         uuid primary key default gen_random_uuid(),
  user_id    uuid not null references auth.users(id) on delete cascade,
  title_ref  text not null,
  stars      int not null check (stars between 1 and 5),
  body       text check (char_length(body) <= 1000),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (user_id, title_ref)
);
create index if not exists reviews_title_idx on public.reviews (title_ref);

create table if not exists public.review_reports (
  id          uuid primary key default gen_random_uuid(),
  review_id   uuid not null references public.reviews(id) on delete cascade,
  reporter_id uuid not null references auth.users(id) on delete cascade,
  reason      text not null,
  resolved    boolean not null default false,
  created_at  timestamptz not null default now(),
  unique (review_id, reporter_id)
);

-- ---------------------------------------------------------------------------
-- Shareable collections (shared watchlists)
-- ---------------------------------------------------------------------------
create table if not exists public.collections (
  id          uuid primary key default gen_random_uuid(),
  owner_id    uuid not null references auth.users(id) on delete cascade,
  name        text not null check (char_length(name) between 1 and 60),
  description text check (char_length(description) <= 300),
  is_public   boolean not null default false,
  share_code  text unique,
  created_at  timestamptz not null default now(),
  updated_at  timestamptz not null default now()
);

create table if not exists public.collection_items (
  collection_id uuid not null references public.collections(id) on delete cascade,
  title_ref     text not null,
  added_at      timestamptz not null default now(),
  primary key (collection_id, title_ref)
);

-- ---------------------------------------------------------------------------
-- Watch parties + chat
-- ---------------------------------------------------------------------------
create table if not exists public.watch_parties (
  id             uuid primary key default gen_random_uuid(),
  host_id        uuid not null references auth.users(id) on delete cascade,
  title_ref      text not null,
  episode_number int not null default 0,
  invite_code    text not null unique,
  is_live        boolean not null default true,
  created_at     timestamptz not null default now(),
  ended_at       timestamptz
);

create table if not exists public.party_participants (
  party_id  uuid not null references public.watch_parties(id) on delete cascade,
  user_id   uuid not null references auth.users(id) on delete cascade,
  joined_at timestamptz not null default now(),
  primary key (party_id, user_id)
);

create table if not exists public.party_messages (
  id         uuid primary key default gen_random_uuid(),
  party_id   uuid not null references public.watch_parties(id) on delete cascade,
  sender_id  uuid not null references auth.users(id) on delete cascade,
  body       text not null check (char_length(body) between 1 and 500),
  created_at timestamptz not null default now()
);
create index if not exists party_messages_party_idx
  on public.party_messages (party_id, created_at);

-- ---------------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------------
alter table public.friendships enable row level security;
alter table public.reviews enable row level security;
alter table public.review_reports enable row level security;
alter table public.collections enable row level security;
alter table public.collection_items enable row level security;
alter table public.watch_parties enable row level security;
alter table public.party_participants enable row level security;
alter table public.party_messages enable row level security;

-- Friendships: both parties can read; requester creates; either can update
-- (accept/block) or delete (unfriend/decline).
create policy friendships_select on public.friendships
  for select using (auth.uid() in (requester_id, addressee_id));
create policy friendships_insert on public.friendships
  for insert with check (auth.uid() = requester_id);
create policy friendships_update on public.friendships
  for update using (auth.uid() in (requester_id, addressee_id));
create policy friendships_delete on public.friendships
  for delete using (auth.uid() in (requester_id, addressee_id));

-- Reviews: public read (app filters by profile visibility for display);
-- owners write their own.
create policy reviews_select on public.reviews for select using (true);
create policy reviews_insert on public.reviews
  for insert with check (auth.uid() = user_id);
create policy reviews_update on public.reviews
  for update using (auth.uid() = user_id);
create policy reviews_delete on public.reviews
  for delete using (auth.uid() = user_id);

create policy review_reports_insert on public.review_reports
  for insert with check (auth.uid() = reporter_id);
create policy review_reports_select_own on public.review_reports
  for select using (auth.uid() = reporter_id);

-- Collections: public ones readable by all; owners manage their own.
create policy collections_select on public.collections
  for select using (is_public or auth.uid() = owner_id);
create policy collections_write on public.collections
  for all using (auth.uid() = owner_id) with check (auth.uid() = owner_id);

create policy collection_items_select on public.collection_items
  for select using (exists (
    select 1 from public.collections c
    where c.id = collection_id and (c.is_public or c.owner_id = auth.uid())
  ));
create policy collection_items_write on public.collection_items
  for all using (exists (
    select 1 from public.collections c
    where c.id = collection_id and c.owner_id = auth.uid()
  ));

-- Watch parties: participants + host can read; host manages the party.
create policy watch_parties_select on public.watch_parties
  for select using (
    auth.uid() = host_id or exists (
      select 1 from public.party_participants p
      where p.party_id = id and p.user_id = auth.uid()
    )
  );
create policy watch_parties_insert on public.watch_parties
  for insert with check (auth.uid() = host_id);
create policy watch_parties_update on public.watch_parties
  for update using (auth.uid() = host_id);
create policy watch_parties_delete on public.watch_parties
  for delete using (auth.uid() = host_id);

create policy party_participants_select on public.party_participants
  for select using (exists (
    select 1 from public.party_participants me
    where me.party_id = party_id and me.user_id = auth.uid()
  ) or exists (
    select 1 from public.watch_parties w
    where w.id = party_id and w.host_id = auth.uid()
  ));
create policy party_participants_insert on public.party_participants
  for insert with check (auth.uid() = user_id);
create policy party_participants_delete on public.party_participants
  for delete using (auth.uid() = user_id);

create policy party_messages_select on public.party_messages
  for select using (exists (
    select 1 from public.party_participants p
    where p.party_id = party_id and p.user_id = auth.uid()
  ) or exists (
    select 1 from public.watch_parties w
    where w.id = party_id and w.host_id = auth.uid()
  ));
create policy party_messages_insert on public.party_messages
  for insert with check (
    auth.uid() = sender_id and exists (
      select 1 from public.party_participants p
      where p.party_id = party_id and p.user_id = auth.uid()
    )
  );
