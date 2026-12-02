# פנקס רעיונות קולי

Hebrew, right-to-left voice notebook for a Pixel. Record a note, keep the m4a on the phone, transcribe and file it with Gemini, and back the note up to the signed-in Google account.

This is a separate Gradle project. It does not share code with `bot-bekalut`.

## What the app does

1. A large in-app button and a home-screen widget start a microphone foreground service immediately. The ongoing notification has **עצור**. There is no length limit in the recorder. Audio is AAC in an `.m4a` file under the app's private files directory (`audio/`).
2. When recording stops, a WorkManager job sends the audio inline to Firebase AI Logic (`gemini-3.8-flash`, Gemini Developer API) and asks for JSON `{title, text, category, reminder_iso_or_null}`. Hebrew stays Hebrew; English words stay in Latin letters. The category has to be one of the user's current categories. If the phone is offline the job waits for a network and then retries.
3. Categories are editable: add, rename, delete. Deleting moves that category's ideas to another category. The last category cannot be deleted. The seeded list is אפליקציות וסקריפטים, השקעות, בית ומשפחה, קניות, רעיונות לסיפור, תובנות, לא לשכוח, דברים לאמא, דברים לבית.
4. The main screen groups ideas by category in collapsible sections. Status **נעשה** is hidden there and shows up only in search when **כולל ארכיון** is on. Statuses are חדש, בטיפול, נעשה.
5. The idea screen edits the title and text, plays each clip, changes category and status, sets a reminder, records another clip onto the same idea (**הוסף לרעיון**), and sends the text to a bot (**שלח לבוט**).
6. Search is a `LIKE` query over title and text.
7. Reminder shortcuts are בעוד שעה, הערב 20:00, מחר 09:00, and בעוד שבוע, plus a date and time picker. A time returned by Gemini is stored and scheduled when it is still in the future. Alarms are exact (`setExactAndAllowWhileIdle`). On Android 12+ the app sends the user to the system screen that grants `SCHEDULE_EXACT_ALARM`. Tapping the notification opens the idea.
8. **שלח לבוט** offers קודי, גרוקי, עוזר אישי, and ד״ר קניות. The text is the title, then the body, cut to 1000 characters. The app tries `grokbot://app/v1/prompt?id=…&text=…`, then `grokbot://app/v1/agent?id=…`, then the launch intent of `ai.x.grok.bot`, then copies the text and shows a toast.
9. Backup uses Google Identity `AuthorizationClient` with the `drive.file` scope. A WorkManager job uploads new or changed idea JSON and audio into a Drive folder named **פנקס רעיונות** (created if missing). The side menu has **גבה עכשיו** and the last backup time. Restore is not implemented.
10. The side menu picks a color theme. Each theme changes the accent and the background tint. There is no dark theme. Opening the main list or search jumps to the first unseen idea with status חדש and highlights it briefly. A **לאחרון** button appears when the latest idea is below the viewport.

## Signing

Debug and release builds both use `app/voice-notebook-debug.keystore`, checked in with `app/keystore.properties`. The published APK is the debug build, same approach as bot-bekalut, so an update installs over the previous one.

Register this certificate with Firebase and with the Drive Android OAuth client:

- Package: `com.galmerom.voicenotebook`
- SHA-1: `DC:08:D0:70:0B:E8:3A:23:B1:34:4A:DA:4E:E5:AA:CC:0B:96:D9:67`
- SHA-256: `DF:DE:F4:CC:4E:7D:55:40:60:AC:25:E7:85:A4:DA:AC:BD:C8:E8:A6:D5:F6:B1:69:CC:65:BA:9C:C4:45:63:C8`

## What Gal still has to click

The machine that created this project could not sign in to Firebase, so `google-services.json` is not in the repo. The app installs and records without it. Transcription stays pending with an error until the file is added and Gemini is enabled. Drive backup needs an OAuth client as well.

Use the existing Firebase / Cloud project `bot-bekalut` (project number `797629258178`), which already backs the other app. A new project works too; use its id in the same URLs.

1. Add the Android app: <https://console.firebase.google.com/project/bot-bekalut/settings/general>
   - Package name `com.galmerom.voicenotebook`
   - SHA-1 and SHA-256 above
   - Download `google-services.json` to `voice-notebook/app/google-services.json` and commit it (same as bot-bekalut; this file is the client config, not an OAuth secret)
2. Turn on Firebase AI Logic with the Gemini Developer API: <https://console.firebase.google.com/project/bot-bekalut/ailogic>
   - Or, after `npx -y firebase-tools@latest login` and `npx -y firebase-tools@latest use bot-bekalut`: register the app if needed, then `npx -y firebase-tools@latest init ailogic` for that Android app id
3. Enable the Drive API: <https://console.cloud.google.com/apis/library/drive.googleapis.com?project=bot-bekalut>
4. Configure the OAuth consent screen and add the Google account as a test user if the app is in testing: <https://console.cloud.google.com/auth/overview?project=bot-bekalut>
5. Create an Android OAuth client id: <https://console.cloud.google.com/apis/credentials?project=bot-bekalut>
   - Package `com.galmerom.voicenotebook`
   - SHA-1 `DC:08:D0:70:0B:E8:3A:23:B1:34:4A:DA:4E:E5:AA:CC:0B:96:D9:67`
6. Download `google-services.json` again after the SHA-1 is saved, so the Android OAuth client is listed in it, and commit the replacement.

The Google services Gradle plugin is applied only when `voice-notebook/app/google-services.json` exists. `VoiceNotebookApp` calls `FirebaseApp.initializeApp` when that plugin has generated `google_app_id`.

On the phone, the first recording asks for the microphone and for notifications. The first exact reminder asks for the special exact-alarm permission. Backup asks for the Drive file scope once.

## Build

CI (`.github/workflows/voice-notebook.yml`) runs `testDebugUnitTest` and `assembleDebug` on pushes to this branch and to `main` when `voice-notebook/` changes. A successful push publishes `voice-notebook.apk` on the GitHub release tag `voice-notebook-latest`.

Local check, from `voice-notebook/`:

```bash
./gradlew testDebugUnitTest assembleDebug
```

## Tests

JVM unit tests, no device:

- `GeminiJsonParserTest` — fences, unknown category, null reminder, English words left as written
- `ReminderTimesTest` — the four shortcuts and ISO parsing, in `Asia/Jerusalem`
- `BotLinkBuilderTest` — title first, 1000-character cut, percent-encoding, agent link

## Architecture

One activity (`MainActivity`) hosts Compose. A second activity (`RecordTrampolineActivity`) is invisible: the widget starts it so Android treats the microphone foreground service as user-initiated. Room is the source of truth. WorkManager runs transcription and Drive upload. Preferences DataStore stores the theme, Drive consent, folder id, and last backup time.

Transcription prompt and response schema live in `GeminiTranscriber`. Anything that must be tested without Android (parser, reminder math, bot URL) lives in `logic/` and uses only the JDK plus kotlinx.serialization.

Ideas with status `DONE` stay in the database. The home query drops them. Search includes them only when the archive switch is on.

A changed idea sets `updatedAt`. Backup uploads when `lastBackedUpAt` is null or older than `updatedAt`, and uploads any clip that has no `driveFileId`. The JSON file in Drive is `idea-<id>.json`. Audio files are `idea-<id>-<clip file name>`.

## File map

```
voice-notebook/
  settings.gradle.kts              project name and repositories
  build.gradle.kts                 plugin versions, Kotlin 2.4.21 alignment
  gradle/libs.versions.toml        Room, WorkManager, Glance, Firebase AI, Play services
  app/build.gradle.kts             id, SDK 37, stable signing, optional google-services
  app/keystore.properties          signing passwords (committed, same approach as bot-bekalut)
  app/voice-notebook-debug.keystore
  app/src/main/AndroidManifest.xml permissions, widget, alarms, grokbot queries
  app/src/main/java/com/galmerom/voicenotebook/
    VoiceNotebookApp.kt            graph, Firebase init, seed categories, reschedule alarms
    MainActivity.kt                Compose host, notification and widget intents
    RecordTrampolineActivity.kt    widget tap → foreground service
    LaunchBus.kt                   one-shot "open idea" / "ask for mic" events
    logic/GeminiJsonParser.kt      model JSON → title, text, category, reminder
    logic/ReminderTimes.kt         shortcut clocks and ISO parsing
    logic/BotLinkBuilder.kt        grokbot URL, 1000-char text, bot ids
    data/Models.kt                 statuses and the default category names
    data/Entities.kt               Room tables: categories, ideas, clips
    data/IdeaDao.kt                queries, including search and backup selection
    data/IdeaDatabase.kt
    data/IdeaRepository.kt         seed, edits, transcript apply, audio files
    data/SettingsStore.kt          theme, Drive consent, last backup
    record/RecordingService.kt     MediaRecorder, foreground notification, Stop
    record/RecordingBus.kt         in-app recording indicator
    transcribe/GeminiTranscriber.kt  inline audio + JSON schema
    transcribe/TranscribeWorker.kt   offline queue and retries
    reminder/Reminders.kt          exact alarms, notification, boot reschedule
    backup/DriveAuth.kt            AuthorizationClient, drive.file
    backup/DriveClient.kt          folder פנקס רעיונות, multipart upload
    backup/DriveBackupWorker.kt    incremental JSON + audio upload
    widget/RecordWidget.kt         Glance widget
    ui/NotebookApp.kt              drawer, themes, RTL, permissions, navigation
    ui/NotebookViewModel.kt
    ui/HomeScreen.kt               grouped list, jump to first new, לאחרון
    ui/IdeaScreen.kt               edit, play, reminder, append, send to bot
    ui/SearchScreen.kt
    ui/CategoriesScreen.kt
    ui/DrawerSheet.kt              themes and backup
    ui/theme/NotebookThemes.kt     accent + background tint, no dark mode
  app/src/test/java/.../logic/     the three unit tests
.github/workflows/voice-notebook.yml
```

## Limits

- Restore from Drive is not built.
- Gemini inline requests are capped around 20 MB after base64. The worker refuses files over 14 MB (about half an hour at 64 kbps mono) and keeps the file on the phone.
- App Check is not configured. A sideloaded APK has no Play Integrity setup, so the Gemini quota is protected only by the key restrictions on the Android app.
- The widget starts recording. Stop is the notification action, or the in-app button.
- Exact reminders do nothing until the system exact-alarm permission is granted. The idea screen links to that setting.
- `drive.file` can only see files this app created.
- Themes are light only, on purpose.
