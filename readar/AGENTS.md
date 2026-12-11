# Readar

Android-only (Pixel 6). Package `com.galmerom.readar`. Hebrew RTL UI, light themes only. Do not change other apps in this repo.

CI is the build. Workflow: `.github/workflows/readar.yml`. It runs `printSigningSha1`, `testDebugUnitTest`, and `assembleDebug`. On push to `cursor/readar-v1-113a` it publishes `readar.apk` to the `readar-latest` release. Signing is the committed debug keystore `app/readar-debug.keystore` plus `app/keystore.properties`. Do not print the keystore passwords.

`app/google-services.json` is the Firebase Android config for project `readar-books`. Do not log it. Gemini is `gemini-2.5-flash` through Firebase AI Logic (`Firebase.ai(backend = GenerativeBackend.googleAI())`). There is no Gemini API key in the APK or in settings.

Firestore and Storage data live only under `users/{uid}/...` (`books`, `recommendations`, `people`, `settings`, `audio`, `covers`).
