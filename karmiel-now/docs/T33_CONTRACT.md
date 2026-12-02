# T33_CONTRACT — Firestore data the T-33 app reads (box side built by קודי, 02.12.2026)

Project `bot-bekalut`. Box scripts write with the admin token; the app reads with `isFamily()` unless noted.
Timestamps are Firestore timestamps (UTC). Everything below is LIVE except where marked.

## 1. `first_seen_at` (new, on kn_events, kn_places, kn_cinema, kn_news, kn_services; kn_trucks keeps `first_seen`)
Written once when a doc is first created, never moved afterwards. Docs that existed before T-33 carry the
backfill constant **2026-12-01T00:00:00Z**. Badge rule for the app: an item is «new» when
`first_seen_at > max(cursor_of_feed, install_time)` — so the launch badge starts at 0, not 177.
`fetched_at` stays "last checked" — never use it for badges.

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
02.12: pharmacy 24 (7 open Shabbat), supermarket 39 (12), leisure 34 (21; 12 without hours), urgent_care 1 (Terem).
Leisure without hours → show under «שעות לא ידועות», never as «פתוח».

## 6. kn_info (new) — Info sub-menu
* `yard_waste`: neighborhoods[{name, day_he, weekday, hours, streets[]}] (13 / 186 streets), rules_he[],
  site{name, address, hours_he}, phone, page_url, checked_at. App: pick a neighborhood once (saved locally) or
  search a street; «יום הוצאה: … · האיסוף למחרת».
* `terem`: name, subtitle, address, phone, hours (kn_places shape, 08:00–01:00 daily), maps_url, source_url, note_he.
* `pharmacies`: note_he (no official duty roster), moh_url. The list = kn_services kind=pharmacy.
* City alerts = existing kn_alerts (road/water/power/fault only).

## 7. Medicines (new, ONLY Gal — enforced by rules `isMedUser()` = verified `energy2@gmail.com`)
* App writes `kn_med_request_images/{reqId}_{i}` {req_id, idx, mime "image/jpeg", data_b64 (< 1,000,000 chars;
  use `jpegBase64ForUpload` from MenuUploadRepository)} FIRST, then `kn_med_requests/{reqId}` {query (≤300 chars,
  may be ""), image_count (int ≥ 0; query or ≥1 image), area («כרמיאל» or typed city), requester_email (= token
  email), requester_uid (= auth.uid), created_at (serverTimestamp), status "pending"}. No client update/delete.
* Box/bot sets: `checking` (+checking_at) → `done` (+answer_he, identified_name?, answered_at) or `failed`
  (+error_he, answered_at). App listens (snapshot listener) to its own doc; 20 min without answer →
  «הבוט לא זמין כרגע» (keep the request).
* Push: FCM topic `kn_med_<uid>` (subscribe only when Gal is signed in), body «התשובה על התרופה מוכנה»; tap opens
  Medicines. The answer text is never in the push. Box CLI: `scripts/kn_med.py` (docstring).

## 8. kn_build_assets (TEMPORARY, public read) — hand-off of icons/docs to the cloud agent
`kn_build_assets/<name>` {name, path (repo path), mime, bytes, sha256, data_b64}. List:
`GET https://firestore.googleapis.com/v1/projects/bot-bekalut/databases/(default)/documents/kn_build_assets?pageSize=100`.
Deleted (and its rule removed) after the agent has committed the files.
