# Changelog

## Unreleased (next: 1.1.0-beta18)

- New (themes): **focus light.** On a photo or video background (Heykel, Sinema, Sinaps, Kokpit, a built-in wall or your own photo) the focused app's own colour glows softly in the room behind its tile; moving to another app, the light there comes up as the old one goes down; on the dock or clock the room goes dark. The light is a 64 px picture stretched (bilinear), moved by translation and faded by alpha. It is capped at luminance 0.12, so light text over a darker background never drops below its old contrast, or below 6.2:1 for white (unit-tested). Off with Still screen and with animations off; colour and scene themes (Kolay among them) are unchanged. Emulator: right colour and spot on 4 themes in 3 starts out of 3 each, rapid key bursts end on the last app, the light goes off on the dock. Frames over 16 app moves on Heykel (3 interleaved rounds): p90 133/129/125 ms with the light vs 133/133/150 ms before (the emulator was slow that hour); a first version with a full-size gradient cost more (p90 150/150/133). Not tried on the Mi Box.
- Fixed (themes): the photo-wall parallax (Kokpit, Sinaps) showed a dark strip at the screen edge when the wall slid: a theme's own photo covered only the screen, not the 40 px margin. Theme photos are now placed with the same small overscan as videos (enlarged evenly by about 2.3 %). The wall also no longer slides to the far corner when the focus lands on a tile that isn't laid out yet. Emulator: edge columns match the inside on Kokpit and Sinaps at start and at both dock ends.
- New (themes): focus parallax in the video themes Heykel and Sinema. The video and its poster are placed with the same small overscan on every side (22 px, the picture enlarged evenly by about 2.3 %), and the video layer slides with the focus like the photo wall (up to 18 px, 60 % of that vertically). Only the layer moves, nothing is redrawn; the dim moves with it only where it crops the video. Off with Still screen. Emulator (SurfaceFlinger): Heykel tx −160 → −178, Sinema −12 → −30 as focus went from the left to the right dock end; edges stay covered; janky frames over 16 dock moves on Heykel, re-measured after the review fixes with each install checked (3 interleaved rounds): 163–168 before the parallax, 105–116 now, p90 28–32 vs 30–32 ms. (A first figure, 206–216 vs 172–195, was taken by a script whose install silently failed, so both sides were probably the same build: discarded.) Not tried on the Mi Box, whose hardware video plane may lag a frame behind.
- New (themes): focus parallax now also in Reaktör, and on the photo wall (Kokpit, Sinaps, and a photo you picked yourself). The wall slides by moving its layer only, so no pixel of the photo is redrawn. Off with Still screen.
- New (themes): focus parallax in Fragman, Teras, Moai and Tekillik. The scene is a window you look through: as the focus moves, the picture slides gently the other way and the dust, snow or shards in front slide further, with an exponential ease-out. It is off with Still screen or system animations off, and then the scene draws exactly as before.
- New (accessibility, memory): the Kolay theme shows the part of the day in big words at the top left, "Now / afternoon", as day clocks for dementia do. The information key, "Say the time" and the voice "what time is it" now say it too ("It is 12:24, midday.").
- Added (works without network debugging): in Maintenance, "Clear caches" opens the TV's Storage screen when there is no ADB; the Chromecast button opens Google Cast's app page (Disable/Enable). "Free up RAM" closes background apps with Android's own permission on Android 13 and older, never touching apps with a media session (playing or paused) or known players; on Android 14+ it says the TV manages memory itself. Both buttons now show in the Play build too. Fixed: opening Maintenance no longer puts a USB-debugging question on the TV (app sizes are read quietly). Emulator-checked; not yet tried on the Mi Box.
- Fixed (accessibility): the theme name in the corner sits on a small dark capsule (2.8:1 on Modüler's grey rack before); Şafak's weather line gets a stronger veil at dusk (4.1:1 before). The contrast tool now applies the sky mode (it was ignored, so dawn/dusk were never really measured) and uses each text's real colour from Sedir instead of guessing the ink, which removes false alarms from the sun. Emulator: 20 themes, 526 texts, 0 below the threshold; Şafak 0 in dawn, day, dusk and night.
- Fixed (accessibility): the "N more notifications" line checks night, Do Not Disturb, the sleep question and the screensaver again when it is due. Emulator: 3 posts, DND on within the 10 s → only the first was said.
- Fixed (accessibility, Şafak theme): the sunrise/sunset times under the sun arc were 2.2:1 on the daytime sky and unfocused app names 4.4:1. The times now sit on a soft dark capsule in a heavier weight, and unfocused names are drawn at 65% instead of 55%. Measured on the emulator with scripts/kontrast.py: 5 of 28 texts below the threshold → 0 of 29. Dawn and dusk skies were not measured this time.
- New (accessibility): **The TV's accessibility settings** row in Sedir's Accessibility group opens the TV's own page (TalkBack, caption style, system text size, colour correction). Emulator: OK opened com.android.tv.settings AccessibilitySettingsActivity, Back came back to Sedir's settings. On the phone/web remote the row has no options.
- New (accessibility): a separate switch **Say new notifications** (Accessibility, on by default), so the speech can be stopped without hiding notifications from the control centre. Emulator: off → not said; default → said. The row itself was not seen on the TV screen.
- Fixed (accessibility): spoken new notifications stay quiet at night (22:00–08:00), with Do Not Disturb, for low-importance channels, for updates an app marks as alerting once (progress, scores), while something plays, over the sleep question or the screensaver, and in kids mode. A burst is said as one line and then "N more notifications", instead of each cutting off the last. Measured on the emulator: 4 posts → one line + "3 bildirim daha"; DND and 22:50 not said. Not tested: low-importance channels, alert-once updates, playing sound, kids mode.
- Accessibility: with the spoken guide on and "Notifications on the home screen" allowed, a new message arriving while the home screen is in front is said as "Yeni bildirim, <app>: <title>". Only the app and title are said, not the message text (for some apps the title is itself the content, such as an e-mail subject) (a room may hear it); the same notification is not said twice; apps hidden from a guest are not said. Measured on the emulator with a shell notification: said once, not again for the same post, said again for new text, not said with the setting off or with another app in front.
- Fixed: the app opened at start-up was announced by its package name ("com.… açılıyor"); it now says the app's name (not run on the emulator: needs a boot). Under the Invert filter the sleep-timer card no longer turns its see-through dark veil into a white haze over the video: only the card is filtered (emulator screenshot docs/olcum/uyku-karti-ters-26ara.png).
- Accessibility: the colour filter now also covers the screensaver, the reminder and timer screen, the backup alarm screen, the flash alarm, "Learn the remote's keys" and the sleep-timer card. Measured on the emulator for the reminder screen only (grey: 0 coloured sample pixels, against 36 with the filter off; invert: mean brightness 2 → 253). The screensaver could not be started on the emulator (needs root), so it was not run.
- Accessibility: with the spoken guide on, opening an app from the dock or the shelf now says "<app> açılıyor" ("<app> opening"), so a blind user knows the press was taken while a slow app shows a black screen. Stays quiet when TalkBack is on. Measured on the emulator (dock, Zapla TV: said and spoken by the TTS engine); the shelf path uses the same call but was not run.
- Fixed: 11 dialogs (the settings choice lists, app and folder long-press menus, settings backup, YouTube account, alarm-song search and others) were not connected to the accessibility layer, so the spoken guide, one-key scanning, the focus lens and the colour filter did not work in them.
- New: **Colour filter** (Settings › Accessibility): greyscale, high contrast, inverted colours, and colour-blind help for deuteranopia, protanopia and tritanopia (daltonisation with the Machado 2009 matrices). It covers the home screen (every theme and photo, and the YouTube mini window), Settings and Sedir's dialogs (later also the screensaver and full-screen alerts, see above); not other apps. The tritanopia help is weaker than the red-green ones.
- New: **Learn the remote's keys** (Settings › Accessibility): every key pressed is named and explained, aloud and in very large type, and does nothing else (shortcut keys say their app). Back twice leaves (with one-key scanning, OK held a second also counts as Back). With TalkBack the key's name and explanation are announced together on every press. For blind users and anyone new to the remote.
- Countdown and sleep timers keep their length when the TV's clock moves (the box setting its time from the network after starting): a clock set forward silently dropped a running countdown before.
- Scan keyboard: with capitals on, the spoken guide says "capital A" for a letter key (it said "a" while "A" was typed); the capitals announcement no longer doubles TalkBack.
- Sleep timer: when the warning card turns the TV off, the timer's own late alarm is cancelled (a TV woken straight after could be put to sleep again); the warning also replaces an open "Still watching?" card instead of being skipped.
- The home screen's silent YouTube window shows captions when the TV's captions setting is on (in the captions language, else the TV's language). Before, the silent preview always hid them.
- The spoken guide now reads Sedir's short on-screen messages too ("Wrong PIN", "Couldn't open…", "Saved", status lines in panels): 53 messages were silent to it before.
- An update of Sedir (or a clock change) no longer cancels a running sleep timer or countdown: both are set again for the same moment. A countdown that ended during the update rings at once if under 10 minutes late.
- Sleep timer: a minute before the TV turns off, a large card counts down (said aloud with the spoken guide); any key gives 15 more minutes. Before, the TV turned off with no warning. The "Still watching?" card's text is larger too.
- Settings: when the focused row goes away while you are out (an alarm permission granted), the focus lands on its neighbour instead of jumping to the top of the list.
- One-key scanning keyboard: a capitals key (letter keys show small or capital letters), and two-field forms (Emby sign-in) get a row that picks the field being typed into.
- Countdown timer in the alarm panel (1–90 min): when it ends it is said aloud and shown in large type on a full screen (flashing with the visual alarm), on the second while Sedir runs.
- The scanning keyboard also appears in Sedir's other text questions (PIN with digits only, home name, renaming, settings, song search, YouTube link) and has a punctuation row.
- One-key scanning can type: with scanning on, Search shows Sedir's own row-column keyboard (the system keyboard's window cannot be scanned).
- Text fields in questions (PIN, home name, settings inputs) say what they are for when empty, so a screen reader no longer reads them as nothing.
- Screen-reader names checked on all 20 themes (none unnamed); the all-apps tile is now read as "All apps" everywhere.
- Background work (alarm repeats, the "asleep?" check, waking for an alarm) no longer puts the network-debugging approval question on the TV; only features you press can ask for it.
- Alarm repeats stay quiet without network debugging too: a key on Sedir after the alarm, the screen turned off or the alarm's music paused counts as awake.
- Contrast: Moai's app names keep a denser halo over the sunset glow, Teras's theme name is brighter, Modüler's Ivory finish uses darker ink; all measured above 4.5:1.
- Accessibility: theme names, forecast day names and app names on the picture themes keep a steady opacity and a dark halo; Flyer's TAPE tab fits its word and is no longer half hidden by the YouTube window. Audit: 1 of 522 texts below 4.5:1.
- Accessibility: Modüler stays readable at night (lighter night shade, half the dimming on unfocused modules, stronger small print, light labels on the dark weather panel); Flyer's NOW sticker, forecast label and focused dock word reach 4.5:1 in every palette. Night audit: 5 of 522 texts below the threshold.
- Accessibility: text contrast is now measured on the themes that paint their own words, too (515 texts instead of 198). Dock labels and app names that were below 4.5:1 were brightened in Caz, Depo, Pikap, Lazer, Reaktor, and on the picture themes (Fragman, Teras, Moai, Tekillik) app names got a lighter colour and a dark halo; 23 of 515 remain, mostly in Flyer and Modüler.
- Accessibility: still screen (Settings › Accessibility), for light sensitivity and dizziness. Moving backgrounds, particles and decor lights stop for good and the YouTube window no longer starts by itself. Measured on 20 themes with the new `scripts/hareket.py`.
- Key shortcuts (Settings, top): give the remote's colour keys and 1–9 an app; on the home screen the key opens it, through the same child-lock check as its tile.
- Accessibility: audio cues (Settings › Accessibility). A short tone on every focus move says where the focus is without words: left and right in the speakers, height in the pitch; a low double knock at an edge.
- Fix: closing a panel with a short Back no longer switches the spoken guide on or off three seconds later (the hold timer never saw the release once the panel's window was gone).
- Accessibility: with the spoken guide on, an arrow that finds nothing more says so ("Solda başka öğe yok"), so a blind user knows the press was heard and where the items end.
- Voice reminders: "10 dakika sonra yine/tekrar hatırlat" (once more, in 10 minutes) is now set; repeat requests ("ara ara", "sık sık", "kalkana dek") are refused rather than set once; "yarım dakika" is no longer read as 30 minutes.
- Şafak: every text on the sky now reaches 4.5:1 (WCAG AA) at every hour: a soft plate appears behind a word only when neither ink nor cream is enough, and daytime ink is fully opaque. Measured on the emulator in day, dawn, dusk and night skies: 0 texts below the threshold.
- Set a talking reminder by voice: "saat 9'da ilacımı hatırlat", "her gün akşam 8 buçukta su içmeyi hatırlat", "10 dakika sonra hatırlat". The reminder is said back in full; with no time (or "tomorrow") it explains how to say it instead of guessing.
- Talking clock (Accessibility › Say the time aloud): every hour or half hour Sedir says the time ("Saat 14", "Saat 9 buçuk"); quiet 22:00–08:00 and while something plays. "Pause motion when idle" at 0 now reads "Off" instead of "No limit".
- Reminder edits keep an odd minute (08:07 stays, shown as "current"); changing only the words keeps a reminder on or off as it was; set/changed is said aloud with the voice guide; with key slowdown on, a held key no longer closes the reminder screen.
- Reminders can be edited (time and days, or the words). The time is chosen from two large lists, hour then minute in 5-minute steps, which the voice guide reads line by line, instead of the clock-face picker.
- Reminders: one that comes late (the box was off) is said as "missed, at 14:00", and only up to half an hour late, so a medicine is never announced hours later as if due now. Out of sight it stops talking and flashing, and goes on when seen again.
- Reminders after review: two at the same minute (or ones a late alarm would skip) are shown and said together; the words are said even if the screen can't open; a TV turned down is raised to half volume for the reminder; it says how to close it; the flash keeps the words readable; a key already held doesn't close it; it is set again when the clock or time zone changes.
- **Talking reminders** (Settings › Talking reminders): "time for your medicine", water, a meal, an appointment or your own words, every day, on weekdays, at weekends or once. At the time they fill the screen in very large type and are said aloud even with the spoken guide off, three times 30 s apart if nobody answers; with the visual alarm on the screen also flashes. Any key closes them.
- Voice: "rehber açık mı" answers whether the spoken guide is on; other guides (phone book, channel guide, "acil durum rehberi") no longer switch it; a leading "lütfen" is ignored.
- Voice commands understand everyday Turkish ("açar mısın", "kapatır mısın", "saat kaç oldu", "hava bugün nasıl"), open the app you named exactly (YouTube rather than YouTube Music), and leave "TV rehberi" to the channel guide. The magnifier enlarges a wide row only as far as it fits, so its value stays visible.
- Accessibility fixes after review: the Back-hold shortcut can no longer swallow the next Back; large text no longer doubles the TV's own text size; voice commands need whole phrases (song titles like "Sıcak Hava" stay searches) and open an app only on one clear match; the magnifier follows scrolling lists, keeps edge items whole and leaves full-screen video alone.
- New setting **Screen magnifier** (100–250 %): the whole screen is enlarged around the selected item, so the focus never leaves the screen and its neighbours come into view as it moves. The bold ring grows with it; dialogs keep their size.
- **Voice commands** in "Sesle ara" (Search › Speak): "saat kaç", "hava nasıl", "neredeyim", "sesli rehberi aç / kapat", and "… aç" for any Sedir feature or app ("alarmı aç", "YouTube'u aç", "Zapla TV yi aç"). Every answer is both said aloud and shown in large type. Anything else is still an ordinary search.
- **Hold Back for 3 seconds on any screen** to turn the spoken guide on or off, said aloud either way (the first-run welcome mentions it). Large text follows the TV's own text size until you set it. The scan's Back key moved to the bottom right; a press cut short by another window no longer counts as OK.
- Scanning, fixed on Android 13+: the scan's Back runs the screen's own Back (a dialog first offers it to its rows, then closes). The walk holds still while OK is down; a long press is one full second by the clock; a release whose press closed the previous screen chooses nothing. The scan's Back key moved to the bottom left, clear of titles.
- Scanning: OK no longer reaches the screen at once; a short press is sent on as one OK when it ends and a long press is only Back, so an item's own long-press menu never opens together with Back. Back from the scan is a real Back key, so the search panel closes too.
- Spoken guide: an empty field reads its hint; turning the guide off says "Spoken guide off"; announcements last as long as the chosen speech rate needs.
- Smaller download: the release APK went from 64.2 MB to 42.7 MB. 11 wallpapers are stored as WebP (quality 90; names kept, so saved choices still work), the 4K cinema loop was re-encoded (HEVC Main10, same 360 frames; 11.7 MB → 0.6 MB, SSIM 0.9996) and its 1080p loop too (2.9 → 1.9 MB, SSIM 0.998).
- Accessibility now reaches Sedir's questions and choices (53 dialogs): the spoken guide reads the rows, the bold ring sits on the selected row, scanning walks row by row and the slowdown filters keys there too.
- Scanning: a **Back** key at the top left is part of the walk, and a long press on OK is Back, so one switch can always go back. An item that refuses the focus is skipped instead of trapping the scan.
- New setting **Large text** (100–200 %): every word in settings, pages and dialogs grows; back to its own size at 100 %. Kolay's bottom bar now has large white words and always shows the bold ring.
- Key slowdown no longer blocks long presses on OK. The visual alarm flashes amber and black once a second (no red, gentler for photosensitive viewers). The information key reads the weather too; Back on the home screen also names the selected item.
- New theme **Kolay (Easy)** for low vision and older eyes: pure black, the largest type in Sedir (170 px clock, 46 px date, 42 px app names), six big tiles in two rows, focus as a solid yellow tile with black words. Contrast check: 8 texts, none below the threshold.
- Light panel: the colour dots have names for a screen reader and the spoken guide ("Turuncu", "Mavi"…).
- **Accessibility (new settings group, offered on the first screen):**
  - Spoken guide: the focused item is read aloud in Turkish in every screen, without TalkBack (quiet when TalkBack runs). Back on the home screen says the time, date and weather; announcements are not cut off by the next focus name. Speech rate setting.
  - Focus lens: the focused item's name in very large yellow-on-black type, on the half of the screen the focus is not on.
  - Bold focus ring: a thick yellow ring with a black edge around the selected item, on any background.
  - One-key scanning: the focus walks through the screen by itself, long lists included; OK alone chooses (a single switch is enough).
  - Key slowdown: repeat presses of the same key within the set time, and held keys, are ignored (hand tremor).
  - Visual alarm: an alarm flashes the screen white, red and black (2 changes per second, under the 3-per-second seizure limit) with a large message; any key stops it.
  - First run: the welcome says aloud "press Left to turn on the spoken guide", and an Accessibility button offers Sight, Movement and Hearing help as three switches.
  - The info / guide / captions key says where you are (time, date, focused item) for everyone. Control centre: "Erişilebilirlik" and "Saati söyle".
  - The YouTube window tells a screen reader what is playing, muted or with sound, paused or not.
- Code: the power menu moved out of MainActivity into PowerPanel.java (no change in behaviour).
- Şafak: words over the sky now take the sun into account. When the sun stands behind the date or the clock (it follows the selected app), they switch to ink; before, the date stayed cream on the sun at about 1.8:1. Measured on the emulator at full resolution: date 8.8:1, clock 5.4:1 at dawn and dusk.
- Şafak: the three-day forecast showed "--" after the screen was rebuilt (a theme switch or the sky changing), until the next half-hourly fetch; it now shows the last forecast at once. The clock picks cream or ink for the worst part of the sky behind its full height, not one point (emulator, dawn: 2.06:1 → above 3:1; dusk 1.82 → 2.76:1).
- Down from the mini window goes back to the tile you came up from (Pikap: the crate, not the bottom row). The playlists page's "Liked videos" row has a cover too: the newest liked video.
- Kaset and Pikap: the mini window no longer covers the scene. In Kaset it sits on the right speaker, as tall as the deck row; in Pikap in the band between the BPM and the weather, so the turntable stays whole. A narrower window draws its keys smaller, so all seven (with Close) always fit. In Pikap only one place is lit when focus moves to the window, and the turntable's focus frame fits the turntable.
- The playlists page shows the focused list's or song's cover, large, in the right-hand box (it was an empty box). Kaset and Pikap's "now playing" clock follows the mini window's video instead of standing at 00:00.
- Search from the home screen (Ara, in the control centre): type or speak a name; the apps that fit come first and open with OK (Turkish letters fold, so "sahin" finds "Şahin"), and the same words can be searched in YouTube or played on the home screen's music player. The panel sits at the top so the on-screen keyboard never covers the results. The remote's search key opens it where the TV passes that key to Sedir (Google TV keeps it for its own search).
- One player on the home screen: the mini YouTube window. In every theme the music card steps aside while the window is shown (it comes back only when the window is closed). The window's "Choose music" key, and the same key in the player panel, open one page: sign in first if needed, then your own YouTube lists. A song, or "Play the whole playlist", plays at once in the mini window with sound and the page closes; before, picks went to a second player. Home search plays in the window too. Kaset and Pikap show the window's song as now playing. In Sinaps the window moved under the weather, clear of the bottom row. The panel's Pause/Play label follows the player.
- After a minute without a key, the parts of the home screen that hold still are kept as one finished picture, so each frame redraws only the moving scene (Tekillik on the emulator: drawing commands 2.7 → 1.4–1.7 ms a frame, Sedir 8.7/18.8 → 6.9/7.4 % CPU).
- Board (Pano) layout: the YouTube mini screen now sits in the music tile (444×250, 16:9) instead of falling over the shortcut bar in the bottom-right corner, and the arrow keys reach it like the tile it stands in for.
- A music card that steps aside for the mini screen no longer leaves an invisible row of keys behind for the arrows to land on.
- Kodi on the Continue panel: half-watched films and episodes from Kodi (on this TV or another box at home), newest first, with their pictures and time left; a card brings Kodi forward and plays from where you stopped. Set it under Settings › Media server; Kodi's web password stays on this TV and is never written to a backup.
- Screen brightness goes down to 0 %: the screen turns fully black, like a TV switched off, but the box stays awake and reachable on the network. Any key brings the picture back at the brightness you had; opening another app lifts it too. The panel says so for 2 seconds before the screen goes dark.
- Dimming while you watch: after you open an app from Sedir (YouTube, say) and press Home, the brightness panel offers "OK: back" to that app, which stays dimmed. Before, the other levels stopped at 88 % dark; 5–95 % are unchanged.
- A calmer background when idle: after a minute without a key, moving scenes draw 15 frames a second instead of 30 (their speed stays the same) and the first key brings full motion back; never while music plays. On the emulator the Singularity theme went from 18–20 % to 10 % CPU.
- The moving background rests when nobody touches the remote: after 10 minutes without a key (Settings › Look › "Pause motion when idle", 0 = off) scenes, loops and particles stop and the first key brings them back; never while music plays.
- Fixed: the Disco scene froze for good after you came back from an app.
- A very bright background photo (your own, or a Studio theme's) now gets an even dark veil so the clock and labels stay readable; dark and mid photos, the shared wallpapers and the built-in themes are left as they are. Settings › Look › "Soften bright photos" turns it off.
- Settings › About › Diagnostics: version, device, memory, the last crash and the last few times Android ended Sedir, as text and as a QR code to scan with a phone for a problem report. Nothing is sent; no account, network or app list is written.
- YouTube sign-in on the YouTube page: a code and QR to approve on the phone, then your own YouTube and YouTube Music playlists (liked videos first) play in the mini window; sign out from the Account button. Tried against the real Google: your lists come in and play.
- Your own lists and their songs on the YouTube page now show their cover art.
- The setup wizard has an optional "Link your YouTube" step before the Home key test.
- Singularity, Terrace, Moai and Trailer: "Tüm uygulamalar" under the app card is no longer cut; long names are drawn a little smaller.
- Large text: one-line texts that would end in "…" are drawn a little smaller instead (never below their normal size).
- Laser: the YouTube mini window no longer covers the first digit of the clock.
- Mixtape: long names on the tape cases and shelf tags ("Tüm uygulamalar") are no longer cut.
- Turntable: app names on the record sleeves are no longer cut after 8 letters ("Play Gam").
- The APK is 0.45 MB smaller: bundled fonts no longer carry scripts Sedir never shows.
- The home screen's texts follow the TV's text size setting (up to 1.3×); labels in tight spots shrink to fit instead of being cut. Clocks and other display text keep their size; a date that would run under the mini window is drawn a little smaller.
- Signed in, the home screen's music shelf (the YouTube window's lists) also has your own YouTube and YouTube Music lists; pick a song and it plays in the window.
- Settings › YouTube account shows who is signed in and signs out; the sign-out box opens on Close, so a stray OK keeps you signed in.
- Groundwork for more languages: on a TV in another language, texts come from a translation table when the app ships one (English otherwise). No new language ships yet.
- Studio themes have a Widget layer: the first widget of the Widgets panel, placed and sized anywhere on the home screen (off by default). The Sedir clock widget fits smaller boxes.
- Backups no longer contain media server sign-in tokens or ids that only mean something on this TV (widget ids, the Plex client id), and restoring a backup can't plant them either. Server addresses, custom names, icons and folders are still backed up.
- Emby on the Continue panel (Settings › Media server › Emby server): sign in once with the Emby user name and password. The password goes only to that server and is not kept.
- Plex on the Continue panel (Settings › Media server › Plex): connect with a plex.tv/link code, so no password is typed on the TV. The server's On Deck list leads the panel. Tokens are sent only as headers, the account token to plex.tv and the server token to that server.
- Widgets panel in the control centre: up to four widgets from installed apps. Where the TV has no widget permission screen (Google TV), Sedir offers the one-time grant over network debugging or shows the one command to run. Sedir now also offers its own clock widget.
- Jellyfin on the Continue panel: enter the server in Settings › Media server, then connect with a Quick Connect code shown on the TV, so no password is typed on the TV. Half-watched items from the server lead the panel; OK opens the Jellyfin app.
- Folders on the home row: "Put on the row" in a folder's menu in All apps. The folder becomes one tile showing up to four of its apps' icons, and its apps leave the row. OK opens the folder; renaming keeps its place.
- Change an app's icon: its banner, a letter badge in one of seven colours, or another installed app's icon. Available from the long-press menu and All apps; the pick shows in every theme, and wins over theme icon packs.
- Notifications on the home screen (opt-in, off by default): other apps' current notifications in the control centre, newest first. Statuses and running services are left out, and OK opens the notification. Uses the existing notification access; nothing is stored or sent off the TV. The privacy policy is updated.
- Guest mode: the owner picks the apps a guest may use with the PIN. The home screen and All apps show only those. Settings, other apps and leaving guest mode ask for the PIN. Nothing of the owner's is changed.
- Folders in All apps: "Put in a folder…" from an app's menu (an existing folder or a new one). Folders come first, showing up to four icons. Back leaves a folder. A folder can be renamed or broken up; its apps always stay installed.
- Rename an app: "Rename" in an app's long-press menu on any theme's row and in All apps. Every theme and All apps show the new name; leave it empty to bring back the app's own name.
- Idle sleep: the "Still watching?" prompt can now ask in the daytime too ("Ask in the daytime too"), but never while sound or video plays. At night it still asks during playback. With the Home key helper on, idle time comes from the last remote key the helper saw, without ADB.
- Timed watching: a parent gives the TV for 15 to 120 minutes with the PIN. When the time is up, the home screen says so and the screen turns off; "15 more minutes" and "End the timer" ask for the PIN. Fixed: when child mode's daily limit or bedtime came while another app was in front, Android blocked Sedir from coming forward unless the Home key helper was running. Now the screen turns off straight away, and Sedir explains why when it next opens.
- "Navigation sound" in Settings › Look: a quiet click each time the focus moves with the remote. It is off by default.
- Picture test in the control centre: seven patterns for setting the TV's picture by eye. They are black level, white level, colour bars, a grey ramp for banding, sharpness, edges and overscan, and solid colours for dead pixels. Each pattern has a one-line tip. Right / Left: next pattern · OK: hide the text · Back: close.
- Inputs and "Open at start-up". On TVs with Android TV built in, "Inputs" switches to HDMI 1, the console or the set-top box in one press; it is hidden on boxes that have no inputs. Under the Home key row in Settings, "Open at start-up" opens a chosen app or input once each time the TV starts, and Home brings you back. On Google TV this needs the Home key helper. Tried on the Google TV emulator: after a real restart, the chosen app opened by itself, and Home then stayed on Sedir. Switching to a real HDMI input has not been tried, because the emulator has no inputs.
- You decide the order of the apps on the home row, and they stay where you put them. Press and hold an app in any of the 19 themes for: Open, Move left, Move to the start, Move right, Remove from the row, App info and Uninstall. Uninstall shows only for apps you installed, and Android asks you to confirm. All apps also has "Put first on the row", so phone apps can be added to the row. The "On" item in that menu now reads "Open". In the Warehouse theme, the spotlight no longer lights the wrong app after the Continue card appears.
- In the Warehouse, Laser, Turntable, Art HUD and Reactor themes, "Tomorrow" in the weather forecast is no longer cut to the width of the temperature below it. A new check, `scripts/buyuk-yazi.sh`, counts the home-screen texts that do not fit their box. Before the fix it found 3 cut texts on the Google TV emulator; after it, 0 across all 19 themes. The same check shows that the system font size does not change Sedir's home screen yet.
- A way out when Sedir keeps crashing. With the Home key helper on, every Home press opened Sedir; a Sedir that crashed at start would have left the TV's own home screen out of reach. Each crash is now written down before the process dies. After three crashes within two minutes, the helper lets Home through to the TV's own home screen for ten minutes, and it opens Sedir again once Sedir has stayed up for 20 seconds. Tried on the Google TV emulator with the real Home key (virtual remote):
  - Home opened Sedir.
  - With three crashes on record and the helper running, Home opened the TV's own home screen (logged).
  - After Sedir had been up 20 seconds, Home opened Sedir again.
  - Real crashes were recorded.
- A Google Play build (`:home:bundleStore`) without self-ADB. Play doesn't allow an app to drive the box's own network debugging. In that build the power menu has Screen off and Sleep timer, and Upkeep has the speed test and the memory and storage meters. R8 leaves no ADB connection code in it (checked in the APK). Both builds were tried on the Google TV emulator. GitHub releases are unchanged.
- Play listing texts (Turkish and English) in `fastlane/metadata/android/`, checked against Play's length limits by a unit test. The unused `KILL_BACKGROUND_PROCESSES` permission is gone, one of the store-review risks in the store plan. The debug-only `dumptext` and `clipcheck` checks now work only in debug builds.
- Focused controls are no longer cut off. In Fragman, Moai, Reaktör, Tekillik and Teras the music card's focused Play and "Videos and lists" buttons lost the edge of their ring to the button row's box. In Modüler the tenth bottom key, Power, sat past the right edge of the screen; the rack's own POWER module is now the power key. A new debug check (`scripts/kirpma.sh`) focuses every control on the home in turn and reports any whose focused size plus glow reaches past a clipping box or the screen. Across the 19 themes on the Google TV emulator it found 11 before (16–18 controls per theme) and 0 after.
- Home key on Android TV: measured on the Android TV 16 emulator, the stock launcher outranks the home app choice, so Home still opened it with Sedir holding the home role (0/4; with the helper 4/4). Sedir now recognises this case as well as Google TV: "Fix" no longer offers "Choose the home app" there, which could not help, and goes to the Home key helper. `scripts/gece-home.sh` finds the stock home on both Google TV and Android TV.
- Şafak is easier to read by day. Its clock, date, weather and name were cream on a sky that turns pale in the morning (the date measured 1.2:1). Words written on the sky now turn to a deep ink when that stands out more, the weather block decides as one, and the clock's colon follows. A unit test checks the clock against the sky at every quarter hour of the day (at least 3:1). Behind the small words (the name, the weather and the date) a soft, edgeless glow now rises only as much as the sky needs: a light one behind ink, a shade behind cream, none on a clear night; the date is set a weight heavier. Measured on the emulator at 10:00 with `scripts/kontrast.py`: 1 of 13 texts under the threshold (a forecast temperature at 4.36:1), down from 10 of 13 before the glow. A unit test checks the glow reaches 4.5:1 on the drawn sky at every quarter hour and never goes past half strength. The forecast labels also kept their own width, so "Tomorrow" is no longer cut.
- `scripts/kontrast.py`: estimates the contrast of every text on every built-in theme from a screenshot (WCAG 4.5:1, 3:1 for large text). It waits until Sedir reports the theme drawn, then asks Sedir itself for the texts on screen and their exact line boxes (a debug intent, `--ez dumptext true`) instead of a uiautomator dump, which never finished on moving scenes and once measured one theme's text on the previous theme's picture. A full run over 19 themes takes about 2.5 minutes. It is an estimate, and six themes that draw their words themselves (Anadolu, Caz, Disko, Flyer, Kaset, Modüler) are not measured.
- Four near-misses fixed after that run (4.1–4.44:1 before): Fragman's muted grey a step lighter, Lazer's forecast day names one weight heavier and lighter, the photo credit at 62% white instead of 50%, Şafak's weather glow wider. Now 1 of 213 measured texts is under the threshold (a Şafak forecast temperature at 4.47:1).
- `scripts/tus-uyum.sh`: checks that Sedir's Home helper leaves every other remote key alone. It presses real volume, mute, Back and Play/Pause keys through a virtual remote and reads what the TV did. Google TV 16 emulator, helper on and off: 5/5 both ways (table in `docs/olcum/tus-uyum.md`).
- A Continue tile on the home screen. When a TV app has a half-watched show or a next episode in Android's Watch Next list, the first tile of the apps row shows it: the show's picture (or the app's icon), "Continue", its name and a progress line. OK opens it where it was left; child lock still asks first. The row keeps its width (the last app gives its place; All apps stays), and the tile updates in place when you come back home, without rebuilding the screen or stopping the mini window.
- Music survives a dropped connection. When Wi-Fi drops in the middle of a song, the music card says "Connection lost · reconnecting…" and tries the same song from the same spot every 4 seconds for up to 3 minutes. Before, it skipped to the next song, and after three failures it stopped.
- Fixed: in the QA (debug) build, the first song crashed the launcher (`NoClassDefFoundError: com.android.tools.r8.RecordTag`, from NewPipeExtractor's Java records). The debug build now goes through R8 like the release build. Release builds were not affected.
- `scripts/gece-home.sh`: an automatic Home-key check for each Google TV update. It presses a real Home key (as a remote does) from Sedir, system settings, the stock home screen, Play Store and Zapla, and reports whether Sedir came to the front. First run on the Google TV 16 emulator: helper off 0/5 (Home goes to Google TV's own home), helper on 5/5.
- Every button on the home screen now has a name for screen readers and voice control. A sweep of all 19 built-in themes found 18 drawn buttons with no name (the music card's previous / play / next / lists keys in every theme, and the Flyer theme's app tiles and dock keys); all are named now, and the label follows play / pause.
- A reminder for whoever skipped the Home test during setup: if Home still opens the TV's own home screen a day later, Sedir says so once with a "Fix it" button (the Home key helper or the home-app choice), and once more a week later. Never more than twice; nothing is shown when Home already opens Sedir.
- The app is 3.7 MB smaller (68.2 → 64.5 MB) with no change to any picture: the five PNG theme backgrounds (Fragment, Rooftop, Moai, Singularity, Synapse) are now lossless WebP, pixel for pixel the same.
- A TV left on the home screen can go to its screensaver and sleep again. The YouTube mini window's web player (Chromium) kept the screen on for any playing video, even the muted preview, so the TV never slept while the mini window played; a paused full-screen video also kept it awake. Now the screen stays on only while a video plays full screen or with sound.
- Photos from the phone go straight to the screensaver album. The Studio page on the phone (scan the QR from "Design on phone") has a "Screensaver album" card under Background: pick several photos at once, they are shrunk on the phone and sent one by one, and the TV confirms each one. The session stays open, so photos and a theme can be sent in the same visit. Before, the album could only be filled by Codex-era tools; the TV has no file picker.
- Home key on Android 16 TVs. Google TV and stock Android TV 16 keep sending Home to their own home screen even when Sedir is chosen as the home app (measured: 0 of 8 presses). An optional helper (Settings › Home key) now opens Sedir on a short press: 13 of 13 on Google TV, 10 of 10 on Android TV, 5–25 ms after the key is released. Holding Home keeps the TV's own action (Google TV's panel, Android TV's app list). The settings row says which of the four states the TV is in, and hides "Choose the home app" where it cannot work.
- Moving around right after pressing Home is smooth: the silent YouTube preview starts once the remote has been quiet for 2.5 seconds, instead of loading while you move to an app. On the Mi Box the slowest tenth of frames went from 46–48 ms to 32–38 ms, the same as at rest. Home itself reaches Sedir's first frame in about 100 ms (was 168 ms with beta17).
- Coming back home is lighter: app icons and banners are read again only when an app is installed or removed (or every 10 minutes, in the background), and the All apps grid is built when opened.
- Target SDK 36, which Google Play requires.
- Measurement: `scripts/olc.sh` now records dirty memory and the process priority in front and after 20 s in the background (the part that decides whether Android kills Sedir while a 4K video plays). Emulator baseline: about 78 MB in front, 52 MB in the background, no leak.
- Back is ready for the new Android. Sedir no longer relies on the opt-out Android 16 is retiring (`enableOnBackInvokedCallback="false"`): each screen registers a system back callback that runs its own Back logic, and panels still read the remote's Back key first. Tested with a real (uinput) Back key on Google TV 16: panels, the Background picker, the theme picker, full-screen video, a settings dialog and Settings itself all close as before.
- Settings backup brings everything back. Hidden apps are saved as a list again: before, a restore wrote them as text, and the home screen could crash on the next start (older backups are converted on restore). Your own Studio themes and the photo album are now backed up beside the settings file (sedir-yedek/), and restoring replaces only same-named files, never deletes.
- Apps taken off the shelf in All apps now also leave every theme's app row (they stayed there before); the row rebuilds when All apps closes.
- A Continue key in every dock, beside the Player, with its own icon (a play mark inside a two-thirds ring). Studio docks keep nine keys by dropping the least used first (Upkeep, Screen, Background, Alarm), so Settings and Power always stay.
- Continue watching from every app. The Continue panel (dock key or Player › Continue) now shows half-watched shows and next episodes that TV apps publish to Android's Watch Next list (the one Google TV's own home shows), newest first, as picture cards with the app's icon, a progress line and the time left; Zapla TV's items follow. Reading other apps' list needs one permission, asked in place from a card that says why; after two refusals the card opens Sedir's app settings instead. A card opens the show in its own app, only that app, and child lock still applies. Tested on the Google TV 16 emulator with a row published by another package.
- Back always leaves full screen. Opened from the Player menu, the full-screen window did not take the focus, so Back did nothing.
- Setup ends with a Home key test. A fourth step asks you to press Home on the remote: if Sedir comes back, a green check and setup finishes by itself; if the TV's own home screen opened, coming back shows what happened and one button turns on the Home key helper. "Skip for now" is always there. Tested on the Google TV 16 emulator, both ways.
- Screen off without network debugging. Screen off, the sleep timer and the child lock's bedtime now put the TV to sleep through the Home key helper, with no prompt (Android 9 and later); network debugging is only the fallback. Where neither is on, they say so and offer to turn on the helper, and the sleep timer is no longer set when it could not fire. Tested on the Google TV 16 emulator: the box went to sleep at once ("due to accessibility").
- Power keys explain themselves on TVs without network debugging: Restart and Remote access open a short guide instead of doing nothing.
- Sleep timer buttons are in English when the TV is.
- The first-run card no longer covers the weather card; cards under it fade while it is open and come back after.
- The theme video lets go of the hardware video decoder when the home screen leaves the front (fixes YouTube freezing on the Mi Box), and a silent YouTube preview rests on its still after 40 seconds.
- Settings backup: write all settings to a file on the TV and restore them later.
- Light panel: dim the bulb while something plays full screen (off by default).
- App tiles focus with a thin glass edge instead of a thick gold frame. The extra "YouTube" text tile after the apps is gone; the dock's Player key does the same job.
- Test build only.

## 1.1.0-beta17 · device preview

- A Power key, last in every dock: screen off, sleep timer, restart (press twice) and "Remote access while off". With that option on, switching the TV off with its own remote leaves the box awake and on the network (it turns off the HDMI-CEC "turn this device off with the TV" setting, and puts it back when turned off). A sleeping TV box drops Wi-Fi, so nothing on the network can reach or wake it.
- Dock keys light up instead of drawing rings: the focused key's plate turns to frosted glass with a soft glow in the theme's colour and springs a little larger; OK dips it in and back with the click sound. The second ring around the focused key is gone. Studio docks hold nine keys, and Settings and Power always stay.
- A Player key ("Oynatıcı"; the panel is "Mini player") controls the home-screen YouTube window from the menu: open or close it, sound, previous, play or pause, next, full screen, my lists, the YouTube page, the YouTube app and opening a link.
- Live radio: a "Live radio" shelf of 24-hour music streams (lofi, jazz, synthwave, ambient, chill house). Live streams show no progress line and are never treated as ending.
- Prayer times (off by default; Settings › Sections): today's six times in the Today panel, computed on the TV with the Diyanet method for the weather location, and the next one on the screensaver. The YouTube window can be muted at each prayer time.
- Screensaver › Paintings: public-domain paintings from Wikimedia Commons instead of landscapes, with title, artist and year.
- Lock (Settings › Lock): a PIN for Settings and for apps outside an allowed list. Child mode adds a daily screen-time limit and a bedtime; when time is up a full-screen notice turns the screen off, and the parent PIN adds 30 minutes. Business mode turns the screen on at opening time and off at closing time.
- Zapla TV's "Continue watching" shelf (when Zapla TV is installed with the same signing key): resumes a half-watched video or the next episode in Zapla.
- Light panel › Match the theme: the bulb takes the theme's accent colour.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta16 · device preview

- Theme Gallery: a theme's detail page is fully opaque, so the grid no longer shows through its text. Sizes read like sizes: a small theme shows "1 KB" rather than "0.0 MB".
- The YouTube window no longer covers a theme's words. When a theme's own player is smaller than the window (Sinema, and the gallery's Mürekkep), the window moves to the emptiest corner instead of sitting over the date. The other 17 built-in themes keep their places; this was checked theme by theme.
- Each theme keeps its own background. Leaving a theme remembers the photo chosen with it, and coming back brings that photo back; the theme picker previews it too.
- Two themes with the same name (two saved Studio designs) are told apart in the theme picker by the day each was saved, e.g. "Stüdyom · 17 Ara".
- The YouTube window can be turned back on: Settings › Sections › YouTube window. Before, its close message pointed to a menu that could not be reached. Turning it on from Settings now also puts the window in place of the theme's music card, as a fresh start does.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta15 · device preview

- The YouTube window is redrawn. At rest it shows only the picture, a small muted mark and a thin progress line in the theme's accent. YouTube's own title card and pause screen are covered by the video's still.
- With focus, a control row rises over its lower part: sound, previous, play or pause, next, music, full screen and close. Left and Right pick a key and its name shows above the row; OK runs it. The row hides five seconds after the last key while a video plays.
- Music, without leaving the home screen: a sheet opens on the other side of the screen with Sedir's picks and every list made on the YouTube page, each song with its picture. OK plays it in the window, and the choice is kept.
- Full screen fills the TV with a larger control row; Back returns the window to its place. The screen stays on while a video plays with sound, or full screen.
- On a crowded screen (a Studio design with a very large clock) the window picks the corner that covers nothing and shrinks a little if it must (to 86 % at most), rather than covering the clock.
- YouTube's end screen (suggested videos in a video's last seconds) is covered by the still. In full screen the player stays at 720p and is scaled up, so it does not stall and bring YouTube's bar over the picture.
- It still always starts muted. Close removes it until it is turned on again (from beta16: Settings › Sections › YouTube window); holding OK or Menu also offers its place.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta14 · device preview

- A YouTube window on every home screen, about a twelfth of the screen (560×315 on 1920×1080). It plays the list chosen on the YouTube page, or Sedir's picks until one is chosen, silently. OK turns the sound on, then pauses and resumes; Menu (or holding OK) opens next, previous, choose a list, place and hide.
- The window takes the place of each theme's own YouTube player. Kokpit shows it on the right-hand screen with a compact weather card below; Modüler on the oscilloscope; Anadolu on the 45's sleeve beside a two-day forecast; the art themes beside the clock. Studio themes put it in the emptiest corner. Its place can also be set by hand.
- The remote reaches it from the keys around it, and it reaches them back. It stops as soon as another app opens and starts again, silent, back home.
- It can be hidden in Customise › Sections. The small screen inside the music card from beta12 is gone; the music card plays music again.
- Studio's side rail keeps the widest label (Background) clear of the screen edge.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta13 · device preview

- Theme Gallery: Settings › Theme Gallery shows every Sedir theme with a large preview. Filter by type, colour and light or dark; sort by most liked, newest or A–Z; like the ones you love. Built-in themes apply at once; downloadable ones are fetched from sedir.brand35.com, checked against their size and SHA-256 fingerprint, installed and applied in one press.
- Send my theme: a theme you made in Studio or imported goes to the gallery for review, with your consent. Approved themes appear for everyone under Community.
- The same gallery is on the web at sedir.brand35.com/galeri, with the same filters, likes and a form to send a .sedirtema file.
- Every theme sent to the gallery passes a security check before it is published (zip structure, file types and contents, images, videos, fonts, and the TV's own importer).
- Twelve of the thirteen landscape photos are now 3840×2160, with the same framing. They are decoded at the screen's size, so a 1080p TV is not slowed down.
- The privacy text explains what the gallery stores (a random device id and IP address, both only as one-way hashes).
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md) and [Tema Galerisi](docs/TEMA-GALERISI.md).

## 1.1.0-beta12 · device preview

- Watch a playlist on the home screen. On the YouTube page, open a list and choose Play on the home screen: the music card turns into a small video screen that plays the list silently. Play turns the sound on, Previous and Next move through the list, and the list loops. Videos that cannot be embedded are skipped.
- The mini screen stops as soon as another app opens and starts again, silent, back on the home screen. It uses the official YouTube player and is never hidden.
- Sinema's projector beam is redrawn: 3840×2160 HEVC Main10 for 4K screens with a hardware decoder, and a new 1080p version at six times the bitrate for every other TV. The dark gradient no longer shows bands or blocks.
- Theme videos refresh after an update; an older copy in the cache is no longer played.
- 4K theme pictures are decoded at the screen's size, so a 2 GB box never holds a full 4K bitmap.
- The Studio editor no longer wraps: Up, Down, Left and Right stop at the first and last item, and the arrows fade at each end. Back while moving puts the item back.
- Removed six unused images.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta11 · device preview

- Design the home screen on the TV with the remote. Settings › Sedir Studio opens a side panel over the live home screen: pick a row with Up/Down, change it with Left/Right (hold to speed up) and press OK on Position to move the clock, date, apps or dock with the arrows. Nothing is saved until Save; Back twice leaves without saving.
- Place the clock, date and apps on any pixel of the 1920×1080 screen with left, centre or right alignment. Every value shows its number.
- Clock size up to 640 px, date up to 200 px. Letter spacing, shadow, weight and colour for each. The date can have its own font, colour and capitals, or be hidden.
- Dock: any edge, start, centre or end along it, 0 px from the edge (flush), shift, icon size 40–300 %, spacing and labels. The apps row can be hidden.
- 64 bundled fonts in six groups: sans, condensed, display, serif, mono and script. The phone editor shows each one in the real font served by the TV.
- The phone editor is rebuilt: a drag-to-place preview with snapping to the centre and edges, numeric fields with − and +, nudge buttons, undo and redo, and a two-column layout on wide screens.
- A date placed right under the clock moves with it when the clock grows or moves.
- Y 0 puts the top of the digits on the screen edge (measured from the letters, not the font's line box). Older Studio designs keep their place when opened.
- Fonts are listed A to Z. On the TV, OK on Font opens the list; moving through it tries each font on the screen.
- Save keeps the editor open; Back or Close leaves.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta10 · device preview

- Reopen the Studio design that is on screen. Scanning the code on TV fills the phone page with its name, photo, clock and dock settings. Sending it under the same name updates it; a new name keeps both. Start over clears the page.
- Before installing, the TV shows the received photo, the theme name and whether it is new or replaces one of the same name. Cancel stays the default.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta09 · device preview

- Keep the Lazer clock and date when changing photos. Display an optional active theme caption.
- Design a personal photo theme from a phone with Sedir Studio. Choose clock typography and placement, dock edge, icons and shortcuts, then confirm installation on TV.
- Build local video playlists with the remote. Play clips in a visible YouTube embed. Account access and general search use the official YouTube app.
- Test build only. See [handoff and limitations](docs/BETA09-HANDOFF.md).

## 1.1.0-beta08

- Choose a theme and background on first launch with live previews and remote control navigation.
- Skip setup or reopen it in Settings under Look. Existing installations keep their current preferences.
- Keep the settings and alarm headings legible with light themes.

## 1.1.0-beta07

- Keep the player, clock and controls on screen over custom photos in Turntable, Mixtape, Modular and Flyer.
- Preserve the saved background when reselecting a theme or leaving scene settings without saving.
- Check the live package list before ranking storage use, so old Android snapshots cannot show removed apps.

## 1.1.0-beta06

- Standalone launcher with a shorter dock. Settings now holds the controls, live theme chooser and background gallery.
- Preview photos before applying. Back restores your selection.
- Select your weather location. Idle music cards stop polling.
- Improved Turkish and English TV typography.

## 1.1.0-beta05 — Candidate

- Read privacy, terms and licenses on the TV. Disable automatic backup for personal settings.

- Try 19 built-in themes with a bottom menu. Open playlists from the music card.
- Import themes over the local network using a time-limited QR code and TV confirmation.
- Use the alarm fallback sound if YouTube is unavailable. Wake-up depends on device and permissions.


## 1.0.0 — 2026-12-06

First public release of **Sedir Launcher**, the Android TV home screen.

- Theme packs on four skeletons (Vitrin, Pano, Sakin, Kokpit): Heykel, Afiş, Kokpit, Sinema. Each theme sets its own bottom
  bar (`bar` slot: wave, dock or none), so no theme shows another theme's parts.
- Every setting on the TV: control centre › Settings (look, sections, screen, smart bulb, alarms, music lists).
