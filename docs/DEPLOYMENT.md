# R2 PRO — Deployment Guide

Status at v1.2.0: Android app builds on GitHub Actions (debug APK, R8
release APKs, release AAB). Backend, metadata, streaming and payments are
**NOT CONFIGURED** — structure is in place, credentials are not. Nothing in
this guide invents accounts or keys; every step marked TODO needs a real
account owned by the project owner.

## 1. Android app (CI)

- Repo: `Rout-Pro/r2-pro` (source in `source-native/`).
- Workflow `.github/workflows/build-apk.yml` runs on push to `main` and on
  manual dispatch: JDK 17 + Gradle 8.7 →
  `gradle assembleDebug assembleRelease bundleRelease`.
- Artifacts: `R2Pro-v1.2.0-apk` (debug APK + arm64-v8a/x86_64 release
  APKs), `R2Pro-v1.2.0-aab` (Play bundle).
- Release builds are **debug-signed** until a real upload keystore exists.
  Debug-signed builds install fine for testing but cannot be published.

### Real signing key (required before Play submission)

1. Create an upload keystore locally (never commit it):
   `keytool -genkeypair -v -keystore r2pro-upload.jks -alias r2pro -keyalg RSA -keysize 2048 -validity 10000`
2. Store the keystore + passwords in CI secrets (e.g. base64 keystore,
   `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).
3. Update `app/build.gradle.kts` release `signingConfig` to read those
   secrets; keep the debug fallback only for local/CI test builds.
4. Enroll in Play App Signing; keep the upload key backed up offline.
   Losing it means losing the ability to update the listing.

## 2. Supabase backend (Stage 3/6/9) — NOT CONFIGURED

1. Create a project at supabase.com (owner's account).
2. Apply migrations in order:
   ```bash
   supabase link --project-ref <project-ref>
   supabase db push        # 001_init.sql, then 002_membership.sql
   ```
3. Deploy Edge Functions:
   ```bash
   supabase functions deploy signed-playback-url
   supabase functions deploy create-order
   supabase functions deploy razorpay-webhook --no-verify-jwt
   ```
4. Set function secrets (see `ENV_CHECKLIST.md`). The service-role key and
   provider secrets live ONLY here.
5. Inject the project URL + anon key into the app build config via CI
   secrets (`BackendConfig.SUPABASE_URL` / `SUPABASE_ANON_KEY`). The anon
   key is public by design; RLS is the security boundary.
6. Create the first admin: sign up in the app, then insert a row into
   `admin_roles` with `SUPER_ADMIN` via the SQL editor.

## 3. TMDB metadata (Stage 4) — NOT CONFIGURED

1. Register for a TMDB API key (owner's account) and follow TMDB's
   attribution + non-commercial/commercial terms.
2. Inject via CI secrets into `BackendConfig.TMDB_API_KEY`.
3. Metadata never grants streaming rights: Play stays disabled until a
   licensed asset exists (availability model in the app enforces this).
   AniList anime metadata already works without a key.

## 4. Licensed streaming (Stage 5) — BLOCKED on licensing

1. Choose a licensed video hosting/streaming provider (e.g. Mux, Cloudflare
   Stream, Bunny Stream) under the owner's account.
2. Upload only content R2 PRO owns or has written permission to stream.
3. Add `video_assets` rows (provider asset ids, never raw files in the DB),
   set availability `LICENSED_AVAILABLE`.
4. Set signing secrets on `signed-playback-url`
   (`STREAMING_PROVIDER`, `STREAMING_SIGNING_KEY_ID`,
   `STREAMING_SIGNING_PRIVATE_KEY`) and finish the provider signing TODO
   in that function.
5. Never point the player at scraped/unauthorized sources.

## 5. Razorpay payments (Stage 9) — NOT CONFIGURED

1. Create a Razorpay account (owner's KYC), start in **test mode**.
2. `supabase secrets set RAZORPAY_KEY_ID=... RAZORPAY_KEY_SECRET=...`
   and `RAZORPAY_WEBHOOK_SECRET=...`.
3. Add the webhook in the Razorpay dashboard pointing at
   `https://<project-ref>.supabase.co/functions/v1/razorpay-webhook`
   (events: `payment.captured`, `payment.failed`, `refund.processed`).
4. Put the public key id into the app build config
   (`PaymentsConfig.RAZORPAY_KEY_ID`) and add the Razorpay Android SDK
   checkout implementation behind `CheckoutProvider`.
5. Run full sandbox tests (success, failure, refund, webhook replay)
   before switching to live keys.

## 6. Release checklist

- [ ] Version bumped (`versionCode`/`versionName`) and release notes updated
- [ ] CI green: debug APK + release APKs + AAB artifacts present
- [ ] Release APK installs and opens on a real arm64 phone
- [ ] No secrets in source (scan) — keys only via CI/Edge secrets
- [ ] Play listing, privacy policy URL, content rating completed
- [ ] Rollback: previous APK/AAB artifact retained; backend migrations are
      additive (no destructive changes without a backup first)
