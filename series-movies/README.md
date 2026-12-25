# סדרות וסרטים

Android app (Kotlin, Jetpack Compose, Material 3, Hebrew RTL) — package
`com.galmerom.seriesmovies`, versionName 1.0.0. Built from the approved v1
specification (task 068): four bottom tabs (סדרות · סרטים · רוצה לראות ·
תרבותי), title cards/details, actor ratings, quick add with live TMDB search
and voice dictation, Tarbuti two-mode screen, side menu with five light
themes and font size.

## Data and secrets

- Firestore under `users/{uid}` (v1 uid `gal`, silent anonymous auth, no login
  screen), offline persistence enabled. Draft rules ship next to this project
  as `firestore.rules` (not deployed from here).
- No TMDB/Gemini key in the APK. `TmdbClient` production implementation calls
  a server-side function (`ServerFunctionConfig.BASE_URL`, empty until the
  function is deployed); until then search fails with a clear Hebrew message
  and manual add still works. A fake client covers unit tests.
- `app/google-services.json` is added only during integration, outside this
  repository. It is gitignored and must not be committed with real values here.

## Integration notes

- Binary files are not carried in the text snapshot that produced this output.
  Integration must copy the launcher PNGs and `gradle/wrapper/gradle-wrapper.jar`
  from the scaffold inputs (see the task 068 reply for the exact list), plus
  the real `google-services.json`.
- CI: the workflow file from `inputs/068-series-movies-v1/ci/series-movies.yml`
  belongs at `.github/workflows/series-movies.yml` in the repository root
  (it expects this project at `series-movies/`). It is intentionally not
  included in this output.
- `versionCode` keeps the scaffold scheme: `GITHUB_RUN_NUMBER` when built by
  GitHub Actions, otherwise 1. `versionName` is `1.0.0`.
