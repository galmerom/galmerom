# מרצים למיטאפים (meetup-speakers) v1.0.1

Android app (Kotlin, Jetpack Compose, Material 3, Hebrew RTL) for finding
meetup speakers: speaker list with domain/subcategory/residence/talk-location/
outreach filters, keyword search below the filter row with Hebrew <-> English
equivalents, speaker card, quick add from a LinkedIn link (including
ACTION_SEND sharing), «מעניינים / לא רלוונטיים» lists, communities and their
meetups, and a right-side menu with five light themes and four font sizes.

Package: `com.galmerom.meetupspeakers`, versionName `1.0.1`.

## Data

Cloud Firestore, exactly the schema in `FIRESTORE_SCHEMA.md` (task 086 inputs):
`meetup_speakers`, `meetup_communities` (+ `events`), `meetup_speakers_meta`
(`state`, `taxonomy`, `keyword_synonyms`, `blocklist`),
`meetup_speakers_pending`, `meetup_speakers_errors`.
Offline persistence is enabled; sign-in is Firebase Anonymous Auth (mapped
devices only, no login screen). The app writes only the user fields plus new
pending documents. Deleted or blocklisted speakers are hidden everywhere.

`google-services.json` is added only during integration and is never committed
here. Without it the app still opens and shows a Hebrew message instead of
crashing.

## Layout

- `Models.kt` — data model, filter/sort enums.
- `Domain.kt` — pure logic: filters, keyword search + synonyms, sorting,
  hidden-speaker rules, quick-add URL handling, community filtering.
- `FirestoreMapping.kt` — document <-> model mapping (pure maps, testable).
- `Repository.kt` — repository interface, in-memory fake, Firestore impl.
- `AppState.kt` — state holder collecting repository flows.
- `AppShell.kt` — drawer, bottom navigation, overlay navigation.
- `SpeakerListScreen.kt`, `SpeakerCard.kt`, `SpeakerDetailScreen.kt`
  (incl. quick add), `CommunitiesScreen.kt` (incl. relevance lists),
  `UiCommon.kt` — screens and shared UI.

## Build / integration notes

- The APK is built only by GitHub Actions after integration; no APK is built
  or published from this output. The workflow file lives in the scaffold
  inputs (`.github/workflows/build-meetup-speakers.yml`) and is copied during
  integration — it is intentionally not part of this text output.
- Binary files (launcher icon PNGs, `gradle/wrapper/gradle-wrapper.jar`) also
  cannot travel in the text output; copy them from the scaffold inputs to the
  same relative paths during integration.
- Fixed signing (QA-55): `app/build.gradle.kts` reads `app/keystore.properties`
  when present and `signingConfigs.getByName("debug")` takes `storeFile`,
  `storePassword`, `keyAlias`, `keyPassword` from it. Do not commit
  `keystore.properties` or any keystore.
- No API keys or secrets in the app.
