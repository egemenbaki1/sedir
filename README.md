# Sedir Launcher

**1.1 beta** · 19 built-in themes, phone import by QR and bottom navigation. [Changes](CHANGELOG.md) · [Distribution](docs/RELEASE.md)

**A calm, beautiful home screen for Android TV.** Free and open source (GPL-3.0). No account, no ads, no tracking.

*Türkçe: [README.tr.md](README.tr.md).*

- **Themes, not just wallpapers.** Each theme sets the layout, colours, type, background (photos or a looping video) and its own bottom bar. Built in: Heykel, Kokpit, Sinema and more. Make your own with [docs/THEME-SPEC.md](docs/THEME-SPEC.md).
- **Everything on the TV.** All settings are on the TV itself (control centre › Settings): theme, wallpaper, sections, screen brightness, night mode, "still watching?" prompt, alarms and a Tuya smart bulb. Open the music card to manage playlists. No phone app, no web page.
- **A wall that does things.** Clock, weather, a YouTube Music player on the wall, alarms with a local fallback sound (wake from standby depends on device and permissions), sleep timer, upkeep (free RAM, storage).
- **Works with [Zapla](https://github.com/egemenbaki1/zapla).** With Zapla installed, the home screen shows its *continue watching* shelf (half-watched videos, next episodes, with posters) and opens Zapla's catalog of series and films sent from your phone. Without Zapla, Sedir is complete on its own.

## Install

1. Download `Sedir-Launcher.apk` from [Releases](../../releases/latest) and install it on the TV (a USB stick with a file manager, or `adb install`).
2. Make it the home screen: press Home and pick Sedir, or on boxes that don't ask, `adb shell cmd package set-home-activity app.sedir.home/.MainActivity`.
3. Some features use the TV's own network debugging (sleep, upkeep, night check); the first time, accept *Allow USB debugging?* on the TV.

## Build

```sh
./gradlew :home:assembleRelease
./gradlew :home:testDebugUnitTest
sh scripts/qa-themes.sh <tv-ip>      # every theme on a real TV, with screenshots and a crash check
```

Release signing reads `keystore.properties` (never committed) or the `SEDIR_*` environment variables. Sedir and Zapla must be signed with the same key to share the shelf. Release steps: [docs/RELEASE.md](docs/RELEASE.md).

Wallpaper and video credits: [docs/WALLPAPER-CREDITS.md](docs/WALLPAPER-CREDITS.md).
