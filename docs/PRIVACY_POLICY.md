# R2 PRO — Privacy Policy

> **DRAFT — requires legal review before publishing.** This draft describes
> the app's actual behavior at v1.2.0 and must be reviewed by a qualified
> lawyer in the operating jurisdiction, then hosted at a public URL and
> linked from the Play listing and the app. Placeholders: [COMPANY/OWNER
> NAME], [SUPPORT EMAIL], [EFFECTIVE DATE].

Last updated: [EFFECTIVE DATE]

R2 PRO ("the app") is operated by [COMPANY/OWNER NAME]. This policy
explains what data the app collects, why, and the choices you have.

## Data stored on your device

The app stores the following locally on your phone: your watchlist,
favorites, likes, hidden titles, watch history, playback progress, recent
searches, app settings, membership plan state, promo redemptions, and —
if you use the admin preview — local catalog edits. This data stays on
your device unless cloud sync (below) is enabled. The file containing
your encrypted sign-in token is excluded from Android cloud backup and
device-to-device transfer.

## Account and cloud sync

If cloud sign-in is enabled for your build, your email address and a
password (handled by our authentication provider, Supabase; we never see
or store your password) are used to create your account. When signed in,
your watchlist, playback progress and settings sync to our Supabase
database so they follow you across devices. Row Level Security ensures
only you can access your rows.

## Membership and payments

If paid membership is enabled, payments are processed by Razorpay. We
never receive or store your card, UPI or bank details. We store payment
records (plan, amount, status, provider order id) to manage your
subscription and support refunds.

## Metadata providers

To show movie/anime information, the app queries TMDB and AniList with
search terms and title identifiers. These providers receive standard
request data (such as IP address) under their own privacy policies.
Metadata availability does not mean a title is available to stream.

## Personalization

Recommendations and the Ask R2 assistant run on your device against the
app catalog using your favorites, likes and watch history. You can turn
personalization off, reset recommendation history, and clear watch
history at any time in Profile. We do not sell personal data and the app
contains no advertising or third-party analytics SDKs in this version.

## Data retention and deletion

Local data is deleted when you clear it in the app or uninstall. For cloud
data, contact [SUPPORT EMAIL] to request export or deletion of your
account and synced data; we will act within the period required by
applicable law. Payment records may be retained longer where tax or
accounting law requires it.

## Children

The catalog includes content rated up to 18+. The app is not directed at
children under the age required by applicable law in your region.
Parental controls are planned; until they ship, guardians should supervise
use.

## Security

All network traffic uses HTTPS; cleartext traffic is blocked. Sign-in
tokens are encrypted with the Android Keystore. Server secrets never ship
in the app.

## Changes

We will update this policy when data practices change and note the new
effective date above. Material changes will be announced in the app.

## Contact

[SUPPORT EMAIL]
