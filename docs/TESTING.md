# Testing Sedir Launcher

A release ships only when every line below passes. Run it again after any change to the area it covers.

## Automatic

- `./gradlew :home:testDebugUnitTest` — theme packs, skeleton slots, settings schema (CI runs it on every push).
- `sh scripts/qa-themes.sh <tv-ip>` — on a real TV, from the Sedir home screen: opens every built-in theme, saves a
  screenshot of the home screen and of the control centre, puts the user's theme back, fails on a crash.
  Sends no key presses.

## Look at every screenshot

- [ ] Each theme shows **its own** bottom bar: Heykel and Afiş the sound wave, Kokpit the labelled dock, Sinema none.
- [ ] Nothing overlaps: the dock's labels sit centred under their keys, above the photo credit line.
- [ ] The apps row, the clock and the weather are inside the screen on 1080p and 720p TVs.
- [ ] No text points to things that no longer exist (the phone app, the QR remote).

## On a real TV

- [ ] Settings (control centre › Settings): every row changes what it says, Left/Right adjust numbers, Back leaves.
- [ ] Alarms: a new alarm (time → days → YouTube link) turns the TV on and plays at that time.
- [ ] Music lists: add a list, it plays on the wall from ≡.
- [ ] Home key returns to Sedir from any app; after a reboot Sedir is the home screen.
- [ ] Without Zapla: no shelf, no Catalog key, nothing broken. With Zapla: the shelf and the Catalog key appear.
