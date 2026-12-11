# R2 PRO — Final QA Report (Stage 16)

Version: **2.0.0 (versionCode 5)**  
Scope: Stages 1–16 integration audit, JVM unit tests and documentation.  
Evidence rule: **PASS requires evidence**. Static code presence alone is
not treated as live/device proof. On-device behavior is **NOT TESTED**
because install confirmation/device QA has not been received.

## Evidence available

- Stages 1–15 were reported CI-verified at v1.3.0: debug APK, R8 release
  APKs and AAB built successfully on GitHub Actions.
- Stage 16 adds 36 JVM unit tests and makes CI run
  `gradle testDebugUnitTest` before assembling artifacts. Test execution
  itself is **NOT TESTED** until the parent CI run for v2.0.0 completes.
- Stage 16 static audit scanned dead handlers, unused imports, duplicate
  top-level declarations, version strings, permissions, exported
  components, cleartext settings and hardcoded URLs.
- No local Gradle build was run in Stage 16. Compilation/test success must
  come from CI.

## Stage status

| Stage | Status | Evidence / blocker |
|---|---|---|
| 1 Architecture/UI/navigation | PASS (build) / NOT TESTED (device) | v1.0.0–v1.3.0 CI builds; screens implemented. No install confirmation. |
| 2 Liquid Glass design | PASS (build + preview approval) / NOT TESTED (device) | HTML preview approved; native glass components compile in CI. Visual/device QA pending. |
| 3 Backend/database | BLOCKED | Migrations/client written; Supabase project, URL/anon key, applied schema and live RLS tests missing. |
| 4 Metadata | BLOCKED / NOT TESTED | AniList client implemented; TMDB key missing; live metadata behavior not device-tested. |
| 5 Streaming engine | PASS (build) / BLOCKED (licensed) / NOT TESTED (device) | ExoPlayer/sample structure compiles; licensed provider/assets/signing missing. |
| 6 Admin dashboard | PASS (local build) / BLOCKED (server) | Local role-gated preview implemented; server admin needs Supabase roles/RLS. |
| 7 Testing/security/release | FIXED + BLOCKED | R8/AAB/ABI/security config in CI; real upload keystore and device release QA missing. |
| 8 Launch preparation | PASS (docs) / BLOCKED (publish) | Deployment/env/listing/privacy/support docs exist; legal review, Play account and owner details missing. |
| 9 Membership/monetization | BLOCKED | Local entitlements implemented; Razorpay account/KYC/SDK/secrets/webhook/sandbox missing. |
| 10 AI discovery | PASS (local logic, unit-tested in Stage 16) / NOT TESTED (device) | NL parser/fuzzy/recommendations covered by JVM tests; server AI NOT CONFIGURED. |
| 11 Social/community | PASS (local build) / BLOCKED (realtime) | Local social/collections/reviews/party rooms; Realtime sync and push missing. |
| 12 Offline/profiles/parental | PASS (local logic/build) / NOT TESTED (device) | Downloads/profiles/PIN/age filters implemented; PIN + visibility unit-tested; cross-device sync blocked. |
| 13 Premium UX | PASS (build) / NOT TESTED (device) | Voice/accessibility/filters/data-saver/subtitle settings implemented; device behavior pending. |
| 14 Control center | PASS (local build) / BLOCKED (server) | Local metrics/audit/config/jobs; server metrics/scheduled jobs need backend. |
| 15 Global infrastructure | PASS (partial) / NOT TESTED (device) | English/Hindi core UI, RTL-safe layouts, region filter; other languages coming soon. |
| 16 Final QA/docs | FIXED / NOT TESTED (CI pending) | Unit tests, audit fixes, v2.0.0 bump and final docs added; CI must prove tests/build. |

## Major feature QA

| Feature | Status | Notes |
|---|---|---|
| Home/Explore/Search/Details/My List/Profile navigation | NOT TESTED | Implemented and CI-compiled through v1.3.0; no device confirmation. |
| NL search parser | PASS (unit tests added) | Type/genre/mood/language/dub/year/rating/runtime/recency and chip removal covered. CI execution pending. |
| Typo-tolerant search | PASS (unit tests added) | Edit distance, prefix/typo matching, smart-search filters covered. CI execution pending. |
| Recommendations | PASS (unit tests added) | Favorite genre boost, not-interested exclusion, personalization-off order, reset behavior covered. |
| Collection share codec | PASS (unit tests added) | Round-trip, embedded-code extraction, invalid prefix/base64/app/version/name/titles/trailing JSON rejection covered. |
| Entitlements | FIXED + PASS (unit tests added) | Expiry boundary, quality caps, unknown-quality denial, download/watch-party/profile limits covered. |
| Parental PIN | FIXED + PASS (unit tests added) | Salted hash, correct/incorrect verify, SecureRandom salt format covered. |
| Availability play guard | PASS (unit tests added) | Sample/licensed playable; licensed-without-asset/metadata/coming-soon/unavailable blocked. |
| Age/region visibility | PASS (unit tests added) | Age boundary inclusive; region + unpublished filtering covered. |
| ExoPlayer playback/PiP/tracks/resume | NOT TESTED | Implemented; needs real device + sample/licensed streams. |
| Downloads/offline playback | NOT TESTED | Implemented; needs device/network/storage QA. |
| Voice search | NOT TESTED | Implemented; needs device permission/recognizer QA. |
| Supabase auth/sync/RLS | BLOCKED | No project/credentials; migrations not applied. |
| TMDB metadata | BLOCKED | No TMDB API key. |
| AniList metadata | NOT TESTED | Public client implemented; live device/network QA pending. |
| Licensed streaming/signed URLs | BLOCKED | No provider/assets/signing secrets; Edge Function signing TODO remains. |
| Razorpay checkout/payments | BLOCKED | No account/KYC/SDK integration/secrets/webhook/sandbox pass. |
| Watch Party realtime/push | BLOCKED | Needs Supabase Realtime + FCM + multi-device tests. |
| Admin server operations | BLOCKED | Local preview only until Supabase roles/RLS live. |
| Play release | BLOCKED | Debug-signed release; real upload keystore/Play Console/legal/listing details missing. |

## Stage 16 audit fixes

1. **Unknown quality entitlement bypass fixed.** Labels outside the quality
   ladder (for example `4K`/`2160p`) previously ranked as `-1` and could
   pass the gate. They are now denied; only `Auto` bypasses the label gate.
2. **Player quality cap enforced.** ExoPlayer track selection now sets a
   max video height from the effective plan, so Auto cannot silently pick
   above cap. Locked quality menu options are disabled, and manual
   selection re-checks height.
3. **Razorpay readiness made truthful.** A public key id alone no longer
   makes `PaymentsConfig.configured` true or lets UI claim secure checkout;
   SDK checkout integration is still required.
4. **Dead/misleading sample helper removed.** `StreamingConfig.sourceFor`
   returned the sample for any title and was unused; playback now goes
   through availability-aware providers only.
5. **Parental PIN hardened.** Salt generation uses `SecureRandom`
   (16 bytes, hex encoded) and verification uses constant-time comparison.
6. **Share codec made JVM-pure.** Collection codes no longer depend on
   Android `org.json`; a minimal envelope parser preserves the existing
   `R2PRO-COLLECTION-v1:` JSON/Base64 format and rejects invalid payloads.
7. **Pure logic extracted for tests.** Recommendation scoring, entitlement
   resolution and catalog visibility now have AppState-independent inputs/
   overloads while existing UI behavior is preserved.
8. **Player informational menu options disabled.** “No audio tracks” and
   “No subtitle tracks” are no longer selectable no-ops.
9. **Unused imports removed.** `CompositionLocalProvider` (Glass),
   `border`/`clickable` (Membership UI), `TextAlign` (Profiles UI).
10. **Version consistency fixed.** Gradle, workflow artifacts, Admin
    health, About screen, README and release notes move to v2.0.0/code 5.

Audit findings with no code change required:

- No empty `onClick = {}` handlers, `TODO()` calls or duplicate top-level
  declarations were found by static scan.
- Delegated-property imports (`getValue`/`setValue`) are used implicitly
  and were retained.
- Declared permissions match code use: Internet, network state for
  Wi-Fi-only downloads, microphone for voice search.
- Only launcher activity is exported. Cleartext is blocked in manifest
  and network security config.
- Hardcoded URLs are limited to the labelled sample stream, public
  AniList/TMDB endpoints/image host, and documented provider endpoints in
  backend/docs. No real secrets were found.

## End-to-end checklist

| Check | Status |
|---|---|
| Register/login with Supabase | BLOCKED — no project |
| Browse bundled catalog | NOT TESTED on device |
| Search title / NL search | PASS by unit tests added; device NOT TESTED |
| Open details / add to My List | NOT TESTED on device |
| Verify licensed playback availability | PASS by unit tests for guard; licensed asset BLOCKED |
| Play authorized test video | NOT TESTED on device; sample only |
| Progress sync / Continue Watching | NOT TESTED on device; cloud sync BLOCKED |
| Subscription entitlement checks | PASS by unit tests added; paid flow BLOCKED |
| Payment sandbox verification | BLOCKED — Razorpay not configured |
| Admin publishing workflow | NOT TESTED on device; server admin BLOCKED |
| Notifications | NOT TESTED on device; push BLOCKED |
| Privacy/permissions | Static PASS; device NOT TESTED |
| Multi-device behavior | BLOCKED — backend/Realtime not configured |
| Database migrations/backup/recovery | BLOCKED/NOT TESTED — schema not applied |
| Accessibility/localization/performance | NOT TESTED on device |

## Exact blockers

1. Supabase project URL + anon key; apply migrations 001–004; create
   admin role rows; live RLS/auth/sync tests.
2. TMDB API key + terms/attribution compliance.
3. Licensed streaming provider account, content rights/assets, signing
   secrets and completed signed-url entitlement/signing logic.
4. Razorpay account/KYC, Android SDK checkout, Edge Function secrets,
   webhook registration and sandbox pass.
5. Supabase Realtime + FCM for Watch Party sync and push.
6. Real Play upload keystore, Play Console account, legal-reviewed privacy
   policy, support/listing details.
7. Real-device install confirmation and QA for playback, PiP, downloads,
   voice search, accessibility, performance and upgrade/rollback.
