# כרמיאל עכשיו

Hebrew, right-to-left Android app for Gal's family. Package `com.galmerom.karmielnow`. Kotlin, Jetpack Compose, Material 3, minSdk 26. Light themes only — never add a dark mode. Color themes in the side menu change the accent and the light background tint. Font size can only be enlarged (בינוני is the floor).

Phases 1–3: news, alerts, rail, weather, air quality, events, cinema, food, shared family ratings, and Shabbat-open places, plus sign-in, themes, and the unread/jump behavior. City info, medicines, discounts, and the 106 hotline stay out of the menu. No Instagram. No push notifications. The phone does not call Google Places or the Air Quality API.

## Do not

- Do not edit `bot-bekalut/`, `voice-notebook/`, `outfit-tracker/`, `quick-dial/`, or their workflows. The only workflow for this app is `.github/workflows/karmiel-now.yml`.
- Do not enable Firebase billing, Blaze, Cloud Functions, or Firestore TTL.
- Do not commit `app/keystore.properties` or `app/*.keystore`. CI copies the bot-bekalut debug keystore at build time. `app/google-services.json` is the shared bot-bekalut config (bot-bekalut, karmiel-now, and voice-notebook). Replace it only with a file downloaded from that Firebase project.
- Do not write `kn_places`, `kn_air`, or other content collections from the phone. User writes are `users/{uid}/kn_settings`, `users/{uid}/kn_cursor`, and the signed-in user's own `kn_ratings/{placeId}__{uid}` document.
- Do not run local Gradle loops. CI builds and publishes the APK.

## Behavior

- Google sign-in on first launch. Allow-list is `Family.kt`, and the same addresses must be in `firestore.rules`. Anyone else sees «לחשבון הזה אין גישה» and can sign out.
- Opening a feed jumps to the first unread row and highlights it briefly. If nothing is unread, the saved scroll position is restored. «לקפוץ לעדכני» shows while the latest rows are below the viewport. The scrollbar is on the physical left edge.
- Refresh quietly when the app returns to the foreground. The top refresh icon reloads Firestore. The weather button calls Open-Meteo directly.
- Feeds are oldest at the top and latest at the bottom. Events are tier 1 then 2 then 3, and inside a tier by start time. Gallery / new-age events (`hidden_default`) are hidden until the filter is on. Kiryon and Cinemall are off until their buttons are on. Special screenings sit in «הקרנות מיוחדות».

See `SCHEMA.md` for the Firestore contract and `README.md` for the file map.
