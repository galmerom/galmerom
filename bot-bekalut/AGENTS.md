# בוט בקלות (Bot Bekalut)

Hebrew, right-to-left Android reader for Gal's Pixel 6. Package `com.galmerom.botbekalut`. Kotlin, Jetpack Compose, Material 3, minSdk 26. Light theme only — never add a dark mode. Default accent is blue, in the same family as Quick Dial. Color themes in the side menu must change both the accent and a light background tint.

The app shows the last 24 hours of selected Grok Bot routine chats in a large, clear, RTL layout, plus a catalog of Grok Bot Pages. It is mainly a reader, not a composer. Content must appear as it does in the Grok Bot chat (wording, links, images when present, tables, emoji and symbols) — not as a custom headline or summary card. Order is like chat: older at the top, newer at the bottom.

## Do not

- Do not edit `outfit-tracker/`, `quick-dial/`, or their GitHub Actions workflows. You may *read* `quick-dial/` only as a style and stack reference.
- Do not enable Firebase billing, Blaze, Cloud Functions, or Firestore TTL.
- Do not make chat content public. The APK may be published like Quick Dial because messages are loaded only after Google sign-in; never bake personal messages into the APK or a public URL.
- Keep each change limited to what was asked.
- For a later tiny text or color change, skip the local build and tests and let CI publish. On the first build, and on any change that can break compilation, run `./gradlew assembleDebug` in `bot-bekalut/` and fix errors before you finish.
- Do not re-scan the whole repository on every run. Read this file first, then touch only files under `bot-bekalut/` and `.github/workflows/bot-bekalut.yml`.

## Feed display behaviors

- Every Firestore message is its own broadcast: a 4dp dark divider and the broadcast time (HH:mm, Asia/Jerusalem, plus `d.M` when not from today) are drawn above it in `MessageBubble`.
- Button «נקה» clears only the open bot's feed on the phone. It stores `AppSettings.clearedBefore[botId]` and the read cursor as the latest `displayAt()` among messages released now, and hides messages whose `displayAt()` is at or before that cursor (`visibleMessages`). A later split part shares `publishedAt` but has a later `publish_at`, so it still appears when it is released and counts as unread. It never deletes from Firestore. There is no «סמן כנקרא» button; scrolling to the end still marks the bot read.
- The feed refreshes quietly whenever the app returns to the foreground (`LifecycleEventEffect(ON_START)` in `BotBekalutApp`, `refresh(userInitiated = false)`: no «אין עדכונים חדשים» snackbar). Pull-to-refresh and the refresh button still work.
- `FeedScrollbar` (ui/FeedScrollbar.kt) is a thin scrollbar on the physical LEFT edge of each bot's feed, forced to LTR inside the RTL layout. It shows the position by real pixel height (measured item heights, unseen items estimated by the average; thumb ∝ viewport/content height), and a 24dp strip can be touched or dragged to jump to the exact pixel position (`scrollToItem(index, offset)`). Hidden when the list does not scroll. The math lives in domain/ScrollbarMath.kt.
- Markdown tables (ui/TableView.kt): every column has one width shared by all rows (widest cell text measured with `rememberTextMeasurer`, 8dp padding each side, min 48dp, max 260dp for the sticky first column and 320dp for the others; 360/480dp in the fullscreen view). Cells wrap inside that width (no ellipsis); the row grows to its tallest cell. Column widths stay capped, and a wider table still scrolls horizontally. A table whose cells are mostly Hebrew/Arabic (`tableIsRtl`) is laid out RTL, so the first column is on the right and horizontal scroll starts at the right. Width and direction helpers are in domain/TableLayout.kt.
- `stripBroadcastHeader` (domain/Models.kt) removes the temporary header some bots prepend to `content`: leading lines of only ━ characters and a following `🕐 HH:MM` line, so there is no double divider. Keep it until the bots stop adding the header.

## Firebase

- Project ID: `bot-bekalut` (Spark / no billing). Firestore Standard edition, location `me-west1`.
- Android app id: `1:797629258178:android:e0e45c6e96443389b11e5b`
- Package: `com.galmerom.botbekalut`
- Commit `app/google-services.json` from the attached file (includes the Android and Web OAuth clients).
- Google Sign-In is required on first launch. Use the Web client ID `797629258178-bg0gokehgjnhubeq10iv3fuj38vm8uls.apps.googleusercontent.com` as `requestIdToken` / server client ID.
- Only `energy2@gmail.com` (verified) may read chat and pages. This is enforced in `firestore.rules`. If a different Google account signs in, show a clear Hebrew message that this account does not have access, and offer sign-out. Do not crash on empty/denied reads.
- Commit and deploy-ready copies of `firestore.rules` and `firestore.indexes.json` also belong in this folder (already created on Firebase; keep the repo copies in sync).
- The app may write only under `users/{uid}/fcmTokens`, `users/{uid}/hiddenPages`, `users/{uid}/settings`, and create documents in `saved`. It must never write `messages` or `pages`.
- Chat documents live at most 48 hours in Firestore (bots delete older ones on publish). The app itself displays only the last 24 hours. The Pages catalog is separate and is not deleted after 48 hours.
- See `SCHEMA.md` for document shapes, FCM, and how bots publish.

## Signing and CI

Debug (and the sideload APK) are signed with the committed key `app/bot-bekalut-debug.keystore` (PKCS12, alias `botbekalutdebug`) so each APK installs over the last one and the SHA matches Google Sign-In. Copy it from the attached base64 and keep the Gradle `storeType` as `pkcs12`. Put the store/key password in `app/keystore.properties` (and wire that file into `build.gradle.kts`), matching the attached password file. Do not commit `debug-key.pem`, `debug-cert.pem`, or raw secret files from the workspace uploads folder other than the intended keystore + `keystore.properties` + `google-services.json`.

`.github/workflows/bot-bekalut.yml` should follow the Quick Dial pattern:

- Path filters: `bot-bekalut/**` and `.github/workflows/bot-bekalut.yml` only.
- JDK 17, `./gradlew assembleDebug`, upload the APK artifact.
- On push, publish `bot-bekalut.apk` to the pre-release tag `bot-bekalut-latest`.
- Download URL: `https://github.com/galmerom/galmerom/releases/download/bot-bekalut-latest/bot-bekalut.apk`
- `permissions: contents: write`, and a concurrency group so overlapping publishes do not clobber each other badly.
- Do not publish on a pull_request event if that would run from a fork with the wrong permissions; match Quick Dial (publish only on `push`).

## First launch

1. Google sign-in.
2. Request notification permission (Android 13+). Respect system Do Not Disturb; do not use a channel that bypasses DND.
3. After sign-in, pull latest messages and pages from Firestore, cache them on the phone (so a later open can show the last 24 hours even if briefly offline; still try to refresh on open), and show the chat.

## Chat UI

- Top bar: horizontally scrolling bot buttons, then a *fixed* narrow circular-arrow refresh icon to the right of the row (not in the drawer, not a wide button). Only bots that have written in the last 24 hours appear. The button color should match that bot (see `SCHEMA.md` for ids and fallback colors). Unread is a *dot* on the button, not a color change of the button itself. Default button order: אילן, האנליסט, איילת, גרוקי. The user can change that order in side-menu edit mode; persist it. The list of bots must be data-driven — future bots that publish must appear without a code change (use a fallback color if none is stored).
- On a normal open, go to the last bot viewed. If that bot has unread messages, jump to the first unread and briefly highlight it. If all are read, restore the saved per-bot scroll position.
- Mark as read only after the user has scrolled to the end. There is no «סמן כנקרא» button.
- Swipe left/right between bots, in addition to the top buttons.
- Pull-to-refresh, plus the top refresh icon. After a refresh with nothing new, show «אין עדכונים חדשים».
- Small button at the bottom that appears when the user has scrolled up, and jumps back to the latest message.
- Sticky routine title while scrolling a routine's messages.
- Timestamps like a chat.
- Full-text search (1.0.13): a search icon in the row under the top bar (not in the top bar, so bot chips keep their room at large font sizes) opens an overlay over the feed; closing it returns to the previous view/scroll. It searches all loaded/cached messages across all bots plus «שמורים» and «קריאה מאוחרת» (case-insensitive substring, Hebrew/English; domain/Search.kt), with source filter chips and badges (פיד / שמורים / לק�ריאה מאוחרת), highlighted snippets, and tap-to-navigate (feed scroll+highlight, saved/read-later scroll+highlight). Locally deleted messages never resurface in results; a cleared or not-yet-released message found by search is revealed on navigation.
- No in-app notification banner. Phone notifications only (FCM).
- A continuous 3-second press on a news item (a heading, or a bold title line optionally followed by a badge, up to the next item or a `---` separator; `domain/NewsItems.kt`) selects the whole item, highlighted, with «שמור» / «העתק» / «שיתוף» actions. The press timer cancels on release, scroll, or drag. Selection is keyed by message id + item at screen/ViewModel level; tapping any other message/item, or outside the selected item, clears it immediately (Initial-pass tap interception in ui/NewsItemPress.kt, so SelectionContainer cannot swallow the clearing tap or open handles; scrolls and the 3-second press are not taps). A second long press on the selected item, or a long press outside any item, shows manual text-selection handles plus an «העתק הכל» action. A long press never deletes a message.
- Links open in Chrome (`chrome` / Custom Tabs / `ACTION_VIEW` preferring Chrome). Links to X (`x.com` or `twitter.com`) open in the X app if installed, otherwise Chrome.
- Tables: horizontal scroll, slightly smaller font, sticky first column. Tapping a table opens it full screen, also with a sticky first column.
- Images: show them when the message includes them, caption (`alt`) below the image in its own direction; tap to enlarge with pinch zoom, 1:1 pan clamped to the image edges (`domain/ZoomPan.kt`), and double-tap to toggle zoom. Back closes the viewer.
- «עמודים» in the side menu opens a catalog of all bot-created Grok Bot Pages, grouped by bot, each with name and short description. Tapping a row opens the official Page URL (`https://cursor.com/canvas/...`) in the browser or the official Grok Bot app — do not re-render the Page inside this app. Back returns to the chat. New pages just appear; do not badge or notify for new or updated pages. The user can hide a page and unhide it later (store hidden ids under `users/{uid}/hiddenPages`). The pages screen may include bots that are not in the 24-hour chat button row.

## Side menu

- Color themes (accent + background tint). No dark mode.
- Font size.
- Per-bot notification mute. A muted bot still appears in the button row if it wrote in the last 24 hours, but the app unsubscribes from that bot's FCM topic so no phone notification is shown.
- Edit mode to reorder bot buttons.
- «עמודים»
- Sign out of the Google account.

## Notifications

- FCM only, no in-app banner. Text preview is on, including on the lock screen (default / public visibility).
- Respect system Do Not Disturb.
- One grouped notification when several bots update; tapping a single-bot notification opens that bot; tapping the group opens the first bot that still has unread messages.
- Launcher badge shows a number.
- Subscribe to topic `bot_{botId}` for each non-muted bot after sign-in, and also write the device token under `users/{uid}/fcmTokens/{tokenId}`.

## Text direction

Chat blocks do not all follow the app's RTL chrome. `domain/TextDirection.kt` (`blockDirection`) picks a direction from the first strong character: Hebrew or Arabic is RTL, Latin is LTR. It skips leading emoji, digits, punctuation, markdown markers, and `http`/`https` URLs. Each paragraph line, heading, list item, quote line, and table cell is independent, so an English paragraph and a Hebrew line in the same message stay in their own directions. List markers sit on the start side of that item. Inline code and URLs are LTR isolates inside either direction. Rendering is in `ui/MessageView.kt` and `ui/TableView.kt`. The top bar, bot buttons, side menu, and routine titles stay RTL.

## Icon

Launcher art is the blue Grok-style character reading a book. Source image: `design/icon-source.jpg`. Adaptive background is the light color sampled from that image (`#C0D3E6`, `drawable/ic_launcher_background.xml`). The foreground (`drawable-*/ic_launcher_foreground.png`) is the character and book, scaled into the 66dp safe zone so circle masks do not clip it. Legacy `mipmap-*/ic_launcher.png` and `ic_launcher_round.png` cover mdpi through xxxhdpi. The monochrome layer is a head-and-book silhouette (`drawable-*/ic_launcher_monochrome.png`). A 512px Play-style icon is `store-icon-512.png`.

## Features added after the first version

- «משוך הכל» in the chat row pulls every unread, non-locally-deleted message still in Firestore (all bots, up to `MESSAGE_RETENTION_MS`) into the feed by lowering per-bot `clearedBefore` and `readCursors` (`domain/PullFeed.kt`). Locally deleted messages never return. «שחרר הודעות עתידיות» in the side menu (was «משוך הכל עכשיו») releases future `publish_at` parts only.
- «שמורים» in the side menu lists the `saved` collection, newest first. Long-press a message, then «שמור» in the selection menu (next to «העתק הכל») stores only the selected snippet (each link kept as `[text](url)`) plus `botId`, `botName`, `savedAt`, `publishedAt`, and `messageId`. A trash button deletes one saved item after «למחוק את השמור?».
- `video_url` renders a thumbnail and play button (`ui/VideoPreview.kt`) when it is not a direct file. YouTube ids are derived in `domain/Videos.kt`. Tap uses `ACTION_VIEW`.
- `videos` plus a `<!--VIDEO:n-->` line in `content` places that video in the text (`domain/VideoSegments.kt`). A direct file plays in-app after a tap (`ui/InlineVideo.kt`); other links keep `VideoPreview`. Unmarked videos follow the text. Drive files are not downloaded.
- `publish_at`, `group_id`, `part_index`, and `part_count` are read in `FirestoreRepository.toMessage`. Parts not yet due stay hidden until refresh. «שחרר הודעות עתידיות» releases, once, every message that already exists with a future `publish_at` (all bots, `AppSettings.pulledBefore` = press time) and toasts. A part created after that press follows its own `publish_at`. A part label `חלק i/n` is shown when `part_count` is greater than 1. FCM with a future `publish_at` does not post a notification.
- Font sizes in the side menu are בינוני, גדול, גדול מאוד, and ענק. A saved `small` choice maps to בינוני (`FontSizeId.fromId`).
- Inline color markers `{אדום}`/`{red}`, `{ירוק}`/`{green}`, `{כחול}`/`{blue}`, and `{ורוד}`/`{pink}` (closed with `{/…}`) color that span `#C62828`, `#2E7D32`, `#1565C0`, and `#AD1457`. They work inside table cells and together with bold or links. Unknown or unclosed markers stay as written.
- Long-press on an image or direct-file video in a message opens «שמור בשמורים»; media is downloaded to app-private `filesDir/saved_media/` and listed in «שמורים» with type `image`/`video` (text snippets unchanged). Deleting a saved row removes its local file.
- When every bot is read (no unread), the app clears all notifications and the launcher badge (`NotificationCenter.clearAllWhenFullyRead`).
- «כל ההודעות של בוט» loads that bot’s full DB history into the normal `ChatScreen` (chip «חזרה להודעות האחרונות» returns to the 24-hour view). While active, `messagesForBotFeed` uses `fullHistoryMessages` (no clear/local-delete/`publish_at` filters); deletes in that session hide via `databaseHistorySessionDeletedIds` only. The separate full-history screen was removed.
- Each message has a 48dp trash icon (מחק הודעה) at its end; it is the only way to delete a message, after the «מחיקת הודעה» confirm dialog. After deletion the feed scrolls to the start of the next message (previous when the last was deleted) and the saved anchor is reset to that message with offset 0; the reset runs only once the deletion is reflected in the list.
- «קריאה מאוחרת» (read later, 1.0.11): a clock icon at the start of each message header marks it for a temporary local queue, separate from «שמורים». The side-menu entry opens one combined feed of marked messages from all bots, without bot names or routine headers, with its own saved anchor. Deleting there (trash, unmarking, or «נקה הכל») removes only the entry; deleting a message from its bot feed also removes its read-later entry. Entries are full local snapshots in a separate DataStore (`data/ReadLaterStore.kt`, `domain/ReadLater.kt`) — never in `AppSettings`, which syncs to Firestore, and never in Firestore itself. Signing out clears the queue.
- Decorative heading lines (1.0.11): a `{קו}` / `{line}` marker on the line right after a heading draws a line under it — `{קו:עבה}` thick, `{קו:גל}` wave, `{קו:קשת}` arc, `{קו:גרדיאנט}` gradient, optional color (`{קו:כחול}`, `{קו:גל-ירוק}`; אדום/ירוק/כחול/צהוב/אפור or red/green/blue/yellow/gray; English `{line:wave}` etc.). No color means the theme accent. A marker not right after a heading stays plain text; `---` rules are unchanged. Parsing is regex-free in `domain/DecorativeLine.kt`.
- Extra blank lines between markdown blocks add spacing (12dp per blank line, cap 48dp); see `domain/MarkdownSpacing.kt`.
- Refresh (button or pull-to-refresh) and a tap on the message trash icon re-sync `LazyListState` to the current first visible item and offset, unlocking a stuck scroll without jumping when scrolling already works (`domain/FeedScroll.kt`).
- «לאמא» picks (1.0.14): a flat pill next to the thumbs (about 56dp to their right), shown only to Gal and only on `koreh` (קורא) messages, in the feed and in «קריאה מאוחרת» (not in «שמורים» snippets or the `extended_body` expansion). Each top-level bullet of a koreh digest is one article (`bullet_<n>`, `:::details` attached, bold source line is the section label) with its own thumbs + pill row replacing the source-section thumbs; bold-title/`:::details` items keep their row and gain the pill; a single-article message gets one pill by the whole-message thumbs. Picks live in Firestore `bb_mom_picks` (`gal_<messageId>_<itemKey>`, full article text/links/media/source, `status` `pending` → `sent` + `sent_at` by the delivery CLI); tapping a pending pick deletes it, a sent pick is selected but inactive («כבר נשלח»). Logic in `domain/MomPicks.kt`, pill in `ui/MomPickButton.kt`. Other users and other bots see no change.
- 👍👎 feedback (1.0.12, restyled 1.0.13): small flat monochrome outline thumbs (17dp in a 40dp target), muted gray when unselected and softly tinted when selected, in a row below each regular message (next to the trash icon) and below each digest item, aligned to the left (End in RTL). Ratings live in Firestore `bb_feedback` with id `${owner}_${messageId}_${itemKey}` and keep the full rated text after the 48-hour `messages` deletion. Tapping the selected thumb clears the rating.

## Build done when

- `bot-bekalut/` is a complete Android project that compiles with `./gradlew assembleDebug`.
- The CI workflow exists and is path-limited as specified.
- `AGENTS.md`, `SCHEMA.md`, `google-services.json`, `firestore.rules`, `firestore.indexes.json`, and the signing key are in the project.
- A PR is open against the repo default branch with this work and nothing unrelated.
