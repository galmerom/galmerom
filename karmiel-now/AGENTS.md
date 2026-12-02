# כרמיאל עכשיו

Hebrew, right-to-left Android app for Gal's family. Package `com.galmerom.karmielnow`. Kotlin, Jetpack Compose, Material 3, minSdk 26. Light themes only — never add a dark mode. Color themes in the side menu change the accent and the light background tint. Font size can only be enlarged (בינוני is the floor).

The home screen replaces the bottom bar. Feeds are newest first. Opening a screen clears its home badge. City info, deals, the 106 report, and Gal-only medicines are in the app. ynet and medicine answers use FCM. The phone does not call Google Places or the Air Quality API. Deal photos are not stored.

## Do not

- Do not edit `bot-bekalut/`, `voice-notebook/`, `outfit-tracker/`, `quick-dial/`, or their workflows. The only workflow for this app is `.github/workflows/karmiel-now.yml`.
- Do not enable Firebase billing, Blaze, Cloud Functions, or Firestore TTL.
- Do not commit `app/keystore.properties` or `app/*.keystore`. CI copies the bot-bekalut debug keystore at build time. `app/google-services.json` is the shared bot-bekalut config (bot-bekalut, karmiel-now, and voice-notebook). Replace it only with a file downloaded from that Firebase project.
- Do not write `kn_places`, `kn_air`, or other content collections from the phone. User writes are `users/{uid}/kn_settings`, `users/{uid}/kn_cursor`, and the signed-in user's own `kn_ratings/{placeId}__{uid}` document.
- Do not run local Gradle loops. CI builds and publishes the APK.

## Behavior

- Google sign-in on first launch. Allow-list is `Family.kt`, and the same addresses must be in `firestore.rules`. Anyone else sees «לחשבון הזה אין גישה» and can sign out.
- Feeds are newest at the top. There is no jump to an unread row. A home badge counts items newer than the last time that screen was opened, and opening the screen clears it.
- Refresh quietly when the app returns to the foreground. The top refresh icon reloads Firestore. The weather screen can refresh Open-Meteo directly.
- Events are split into כרמיאל ומשגב, האזור, and קריות. Cinema defaults to films in Karmiel today, one card per `film_key`. Shabbat hides places without known hours.

See `SCHEMA.md` for the Firestore contract and `README.md` for the file map.
