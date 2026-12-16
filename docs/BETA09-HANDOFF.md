# Sedir Beta 09 · engineering handoff

Build 1.1.0-beta09 (10) on beta08 commit 00cfc72. This branch is a device preview, not a public release. Review against main before merging. Do not overwrite concurrent changes or upload development-signed test packages to Releases.

## What shipped to the test device

- MainActivity.showWallpaper and Lazer.Scene now replace the background without hiding the canvas clock. The active name at bottom left is controlled by show_theme_name in Settings.
- Settings → Sedir Studio opens ThemeDropActivity. The sender page lives at home/src/main/assets/studio.html. It creates a format 1 vitrin ZIP locally with theme.json and an optional resized JPEG. Filename paths are constant. The photo only travels when the user sends the theme. Same name generates the same theme ID. On TV a replacement needs confirmation. New studio fields in ThemePack.Studio include x/y (0–100 within safe limits), size (76–184), ink, edge and shape. MainActivity.skStudio, skDock and linkStudio render the layout. Settings stays available. Existing theme ZIP import is in the disclosure at the bottom of the page.
- MediaActivity is reachable under Settings or from the home player. OK plays, holding OK saves a pick or removes a saved item. Named lists are local in home/video_lists_v1. Legacy MusicLists are read without deleting them. MiniPlayer uses the official YouTube iframe, no native JS bridge, and destroys the WebView on pause. Search and account controls hand off to YouTube TV. No account sync or arbitrary in-app search. No payments or proprietary login.
- Existing GPL notices and licence links remain. No coupling to other apps was added.

## Verified

Run Gradle with Java 17+ and the Android SDK. Use the existing signing setup in docs/RELEASE.md. Run :home:testDebugUnitTest :home:lintDebug :home:assembleRelease :home:bundleRelease. Result on Dec 16: 205 tests, 0 failures, 0 skipped, lint 0 errors and 157 warnings. VideoLibraryTest covers links, validation, duplicate handling, storage and removal.
- Android TV emulator, Turkish. Beta08 upgrade, Lazer wizard step 3 left/right photo preview and save, actual play, pause, local list creation, second item via long OK, cold relaunch, saved queue and Next. Playback exercised on first beta09 build. Reinstalled final build for Studio tests.
- Mobile Chromium at 390 px. Picked a JPEG, changed font, dock to left and square, deselected a shortcut, downloaded ZIP, checked CRC. Emulated Android TV QR decoded. GET 200 and POST 202 over emulator-local HTTP with that ZIP. Tested Cancel then Install and focused left dock. The browser and TV HTTP legs were tested separately. A physical phone-to-TV transfer remains to verify.
- Mi Box upgraded in place after checking signature and backing up the pre-update APK. Confirmed version and inspected Lazer with the user's photo selection, clock, date and subtle caption. No data clearing. No automated video playback on the physical TV.

## Continue here

1. Coordinate device ownership with the user and other agents. Never interrupt active playback. Verify QR with an actual phone, both success and timeout, inspect physical remote focus and all 4 edges with 1 and 8 keys. Verify all 19 existing themes on bright and dark photos, both locales and 720p. The current test covered the left edge. The Studio preview uses fallback fonts and placeholder app icons. It creates new themes and cannot yet reload settings for editing. Same-name replacement should show the exact name and thumbnail before confirmation. Add deletion, undo and storage limits. Consider separate short upload windows for Studio and legacy import.
2. Verify playback, ads, unavailable embeds, offline retry, long OK, sign-in handoff and search on YouTube TV. ACTION_SEARCH was not resolved on the test box, the fallback results URL resolved but may open the app without the query. Validate the eight curated links periodically. Add real search and save from results via approved YouTube Data API with quota controls. Never collect Google credentials or put API secrets in git. Official YouTube account login does not authenticate the iframe.
3. Resolve store blockers before distribution. Audit legacy Yt, MusicService, alarms and NewPipe extraction separately. Preserve local fallback alarms. Review permissions, local ADB tools, network transport, target SDK, Data safety, third party assets, GPL source availability, YouTube terms and Android TV quality. Do not charge for YouTube access. No Play release, payments, account registration or public site changes in this beta.
4. First revenue experiment should validate advanced personalisation and extra saved designs. Leave remote playback and one useful editable design free. Use Google Play test products, verified purchase restoration, revocation and refunds before a paid rollout. Keep private financial assumptions out of the public repository.

## Beta 10 addendum · 16 Dec

- Studio reopens the current design. ThemeDropActivity injects the active Studio theme's theme.json into studio.html (`const CURRENT`, `<` and U+2028/2029 escaped) and serves its first photo read-only at `<session path>/photo.jpg`. Built-in or non-Studio themes open an empty page as before.
- ThemePacks.peek reads theme.json and the first photo from the received ZIP without writing anything. The TV dialog shows thumbnail, exact name, and "New theme" vs "Update" by ID. Unreadable files end with the existing error toast.
- Verified: 210 unit tests (StudioEditTest added), lint 0 errors. Phone page at 390 px with an injected design: all fields, shortcuts and photo restored, Start over resets. Android TV emulator with a side-by-side `.qa` debug build: real session over nc, GET photo 200, injected JSON, first send "New theme", second send "Update", Cancel leaves the theme untouched. The `.qa` build was removed afterwards.
- Still open: physical phone QR transfer, edit/delete of non-current Studio themes, undo, storage limits.


## Beta11 addendum

- **TV editor:** `StudioEditor` (a FrameLayout over `MainActivity.root`) holds a working copy of theme.json. Each change re-parses it into a `ThemePack` and redraws the real home screen (`studioPreview`, at most every 80 ms). `ThemePacks.saveStudio` validates before it writes `theme.json` atomically. A non-Studio theme starts a new design `studio-tv-<time>` with a gradient background; photos still come from the phone.
- **Layout format:** `studio.clock`, `studio.date`, `studio.dock` and `studio.apps` hold design pixels (1920×1080). Older packs without them keep their beta09/beta10 layout; `StudioLayoutTest` covers this.
- **Fonts:** 64 entries in `assets/fonts/catalog.json`, all OFL (see THIRD_PARTY_NOTICES.md). Fonts with a Reserved Font Name are shipped unmodified; the others are subset to Latin and Latin Extended. Italiana, Orbitron, Share Tech Mono and Permanent Marker lack Turkish letters and are marked in both editors. ThemeDrop serves `/font/<id>.ttf` only for ids in the catalog.
- **ThemeDrop server:** handles up to six connections in parallel (phones preconnect sockets); one upload at a time, a second gets 409.
- **Open:** edit or delete non-current Studio themes, photo choice on the TV, undo inside the TV editor, a physical phone QR test with the new page.
