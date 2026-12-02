# כרמיאל עכשיו — schema the app reads

Firestore project `bot-bekalut`. All content collections are `kn_*`. Times are Firestore timestamps (UTC). The app shows them in `Asia/Jerusalem`. Document id is the script's id (sha1 of the dedupe key, first 20 hex). The phone never writes content collections.

Common fields the parsers accept when present: `fetched_at`, `expire_at`, `sources[]` (`name`, `url`), `hidden_default`.

## Content

- `kn_news/{id}`: `title`, `url`, `source`, `source_kind` (`muni` | `press` | `rail` | `project`), `published_at`, `summary` (the app keeps at most 200 characters), `category` (`muni` | `projects` | `culture` | `crime` | `rail` | `business` | `general`). Hidden after `expire_at`, or 14 days after `published_at` when `expire_at` is missing.
- `kn_alerts/{id}`: `kind` (`road` | `outage` | `water` | `power` | `emergency` | `rail`), `text`, `area`, `posted_at`, `until`, `source`, `url`. Hidden when `until` has passed, or after `expire_at`, or 48 hours after `posted_at` when `expire_at` is missing.
- `kn_events/{id}`: `title`, `start_at`, `end_at`, `venue`, `city`, `tier` (1–3), `type` (`concert` | `lecture` | `meetup` | `festival` | `theater` | `other`), `labels[]`, `hidden_default`, `price`, `url`, `synopsis`, `cast[]`, `rating` `{value, count, url}`, `source_kinds[]`. Hidden after `expire_at`, or one day after `start_at` when `expire_at` is missing. A Cyrillic title is not shown.
- `kn_cinema/{id}`: `cinema` (`movieland` | `hot_karmiel` | `hot_kiryon` | `planet_cinemall`), `default_visible`, `title`, `synopsis`, `age`, `minutes`, `genres[]`, `special`, `screenings[]` `{start, lang, dubbed, 3d, vip, url}`, `expire_at`. Past screenings (more than 30 minutes ago) are hidden. A film with no remaining screening is hidden. A Cyrillic title is not shown.
- `kn_weather/current`: bot-bekalut weather shape `place`, `now` `{temp, feels, humidity, wind_kmh, code}`, `day` `{max, min, rain_pct}`, `hours[]` `{h, code, temp, rain_pct, mm}`, `days[]` `{date, code, max, min, rain_pct, hours[]}`, plus `ims_warnings[]` and `updated_at`.
- `kn_meta/{source}`: `last_ok_at`, `last_error`, `items`, `ms`. The app looks up `news`, `alerts`, `rail`, `events`, `cinema`, and `weather`, then any doc id that contains that word.

Rail is not its own collection. Rows with `source_kind` or `category` `rail` are the rail strip. Other news rows are the news feed. The card footer always says «ממקור לא מאומת».

The phone reads each collection in full and filters locally, so `firestore.indexes.json` has no composite indexes.

## Per user

- `users/{uid}/kn_settings/app`: `theme` (`blue` | `ocean` | `sage` | `lilac` | `warm`), `font_scale` (`medium` | `large` | `xlarge` | `huge`), `home_area` (kept if present; this phase has no editor), `updated_at`.
- `users/{uid}/kn_cursor/{feed}`: `read_at`, `item_id`. Feed ids: `news`, `alerts`, `rail`, `events`, `cinema`. An item is unread when its time is strictly after `read_at`. Reaching the bottom of a feed moves `read_at` to the newest item in that feed.
- `users/{uid}/kn_ratings/{placeId}` and `users/{uid}/kn_saved/{id}` are allowed by the rules file for later phases. This app does not write them.

Scroll position (which row, pixel offset) stays in DataStore on the phone. It is not a Firestore field.

## Deviations from the build-plan schema

1. `kn_settings` had no document id. The app uses document `app` and the field names above (`theme`, `font_scale`, `home_area`, `updated_at`).
2. `kn_cursor/{feed}` had no field names. The app writes `read_at` (timestamp) and `item_id` (string). Pixel scroll anchors are on-device only.
3. `ims_warnings[]` had no element shape. The app shows a string, or a map's `text`, `title`, or `message`.
4. The weather refresh button calls Open-Meteo on the phone (Karmiel 32.919, 35.296, `Asia/Jerusalem`) and does not write `kn_weather`. Client writes to content collections stay forbidden. IMS warnings stay the ones last read from Firestore.
5. `price` is shown as text. A number is accepted and rendered without a trailing `.0`.
6. Only `energy2@gmail.com` is on the family list. Sharon and the kids are not omitted by a schema change; their Google addresses were not provided. Add them in `firestore.rules` `isFamily()` and in `Family.kt` together.

Instagram is not stored and not shown. There is no push-notification collection.
