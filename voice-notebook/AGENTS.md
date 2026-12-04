# פנקס רעיונות קולי

Android-only (Pixel 6). Package `com.galmerom.voicenotebook`. UI is Hebrew, RTL, light themes only. Do not change other apps in this repo.

CI is the only build. Workflow: `.github/workflows/voice-notebook.yml`. It runs `testDebugUnitTest` and `assembleDebug`, prints `SIGNING_SHA1`, and on push publishes `voice-notebook.apk` to the `voice-notebook-latest` release. Signing is the committed debug keystore `app/voice-notebook-debug.keystore` plus `app/keystore.properties` (same mechanism as bot-bekalut). Do not print the keystore passwords.

`app/google-services.json` is committed so the Google Services plugin can build. It targets this package in the Firebase project `bot-bekalut`. Replace the whole file after the app is registered in Firebase. Do not log its contents.

Gemini model: `gemini-3.8-flash` through Firebase AI Logic (`firebase-ai`, Gemini Developer API). One call per clip, JSON schema, inline `audio/mp4`. Thinking level is `LOW` (`MINIMAL` is rejected by this model). Debug builds install the App Check debug provider; release builds use Play Integrity. Do not commit a debug token. Recordings have no duration cap. Inline requests over about 14 MB are kept on disk and not retried. The release upload runs only for a push to `refs/heads/cursor/voice-notebook-a3c3`.

Drive backup uses AuthorizationClient and the `drive.file` scope. Folder name `פנקס רעיונות קולי`. Network constraint is `CONNECTED` (not unmetered).

Reminder shortcuts, Asia/Jerusalem: בעוד שעה = +1 hour, הערב = 19:00 (next day if later), מחר בבוקר = 08:00 tomorrow, בעוד שבוע = +7 days.

## File map

| Feature | Files |
| --- | --- |
| CI, Gradle, signing, Firebase plugin | `.github/workflows/voice-notebook.yml`, `build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/keystore.properties`, `app/google-services.json` |
| Category parsing, defaults, prompt | `app/src/main/java/com/galmerom/voicenotebook/domain/CategoryParsing.kt` |
| Reminder shortcuts | `domain/ReminderShortcuts.kt`, `domain/Times.kt` |
| Archive and main search filter | `domain/ArchiveFilter.kt` |
| Transcript append | `domain/Transcripts.kt` |
| Bots and 1000-character payload | `domain/Bots.kt`, `ui/BotLauncher.kt`, `<queries>` in `AndroidManifest.xml` |
| Themes (accent and background, no dark mode) | `domain/Themes.kt`, `ui/Theme.kt`, `ui/OtherScreens.kt` (`ThemePicker`) |
| Room storage | `data/db/Entities.kt`, `NotebookDao.kt`, `NotebookDatabase.kt`, `data/NotebookRepository.kt` |
| Audio files | `data/AudioFiles.kt` |
| Settings | `data/SettingsStore.kt` |
| Transcription | `data/GeminiTranscriber.kt`, `work/Schedulers.kt` (`TranscribeWorker`) |
| Drive backup and restore | `data/DriveBackup.kt`, `data/BackupModels.kt`, `work/Schedulers.kt` (`BackupWorker`) |
| Recording, notification, widget | `record/RecordingService.kt`, `record/RecordingSession.kt`, `record/Notifications.kt`, `widget/RecordWidget.kt` |
| Reminders and exact alarms | `remind/ReminderScheduler.kt`, `ReminderReceiver.kt`, `BootReceiver.kt` |
| Main list, jump, highlight, archive | `ui/MainScreen.kt` |
| Idea screen | `ui/IdeaScreen.kt` |
| Categories and backup settings | `ui/OtherScreens.kt` |
| Navigation and drawer | `ui/NotebookApp.kt`, `ui/NotebookViewModel.kt`, `MainActivity.kt`, `VoiceNotebookApp.kt` |
| Unit tests | `app/src/test/java/com/galmerom/voicenotebook/` |
