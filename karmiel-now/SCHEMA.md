# כרמיאל עכשיו — schema the app reads

Firestore project `bot-bekalut`. All content collections are `kn_*`. Times are Firestore timestamps (UTC). The app shows them in `Asia/Jerusalem`. Document id is the script's id (sha1 of the dedupe key, first 20 hex). The phone never writes content collections.

Common fields the parsers accept when present: `fetched_at`, `expire_at`, `sources[]` (`name`, `url`), `hidden_default`.

## Content

- `kn_news/{id}`: `title`, `url`, `source`, `source_kind`, `published_at`, `summary` (at most 200 characters), `category` (including `rail`), `first_seen_at`, `image_url`, `video_url`, `video_thumb_url`, `embed_url`, `media_kind` (`none` | `image` | `video`), `image_only`. Photo-only posts use the title «עדכון מטלגרם העירייה (תמונה)». Hidden after 14 days. The box deletes older news, alerts, and events.
- `kn_alerts/{id}`: `kind` (`road` | `outage` | `water` | `power` | `emergency` | `rail`), `text`, `area`, `posted_at`, `until`, `source`, `url`. Hidden when `until` has passed, or after `expire_at`, or 48 hours after `posted_at` when `expire_at` is missing.
- `kn_events/{id}`: `title`, `start_at`, `end_at`, `venue`, `city`, `tier` (1–3), `type` (`concert` | `lecture` | `meetup` | `festival` | `theater` | `other`), `labels[]`, `hidden_default`, `price`, `url`, `synopsis`, `cast[]`, `rating` `{value, count, url}`, `source_kinds[]`. Hidden after `expire_at`, or one day after `start_at` when `expire_at` is missing. A Cyrillic title is not shown.
- `kn_cinema/{id}`: `cinema` (`movieland` | `hot_karmiel` | `hot_kiryon` | `planet_cinemall`), `default_visible`, `title`, `synopsis`, `age`, `minutes`, `genres[]`, `special`, `screenings[]` `{start, lang, dubbed, 3d, vip, url}`, `expire_at`. Past screenings (more than 30 minutes ago) are hidden. A film with no remaining screening is hidden. A Cyrillic title is not shown.
- `kn_weather/current`: bot-bekalut weather shape `place`, `now` `{temp, feels, humidity, wind_kmh, code}`, `day` `{max, min, rain_pct}`, `hours[]` `{h, code, temp, rain_pct, mm}`, `days[]` `{date, code, max, min, rain_pct, hours[]}`, plus `ims_warnings[]` and `updated_at`.
- `kn_meta/{source}`: `last_ok_at`, `last_error`, `items`, `ms`. The app looks up `news`, `alerts`, `rail`, `events`, `cinema`, and `weather`, then any doc id that contains that word.
- `kn_places/{placeId}`: `name`, `kind` (`restaurant` | `cafe` | `bar`), `cuisine`, `price_level` (0–4 or null), `lat`, `lng`, `address`, `city`, `phone`, `website`, `delivery`, `hours` (`sun`…`sat` → `[["HH:MM","HH:MM"], …]`, a close before the open spills past midnight), `open_shabbat`, `menu_url`, `menu_text`, `menu_source` (`site` | `wolt` | `10bis` | `gmaps`, absent keeps the old menu), `menu_items` (`section`, `name`, `price` in ILS, `desc`), `order_links` (`provider` `wolt` | `10bis`, `url`), `menu_checked_at`, `google_rating`, `google_count`, `maps_url`, `last_seen`, `expire_at` (hidden after it, or 30 days after `last_seen` when `expire_at` is missing). Open-now is computed on the phone. Holiday hours can be wrong; the screen says so.
- `kn_air/current`: `aqi` (Universal AQI), `category` (Hebrew), `dominant`, `color_level` (`good` | `moderate` | `poor` | `bad`), `health_rec` (Hebrew), `updated_at`. Shown under the weather card. `poor` and `bad` use orange and red.

Rail is not its own collection. Rows with `source_kind` or `category` `rail` are the rail strip. Other news rows are the news feed. The card footer always says «ממקור לא מאומת».

- `kn_deals/meta` plus `kn_deals/{chunk}`: chain discounts. The phone matches a photo or a typed name with `norm_key` and does not show `how_to_use`.
- `kn_services/{id}`: `pharmacy` | `supermarket` | `leisure` | `urgent_care`, hours, `hours_known`, `open_shabbat`, `shabbat_hours`. Shabbat lists hide unknown hours. The box no longer stores services without opening hours.
- `kn_info/yard_waste`, `kn_info/terem`, `kn_info/pharmacies`: city info pages.
- `kn_med_requests/{id}`: Gal writes `query`, `image_count`, `area`, `requester_email`, `requester_uid`, `created_at`, `status`. Images go to `kn_med_request_images/{id}_{i}` first. The answer is `answer` (fallback `answer_he`) when `status` is `done`, with `answered_at`. FCM topic `kn_med_<uid>`, data `kind=kn_med` and `req_id`.
- `first_seen_at` on news, events, places, cinema, and services. Trucks keep `first_seen`. Badges compare it with the later of install time and the last time that screen was opened.

The phone reads each collection in full and filters locally, so `firestore.indexes.json` has no composite indexes. The rules file is a sync of the live box rules and is not deployed from this repo.

## Per user

- `users/{uid}/kn_settings/app`: `theme` (`blue` | `ocean` | `sage` | `lilac` | `warm`), `font_scale` (`medium` | `large` | `xlarge` | `huge`), `home_area` (kept if present; this phase has no editor), `updated_at`.
- `users/{uid}/kn_cursor/{feed}`: `read_at`, `item_id`. Feed ids: `news`, `alerts`, `rail`, `events`, `cinema`. An item is unread when its time is strictly after `read_at`. Reaching the bottom of a feed moves `read_at` to the newest item in that feed.
- `kn_reviews/{id}`: family reviews of a place or a dish (`target`, `stars`, optional `cat_stars`, `text`, `photo_count`, `author_uid`, `author_name`). Photos are `kn_review_images/{reviewId}_{idx}`. Legacy `kn_ratings` is still read.
- `kn_events` may include `image_url`. `kn_trucks` may include `settlement` and `settlement_area`. `kn_info/vet` lists on-call vets. Yard waste may include `default_street` and `extra_streets`. Pharmacies info includes a home point for sorting.
- `kn_ratings/{placeId}__{uid}`: `place_id`, `uid`, `email`, `display_name`, `stars` (1–5), `text`, `price` (text as typed), `with_whom`, `reorder`, `date`, `updated_at`. Every family member can read all ratings. Create, update, and delete are only the signed-in user's own document (doc id ends with `__` + uid, and `uid` matches). The app sorts by the family average. `users/{uid}/kn_ratings` is not read or written. The old per-user rule is still in the rules file and unused.
- `users/{uid}/kn_saved/{id}` stays allowed for a later phase. This app does not write it.

Scroll position (which row, pixel offset) stays in DataStore on the phone. It is not a Firestore field.

## Deviations from the build-plan schema

1. `kn_settings` had no document id. The app uses document `app` and the field names above (`theme`, `font_scale`, `home_area`, `updated_at`).
2. `kn_cursor/{feed}` had no field names. The app writes `read_at` (timestamp) and `item_id` (string). Pixel scroll anchors are on-device only.
3. `ims_warnings[]` had no element shape. The app shows a string, or a map's `text`, `title`, or `message`.
4. The weather refresh button calls Open-Meteo on the phone (Karmiel 32.919, 35.296, `Asia/Jerusalem`) and does not write `kn_weather`. Client writes to content collections stay forbidden. IMS warnings stay the ones last read from Firestore.
5. `price` is shown as text. A number is accepted and rendered without a trailing `.0`.
6. `isFamily()` and `Family.kt` list `energy2@gmail.com` and `sharon.gold@gmail.com`. The kids' addresses are not listed yet. Add them in both places together.
7. On create, Firestore has no existing `resource.data`, so the rating rule checks `request.resource.data.uid`. Update and delete check `resource.data.uid`.

Instagram is not stored and not shown. There is no push-notification collection.
