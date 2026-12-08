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
  (Super-Pharm name variants), `sort_he`, `on_duty_source` (unofficial Super-Pharm מעלה כמון 14, Gal approved
  03.12.2026). kn_services: Super-Pharm ביג כרמיאל (מעלה כמון 14, place_id ChIJ2yDwQHQxHBURI7UYC9Wl4T4) carries
  `on_duty: true` (and `on_duty_source`); other pharmacies do not. Show the duty icon only when on_duty is true.
  Flag is re-applied every services run from configs/services.json on_duty[].
* `vet` (NEW): {title_he, note_he, verified_at, entries[{name, kind, city, address, phone, emergency_phone,
  emergency_24h, hours_he, hours (kn_places shape), waze_hint?, maps_url, source_url}]} — Dr. Ben Karmiel (24h
  emergency line) + חוות דעת חיפה (24/7 hospital).
* `yard_waste`: + `default_street` «רמים», `extra_streets` [{street «רמים», neighborhood «מגדים», source «Gal confirmed»,
  verified true, note_he}] and «רמים» is also in neighborhoods[מגדים].streets (Gal 03.12: רמים is in מגדים, Tuesday).

## R3 (03.12.2026, Gal t615u)
* `kn_places.menu_checked_at` (already LIVE on all 78 places): the app shows «תפריט עודכן dd.MM.yyyy» (date only, no hour) next to the existing label when this field is present and within the existing freshness window. No box schema change.
* `kn_info/yard_waste`: `default_neighborhood` «מגדים» replaces `default_street` «רמים» (field removed). `extra_streets` still injects «רמים» into neighborhoods[מגדים].streets; `note_he` is factual only (no «אושר ע״י גל»). App selects a neighborhood (default מגדים); no street input.
* `kn_info/terem`: hours, hours_rows_he, same_every_day, verified_at («2026-12-03»), address/phone/maps/source_url only. **Do not write** `note_he` or `hours_note_he` (caveat / Maccabi / holiday-call-first text removed). App shows hours + verified_at as a date (dd.MM.yyyy), nothing else of that kind.
* `kn_info/pharmacies`: `note_he` is only «אין לוח תורנות רשמי לבתי מרקחת בכרמיאל.» + `verified_at` «2026-12-03». No «אושר ע״י גל» / «כדאי להתקשר». home / priority_chain_keys / on_duty unchanged in meaning.
* `kn_info/vet`: `note_he` is only «אין לוח תורנות רשמי לווטרינרים באזור.» + `verified_at` «2026-12-03». No «כדאי להתקשר לפני שנוסעים».

## R4 (03.12.2026, Gal approved 11:03)
* Menus: non-food extras are dropped at ingest (configs/menu_nonfood.json, kn_lib/menu_filter.py) from `menu_items` / `photo_menu_items` / `menu_text` (Wolt `to_menu` + monthly menus run). Cutlery (סכו״ם, chopsticks), bags, napkins, deposit, straws, gloves, greeting cards, waiter-count sections («מספר סועדים»), and notice/allergen rows. Matching is whole-word after stripping bidi marks, emoji and geresh. Existing Firestore menus were cleaned in a one-shot (`kn_r4_cleanup.py`) on 03.12.
* News → events: municipal/press **event posters** (classify.json `news.event_route`, e.g. «חנוכה בכרמיאל 2026 | כל האירועים…») are written to `kn_events` (`source_kinds` includes `muni_news`, dates from the text or `event_route.holidays`, image kept) and removed from `kn_news`. They bypass the kids/religious event drops so a city festival listing is not discarded. The existing Gemini keep/drop filter (`news_ai`) is unchanged and is not called for routed items.
* News images: `image_url` / `video_thumb_url` are written only when the URL is a real http(s) image (no empty, relative, logo/placeholder, gif/svg). `media_kind` is `none` when there is no real image, so the app can hide the image area.

## R5 (03.12.2026, Gal approved t650u)
* **Alerts → news.** classify.json `alerts.as_news = true`: municipal Telegram and WhatsApp-inbox alerts are written to `kn_news` (not `kn_alerts`) with `category "alerts"`, `source_kind "alert"`, `alert_kind` (emergency|power|water|road|outage), `alert_kind_he`, optional `area`, optional `until` (timestamp), `summary` = full text (≤1500), `media_kind "none"`, `expire_at` = until or posted+48h. `kn_alerts` is no longer written (it is empty now). The app removes the «התרעות עירייה» sub-icon/page from «מידע» and adds a news category `alerts` = «התרעות».
* **Medicines for all family users.** Rules `isMedUser()` = `isFamily()`. `kn_med.py` default allow-list = the 4 family emails. New `kn_med.py show --id ID [--claim]`.
* **Webhooks.** `kn_config/webhooks` = `{med:{url,header_name,header_value}, doc:{url,header_name,header_value}, updated_at}` (family read). Empty now; filled after Gal approves the עוזר אישי routines. App: after creating a request, POST `{"kind":"kn_med"|"kn_doc","req_id":ID}` (Content-Type application/json) to `url`, adding header `header_name: header_value` when both are non-empty. No retries loop: one try, on failure show «לא הצלחתי להעביר לבוט, נסה שוב» with a retry button that re-POSTs the same id.
* **Doctor search.** `kn_doc_requests/{id}` app create (family): `{specialty_name, specialty_code, doctor_name, max_distance near|medium|far, pref clinic|both, until "YYYY-MM-DD", requester_email, requester_uid, created_at (server ts), status "pending"}`; rules require specialty_name or doctor_name non-empty, read only own docs. Bot (kn_doc.py) writes `status checking → done` with `results[]`, `exceptions[]`, `result_count`, `specialty_used`, `field_code`, `answer` (text), `answered_at`; or `failed` + `error_he`. Each result: `{name, city, address, tier, tier_he, earliest, slots:[{type clinic|phone, type_he, date, text}], link, unsplit}`; `results` already sorted (earliest date, then tier near<medium<far, then city order). `exceptions` tier `outside` / «מחוץ לרשימה». FCM topic `kn_doc_<uid>`, data `{kind:"kn_doc", req_id}`, body «תוצאות חיפוש הרופא מוכנות».
* **Specialty list.** `kn_config/doctor_fields` = `{fields:[{k:"006", v:"אורתופדיה"}, …] (103, sorted by v), count, source, updated_at}`.
* **Deal cards.** `kn_config/deal_cards` = `{cards:{hot:{label_he «כרטיס הוט», drive_url, password_sha256, message_he ""}, pais:{label_he «כרטיס פיס», drive_url "", password_sha256, message_he «אתם צריכים לפנות לגל והוא צריך להעביר פיזית את הכרטיס»}}, updated_at}`. Password check: `sha256_hex("kn|" + typed.trim())` == `password_sha256` (empty hash → «הכרטיס עוד לא הוגדר»).

## R5 §A (03.12.2026, Gal t635u, approved t650u): box fields for the app round
Live in Firestore now (cinema, events, services, places re-run 03.12 14:19–14:25). Every field is optional for old docs; the app must tolerate absence.
* **kn_cinema** (each version doc): `kids` bool + `kids_reason` (title|genre|dubbed|synopsis|age). Kids films are NO LONGER dropped; liberal flag (חתול תעלול now included). The app lists every `kids == true` film under a header «סרטי ילדים» at the END of the movie list, after the sorted list, in any sort. `age_label` = display label: «הותר לכל הגילאים» (no leading number) / «הותר מגיל N» / «ליווי מבוגר עד גיל N»; null when unknown. `trailer_url` = YouTube watch URL (HOT film page embed, Planet videoLink, cross-filled by film_key), else a YouTube search URL with `trailer_is_search = true`. Every doc has a `trailer_url`.
* **kn_events**: one card per event. Same city + same local date (time within 45 min, or a date-only item) + matching core title tokens → one doc; the doc with a picture is kept and all sources are merged into `sources[]` ({name,url}, each name once). The same show (same title + city) on several dates → ONE doc with `dates` (sorted timestamps); `start_at` = the next upcoming date, `end_at` null when `dates` has 2+. `town` = the real settlement for display (Galiluz city, venue map: Misgav's «מרכז קלור למוסיקה ואומנויות הבמה» = משגב, «אולם מרכז קלור» = כפר בלום; else `city`). `url_kind` = event|schedule|search: event = the event's own page; schedule = Galiluz day schedule (Galiluz has no public per-event page); the store swaps a weak link for a specific one from any other source of the same event. `synopsis` up to 1500 chars (was 400); theater/concert/festival get it from the event's own page (og:description / longest paragraph) when missing. Events that explicitly say they are in Russian (ברוסית, לדוברי רוסית, на русском…) are dropped. News: the near-duplicate key is the order-free core of the title (≥3 tokens), so the same story with a reordered title is one card; `sources[]` lists every outlet.
* **kn_services**: `town` (כרמיאל or the Misgav village, e.g. יודפת), `open_shabbat` = open at 12:00 on Saturday, `open_motzash` = not open at noon but open on Saturday after 18:00, `photo_url` for leisure (one Google photo, https, keyless photoUri, cached 30 days). Kind `drinks` («חנות משקאות», ריזרב משקאות). טוטסי מטבח מעדנייה and ביגה כרמיאל removed (they are restaurants in kn_places).
* **kn_places**: `town`, `open_shabbat` (noon rule; manual overrides still win), `open_motzash`. **kn_trucks**: `open_shabbat` (noon rule), `open_motzash`.
