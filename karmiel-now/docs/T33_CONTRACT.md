# T33_CONTRACT — Firestore data the T-33 app reads (box side built by קודי, 02.12.2026)

Project `bot-bekalut`. Box scripts write with the admin token; the app reads with `isFamily()` unless noted.
Timestamps are Firestore timestamps (UTC). Everything below is LIVE except where marked.

## 1. `first_seen_at` (new, on kn_events, kn_places, kn_cinema, kn_news, kn_services; kn_trucks keeps `first_seen`)
Written once when a doc is first created, never moved afterwards. Docs that existed before T-33 carry the
backfill constant **2026-12-01T00:00:00Z**. Badge rule for the app: an item is «new» when
`first_seen_at > max(cursor_of_feed, install_time)` — so the launch badge starts at 0, not 177.
`fetched_at` stays "last checked" — never use it for badges.
Feed cleanup (Gal 02.12): kn_news, kn_alerts and past kn_events are deleted 14 days after their content date
(published_at / posted_at / end_at or start_at). The app also hides items older than 14 days. Not applied to
kn_deals, kn_services or kn_info.

## 2. kn_news — media fields (new)
`image_url?` (first image, https), `video_url?` (direct mp4 from t.me CDN; may expire — refetch on 403),
`video_thumb_url?`, `embed_url?` (Telegram player `https://t.me/<channel>/<id>?embed=1&mode=tme`, use when
`video_url` is missing or fails), `media_kind` = `none|image|video`, `image_only` (bool; title is then
«עדכון מטלגרם העירייה (תמונה)» / «… (סרטון)»). Coverage on 02.12: telegram 12/20 with media, kol_hagalil 8/9,
ynet 11/11, muni site 10/10, zhk 1/4. Emergency/«פיקוד העורף» posts no longer go to kn_alerts; they are news
(category unchanged). Source link = existing `url`; source name = `sources[0].name`.

## 3. kn_cinema — cross-cinema grouping (new)
`film_key` (normalized title without version tags — «(מדובב)», «(כתוביות)», 3D, «דיבוב …»): **one card per
film_key**, screenings from every cinema grouped under it. `city` («כרמיאל» | «קריית ביאליק» | «חיפה»),
`in_karmiel` (bool; default feed = true only; «סרטים מחוץ לכרמיאל» adds the rest), `poster_url?` (Movieland
28/28, Planet 25/25; HOT has no own poster — filled from another cinema with the same film_key when one exists;
else the app shows a neutral placeholder tile).

## 4. kn_deals (new) — «מבצעים», read by everyone signed in
* `kn_deals/meta`: generated_at, schema_version 1, notes_he, chain_count, benefit_count, chunk_count,
  `chunk_ids[]`, clubs[{club, club_he, benefits}], clubs_missing[] (now `max`, `isracard`), hot_yoter_eligible,
  norm_version 1, source_file.
* `kn_deals/chunk_NN`: idx, generated_at, `chains[]` = {chain_id, name_he, name_en, aliases[], keys[], category,
  category_he, local_karmiel, first_seen_at, best_pct, benefits[{club, club_he, form, form_he, discount_pct, limits,
  online, online_he, how_to_use (DO NOT SHOW yet), valid_until, url, checked_at, note?, tier?, tier_he?}]}.
* App: read meta, then every id in `chunk_ids` (≈7 reads), cache on the phone. 1,325 chains / 4,308 benefits now.
* **norm_key v1** (implement identically in Kotlin and unit-test it): NFKC → lowercase → drop U+0591..U+05C7 →
  final letters ך→כ ם→מ ן→נ ף→פ ץ→צ → every non-word char (`[^\w]`, also `_`) → space → collapse spaces, trim →
  drop a leading «רשת ». A chain matches when one of its `keys` occurs in the normalized OCR/typed text as a whole
  word sequence (space-bounded). Prefer the longest key; ties → `local_karmiel` first.

## 5. kn_services/{placeId} (new) — Shabbat & Info lists (monthly, Google Places)
name, kind `pharmacy|supermarket|leisure|urgent_care`, kind_he, lat, lng, address, city, phone?, website?,
hours {sun..sat: [["HH:MM","HH:MM"],…]} (same shape as kn_places; close ≤ open = past midnight), hours_known,
open_24h, open_shabbat, shabbat_hours, google_rating?, google_count?, maps_url, last_seen, first_seen_at.
Places with no opening hours are not written (Gal 02.12: Shabbat hides them; Info lists stay consistent).
hours_known is therefore always true on these docs. Live 02.12 before the drop: pharmacy 24 (6 no hours),
supermarket 39 (1), leisure 34 (12); next services run removes the no-hours docs.

## 6. kn_info (new) — Info sub-menu
* `yard_waste`: neighborhoods[{name, day_he, weekday, hours, streets[]}] (13 / 186 streets), rules_he[],
  site{name, address, hours_he}, phone, page_url, checked_at. App: pick a neighborhood once (saved locally) or
  search a street; «יום הוצאה: … · האיסוף למחרת».
* `terem`: name, subtitle, address, phone, hours (kn_places shape, 08:00–01:00 daily), maps_url, source_url, note_he.
* `pharmacies`: note_he (no official duty roster), moh_url. The list = kn_services kind=pharmacy.
* City alerts = existing kn_alerts (road/water/power/fault only).

## 7. Medicines (ONLY Gal — rules `isMedUser()` = verified `energy2@gmail.com`). No poller/routine.
The app writes the request, then shares it with the bot «עוזר אישי»; that bot answers by running:
`python3 /home/box/agent-data/karmiel-now/kn_med.py answer --id <REQUEST_ID> --text "<answer>"`
* App writes `kn_med_request_images/{reqId}_{i}` {req_id, idx, mime "image/jpeg", data_b64 (< 1,000,000 chars;
  use `jpegBase64ForUpload` from MenuUploadRepository)} FIRST, then `kn_med_requests/{reqId}` {query (≤300 chars
  in the rules), image_count (int ≥ 0; query or ≥1 image), area («כרמיאל» or typed city), requester_email (= token
  email), requester_uid (= auth.uid), created_at (serverTimestamp), status "pending"}. No client update/delete.
* Box/bot sets: `checking` (+checking_at, optional) → `done` + **answer** (string, no length cap) + **answer_he**
  (same text; read `answer`, fall back to `answer_he`) + identified_name? + **answered_at**, or `failed` +
  error_he + answered_at. App listens (snapshot listener) to its own doc; 20 min without answer →
  «הבוט לא זמין כרגע» (keep the request). Images are deleted after done/failed.
* Push: FCM topic `kn_med_<requester_uid>` (subscribe only when Gal is signed in), data.kind=`kn_med`,
  data.req_id, notification title «כרמיאל עכשיו», body «התשובה על התרופה מוכנה» (never the answer text).
  Tap opens Medicines.

## 8. kn_build_assets (TEMPORARY, public read) — hand-off of icons/docs to the cloud agent
`kn_build_assets/<name>` {name, path (repo path), mime, bytes, sha256, data_b64}. List:
`GET https://firestore.googleapis.com/v1/projects/bot-bekalut/databases/(default)/documents/kn_build_assets?pageSize=100`.
Deleted (and its rule removed) after the agent has committed the files.

---
## R2 (03.12.2026) — round-2 additions (Gal's device-test feedback, approved t595s2708)

### R2.1 kn_news
* City WEBSITE source (`muni_posts`, «אתר עיריית כרמיאל») is OFF; its docs were deleted. City Telegram stays.
* Age gate at ingest for every news source: nothing with published_at older than 14 days is written; older docs are
  purged on every news run. (ynet's Karmiel topic page is an archive — newest item there is 16.09.26.)
* Gemini filter (box only, `kn_lib/news_ai.py`): fluff / ads / non-local items never reach kn_news. No new fields.

### R2.2 kn_places (no schema change — the data was already there)
`google_rating` (double) + `google_count` (int, number of Google reviewers) on every place. `menu_items[]` =
{section, name, price, desc} (54 places), `menu_text` (62 places; for the ~8 with text only, split lines for dish search).
A place with neither has no menu → excluded from dish search results.

### R2.3 kn_reviews/{autoId} (NEW, family read/write; author-only edit/delete; rules LIVE)
`target` "place"|"dish", `place_id` (kn_places doc id), `place_name?`, `dish_name` (required when target=dish,
≤200), `dish_section?`, `stars` int 1–5 (overall), `cat_stars?` map {service, food, atmosphere, value, cleanliness}
each int 1–5 (any subset; Hebrew labels שירות, רמת אוכל, אווירה, תמורה למחיר, ניקיון), `text?` ≤5000,
`photo_count` int ≥0, `author_uid` (= auth.uid), `author_name` ≤100 (display name, no email), `created_at`
(serverTimestamp on create, immutable), `updated_at` (serverTimestamp on every write). Immutable on update: target,
place_id, dish_name, created_at. No other keys allowed. Several reviews per person per place/dish are allowed.
Legacy `kn_ratings` (old one-per-person stars) stays readable; show them as reviews (stars+text) until replaced.

### R2.4 kn_review_images/{reviewId}_{idx} (NEW)
{review_id, idx int ≥0, mime "image/jpeg", data_b64 (<1,000,000 chars; reuse `jpegBase64ForUpload`), author_uid,
created_at (serverTimestamp)}. Create ONLY after the review doc exists and only by its author (rule does a get()).
No update. Author may delete. On review delete: delete its images first, then the review.

### R2.5 kn_events.image_url? (NEW) — the event's OWN poster, https: source data first (municipality featured_image,
Galiluz media), else og:image / poster <img> of the event's own ticket/venue page. Coverage: see box report.
Box also drops events on excluded topics (violence against women, Holocaust survivors; configs/classify.json
events.exclude_topics) — nothing for the app to do.
No image → app shows the wide generic drawable by `type`: concert→kn_wide_event_concert, theater→…_theater,
festival→…_festival, lecture→…_lecture, other/meetup/unknown→…_general.

### R2.6 kn_trucks: `settlement?` (Hebrew ישוב name, OSM) + `settlement_area?` («מועצה אזורית …» when no settlement)
`photo_url` coverage 90/92 (+ og:image of the truck's website when missing). No photo → kn_wide_foodtruck /
kn_wide_coffeecart by `kind` (food_truck / coffee_cart).

### R2.7 kn_cinema: `poster_url` now from every cinema's own page (HOT film page 314×451 image, Movieland, Planet).
No TMDB. One card per `film_key` (unchanged). NOTE: posters/film_key reach Firestore only after a cinema run with the
T-33 code (done 03.12 in the validation run).

### R2.8 kn_info
* `terem`: + `same_every_day` true, `hours_rows_he` [{days_he, hours}] («א׳-ה׳ 08:00-01:00», «שישי …», «שבת …»),
  `hours_note_he`, verified_at 2026-12-03 (terem.com = Google; only the Maccabi guide differs).
* `pharmacies`: + `home` {label «רחוב רמים, כרמיאל», lat 32.9212332, lng 35.2936563}, `priority_chain_keys`
  (Super-Pharm name variants), `sort_he`, `on_duty_source` null (no official duty roster exists → no on_duty field
  on kn_services; do NOT show a duty icon until a doc carries `on_duty: true`).
* `vet` (NEW): {title_he, note_he, verified_at, entries[{name, kind, city, address, phone, emergency_phone,
  emergency_24h, hours_he, hours (kn_places shape), waze_hint?, maps_url, source_url}]} — Dr. Ben Karmiel (24h
  emergency line) + חוות דעת חיפה (24/7 hospital).
* `yard_waste`: + `default_street` «רמים», `extra_streets` [{street «רמים», neighborhood «מגדים», source, verified
  false, note_he}] (רמים is missing from the city table; OSM puts it in מגדים → יום ג׳).

---
## R3 (03.12.2026) — round-3 app contract (data already LIVE; approved t615u)

No box schema change beyond the fields below, which are already published. The app does not deploy rules and does not write these docs.

* `kn_places.menu_checked_at` — timestamp, already on all places. When it is present and still inside `MENU_FRESH_MS`, the app shows «תפריט עודכן dd.MM.yyyy» (Jerusalem date, no hour). Missing timestamp → show nothing.
* `kn_info/yard_waste`: `default_neighborhood` «מגדים» replaces `default_street` (that field is no longer written). `extra_streets` still injects «רמים» into `neighborhoods[מגדים].streets` on the box side. The app selects a neighborhood (default מגדים when nothing is saved). No street text field and no extra-street notes on screen. An old cached doc that only has `default_street` still parses; that street is not the default pick.
* `kn_info/terem`: hours, `hours_rows_he`, `same_every_day`, `verified_at` («2026-12-03»), address/phone/maps/source_url. `note_he` and `hours_note_he` are no longer written. The app shows hours and `verified_at` as «עודכן dd.MM.yyyy». It does not display `note_he` / `hours_note_he` even if a stale cache still has them.
* `kn_info/pharmacies`: `note_he` is only «אין לוח תורנות רשמי לבתי מרקחת בכרמיאל.» plus `verified_at` «2026-12-03». Show that note and «עודכן dd.MM.yyyy». home / priority / on_duty are unchanged. Do not display `on_duty_source`.
* `kn_info/vet`: `note_he` is only «אין לוח תורנות רשמי לווטרינרים באזור.» plus `verified_at` «2026-12-03». Show that note and the date. Do not show «כדאי להתקשר…».
* Info-card dates prefer `verified_at` (string `yyyy-MM-dd` or a timestamp). Do not use `fetched_at`.
* Dish search is in the app only: whole word on `menu_items` name/section, or `menu_text` lines when there are no items. Never the place name. A token matches the query, or the query plus `ים` / `ות` / `ה`. A separate single name row may appear when the query resembles one restaurant name.

---
## R4 (03.12.2026) — round-4 app contract (data already LIVE)

No rules deploy and no Firestore writes from the app.

* Menus: `menu_items` / `photo_menu_items` no longer contain non-food extras (cutlery / סכו״ם, bags, napkins, packaging-as-an-item, deposit, straws, gloves, greeting cards, waiter-count sections, notice/allergen rows). The app renders the items as stored; it does not filter them again.
* Event posters that used to appear in the news feed (for example «חנוכה בכרמיאל 2026 | כל האירועים…» from the municipality Telegram channel) now live in `kn_events` (`source_kinds` includes `muni_news`, `type` often `festival`, `image_url` and `start_at`/`end_at` when known). They are gone from `kn_news`. The Events screen already lists `kn_events` (tier 1 = כרמיאל, type filter includes «פסטיבלים»). Do not hide `source_kinds=muni_news` or `type=festival`.
* News docs with no real image have no `image_url` field and `media_kind` is `none`. The app hides the image area when the URL is missing and when Coil fails to load a URL that is present.
