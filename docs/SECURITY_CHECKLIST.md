# R2 PRO — Security Checklist

Version documented: 2.0.0. Status values are truthful: checked in code,
BLOCKED on configuration, or NOT TESTED on device/live backend.

## Secrets and configuration

- [x] No real API keys, passwords, signing keys or provider secrets are
  hardcoded in Android source.
- [x] Supabase service-role, Razorpay secret/webhook secret and streaming
  signing keys are documented as Edge Function secrets only.
- [x] Public config placeholders are empty and labelled NOT CONFIGURED.
- [x] Razorpay UI cannot claim checkout readiness from a key id alone;
  SDK checkout integration is still required.
- [ ] Inject public config through build config/CI secrets instead of
  editing source constants for release builds.
- [ ] Rotate any leaked anon/public key; immediately rotate private keys
  in provider dashboards and Edge Function secrets.

## Android app

- [x] Cleartext traffic blocked in manifest and network security config.
- [x] Only `INTERNET`, `ACCESS_NETWORK_STATE` and `RECORD_AUDIO`
  permissions are declared. Network state is used for Wi-Fi-only
  downloads; microphone is runtime-requested for voice search.
- [x] Only launcher `MainActivity` is exported; no other exported
  components are declared.
- [x] Refresh token is encrypted with Android Keystore before storage.
- [x] Backup/data-extraction rules exclude `r2pro_library.json`, shared
  prefs and databases.
- [x] Parental PIN is stored only as a salted SHA-256 hash; salt uses
  `SecureRandom`; verification uses constant-time comparison.
- [x] Admin asset URLs and downloads require HTTPS.
- [x] Availability guard prevents Play for metadata-only/coming-soon/
  unavailable titles and licensed titles without an asset.
- [x] Player track selection enforces plan quality cap, including Auto;
  locked quality options are disabled.
- [x] Unknown quality labels fail the entitlement gate.
- [ ] Device-test permission denial paths, PiP, downloads, voice search,
  subtitle/audio tracks and process-death restore.
- [ ] Add certificate pinning only if an operational rotation plan exists;
  do not pin blindly.

## Authentication and authorization

- [ ] Supabase project is BLOCKED/NOT CONFIGURED.
- [ ] Apply migrations 001–004 and test RLS with anon, owner, other-user,
  Content Manager, Moderator, Analytics Viewer and Super Admin accounts.
- [ ] Confirm clients cannot write `subscriptions`, `payments`,
  `video_assets`, `subtitles`, `admin_roles` or other users' private rows.
- [ ] Confirm local Admin preview cannot be mistaken for production admin;
  production admin must depend on server `admin_roles` + RLS.
- [ ] Test session refresh, revoked sessions, email verification and
  account deletion/export flows.

## Streaming and licensing

- [x] Only labelled sample stream is bundled; no scraped sources.
- [ ] Licensed provider, content rights, asset rows and signing secrets
  are BLOCKED/NOT CONFIGURED.
- [ ] Complete `signed-playback-url` entitlement, age-cap, territory,
  license-window and provider-signing checks.
- [ ] Test signed URL expiry, replay, wrong-user access, region denial,
  child-profile denial and expired-license denial.
- [ ] Confirm downloads only work for assets whose license/provider terms
  explicitly allow offline use.

## Payments

- [ ] Razorpay account/KYC, SDK checkout, Edge Function secrets and
  webhook registration are BLOCKED/NOT CONFIGURED.
- [x] Client never stores card/UPI/bank details and never grants a plan
  from a client-side success claim.
- [ ] Sandbox-test order creation, checkout success/failure, webhook
  signature failure, replay/idempotency, refunds and subscription expiry.
- [ ] Complete refund-expiry handling in `razorpay-webhook`.

## Privacy and data

- [ ] Privacy policy is still a draft requiring legal review and hosting.
- [ ] Fill Play Data Safety from actual configured behavior only.
- [ ] Decide crash/analytics provider and disclose it before enabling.
- [ ] Test local data deletion, backup exclusion, account export/deletion
  and child-profile restrictions on device.
- [ ] Review social visibility defaults and moderation/reporting flows
  before enabling cross-device social.

## Release

- [x] CI runs JVM unit tests before assembling APK/AAB.
- [x] Release build uses R8 + resource shrinking and ABI splits.
- [ ] Real Play upload keystore and Play Console account are BLOCKED.
- [ ] Verify release APK/AAB install, upgrade, signing and rollback on a
  real arm64 device.
- [ ] Complete Play listing, content rating, privacy URL, support email
  and data-safety declarations with owner-approved details.
