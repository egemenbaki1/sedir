# Example themes

Theme packs that are not built into Sedir. Each folder is one theme in the [theme format](../../docs/THEME-SPEC.md):
`theme.json`, plus a `media/` folder if the theme has photos, a video or a font.

| Theme | Skeleton | What it shows |
|---|---|---|
| [`murekkep`](murekkep/theme.json) (Mürekkep / Ink) | Sakin | A theme with no media at all: a deep ink-blue gradient, a Cormorant clock, warm ivory text, brass focus. CC0, so you can copy it freely. |
| [`hat-varak`](hat-varak/theme.json) (Hat ve Varak / Ink & Gold Leaf) | Sakin | Signature Theme Engine v2 (`format: 2`) showcase: seamless marbled ink & gold leaf video loop, 4 animated `decor` layers, `dust` gold-flake particles with sprite, 20 bespoke `duotone` dock & app category seal icons, `scale` staggered transitions, and `micro` animations (`CC BY 4.0`). |
| [`gece-otobani`](gece-otobani/theme.json) (Gece Otobanı / Night Highway) | Pano | Kinetic outrun perspective-grid loop (`format: 2`) on the 6-tile `Pano` layout: 21 bespoke `duotone` neon-prism icons (`13/13` dock + `8` app seals), 4 animated HUD/bloom `decor` layers, rising prism sparks, and `slide` + `overshoot-soft` staggered transitions (`CC BY 4.0`). |

The unit tests load every example with the same loader the TV uses, so an example that no longer fits the format
fails the build.

## Make your own from an example

1. Copy the folder and rename it, for example `examples/themes/my-theme/`.
2. In `theme.json`, set `id` to the folder name (2–32 characters: `a-z`, `0-9`, `-`; not `heykel`, `afis`,
   `kokpit` or `sinema`) and give it a `name` in Turkish and English.
3. Change the colours, fonts, background and slots. Every field is described in
   [THEME-SPEC.md](../../docs/THEME-SPEC.md). Keep the text readable from the sofa: light text on a dark
   background, or `dim` on a photo or video.
4. If you add media, put it in `media/` and set `license` to a license that covers every file.
5. Run `./gradlew :home:testDebugUnitTest` to check it.

## Pack it

```sh
./gradlew packThemes          # every folder here → build/themes/<id>.sedirtema
```

A `.sedirtema` is a plain zip with `theme.json` and `media/` at its root (not inside a folder), so any zip tool
works too. Packed files are not committed.

## Install it

Pack the theme with `./gradlew packThemes` (produces `build/themes/<id>.sedirtema`), copy the `.sedirtema` file to your phone, and open *Settings* › *Send theme to Sedir* (*Ayarlar* › *Sedir'e tema gönder*) in the Zapla phone app. Zapla sends it over Wi-Fi, Sedir validates and installs it into `files/themes/<id>/`, reloads the theme list automatically, and switches to it.

For local developer testing over ADB without Zapla (requires a debuggable build `./gradlew :home:installDebug` on Android 6+, because it uses `run-as`):

> If the TV has a release-signed Sedir (for example from a store), a debug build can't be installed over it: you
> have to uninstall Sedir first, and that deletes its settings.

```sh
adb push examples/themes/murekkep /data/local/tmp/murekkep
adb shell run-as app.sedir.home mkdir -p files/themes
adb shell run-as app.sedir.home cp -r /data/local/tmp/murekkep files/themes/
adb shell rm -r /data/local/tmp/murekkep
adb shell run-as app.sedir.home ls files/themes/murekkep     # must list theme.json
adb shell am force-stop app.sedir.home          # Sedir reads the theme list once per start
adb shell am start -n app.sedir.home/.MainActivity --es themeid murekkep
```

If the device has no `cp` for `run-as`, copy file by file instead (repeat for each file in `media/`):

```sh
adb shell "run-as app.sedir.home sh -c 'mkdir -p files/themes/murekkep/media && cat > files/themes/murekkep/theme.json'"     < examples/themes/murekkep/theme.json
```

If the theme doesn't open, Sedir keeps the current theme and shows a short notice (*Tema bulunamadı* / *Theme not found*). Check `adb logcat -s SedirHome` for the rejection reason.

To remove it, choose another theme, then
`adb shell run-as app.sedir.home rm -r files/themes/murekkep` and restart Sedir.
