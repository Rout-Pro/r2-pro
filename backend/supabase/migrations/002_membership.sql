-- R2 PRO — Stage 9 membership & payments schema (Supabase / PostgreSQL)
-- Apply after 001_init.sql:  supabase db push
--
-- Security model:
--   * RLS on every table. Users read ONLY their own subscription/payment rows.
--   * Plans are publicly readable (pricing page); writes need SUPER_ADMIN.
--   * Subscriptions and payments are written ONLY by Edge Functions using
--     the service-role key (webhook-verified). Clients can never grant
--     themselves a plan — there is no insert/update policy for users.
--   * Promo codes are admin-managed; redemption rows are user-owned but the
--     discount is applied server-side at order creation.

create extension if not exists "pgcrypto";

do $$ begin
  create type public.plan_id as enum ('FREE', 'PREMIUM', 'ULTIMATE');
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.subscription_status as enum (
    'ACTIVE', 'CANCELLED', 'EXPIRED', 'PAST_DUE'
  );
exception when duplicate_object then null; end $$;

do $$ begin
  create type public.payment_status as enum (
    'CREATED', 'PAID', 'FAILED', 'REFUNDED'
  );
exception when duplicate_object then null; end $$;

-- ---------------------------------------------------------------------------
-- Plans (admin-configurable pricing/features)
-- ---------------------------------------------------------------------------
create table if not exists public.plans (
  id              public.plan_id primary key,
  label           text not null,
  price_inr       int  not null default 0 check (price_inr >= 0),
  quality_cap     text not null default '720p',
  profiles_limit  int  not null default 1 check (profiles_limit >= 1),
  enabled         boolean not null default true,
  updated_at      timestamptz not null default now()
);

insert into public.plans (id, label, price_inr, quality_cap, profiles_limit) values
  ('FREE',     'Free',     0,   '720p',  1),
  ('PREMIUM',  'Premium',  149, '1080p', 3),
  ('ULTIMATE', 'Ultimate', 299, '1080p', 5)
on conflict (id) do nothing;

-- ---------------------------------------------------------------------------
-- Subscriptions (server-written only)
-- ---------------------------------------------------------------------------
create table if not exists public.subscriptions (
  id                    uuid primary key default gen_random_uuid(),
  user_id               uuid not null references auth.users (id) on delete cascade,
  plan_id               public.plan_id not null references public.plans (id),
  status                public.subscription_status not null default 'ACTIVE',
  provider              text not null default 'razorpay',
  provider_subscription_id text,
  current_period_start  timestamptz not null default now(),
  current_period_end    timestamptz not null,
  cancel_at_period_end  boolean not null default false,
  created_at            timestamptz not null default now(),
  updated_at            timestamptz not null default now()
);
create index if not exists subscriptions_user_idx
  on public.subscriptions (user_id, status);

-- ---------------------------------------------------------------------------
-- Payments (server-written only, from verified webhooks)
-- ---------------------------------------------------------------------------
create table if not exists public.payments (
  id                uuid primary key default gen_random_uuid(),
  user_id           uuid not null references auth.users (id) on delete cascade,
  plan_id           public.plan_id not null references public.plans (id),
  amount_inr        int not null check (amount_inr >= 0),
  currency          text not null default 'INR',
  status            public.payment_status not null default 'CREATED',
  provider          text not null default 'razorpay',
  provider_order_id text unique,
  provider_payment_id text unique,
  promo_code        text,
  created_at        timestamptz not null default now(),
  updated_at        timestamptz not null default now()
);
create index if not exists payments_user_idx on public.payments (user_id, created_at desc);

-- ---------------------------------------------------------------------------
-- Promo codes + redemptions
-- ---------------------------------------------------------------------------
create table if not exists public.promo_codes (
  code            text primary key,
  percent_off     int not null check (percent_off between 1 and 90),
  plan_id         public.plan_id not null references public.plans (id),
  expires_at      timestamptz not null,
  max_redemptions int not null default 100 check (max_redemptions >= 1),
  active          boolean not null default true,
  created_at      timestamptz not null default now()
);

create table if not exists public.promo_redemptions (
  id          uuid primary key default gen_random_uuid(),
  user_id     uuid not null references auth.users (id) on delete cascade,
  code        text not null references public.promo_codes (code),
  plan_id     public.plan_id not null,
  percent_off int not null,
  redeemed_at timestamptz not null default now(),
  unique (user_id, code)
);
create index if not exists promo_redemptions_code_idx
  on public.promo_redemptions (code);

-- ---------------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------------
alter table public.plans             enable row level security;
alter table public.subscriptions     enable row level security;
alter table public.payments          enable row level security;
alter table public.promo_codes       enable row level security;
alter table public.promo_redemptions enable row level security;

-- Plans: public read, Super Admin write.
drop policy if exists plans_public_read on public.plans;
create policy plans_public_read on public.plans
  for select using (true);
drop policy if exists plans_admin_write on public.plans;
create policy plans_admin_write on public.plans
  for all
  using (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]))
  with check (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]));

-- Subscriptions/payments: owner read only. NO client insert/update/delete —
-- writes happen exclusively through Edge Functions (service role).
drop policy if exists subscriptions_owner_read on public.subscriptions;
create policy subscriptions_owner_read on public.subscriptions
  for select using (auth.uid() = user_id);
drop policy if exists payments_owner_read on public.payments;
create policy payments_owner_read on public.payments
  for select using (auth.uid() = user_id);

-- Promo codes: admin-managed; users validate via Edge Function, not directly.
drop policy if exists promo_codes_admin_all on public.promo_codes;
create policy promo_codes_admin_all on public.promo_codes
  for all
  using (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]))
  with check (public.is_admin(array['SUPER_ADMIN']::public.admin_role[]));

-- Redemptions: owner read; insert happens in create-order after validation.
drop policy if exists promo_redemptions_owner_read on public.promo_redemptions;
create policy promo_redemptions_owner_read on public.promo_redemptions
  for select using (auth.uid() = user_id);

-- Helper: current entitlement for a user (used by signed-playback-url).
create or replace function public.active_plan(p_user uuid)
returns public.plan_id
language sql stable security definer set search_path = public as $$
  select coalesce(
    (select plan_id from public.subscriptions
      where user_id = p_user
        and status = 'ACTIVE'
        and current_period_end > now()
      order by current_period_end desc
      limit 1),
    'FREE'::public.plan_id
  );
$$;
