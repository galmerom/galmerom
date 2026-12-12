# Readar

Android-only (Pixel 6). Package `com.galmerom.readar`. Version 1.0.2. Hebrew RTL UI, light themes only. Do not change other apps in this repo.

CI is the build. Workflow: `.github/workflows/readar.yml`. It runs `printSigningSha1`, `testDebugUnitTest`, and `assembleDebug`. On push to `cursor/readar-v1-113a` it publishes `readar.apk` to the `readar-latest` release. Signing is the committed debug keystore `app/readar-debug.keystore` plus `app/keystore.properties`. Do not print the keystore passwords.

`app/google-services.json` is the Firebase Android config for project `readar-books`. Do not log it. Transcription calls the HTTPS function `transcribeRecommendation` with the signed-in user's Firebase ID token. There is no Gemini API key in the APK or in settings.

Firestore and Storage data live only under `users/{uid}/...` (`books`, `recommendations`, `people`, `settings`, `audio`, `covers`).
