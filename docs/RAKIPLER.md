# Sedir Launcher: competitive teardown of Android TV / Google TV launchers

Research date: 21 Dec 2026. Read-only web research (no installs, no sign-ins).
Baseline device for Sedir: Xiaomi Mi Box S, 2 GB RAM, D-pad remote.

**Source caveats (read first)**
- Reddit is blocked for this research agent (both fetch and search), so Reddit opinion is only indirect: quoted in articles, or through the GitHub issue trackers, which hold much of the same user voice.
- Android Authority, XDA, APKMirror, AppBrain and APKPure often returned HTTP 403. Their search snippets were used where nothing else was available, and are marked as such.
- Play Store pages do not render for the fetcher. Install and rating figures come from AppGoblin (a Play mirror) and are snapshots.
- Some aggregator pages are wrong. SourceForge and one search summary call Projectivy "open source". It is not: AlternativeTo lists it as "Proprietary and Freemium", and its GitHub repo only holds the issue tracker and device configs.
- All quotes are under 15 words. Where a claim comes from my own background knowledge rather than a fetched source, it is marked **[bg]**.

---

## 0. One-screen summary

| | Projectivy | LeTa | FLauncher (+forks) | ATV Launcher Pro | Wolf | Google TV stock | Apple tvOS |
|---|---|---|---|---|---|---|---|
| Model | Freemium, proprietary | Freemium, proprietary | GPL, free | Paid one-time | Free, abandoned | Stock, ad-funded | Stock |
| Installs | 1.9M+ | 6.3K+ (Oct 2026 launch) | 607K+ (original) | 81K+ | n/a | default | default |
| Rating | 4.5★ / 3.3K | none yet | 4.22★ / 446 | 3.51★ / 1.2K | n/a | — | — |
| Last update | Nov–Dec 2026 (v4.74) | Nov–Dec 2026 (v1.9.x) | Apr 2023 (original) | Nov 2026 (v0.1.4x) | stopped | continuous | continuous |
| Premium | ~$7–7.50 one-time | one-time Pro, regional price | — | €3.19 / ~$2.99 | — | — | — |
| Home-button method | Accessibility + optional ADB | Accessibility (opt-in) + overlay/FGS | ADB disable stock / Key Mapper; LTv fork adds Accessibility | "Home Button Redirect" (Accessibility, opt-in) | Launcher Manager (sideload) | native | native |
| Watch Next / channels | Yes (READ_TV_LISTINGS), patchy on Google TV | Yes (READ_TV_LISTINGS) + Plex/Jellyfin/Emby/Kodi/M3U | No (fork LTv has Watch Next) | Yes, repeatable rows | No | Full, privileged | Top Shelf |

**Position in one line each**
- Projectivy: the market leader. It wins on speed of setup, ad-free cleanliness and power-user TV tools, and loses on device-specific home-button fragility, wallpaper bugs and idle CPU.
- LeTa: the new maximalist (Turkish-made, judging by its KVKK references and its Pişti/Batak/Mangala games). Its scope is huge: 74 styles, 37 games, art frames, phone pairing. It is unproven: no ratings, about two months old.
- FLauncher: the open-source minimalist. The original has been unmaintained since 2023, and the ecosystem now lives in forks (LTvLauncher and others).
- ATV Launcher Pro: the layout-editor tinkerer's tool. Cheap, deep and fiddly, with mixed ratings.
- Wolf: dead. It is a Fire TV-era fork of ATV.

---

## 1. Projectivy Launcher (com.spocky.projengmenu), the most important rival

### 1.1 Core concept
An ad-free home screen that started as a Xiaomi projector companion ("projengmenu" = projector engineering menu) and grew into the default "de-Google-TV" recommendation in mainstream tech press. It is a clean app-row/category home with deep TV-hardware tooling: inputs, display calibration, idle/power, and engineering menus.

### 1.2 What users and reviewers praise most
1. **No ads, clean home.** The main reason people install it. Notebookcheck: "strip away pretty much everything you don't want". https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html
2. **User decides what is front and center.** Android Authority: it "gets out of the way". https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/
3. **Predictable positions and muscle memory.** Apps stay where you put them, so you can navigate without looking (Android Authority, same article).
4. **Free tier covers daily use.** "The free version covers everything the author uses daily" (Android Authority). Notebookcheck agrees the free tier is enough for removing ads.
5. **HDMI/input shortcuts.** One click to a set-top box or PS5 input, plus auto-start into a chosen input or app. https://alternativeto.net/software/projectivy-launcher/about
6. **System settings and launcher settings in one place**, plus quick access to TV settings (Android Authority).
7. **Delightful first run.** Theater curtains open onto setup: "delightfully dramatic" (Android Authority).
8. **Wallpapers.** Reddit r/EarthPorn photos by default, animated GIF/video wallpapers, blur/colour, adaptive colours and plugin support. https://github.com/spocky/miproja1 , Notebookcheck.
9. **Power tools.** Parental controls, idle detection with standby or shutdown, display calibration patterns, display profiles, engineering-menu access, and root options (4K UI, freezing stock apps, input-lag reduction). AlternativeTo, GitHub README.
10. **Backup and restore across devices** of the configuration. Gadget Hacks: https://android.gadgethacks.com/how-to/best-google-tv-launcher-replacement-projectivy-setup-guide/
11. **Feels faster than stock.** This is reviewer impression; measurements partly disagree (see 1.5). Gadget Hacks says navigation is "noticeably faster", based on impressions, not benchmarks.

### 1.3 Top complaints, bugs and missing features
Primary evidence is the public tracker https://github.com/spocky/miproja1/issues : **320 open of about 727 total** issues, about 2.6k stars.

1. **The Home override breaks after Google TV or firmware updates.** Issue #155 (Sep 2024, Hisense, Google TV 1.0.66): HOME opened stock again. Android settings showed the accessibility service ON while it was not running, and it switched off after a power cycle. The only fix was uninstalling Google TV updates. https://github.com/spocky/miproja1/issues/155 . Press coverage: Android Authority "google-tv-update-blocks-projectivy-override" and Gadget Hacks.
2. **The launcher doesn't auto-start at boot on TCL Android 14.** Issue #415 is open, has 22 comments and no maintainer reply. TCL's `TclAppBoot` / `AppBootPolicy` whitelist and the `AUTO_START` app-op reset at boot. Workarounds need ADB `appops`/`deviceidle whitelist`. Disabling launcherx and Setup Wraith forced one user into a factory reset. https://github.com/spocky/miproja1/issues/415
3. **The accessibility service conflicts with other apps.** Remote navigation was restored only by turning accessibility off (#722). The toggle turns itself off (#718). Spectrum TV loses audio while the service is on (#711). Netflix/YouTube buttons are blocked on Philips Android 14 and Google TV Streamer (#730, #732). One short volume press changes 5–6 steps, a regression in 4.74 (#729). Physical Home intermittently fails on Sony 2018 and Philips (#736, #723).
4. **Wallpaper is the most-commented bug area.** Black Reddit wallpaper (#311, 40 comments), video wallpaper black screen (#549), the folder picker isn't supported on many TV devices (#69, 32 comments), the wrong file-picker code (#165), folder selection broke in 4.71 (#565), wallpapers not resized (#735), video wallpaper stuck on the old file (#734, #713), and the stock wallpaper is briefly shown (#493).
5. **Video wallpaper hurts AV.** Brief HDMI-ARC audio dropout when returning home with a video wallpaper (#727).
6. **The splash/logo flashes on Home.** Issue #24 has been open since 2023. The developer says it shows only when the app was killed and cold-loaded, not when restored, so this is effectively a low-RAM process-kill symptom. https://github.com/spocky/miproja1/issues/24
7. **Continue Watching on Google TV is unreliable.** Issue #98 (open Apr 2024 to Aug 2025): rows are empty or lose icons. Plex Watch Next shows blank icons (#302). The developer says Google TV uses "closed-source channel behavior". https://github.com/spocky/miproja1/issues/98
8. **Buying Premium is painful.** The Android Authority reviewer couldn't complete payment on four TVs, "months later" still unresolved. Requests for PayPal/Ko-fi/non-Play purchase are the largest upvoted cluster (#374, #573, #480, #517). Premium disappears with more than one Google account (#341). Users ask for a Family Sharing key app (#422).
9. **Missing layout features.** Widgets (#264, #102), folders (#102), a dock (#368), per-category margins (#402), weather in the status bar (#170), and remote key mapping (#286).
10. **Focus rendering glitches.** The focused card glow is clipped at row edges (#728), and cards are clipped at the bottom with effect "None" (#712). The Glow effect can't be selected on Fire Stick (#88).
11. **Idle detection is wrong during playback.** "Don't enter idle mode during playback" fails on Shield (#642), and idle detection misfires while an app is active (#213).
12. **Bus-factor anxiety.** Users ask for source-code escrow "for when Projectivy is EoL" (#577). It is a single developer.
13. **Setup crash on Mi Box 4S (#715).** This is directly relevant to Sedir's Mi Box baseline.

### 1.4 How Projectivy handles the key areas

| Area | Behaviour |
|---|---|
| Becoming default on Google TV | Two paths. (a) Play Store path: grant Accessibility, enable "Home Button Override" and "Boot on Power". The service intercepts HOME; Google TV stays installed. (b) ADB path: `pm disable-user --user 0 com.google.android.apps.tv.launcherx` and `com.google.android.tungsten.setupwraith` (older Android TV: `com.google.android.tvlauncher`). ADB is more durable but harder to undo. Gadget Hacks, Notebookcheck. |
| First-run | Theater-curtain welcome, then setup. Continue Watching asks for a permission whose settings screen is confusing (#98). |
| Rows/channels | Categories of apps (row or grid), custom rows, and an "Edit channels" list. Continue Watching uses TV listings; asking for notification access also helps (forum reports). |
| Wallpaper | Static/Reddit/own image or video, GIF, blur, adaptive colour, and plugins (random wallpaper plugin catalogue, #686). Custom wallpaper is Premium. |
| Focus animation | Several "card effects" (Glow, None, etc.); edge-clipping bugs exist. |
| Low-end performance | Reviewers *feel* it is faster. Measured on a TCL 98C7K it is not (see 1.5). Cold-start splash on low RAM (#24). |
| Settings depth | Very deep: icon size, grid, spacing, fonts (4.71), themes (4.71, Premium), display profiles, calibration, idle, root tools. |
| Backup | Auto backup, export/restore across devices. Custom icons don't survive restore (#332), and exports are 0-byte on Android 6 (#737). |
| Parental controls | Yes. PIN-protects HDMI inputs or apps during set times. Free tier allows 1 protected app; unlimited is Premium. |
| Monetization | Free plus one-time Premium of about $7 (AA) / $7.50 (Notebookcheck). Premium unlocks custom wallpaper, unlimited parental-controlled apps, unlimited display profiles, themes (4.71) and more fonts. |

### 1.5 Measured data
- **AppGoblin:** 1.9M+ installs, 4.5★ from 3.3K ratings, first released 6 Aug 2020, store updated 22 Nov 2026, IAP only. https://appgoblin.info/apps/com.spocky.projengmenu
- **Version:** 4.74 is the latest on APKMirror. Snippets give conflicting upload dates (Jun 2026 and Dec 2026). The volume regression in #729 confirms 4.74 is current. The cadence is roughly monthly-to-quarterly point releases (4.66 → 4.74 over about 18 months).
- **HWBusters benchmark, Projectivy 4.72 vs Google TV Home, TCL 98C7K:** https://hwbusters.com/software/ai-tv-debloating-tcl-98c7k-benchmarks/5/
  - Idle CPU median: **Google 3.76% vs Projectivy 20.47%**. With wallpaper off: 3.77% vs 17.03%.
  - RAM: available RAM about the same (880.0 vs 880.7 MiB). Launcher PSS is about 78–82 MiB for both.
  - Frame time p95: **Google 20.0 ms vs Projectivy 24.0 ms**. Jank is about the same (1.14% vs 1.18%).
  - App launch from launcher: Projectivy 4–5% slower (YouTube 442 vs 467 ms).
  - `set-home-activity` "reported success" but HOME still opened Google TV on this TCL.
  - **Takeaway:** the "feels faster" claim comes from removing ads and autoplay, not from the launcher being efficient. An efficient launcher can beat both.

---

## 2. LeTa Launcher (com.leta.launcher), the newest and most ambitious rival

### 2.1 Core concept
"You've got the remote." A home screen as a *place*: 74 home-screen styles (143–147 "scenarios" depending on version), 37 motion "worlds", 13 Living Scenes, 37 games that run *as* the home screen (Backgammon, Pişti, Batak, XOX, Mangala…), a Painting Atelier, an Icon Atelier, living weather, and media-server shelves. The tagline is "0 ads · 0 accounts · 0 trackers". Android 8.0+, 19 languages. https://letalauncher.com/

### 2.2 Praised points
There are **no independent user reviews yet**: 0 Play ratings on AppGoblin, an Android Central thread with only the developer's post, and r/LeTaLauncher couldn't be read. These are its *claimed* differentiators, which are what reviewers will judge:
1. **Variety and charm.** 74 styles, time-of-day icons, and a Time Machine home (1960s–2000s). https://letalauncher.com/
2. **Games on the home screen** that phones join from a browser, with no app install. The Turkish/regional card games are a local-market hook.
3. **Phone as companion.** QR-code photo upload, a phone editor for Dock and settings, and TV transfer. A one-time code expires in 5 minutes. https://letalauncher.com/gizlilik
4. **Content shelves.** "Continue watching", "Up next" and "Featured" from TV apps *and* Jellyfin, Emby, Plex, Kodi, M3U+XMLTV and Trakt. This works around Watch Next gaps by going straight to media servers.
5. **Family controls.** PIN, profiles, app and input locks, Guest and Restricted modes, and **Kids' time** (hand over the TV for N minutes; a PIN extends it, Pro). https://appgoblin.info/apps/com.leta.launcher
6. **Privacy posture.** No analytics/ads/attribution SDKs, no Android ID or ad ID, crash logs stay on device, and diagnostics are exported only by the user as a file or QR. https://letalauncher.com/gizlilik
7. **Transparent optional permissions.** The Home helper is off until the user accepts an explanation. It only learns the foreground screen, passes other keys back unrecorded and logs locally.
8. **Generous free tier and fair Pro.** A one-time purchase, no subscription, with **5 minutes a day of Pro trial**.
9. **Wallpaper ecosystem.** LeTa rooms, Aerial views, Pexels via proxy, own photos/albums/videos, wallpaper of the day, auto-softening of very bright images, and "pause when idle" for moving wallpapers.
10. **"Hidden channels".** Sixteen utility shortcuts: backup, moving to a new TV, Safe Mode, picture tests and accessibility tools.

### 2.3 Likely complaints and risks (inferred; no user data yet)
1. **Unknown performance.** 74 animated scenes, motion worlds, video wallpapers and games are expensive on a 2 GB Mi Box. Projectivy's idle CPU problem (17–20%) is the cautionary tale.
2. **Feature sprawl and discoverability.** 147 scenarios plus 16 hidden channels plus ateliers may overwhelm users who only want "apps + continue watching".
3. **Paywall ratio.** The free tier is the Default home only; 147 other scenarios are Pro. That risks "bait" reviews.
4. **Unencrypted phone pairing.** Local HTTP, which the policy itself admits.
5. **A wide set of third-party network endpoints.** MET Norway, Pexels, currency/crypto/gold/sports APIs. The more APIs, the more breakage surface.
6. **The Accessibility Home helper** inherits every Projectivy problem in 1.3 (resets, button conflicts).
7. **A brand-new single developer.** No track record, about two months on the store.
8. **The AI-generated marketing** (room illustration, film narration, disclosed on the site) may draw scepticism.
9. **No mention of low-end tuning** or of a "lite" mode on the site.
10. **Inconsistent numbers** across listings (106/124/143/147 scenarios; 33/37 games) look unpolished.

### 2.4 Key areas
| Area | Behaviour |
|---|---|
| Default on Google TV | Optional "Home redirect" (since 1.8.0). It uses AccessibilityService **plus** `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE(_SPECIAL_USE)` and `RECEIVE_BOOT_COMPLETED`, so it can start its activity from the background. It also catches TV keys to find the first channel a TV key opens. |
| First-run | Not documented publicly. |
| Rows/channels | `READ_TV_LISTINGS` for Continue-watching, preview and channel programmes; card images fetched over HTTPS and cached with a size limit. Media-server shelves. Notification-access "Now playing" from MediaSessions. |
| Wallpaper | See 2.2 #9. Phone QR upload sidesteps the "no file picker on TV" problem that plagues Projectivy and FLauncher. |
| Focus | "Focus effects" and "remote-control behavior" are customizable (Android Central post). |
| Low-end | No claims. |
| Settings depth | Very deep (ateliers, dock surface/shape/plate/icon size with live preview). |
| Backup | Free: backup and "moving to new TV". |
| Parental | Strongest in the field on paper (Kids' time, Guest, Restricted, input locks). |
| Monetization | Free plus one-time Pro, price varies by country, 5-minute daily trial. AppGoblin estimates under $10K/month. |

### 2.5 Measured data
- Released **22 Oct 2026**, updated 26 Nov 2026, **6.3K+ installs, 0 ratings** (AppGoblin). AppBrain showed **1K+ installs** in Nov 2026. https://appgoblin.info/apps/com.leta.launcher
- Version line 1.9.x. Privacy policy v1.9.0 is dated 17 Dec 2026, so the cadence is fast (1.6 → 1.9 in about two months).
- Channels: Play, letalauncher.com, a YouTube channel, r/LeTaLauncher, and an Android Central thread (7 Nov 2026). https://forums.androidcentral.com/threads/app-leta-launcher-for-android-tv-google-tv-74-home-screen-styles-games-more.1091296/

---

## 3. FLauncher (me.efesser.flauncher) and its open-source forks

### 3.1 Core concept
A Flutter-based, open-source, minimal launcher: categories as rows or grids, manual reorder, wallpaper, a clock, app info/uninstall, and sideloaded (non-TV) apps. https://www.xda-developers.com/flauncher-android-tv/ , https://gitlab.com/flauncher/flauncher

### 3.2 Praised points
1. Truly ad-free and open source (GPL); a trust anchor for privacy-minded users.
2. Simplicity. Community launcher list: "It's not perfect, but... the best so far." https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05
3. Shows sideloaded phone apps that stock TV launchers hide.
4. Row/grid per category.
5. Lightweight concept and fast to learn.
6. Navigation sound feedback (osrosal fork).
7. Easy to fork: LTvLauncher, aLauncher, Arc Launcher, nejcfurh/tv-launcher, Plume and others build on it.
8. LTvLauncher fork adds Watch Next "Continue Watching", weather, notifications overlay, an OLED screensaver, HDMI switching, a **Home Button Fix (Google TV)** and timestamped backups, with no analytics. https://github.com/LeanBitLab/LtvLauncher (536 stars)

### 3.3 Complaints and bugs (osrosal fork tracker, 32 open issues) https://github.com/osrosal/flauncher/issues
1. **The original is abandoned.** Last release April 2023, and AlternativeTo marks it discontinued. https://alternativeto.net/software/flauncher--android-tv/about/
2. "Early development stage and may be unstable" (the developer's own description).
3. **Disabling the stock launcher breaks Google TV features.** The YouTube remote button dies (README known issue) and **Cast stopped working** (#48).
4. Black screen after returning from sleep on Philips (#43).
5. Layout instability: the apps row moves (#36), icons shift when an app is hidden (#42), and manual organisation is buggy (#46).
6. High CPU usage (#22) and stuck on loading (#31).
7. Input switching broken (#55).
8. Inconsistent focus in settings (#39); the first app isn't selected on start (#51).
9. No channels (#49), no daily/online wallpaper (#47, #20), and wallpaper needs a file explorer installed.
10. Can't change the default launcher from inside the app (#28); requests for F-Droid (#17).

### 3.4 Key areas
- **Default:** no in-app override in the original. Users disable the stock launcher via ADB or remap with Button Mapper/Key Mapper. Forks add Accessibility.
- **Wallpaper:** the app implements its own wallpaper because `WallpaperManager` isn't available on many TV devices.
- **Channels:** none in the original; LTvLauncher adds Watch Next.
- **Backup/parental/monetization:** none in the original; free.

### 3.5 Data
607K+ installs, 4.22★ from 446 ratings, released 10 Jun 2021, last update 21 Apr 2023 (AppGoblin). https://appgoblin.info/apps/me.efesser.flauncher . osrosal fork: 323 stars, 32 open issues.

---

## 4. ATV Launcher / ATV Launcher Pro (ca.dstudio.atvlauncher.*)

### 4.1 Core concept
A "build your own home screen" toolkit: a layout editor, row styles, tiles, widgets, folders and inputs. It is the tinkerer's choice.

### 4.2 Praised points
1. **Live layout editor (v0.1.40).** Insert sections (apps, folders, inputs, widgets, Watch Next, Recommended) between rows. The Menu key on a row moves, hides, restyles or deletes it, previewed live. https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/
2. 12–16 row styles (dock, posters, hero banner, carousel, vertical grid) and 7 tile layouts, with per-row background, border, spacing, radius and tile size.
3. Seven focus effects.
4. **Repeatable** Watch Next and Recommended rows.
5. Android widgets on the TV home (Digital Clock, resizable, third-party).
6. Folders, password protection, hidden apps, custom icons and titles.
7. Backup and restore.
7a. Video/image wallpapers and icon packs.
8. Cheap one-time licence (€3.19 IT; about $2.99), about 5 MB, no IAP, no ads in Pro.
9. "Responsive on older hardware" (developer claim, AppGoblin).
10. Opt-in **Home Button Redirect** via Accessibility, "off by default", with no data collected. https://appgoblin.info/apps/ca.dstudio.atvlauncher.pro

### 4.3 Complaints
1. **Mixed ratings:** 3.51★ / 1.2K (AppGoblin) and 3.2★ (Grand Screen). That is the lowest of the active players.
2. Widgets fail on about 10% of devices, mainly Chinese boxes with custom frameworks. Tuttoandroid advises trying the free version first.
3. Setup takes time to get right; customisation depth becomes complexity. https://grand-screen.com/apps/atv-launcher-pro/
4. Confusing free/Pro split: the free listing appears stale (AppGoblin shows a 2018 update), and there are ads in the free version.
5. History of stagnation: in 2021 it was "last updated 3 years ago". https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926
6. The Accessibility redirect has the same fragility as Projectivy's.
7. Watch Next completeness on Google TV is subject to the same platform limits (section 9).

### 4.4 Data
Pro: 81K+ installs, 3.51★ / 1.2K, updated 24 Nov 2026, paid (AppGoblin). Updates in 2026: v0.1.40 (layout editor, Android 16 support, VPN indicator) and v0.1.41. There is still a 0.1.x version scheme after years.

---

## 5. Wolf Launcher

- **Concept:** a Fire TV-era repost/fork of ATV Launcher: a simple, fast app grid with categories, icon-size control, banner/vertical/horizontal display modes and custom backgrounds.
- **Praise:** "I love it" for categories and icon sizing (Channels community, 2021). It removes sponsored content and shows sideloaded apps.
- **Complaints:** a crash; widgets need USB debugging and "just take up space"; sideload-only distribution through YouTube or Downloader links.
- **Status:** "no longer being updated", and some features no longer work on updated Fire TV and Google TV. Deleting it can cause "complete loss of the user interface" (needs Launcher Manager). https://troypoint.com/wolf-launcher/
- **Default method:** Launcher Manager (sideloaded helper) or Launch on Boot (Fire OS 6 and below only). Amazon now blocks third-party launchers on newer Fire OS.
- **Lesson for Sedir:** sideload-only distribution plus helper-app dependency plus abandonment equals a dead product. Wolf's audience moved to Projectivy.

---

## 6. Reference: stock Google TV home

**Strengths to match**
- Aggregated Continue Watching across services through privileged access (system launcher holds `ACCESS_ALL_EPG_DATA` / `ACCESS_WATCHED_PROGRAMS`, which are signature|privileged). https://github.com/paulbennet/AndroidTVLauncher/issues/1
- Native HOME ownership; Assistant/Gemini, Cast, the YouTube/Netflix buttons and Quick Settings all work.
- Profiles and Kids profiles, ambient mode, and search across apps **[bg]**. PureWow and Six Colors like its favourites row and "really quite pleasant" layout. https://www.tomsguide.com/tvs/google-tv-streamer-vs-apple-tv-4k-which-streaming-device-wins
- Idle CPU about 3.8% and p95 frame time 20 ms on TCL (HWBusters). Efficient when ads aren't animating.

**Weaknesses = Sedir's opportunity**
- Ads everywhere: sponsored full-screen banners, autoplay previews "with full audio", and it "treats you like an ad impression". https://www.androidauthority.com/ditching-google-tv-for-apple-tv-best-decision-why-3673444/
- Sluggish on 2 GB devices; remote inputs "register long after you have pushed". RAM is a known bottleneck on Chromecast HD and 2 GB boxes; Google admits it and keeps patching. https://www.androidcentral.com/streaming-tv/google-tv-new-storage-and-performance-updates
- Your paid apps are "a secondary afterthought" below promoted content.
- Unannounced behaviour changes: the Nov 2026 change where Home lands on the top nav bar instead of favourites (Shield, XGIMI, JBL). https://www.androidauthority.com/android-tv-home-button-navigation-change-3731451/ ; the Sep 2025 nav redesign (Fire TV-like left menu, Library removed). https://www.aftvnews.com/?p=45366

## 7. Reference: Apple tvOS

- **Content-first Top Shelf:** the focused app's content fills the top of the screen, and Apple favours dynamic over static content. https://developer.apple.com/design/human-interface-guidelines/top-shelf
- **Focus as the primary affordance:** scale, lift and **parallax of layered images** instead of rings or outlines. The purpose is to connect with "people sitting on the couch—10 feet from the screen". tvOS HIG.
- **Perceived instant response:** "Navigating the menus feels instantaneous"; "never drops a single frame" (Android Authority switcher piece).
- **No ads, private, simple:** "system navigation that your grandma could figure out".
- **Aerial screensavers** and a calm visual identity **[bg]**.
- **Lesson:** tvOS feels premium mainly because of three things: frame-perfect focus motion, restraint (no ads, few elements), and content imagery at the top. Feature count has little to do with it.

---

## 8. Synthesis A: 15 things Sedir must do flawlessly to beat all of these (ranked)

1. **Own the Home button reliably, every time, on every boot.** It must survive reboots, firmware updates and Google TV app updates. This includes a self-check that detects a "service shows ON but isn't running" state (Projectivy #155) and guides a one-tap re-arm. This is the #1 failure across Projectivy, ATV and LeTa.
2. **Zero collateral damage from the Home helper.** Volume, Netflix/YouTube/brand keys, Live TV/inputs, audio in other apps, Cast and Assistant must behave exactly as stock. Consume only HOME (and on Xiaomi also `KEYCODE_ALL_APPS`); return every other key untouched; never disable launcherx by default. Projectivy issues #711/#722/#729/#730/#732 and FLauncher #48 are the anti-checklist.
3. **Instant, never-cold Home on 2 GB RAM.** No splash or logo on Home (Projectivy #24). Stay small enough not to be low-memory-killed; restore state instantly; target warm-Home under 150 ms on Mi Box S. Use a trimmed-memory strategy: drop bitmaps on `onTrimMemory`, keep the process alive.
4. **Near-stock idle cost.** Idle CPU of about 4% or less with a static wallpaper, about 0% work when the TV is playing elsewhere, and no polling. Projectivy measured 17–20%. Make this a published, CI-tested number.
5. **Frame-perfect focus motion.** p95 frame time of 16.7 ms or less during D-pad scroll on Mi Box S (stock measured 20 ms and Projectivy 24 ms on a faster TCL). There must be no clipping of focus glow at row edges or bottoms (Projectivy #712/#728). Focus has to be the primary affordance, as on tvOS.
6. **Predictable layout and muscle memory.** Apps never move unless the user moves them; hiding an app doesn't shift others (FLauncher #42/#36); focus restores to the last-used tile when returning Home.
7. **Continue Watching that actually fills.** Use `READ_TV_LISTINGS` with a clear one-screen permission explanation (Projectivy #98 users got lost). Add a MediaSession/notification-listener "Now playing" fallback, the launcher's own Recent history, and optional Jellyfin/Plex/Kodi sources. Show graceful empty states, never an empty, broken row.
8. **Hardware-decoder and audio hygiene.** Any home preview or video wallpaper must release the decoder and audio focus the instant another app starts, and never cause HDMI-ARC dropouts (Projectivy #727). Sedir has already fixed one HW-decoder/CMA hold on Mi Box (eb92b20); keep a regression test.
9. **A wallpaper pipeline that never shows black.** Draw it in-app (don't rely on `WallpaperManager`), pre-scale to screen size, cache, and fall back to a bundled image. Swapping a video or file must take effect immediately (Projectivy #311/#549/#734/#735). Offer phone-QR upload instead of TV file pickers (#69/#165).
10. **A two-minute first run that ends with Home working.** Detect the device class (Google TV / Android TV 9 / Xiaomi / TCL / Hisense / Philips), then explain and grant Accessibility, set autostart, optionally grant TV listings, and run a "press Home now" live test with a green check. Never ask for ADB in the default path.
11. **Always-safe exit.** A visible "restore stock home" control, and a guaranteed path so that if Sedir crashes or is uninstalled, HOME still goes somewhere. Never leave a TV without a home (Wolf, Hisense dead-key cases).
12. **Inputs and TV-hardware basics done right.** HDMI/inputs tiles that switch reliably (FLauncher #55, Projectivy #721/#731), Live TV handoff, and idle/sleep that respects playback (Projectivy #642/#213). On Philips, never interfere with picture settings.
13. **Backup, restore and moving devices that restore everything,** including custom icons, wallpaper and hidden apps (Projectivy #332). Export as a file or QR to a phone; no account required.
14. **Parental and kid basics without paywall theatre.** PIN on settings and apps or inputs, a kids timer, and a guest mode. LeTa has set the bar here.
15. **Transparent, honest privacy and updates.** No analytics/ads SDKs, permissions explained in-app, a public changelog, fast fixes after Google TV updates, and an open GPL codebase. That last point is a structural advantage over Projectivy and LeTa, both closed and single-developer (Projectivy #577 asks for source escrow).

## 9. Synthesis B: pain points nobody solves well (opportunities)

1. **Home ownership that heals itself.** Everyone ships an Accessibility toggle and hopes for the best. Nobody ships a watchdog that detects a lost override after boot or update, re-arms when possible, and tells the user in plain words when it can't. Whoever owns this gets the reviews.
2. **Measured efficiency as a feature.** No competitor publishes idle CPU, RAM or frame-time numbers. Sedir can publish a "Mi Box S benchmark" against stock, Projectivy and LeTa (and win, given Projectivy's 17–20% idle CPU).
3. **Low-RAM-first engineering.** The 2 GB fleet (Chromecast HD, Mi Box S, onn 4K, cheap TCL/Hisense) is the largest and least-served segment. The splash-on-Home symptom shows even the leader gets killed.
4. **Reliable Continue Watching on Google TV.** Google's proprietary pipeline means third-party rows are patchy. A hybrid (TV listings, MediaSession now-playing, own launch history, and optional Jellyfin/Plex/Kodi/Trakt) presented as one honest row is still unsolved for the mainstream (LeTa tries via media servers).
5. **Wallpaper and file input without a TV file picker.** Phone-QR upload exists only in LeTa. Everyone else forces file explorers.
6. **Key-handling fidelity.** Remote-specific buttons (YouTube, Netflix, Free TV, Prime, input, Live TV) break under every override method. A per-device key compatibility table, tested and published, is an open niche.
7. **Purchase friction.** Projectivy's most-upvoted cluster is "let me pay outside Play" or "Premium vanished". A GPL app avoids this entirely: free, with optional donation outside Play, or a Play donation without locking features.
8. **Vendor boot blockers (TCL AppBootPolicy, Xiaomi autostart, Hisense accessibility reset).** These are known but solved by nobody in-app. A guided, device-specific fix screen (with ADB-over-Wi-Fi from a phone as an advanced option) would be first-of-kind.
9. **Calm by default.** LeTa goes maximal and Projectivy goes utilitarian. There is room for a "tvOS-calm" home: content-first top area, restraint, perfect motion, no gimmicks, with the extras opt-in.
10. **Trust and continuity.** Single-developer closed apps worry users (#577). An open governance and repo story is marketable.
11. **Localized excellence.** LeTa targets Turkish users with regional games; Sedir can match it with first-class Turkish UX (copy, voice search, TRT/Turkish streaming app awareness, Turkish date/time), without the clutter.
12. **Accessibility for actual accessibility.** Ironically no launcher talks about TalkBack, contrast or large-text support. A real accessibility pass is a differentiator.

## 10. Synthesis C: Google TV / Android 12+ technical hurdles and how competitors work around them

| # | Hurdle | Detail | Competitor workarounds | Recommendation for Sedir |
|---|---|---|---|---|
| 1 | **HOME is bound to the stock launcher** | On Google TV (`com.google.android.apps.tv.launcherx`) and many OEM Android TV 9+ builds, the "choose home app" dialog never fires. `cmd package set-home-activity` may report success but HOME still opens stock (HWBusters on TCL). On Sony it worked with set-home-activity plus Accessibility; on Hisense Android TV 10 HOME did nothing once stock was removed. https://mustafa.net/2026/11/01/replace-google-tv-launcher-without-root/ | (a) AccessibilityService intercepting HOME (Projectivy, ATV "Home Button Redirect", LeTa, LTvLauncher "Home Button Fix"); (b) ADB `pm disable-user` launcherx + setupwraith (Projectivy/FLauncher/LTv docs); (c) Launcher Manager (sideload, Wolf/AT4K); (d) Button Mapper / Key Mapper / tvQuickActions. | Declare HOME + LEANBACK_LAUNCHER categories. Primary path: an opt-in AccessibilityService that consumes only HOME (and `KEYCODE_ALL_APPS` on Xiaomi). Secondary: set-home-activity via a guided ADB helper. Never disable launcherx by default; document the risks. |
| 2 | **Accessibility service silently disabled** | Resets after reboot (Hisense), shows ON but isn't running after Google TV update (#155), turned off after a while (TCL). | Users toggle it twice; rollback Google TV updates; reinstall. | Self-test at boot and on Home press; detect "enabled-but-not-bound"; prompt with a deep link to the service settings; log locally. |
| 3 | **Background Activity Launch (BAL) restrictions (Android 10+, tightened 14/15)** | Starting an activity from the background is blocked unless an exception applies: visible window, `SYSTEM_ALERT_WINDOW` granted, the launcher being the device launcher, and others. PendingIntent senders must opt in from Android 14 (targetSdk 34), creators from 15. https://developer.android.com/guide/components/activities/background-starts | LeTa pairs Accessibility with `SYSTEM_ALERT_WINDOW`, a special-use foreground service and `RECEIVE_BOOT_COMPLETED` for its redirect. | Start Home from inside the AccessibilityService context; request SYSTEM_ALERT_WINDOW as a fallback where the OEM allows it; use `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` on PendingIntents; enable StrictMode `detectBlockedBackgroundActivityLaunch` in debug builds. |
| 4 | **OEM boot/autostart gates** | TCL `TclAppBoot`/AppBootPolicy whitelist and the `AUTO_START`/`APP_AUTO_START` app-op reset at boot (#415). Xiaomi has similar autostart controls **[bg]**. | ADB `cmd appops set <pkg> AUTO_START allow`, `dumpsys deviceidle whitelist +pkg`, Safety Guard UI, Launcher Manager. | Device-specific guide screen; a battery-optimisation exemption request; an ADB helper script on the website; a boot receiver plus first-Home-press recovery. |
| 5 | **Watch Next / channels access** | Writing your own needs `WRITE_EPG_DATA`. Reading other apps' rows needs `READ_TV_LISTINGS` (runtime). `READ_EPG_DATA` is deprecated and returns only own rows. `ACCESS_ALL_EPG_DATA`/`ACCESS_WATCHED_PROGRAMS` are signature/privileged; WHERE clauses throw SecurityException on some builds, so filter in code. Google TV's own continue-watching is "closed-source channel behavior" (Projectivy dev). On Fire OS, standard access is blocked. https://developer.android.com/training/tv/discovery/recommendations-channel , https://github.com/spocky/miproja1/issues/98 | Projectivy and LeTa request READ_TV_LISTINGS; Projectivy also uses notification access; LeTa adds media-server sources; others fall back to a "Recent" row. | Request READ_TV_LISTINGS just in time with an explanation; query without selection and filter in code; cache images with unique URIs; add MediaSession "Now playing" via NotificationListenerService; hide empty rows. |
| 6 | **Program image caching and staleness** | Images are cached by URI; updated art with the same URI never refreshes (Android docs). Plex rows show blank icons (Projectivy #302). | Version fixes per app. | Your own LRU disk cache with size cap, placeholder art and title fallback. |
| 7 | **Wallpaper APIs** | `WallpaperManager` is missing or unusable on many TV devices (FLauncher docs). No system file picker on many TVs (Projectivy #69). | Self-drawn wallpaper; requiring a file manager; LeTa's QR phone upload. | Self-drawn, pre-scaled, GPU-cheap; phone upload over local network with a one-time code (preferably HTTPS or at least token-protected). |
| 8 | **Disabling the stock launcher breaks platform features** | Cast stops (FLauncher #48), the YouTube remote button dies (FLauncher README), Setup Wraith removal led to a factory reset on TCL (#415), and Quick Settings are lost (Launcher Manager path). | Button Mapper re-mapping. | Keep stock installed and enabled; provide its quick-settings and notifications entry points through the Accessibility-redirect path. |
| 9 | **Brand/app keys and media keys** | Netflix/YouTube/Prime/Free TV/Star keys and volume may be swallowed by key-filtering services (Projectivy #729–#732, #315). | Per-device patches. | Do not request key-event filtering at all if HOME can be detected via window-state events; if filtering is needed, return `false` instantly for everything except HOME. |
| 10 | **Package visibility (Android 11+)** | A launcher needs `QUERY_ALL_PACKAGES` or a `<queries>` intent filter for LAUNCHER/LEANBACK_LAUNCHER. Play allows it for launchers with a declaration **[bg]**. | All competitors show sideloaded phone apps. | `<queries>` for both categories plus the Play declaration; show LAUNCHER-only apps with generated banners. |
| 11 | **PiP and home previews** | A launcher cannot embed another app's video. Home "previews" require its own player, which competes for the HW decoder and audio on low-end SoCs (Sedir's own Mi Box incident; Projectivy #727 ARC dropout). PiP windows from other apps float over the launcher **[bg]**. | Projectivy/LeTa video wallpapers; ATV video wallpapers. | Muted, low-resolution, software-or-released-decoder previews that stop on `onPause`/`onStop`; detect active PiP or MediaSession and suppress previews. |
| 12 | **Screensaver/idle and sleep** | Launchers that implement idle/standby clash with playback detection (#642, #213). Black screen after wake (FLauncher #43). | Own idle logic. | Use the system DreamService and screen-off; never sleep while any MediaSession is playing; re-draw on `onResume` after wake. |
| 13 | **Google TV app updates change behaviour silently** | Sep 2024 (#155), the 2025 nav redesign, and the Nov 2026 Home-lands-on-nav change. | Reactive patches; users roll back updates. | Keep a canary device on the latest Google TV build; run nightly automated "press HOME, assert Sedir in front" tests; ship a hotfix channel. |
| 14 | **Fire OS** | Amazon blocks third-party launchers on newer Fire OS (TROYPOINT). | Out of scope for most. | Out of scope; say so clearly. |
| 15 | **Monetisation via Play on TV** | Purchase flows fail on some TVs (Android Authority reviewer); multi-account loss (#341); no Play on Fire TV. | Users demand PayPal. | GPL and free; optional donations; no locked core features. |

## 11. Concrete scorecard Sedir should test against (proposal)

Run each test on the Mi Box S (2 GB) and one Google TV device, against Stock, Projectivy (free) and LeTa (free):
1. HOME press to first frame of the launcher: warm and after the "Recents" swipe.
2. HOME ownership after 10 reboots, after a Google TV app update, and after a Play-services update.
3. Idle CPU (10 s windows ×5) with a static wallpaper and with a motion wallpaper.
4. p95 frame time while scrolling 3 rows × 20 tiles with a held D-pad.
5. Launcher PSS, and whether it survives opening YouTube 4K and returning (no cold start).
6. Continue Watching fill rate for YouTube, SmartTube, Netflix, Prime, Plex, Jellyfin, Kodi and Zapla.
7. Brand keys, volume, Assistant, Cast and inputs: all behave as on stock.
8. First-run: time and number of clicks to "HOME works", for a non-technical user.
9. Backup to a new device: everything restored.
10. Recovery: uninstall or crash Sedir, and HOME still works.

---

## Sources (primary ones used)
- Projectivy issue tracker: https://github.com/spocky/miproja1/issues ; #24 https://github.com/spocky/miproja1/issues/24 ; #98 https://github.com/spocky/miproja1/issues/98 ; #155 https://github.com/spocky/miproja1/issues/155 ; #415 https://github.com/spocky/miproja1/issues/415 ; sorted lists https://github.com/spocky/miproja1/issues?q=is%3Aissue+sort%3Acomments-desc
- Projectivy README: https://github.com/spocky/miproja1
- Android Authority Projectivy review: https://www.androidauthority.com/projectivy-launcher-android-tv-3684205/
- Android Authority override break (snippet only, 403): https://www.androidauthority.com/google-tv-update-blocks-projectivy-override-3649445
- Gadget Hacks setup guide: https://android.gadgethacks.com/how-to/best-google-tv-launcher-replacement-projectivy-setup-guide/
- Gadget Hacks news: https://android.gadgethacks.com/news/google-tv-update-blocks-third-party-launcher-workaround/
- Notebookcheck: https://www.notebookcheck.net/The-Google-TV-launcher-is-mess-of-adverts-but-this-replacement-is-a-clean-beautiful-ad-free-alternative.1018849.0.html
- MakeUseOf: https://www.makeuseof.com/remove-google-tv-home-screen-ads-with-launcher/
- HWBusters benchmarks: https://hwbusters.com/software/ai-tv-debloating-tcl-98c7k-benchmarks/5/ and /4/
- AlternativeTo Projectivy: https://alternativeto.net/software/projectivy-launcher/about
- AppGoblin: https://appgoblin.info/apps/com.spocky.projengmenu , https://appgoblin.info/apps/com.leta.launcher , https://appgoblin.info/apps/me.efesser.flauncher , https://appgoblin.info/apps/ca.dstudio.atvlauncher.pro
- LeTa: https://letalauncher.com/ , https://letalauncher.com/gizlilik , https://forums.androidcentral.com/threads/app-leta-launcher-for-android-tv-google-tv-74-home-screen-styles-games-more.1091296/
- FLauncher: https://www.xda-developers.com/flauncher-android-tv/ , https://github.com/osrosal/flauncher , https://github.com/osrosal/flauncher/issues , https://alternativeto.net/software/flauncher--android-tv/about/ , https://github.com/LeanBitLab/LtvLauncher
- Launcher list: https://gist.github.com/denilsonsa/80cbb3a14b3bf63de75e6bf81c89ee05
- ATV Launcher Pro: https://www.tuttoandroid.net/news/2026/09/01/atv-launcher-pro-editor-layout-android-tv-1170418/ , https://grand-screen.com/apps/atv-launcher-pro/
- Wolf: https://troypoint.com/wolf-launcher/ , https://community.getchannels.com/t/review-of-wolf-launcher-atv-basic-launcher/27926
- Home replacement technical guide: https://mustafa.net/2026/11/01/replace-google-tv-launcher-without-root/
- Watch Next permissions: https://github.com/paulbennet/AndroidTVLauncher/issues/1 ; Android docs https://developer.android.com/training/tv/discovery/recommendations-channel
- BAL rules: https://developer.android.com/guide/components/activities/background-starts
- Google TV changes: https://www.androidauthority.com/android-tv-home-button-navigation-change-3731451/ , https://www.aftvnews.com/?p=45366
- Google TV vs Apple TV: https://www.androidauthority.com/ditching-google-tv-for-apple-tv-best-decision-why-3673444/ , https://www.tomsguide.com/tvs/google-tv-streamer-vs-apple-tv-4k-which-streaming-device-wins , https://www.androidcentral.com/streaming-tv/google-tv-new-storage-and-performance-updates
- tvOS HIG: https://developer.apple.com/design/human-interface-guidelines/top-shelf

## Accessibility (25 Dec 2026)

What the platforms do, from their own documentation:
- **Fire TV:** VoiceView screen reader, which you turn on by holding Back + Menu for 2 s. Screen Magnifier: hold Menu, then Up/Down to zoom; most video can't be zoomed. Text Banner: a high-contrast box with the focused item's text; it doesn't work in every app. Sources: [Amazon help](https://digprjsurvey.amazon.com/csad/help/node/202105050), [Amazon developer guide](https://developer.amazon.com/apps-and-games/blogs/2025/11/guide-to-accessibility-on-amazon-fire-devices), [AFTVnews](https://www.aftvnews.com/new-vision-accessibility-feature-adds-large-text-banner-to-fire-tv-interface/).
- **Apple TV:** VoiceOver with Braille displays; Zoom up to 15×; Switch Control with an adjustable scanning speed; audio descriptions and captions. Source: [Apple support](https://support.apple.com/guide/tv/atvbaeff85db/tvos).
- **Google TV / Android TV:** TalkBack, plus system text scaling on Android 12 and later. Apps are expected to support both. Source: [Android developers](https://developer.android.com/training/tv/accessibility).
- **Third-party launchers (Projectivy, FLauncher, LeTa):** no accessibility features were found in their pages. The search turned up nothing specific, so this is "not found", not "proven absent".

Sedir, working without system services, entirely inside the launcher:
- Its own Turkish spoken guide, with no TalkBack. Like Fire TV's quick toggle, **holding Back for 3 s turns it on or off on any screen**. Back on the home screen and the information key read the time, date and weather.
- Focus lens: the focused item's name in very large yellow-on-black text. This is close to Fire TV's Text Banner.
- Bold focus ring, large text at 100–200 % (settings, pages, dialogs), and the Kolay theme (black, largest type, six big tiles).
- One-switch scanning, close to Apple's Switch Control: OK chooses, a 1 s hold means Back, and there is a Back key in the walk. It also works in Sedir's dialogs.
- Key slowdown (filters tremor and repeats) and a gentle visual alarm (amber/black, once a second).
- Voice commands in its own voice search (time, weather, where am I, guide on/off, "… aç" for a feature or app), answered aloud and in large type.
- Talking reminders (medicine, water, appointments): full screen, very large, said aloud, flashing with the visual alarm. None of the platforms above has this on the TV.
- All of it in one place (Settings › Accessibility), and offered by voice at first start with Vision, Motor and Hearing presets.

Gaps against the platforms:
- Zoom: Sedir's own screens up to 2.5× around the focus (added 25 Dec); Apple goes to 15× and works system-wide.
- No Braille display support.
- The scan works only inside Sedir; Apple's Switch Control works everywhere.
