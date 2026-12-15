# Testing Sedir Launcher

Before a stable release, verify every item below. Prereleases must identify outstanding device tests. Run it again after any change to the area it covers.

## Automatic

- `./gradlew :home:testDebugUnitTest` — theme packs, skeleton slots, settings schema (CI runs it on every push).
- `sh scripts/qa-themes.sh <tv-ip>` — on a dedicated debug installation, from the Sedir home screen: opens every built-in theme, saves a
  screenshot of the home screen and of the control centre, puts the user's theme back, fails on a crash.
  Sends no key presses.

## Look at every screenshot

- [ ] Each theme has a bottom dock with Menu. Open playback and playlists through the music card.
- [ ] Nothing overlaps: the dock's labels sit centred under their keys, above the photo credit line.
- [ ] The apps row, the clock and the weather are inside the screen on 1080p and 720p TVs.
- [ ] Check the QR theme import screen and reject an unexpected upload.

## On a real TV

- [ ] Settings (bottom bar › Settings): every row changes what it says, Left/Right adjust numbers, Back leaves.
- [ ] Alarms: check an alarm while awake and on standby. Record whether wake is supported. Test the offline fallback separately.
- [ ] Music lists: use the music card to manage a list and test playback without enabling notification access.
- [ ] Home key returns to Sedir from any app; after a reboot Sedir is the home screen.

## Signed candidate

Use Settings → Theme with the remote for all 19 scenes. Release builds ignore debug intents. Verify Privacy, Terms and Licenses under About. Check the overlay permission prompt and decline it once. Verify a 1.0.0 upgrade preserves a selected theme.

## Settings and navigation

- Open Settings via the dock or Menu key. Preview a theme and cancel, then save a different theme.
- Test photos on video and canvas themes. Verify that preview, Back, save and restart preserve the intended choice.
- Check both languages, long labels, pinned controls and app navigation at 1280×720.
