# R2 PRO — Support Checklist

Owner placeholders: support inbox [SUPPORT EMAIL], response-time target
[RESPONSE TARGET, e.g. 2 business days]. Nothing here assumes staff or
tooling that does not exist yet.

## Before launch

- [ ] Support email created and monitored; auto-reply with FAQ link set up
- [ ] FAQ page covering: install, sign-in, membership, refunds, playback
      quality, downloads (when shipped), account deletion
- [ ] Refund/cancellation policy written and consistent with Razorpay +
      Play policy (decide: pro-rata or period-end; document it)
- [ ] Privacy policy legally reviewed and hosted; URL in Play listing
- [ ] In-app support entry point (Profile → Support) — TODO, not in v1.2.0
- [ ] Crash reporting decision made (none in v1.2.0; Play Console vitals
      are the minimum)

## Common issues and first responses

| Issue | Check first |
|---|---|
| App will not install | Android version (min 8.0 / API 26), correct ABI APK (arm64-v8a for most phones), storage space |
| Video does not play | Title availability badge — Metadata Only titles have no licensed video by design; network; try sample title to isolate player vs asset |
| Quality stuck at 720p | Free plan cap — Membership screen explains; Premium unlocks 1080p |
| Paid but plan not active | Check `payments` + `subscriptions` rows and webhook delivery in Razorpay dashboard; never grant manually without a verified payment record |
| Promo code rejected | Expiry, plan match, redemption limit, already redeemed (Admin → Plans) |
| Sign-in fails | Backend configured? Email verified? Supabase auth logs |
| Recommendations look wrong | Profile → Smart Discovery → Reset Recommendation History |

## Escalation data to collect (with user consent)

- App version (Profile → About), Android version, device model
- Title name + episode, timestamp, screenshot of the error
- For payments: Razorpay payment id from the user's receipt — never ask
  for card/UPI details or passwords

## Operational routines

- [ ] Weekly: check playback error log trends (Admin → Errors is local-only
      until backend telemetry exists), open content reports, failed webhooks
- [ ] Monthly: review plan pricing/promos, metadata quality queue,
      dependency updates, backup restore test for Supabase
- [ ] Per release: update RELEASE_NOTES.md, Play listing "What's new",
      verify rollback artifact exists
