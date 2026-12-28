# Firestore and publish schema — בוט בקלות

Firebase project: `bot-bekalut` (Spark, no billing). Database `(default)`, Standard edition, `me-west1`.

Bots publish with the Firebase Admin / MCP tools (they bypass security rules). The Android app uses the client SDK and can only read `messages` and `pages`, create and read `saved`, and read/write its own `users/{uid}/...` docs.

Allowed reader: verified Google account `energy2@gmail.com`.

## `messages/{messageId}`

One document per chat message (or one document per routine run if the bot sends a single combined message; if a run also sends a leftover/separate chat message, that is a second document). Store the text *exactly* as it appears in the Grok Bot chat, including markdown, links, tables, emoji, and image URLs.

Fields:

- `botId` (string, required): stable id, lowercase ASCII. Known ids: `ilan`, `analyst`, `ayelet`, `groki`. New bots pick a new stable id; the app must display them without a code change.
- `botName` (string, required): display name, e.g. `אילן`, `האנליסט`, `איילת`, `גרוקי`.
- `botColor` (string, optional): `#RRGGBB` used for that bot's button. Fallback colors if missing: ilan `#1565C0`, analyst `#2E7D32`, ayelet `#6A1B9A`, groki `#EF6C00`. Any other bot: derive a stable color from `botId`.
- `routineId` (string, required): a stable routine folder or slug.
- `routineName` (string, required): the human title, used as the sticky heading.
- `publishedAt` (timestamp, required).
- `content` (string, required): markdown / chat body.
- `images` (array of maps, optional): `{ "url": string, "alt": string }`. A line `<!--IMG:n-->` in `content` (1-based into `images`) places image n at that point; images with no marker are shown after the text (and after leftover videos); out-of-range markers are ignored; old documents without markers render as before.
- `sourceMessageId` (string, optional): id in the originating chat, if any, for de-duplication.
- `video_url` (string, optional): https link only. A direct file (`.mp4`, `.webm`, `.m3u8`, `.mov`) plays in the app. Any other link (YouTube, an X status page) keeps the thumbnail and opens with `ACTION_VIEW`. YouTube thumbnails use `https://img.youtube.com/vi/{id}/hqdefault.jpg` when the id can be derived. When `videos` is present this field mirrors the first video's `page_url` or `url` so older builds still have a link.
- `videos` (array of maps, optional): `{ url, drive_id, page_url, thumb_url, name }`. A line `<!--VIDEO:n-->` in `content` (1-based) places video n at that point. Videos with no marker are shown after the text. A URL ending in `.mp4`, `.webm`, `.m3u8`, or `.mov` plays in-app after a tap; other links use the thumbnail card. The app does not download Drive files. Old documents with only `video_url` render as before.
- `weather` (map, optional): a forecast card drawn above the message text. Missing means no card, and old documents render exactly as before. Shape: `{ place, now: { temp, feels, humidity, wind_kmh, code }, day: { max, min, rain_pct }, hours: [{ h, code, temp, rain_pct, mm? }], days: [{ date, code, max, min, rain_pct, hours? }] }`. `hours` is the rest of today (`h` is 0–23). Each hour may include optional `mm` (rain amount in millimetres, one decimal). `days` is optional and lists the coming days including today; `date` is `YYYY-MM-DD`. A day may include optional `hours` (all 24 hours of that day, same fields as top-level `hours`). The app shows at most 5 day rows, labels today as היום, and expands a day that has `hours` when that row is tapped. A day without `hours`, and a missing or invalid `days` list, draws as before. `code` is a WMO weather code. Numbers may be integers or doubles. Unknown codes use a neutral icon.
- `publish_at` (timestamp, optional): the app shows the message only when this is `<= now`. Missing means show immediately. Do not send FCM for a part whose `publish_at` is still in the future; the app also ignores such a data message. In FCM data, if present, send epoch milliseconds.
- `group_id` (string, optional): shared by the parts of one long message.
- `part_index` (number, optional): 1-based index of this part.
- `part_count` (number, optional): how many parts. When greater than 1 the app shows `חלק {part_index}/{part_count}`.

The app queries messages with `publishedAt` greater than now minus 24 hours on a normal refresh; «משוך הכל» fetches up to 48 hours per bot from Firestore. Display order is `publish_at` when set, otherwise `publishedAt`, ascending (older at the top). «שחרר הודעות עתידיות» is a session-only override that also shows messages whose `publish_at` is still in the future.

### 48-hour deletion

There is no TTL and no Cloud Functions. On **every** publish, before or after writing the new document, delete all `messages` documents whose `publishedAt` is older than 48 hours (not only the current bot's). Do not delete `pages`.

### FCM on publish (chat only, never for pages)

After writing a `messages` document, send FCM to topic `bot_{botId}` (example: `bot_ilan`) with:

- Notification title: `botName`
- Notification body: a short plain-text preview of `content`
- Data: `botId`, `messageId`, `type=chat`
- Android: default channel, do not set bypass-DND; use a group/thread key such as `bot_bekalut_updates` so several bot updates appear as one group; include a count suitable for a launcher badge when the API allows it.

Do not send a notification when only a Page catalog row is created or updated. Do not send a notification for a message whose `publish_at` is still in the future.

## `pages/{canvasId}`

Use the Grok Bot canvas id as the document id so updates refresh the same row (no duplicates).

Fields:

- `canvasId` (string)
- `title` (string)
- `description` (string): short description
- `url` (string): official URL of the form `https://cursor.com/canvas/store-e0679216-46ae-4dd4-9bc5-1314570c8ed2/{canvasId}`
- `botId` (string): `ilan`, `analyst`, `ayelet`, `groki`, `sharon`, or another stable id. If the author is not yet known, use `unknown` rather than guessing.
- `botName` (string)
- `createdAt` (timestamp)
- `updatedAt` (timestamp)

These documents are **not** deleted after 48 hours. Hidden pages are a per-user list, not a delete.

## `users/{uid}/fcmTokens/{tokenId}`

The app writes the device FCM registration token so a targeted send is possible if needed. Primary delivery is still the per-bot topic.

## `users/{uid}/hiddenPages/{canvasId}`

Exists if the user hid that page. Unhide = delete the doc.

## `saved/{id}`

Snippets the reader saved from a text selection. No TTL. The client may create, read, and delete; it does not update.

Fields:

- `snippet` (string): the selected text only.
- `botId` (string)
- `botName` (string)
- `savedAt` (timestamp): when the reader saved it.
- `publishedAt` (timestamp): the source message's `publishedAt`.
- `messageId` (string): the source `messages` document id.

## `bb_feedback/{owner}_{messageId}_{itemKey}`

Reader thumbs-up / thumbs-down ratings. The document id is deterministic so a later tap updates or deletes the same row. `itemKey` is `msg` for a whole regular message, or `item_<index>` (0-based) for one item in a split digest (`splitNewsItems`, or two or more `:::details` blocks). Chat documents in `messages` are deleted after 48 hours; `text` stores the full rated message or item so the rating remains useful afterwards.

Fields:

- `owner` (string): `gal`, `rina`, or `shahar`
- `email` (string): signed-in user email
- `bot_id` (string)
- `bot_name` (string)
- `message_id` (string)
- `item_key` (string): `msg` or `item_<index>`
- `rating` (string): `up` or `down`
- `text` (string): full text of the rated message or item
- `created_at` (timestamp)
- `updated_at` (timestamp)

Allowed signed-in users may read, create, update, and delete these documents. Tapping the already-selected thumb deletes the document.

## `bb_mom_picks/{owner}_{messageId}_{itemKey}`

«לאמא» article picks (1.0.14): Gal marks single articles in `koreh` (קורא) digests with the «לאמא» button for later batch delivery. The document id is deterministic (`gal_<messageId>_<itemKey>`), so toggling the button creates/overwrites or deletes the same row. `itemKey` is `bullet_<n>` (0-based top-level bullet in the message, counting across source sections) for bullet digests, `item_<index>` for bold-title / `:::details` digest items, or `msg` for a whole single-article message. Chat documents in `messages` are deleted after 48 hours; `text` stores the full article (including its `:::details` expansion and link URLs) so the pick remains usable afterwards.

Fields:

- `owner` (string): always `gal`
- `email` (string): signed-in user email
- `bot_id` (string): always `koreh`
- `bot_name` (string): message bot name
- `message_id` (string): `messages` document id
- `item_key` (string): `bullet_<n>`, `item_<index>`, or `msg`
- `title` (string): article title (bold lead / heading), empty string if none
- `text` (string): full article text as plain text, including its `:::details` expansion and link URLs
- `links` (array of strings): URLs found in the article (markdown links and bare URLs), in order, no duplicates
- `media` (array of maps): images/videos that belong to the article (assigned by their `<!--IMG:n-->` / `<!--VIDEO:n-->` marker position, 1.0.22) or to the whole message, in appearance order: image `{ "type": "image", "url": string, "alt"?: string }`, video `{ "type": "video", "url": string, "thumb_url"?: string, "name"?: string, "page_url"?: string, "drive_id"?: string }` (blank optional keys omitted; a poster image before a video becomes its `thumb_url`); empty array if none
- `source` (string): source label of the section (the bold source line, plain text), empty string if none
- `published_at` (timestamp): the source message's `publishedAt`
- `status` (string): `pending` when picked; the delivery CLI later sets `sent`
- `created_at` (timestamp): server timestamp of the pick
- `sent_at` (timestamp, optional): set by the delivery CLI when the pick is sent

Only the verified owner account may read, create, update, and delete these documents. Tapping a `pending` pick deletes the document; a `sent` pick is shown selected but inactive and is never deleted or rewritten by the app.

## `users/{uid}/settings/{docId}`

App preferences that should roam (optional): bot button order, last bot viewed, per-bot mute, font size, theme id, per-bot scroll anchors, read cursors. Local DataStore is also fine for most of these; use Firestore if it is simple. Mute must also drive FCM topic subscribe/unsubscribe.

## Known routine sources (first version)

Publish only these unless Gal asks otherwise. Use the exact routine names as `routineName`.

- `ilan` / אילן: `סיכום X פעמיים ביום` (morning and evening). Also publish leftover Elon posts that did not fit the regular summary, as a separate message, same `botId`, with a distinct `routineName` such as the heading used in chat.
- `analyst` / האנליסט: `ריצת 10:00 ו-19:00 – חדשות + KORU + תזכורות + אג״ח + מדדים`; and `ריצת 12:00 – KORU + אג״ח + מדדים`. Do not publish `מתכנן יומן מדדים כלכליים שבועי`.
- `ayelet` / איילת: `חדשות לאיילת: בוקר, צהריים וערב`.
- `groki` / גרוקי: `חדשות Grok Bot מ-X (צהריים)`. Do not publish `התראה שעתיים לפני איפוס מכסת Grok Bot` or `עדכון לוח בקרת צריכת הבוטים`.

## Existing Pages to seed (do not guess missing authors)

The Android app only *reads* this catalog. Seeding is done separately. Known rows:

| title | canvasId | botId | botName |
| --- | --- | --- | --- |
| לוח בקרה: צריכת השימוש של הבוטים | f29e8ebd-8603-48a3-b372-a10ef4b75fd3 | groki | גרוקי |
| מפת חום: משקל ממוצע בכל תרגיל לפי חודש | ec28c8d5-3bb7-4a82-92ed-3af1897934d1 | groki | גרוקי |
| מודל SpaceX: תמונת מצב | e563c85a-8ce5-40cb-9813-4be64f72c5ba | unknown | |
| מודל Tesla: תוכנית אסטרטגית 2026-2031 | e79b881e-0fc7-44a9-81f8-4e2ef2427fbf | unknown | |
| לוח מעקב: צי הרכבים של Waymo וטסלה | 1208d222-03d8-4a2f-9d6f-7b839254eb32 | unknown | |
| גיוסי סטארטאפים בנורטק 2026 | 99b07e5c-ea1f-4b38-b5cf-5d802f79c6f0 | unknown | |
