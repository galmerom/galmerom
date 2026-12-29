# מרצים למיטאפים (meetup-speakers) v1.2.0

Android app (Kotlin, Jetpack Compose, Material 3, Hebrew RTL) for finding
meetup speakers: speaker list with domain/subcategory/residence/talk-location/
outreach filters, a compact «איפוס» reset, one compact search row below the filter row
(a wide search field with a × clear and a «חפש» button that applies the
text at once; comma-separated words match any of them (OR) by default, and
a long press on the search field opens the comma explanation together with
a radio choice between «לפחות אחת (OR)» and «כל המילים (AND)») with bilingual Hebrew <-> English synonym search
(including Industry 4.0 terms), user-added categories managed from
«ניהול קטגוריות» in the right-side drawer (add, rename, delete, and hide or
restore the built-in categories), speaker card with a numeric rating badge
under the photo and a LinkedIn button above the green meetup-count circle
(no outreach tag on the list card), «✓ מעניין» opening the multi-select
«שיוך לרשימות» dialog, list management («ניהול רשימות» in the right-side
drawer: hide/restore, rename, delete, add), a speaker detail screen with
LinkedIn at the top and at most 5 past talks,
quick add from a LinkedIn link (including ACTION_SEND sharing), multiple
named lists next to the default «מעניינים» list and «לא רלוונטיים»,
communities and their
meetups, and a right-side menu with five light themes and four font sizes. Text size
follows only the in-app font-size setting in the right-side drawer; the
Android system font scale is ignored, so two phones with the same in-app
setting render the same text size. Speaker search uses an in-memory index,
a 250 ms typing debounce and background execution, so typing stays fast
even with thousands of speakers.

Package: `com.galmerom.meetupspeakers`, versionName `1.2.0`.

1.2.0: «+ הוספה» at the top-left instead of the floating button, split
«חפש | ▾» search button with regular/smart options and an active
smart-search chip, muted grey-blue speaker-card tags, organization and
role on separate lines, a visible light-blue active bottom-navigation
indicator, a cleaner speaker detail header with «דירוג והערות» directly
under it, and Sharon's rating in shared list text when a rating exists.

1.0.9: redesigned «ניהול רשימות» and «ניהול קטגוריות» dialogs (cards,
action pills, sticky add button), removed the «איפוס רלוונטיות» button,
and the installed version («גרסה …») shows at the bottom of the side menu.

1.1.0: approved design rounds 1-4 (main screen spacing, speaker-card header,
vector bottom-navigation icons, calm community cards, full-width list selector,
grouped side drawer with theme mini-cards and font preview, community header
and compact event cards, «פרטי קשר» button, «סטטוס פנייה» row, quick-add paste
and custom categories, native contact link without contacts permission, list
and category counts, list sharing, previous/next in the speaker card), plus
«חיפוש חכם» bilingual smart search and ambiguous-term chips
(ארכיטקט/מעצב).

1.1.1: searching for construction no longer brings in software architecture
or, in smart search, cloud infrastructure speakers.

## Data

Cloud Firestore, exactly the schema in `FIRESTORE_SCHEMA.md` (task 086 inputs):
`meetup_speakers`, `meetup_communities` (+ `events`), `meetup_speakers_meta`
(`state`, `taxonomy`, `keyword_synonyms`, `blocklist`, `custom_categories`),
`meetup_speaker_lists`, `meetup_speakers_pending`, `meetup_speakers_errors`.
Custom categories live in `meetup_speakers_meta/custom_categories`, whose
document has only the keys `categories` and `updatedAt`. The `categories`
array (at most 100 items) holds one `{id, name, createdAt}` item per custom
category and, optionally, two reserved metadata items:
`{id: "__hidden_builtin_domains__", name: "", hiddenBuiltInDomains: [...]}`
listing the built-in categories hidden from the filter, and
`{id: "__hidden_speaker_lists__", name: "", hiddenSpeakerListIds: [...]}`
listing the custom lists hidden from the «שיוך לרשימות» dialog and the
«רשימה» dropdown (a `hidden` field on a list document would be rejected by
the rules, so list documents keep only `name`, `speakerIds`, `createdAt`,
`updatedAt`). Hidden lists keep every speaker; restoring brings them back
intact, and saving the assignment dialog never changes hidden membership.
The empty `name` makes older app versions ignore both metadata items. Categories are assigned through
the speaker user field `customCategoryIds`; deleting a category leaves that
id on speakers, where it is ignored. Hiding a built-in category affects only
the filter options, never speaker data. Named lists
live in `meetup_speaker_lists/{listId}` (`name`, `speakerIds`, `createdAt`,
`updatedAt`); the default «מעניינים» list stays `relevance == "interesting"`
on the speaker. If the new locations are not readable or writable yet, the
app keeps working with the built-in categories and the default lists.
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
- `SpeakerListScreen.kt`, `SpeakerCard.kt`, `SpeakerDetailScreen.kt`,
  `CategoriesListsUi.kt` (category/list dialogs),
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
