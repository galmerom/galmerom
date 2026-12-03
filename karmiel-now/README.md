# כרמיאל עכשיו

Family Android app (package `com.galmerom.karmielnow`) for news, municipal alerts, rail notes, weather, events, and cinema in Karmiel. Hebrew, right to left, light color themes only. It reads Firestore in the existing Firebase project `bot-bekalut` and does not write those collections.

Box scripts that fill `kn_*` are built separately. The home screen is an 11-icon grid (no bottom bar). It covers weather, restaurants, news, events, deals, a 106 WhatsApp report, cinema, food trucks, city info, Shabbat lists, and a Gal-only medicines hand-off. Family ratings are shared in `kn_reviews` (legacy `kn_ratings` is still read). Info includes a vet page. Event and truck cards use wide photos, with a generic picture when none exists. Round icons live in `res/drawable-nodpi`. Firestore rules in this folder are a sync of the live box copy and are not deployed from here.

## Architecture

```
Google sign-in (allow-list)
        │
        ▼
KarmielNowViewModel
        │
        ├── KnRepository ── Firestore kn_news, kn_alerts, kn_events,
        │                    kn_cinema, kn_weather/current, kn_meta,
        │                    users/{uid}/kn_settings/app, kn_cursor/{feed}
        ├── FeedCache     ── filesDir/karmiel-now-cache.json (offline)
        ├── SettingsStore ── DataStore (theme, font, scroll anchors)
        └── OpenMeteoClient ── GET api.open-meteo.com (refresh button only)
```

Firestore persistence is the Android SDK default. A refresh on resume replaces whatever the server returned and keeps the previous list when a collection could not be read. The weather button builds the same card shape as `kn_weather/current` from Open-Meteo (latitude 32.919, longitude 35.296, timezone `Asia/Jerusalem`, 5 days, hourly temperature, rain percent, millimetres, WMO code) and shows it only on the phone. The line under the card is `Weather data by Open-Meteo.com`.

Sign-in uses the project's existing web client id (`WEB_CLIENT_ID` in `Family.kt`) with Credential Manager, then Firebase Auth. There is no FCM and no notification permission.

Debug APKs are signed with the same debug key as בוט בקלות so the SHA-1 stays stable. The keystore is not in this folder. CI copies it from the bot-bekalut tree before `./gradlew`.

## File map

```
karmiel-now/
  AGENTS.md                         house rules for later edits
  SCHEMA.md                         Firestore contract and deviations
  README.md                         this file
  firestore.rules                   proposed rules (bot-bekalut + kn_*)
  firestore.indexes.json            empty; the phone filters in memory
  build.gradle.kts                  root plugins
  settings.gradle.kts
  gradle.properties
  gradle/libs.versions.toml
  gradle/wrapper/                   Gradle 9.6 wrapper
  gradlew, gradlew.bat
  app/build.gradle.kts              applicationId, signing, dependencies
  app/google-services.json          shared bot-bekalut config (three Android packages)
  app/proguard-rules.pro
  app/src/main/AndroidManifest.xml  INTERNET only
  app/src/main/res/                 Hebrew locale, light theme, launcher icon
  app/src/main/java/com/galmerom/karmielnow/
    KarmielNowApplication.kt
    MainActivity.kt                 Hebrew locale, edge-to-edge light bars
    KarmielNowViewModel.kt          sign-in, refresh, cursors, settings
    data/SettingsStore.kt           theme, font, scroll anchors
    data/FeedCache.kt               offline JSON cache
    data/KnRepository.kt            Firestore reads and the two user writes
    data/OpenMeteoClient.kt         on-demand forecast
    domain/Epoch.kt                 timestamp parsing
    domain/Family.kt                allow-list and web client id
    domain/Settings.kt              themes and font steps
    domain/TimeFormat.kt            Asia/Jerusalem stamps
    domain/TextDirection.kt         Hebrew vs Latin blocks
    domain/Weather.kt               bot-bekalut weather card
    domain/OpenMeteo.kt             Open-Meteo JSON → that card
    domain/News.kt                  news vs rail
    domain/Alerts.kt
    domain/Events.kt                tiers, hidden gallery/new-age, share text
    domain/Cinema.kt                default cinemas, specials
    domain/Freshness.kt             «עודכן לפני…» from kn_meta
    domain/Unread.kt                first unread index
    domain/Values.kt                loose Firestore value readers
    domain/ScrollbarMath.kt
    ui/KarmielNowApp.kt             drawer, bottom bar, sign-in
    ui/DrawerSheet.kt               color themes and font
    ui/NowScreen.kt                 weather, alerts, rail
    ui/NewsScreen.kt
    ui/EventsScreen.kt
    ui/CinemaScreen.kt
    ui/UnreadFeed.kt                jump to unread, jump to latest
    ui/FeedScrollbar.kt             physical left edge
    ui/WeatherCardView.kt
    ui/LinkOpener.kt                Chrome tabs, WhatsApp share
    ui/FeedBits.kt
    ui/theme/                       five light themes, no dark mode
  app/src/test/java/com/galmerom/karmielnow/
    SchemaParseTest.kt
    TimeDisplayTest.kt
    FeedLogicTest.kt                unread, news/rail, events, cinema, Open-Meteo

.github/workflows/karmiel-now.yml   test + debug APK, tag karmiel-now-latest
```

## Manual setup (Gal)

This machine could not call `firebase apps:create` (no Firebase login). Until the steps below are done, the APK installs and explains that Firebase registration is missing. It will not complete Google sign-in.

1. Open [Project settings](https://console.firebase.google.com/project/bot-bekalut/settings/general) for project **bot-bekalut**.
2. Under **Your apps**, choose **Add app** → **Android**.
3. Package name: `com.galmerom.karmielnow`. Nickname: `כרמיאל עכשיו`.
4. Debug signing certificate SHA-1 (same key as בוט בקלות):
   `E4:48:7D:58:DE:6C:89:8F:F5:B5:6D:43:A4:D7:A0:DB:B5:BC:09:33`
   SHA-256:
   `57:D8:CA:E7:31:B9:48:FF:98:C5:A0:CB:E6:24:06:7B:E7:2A:FC:5D:CB:EB:08:C5:99:B6:56:66:1B:E2:AA:9B`
5. `karmiel-now/app/google-services.json` is already the registered multi-app file (packages `com.galmerom.botbekalut`, `com.galmerom.karmielnow`, `com.galmerom.voicenotebook`). Leave the Google sign-in provider as it is. The app uses web client `797629258178-bg0gokehgjnhubeq10iv3fuj38vm8uls.apps.googleusercontent.com`.
6. Firestore → Rules. Publish `karmiel-now/firestore.rules.merged` after diffing it against the live rules. It keeps the בוט בקלות matches from `cursor/bot-bekalut-754f` at `a919ad2` and adds `kn_*`. Voice-notebook has no rules file in the repo, so none were merged. Do not remove `messages`, `pages`, `saved`, or the בוט בקלות `users` matches if the console has newer ones.
7. `isFamily()` and `Family.kt` already include `energy2@gmail.com` and `sharon.gold@gmail.com`. Add the kids' verified Gmail addresses in both places when Gal provides them.
8. Install `https://github.com/galmerom/galmerom/releases/download/karmiel-now-latest/karmiel-now.apk`. First launch: **כניסה עם Google**. There is no notification prompt.

Empty screens are expected until the box scripts write `kn_*` documents. The weather **רענון** button calls Open-Meteo directly after sign-in.

## CI

Workflow `.github/workflows/karmiel-now.yml` runs on changes under `karmiel-now/**`. It runs `testDebugUnitTest` and `assembleDebug`, then on push uploads `karmiel-now.apk` to the pre-release tag `karmiel-now-latest`.
