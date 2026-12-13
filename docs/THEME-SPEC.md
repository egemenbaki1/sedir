# Sedir theme format (format 1 & format 2)

A Sedir theme changes how the home screen looks. It contains declarative data only: colours, fonts, a background,
where each part of the screen sits, and in format 2, custom icon packs, layered GPU motion, particles and menu
choreography. Themes run no code, so a theme can't break or spy on the TV.

You don't have to write code to make a theme. Pick one of the five **skeletons** (Vitrin, Pano, Sakin, Kokpit, Ufuk), then
choose the colours, the background and the place of each part. To get started quickly, give an AI assistant the
prompt at the end of this page.

## The package

- A theme is a zip file named `<id>.sedirtema`.
- At the root of the zip is `theme.json`. Media files go in a `media/` folder next to it.
- The built-in themes live in `home/src/main/assets/themes/<id>/` in the same layout and go through the same loader.

```
my-theme.sedirtema
├── theme.json
└── media/
    ├── loop.mp4
    ├── loop.jpg
    └── MyFont.ttf
```

**Single-source limits & defaults table (Sedir `ThemePack` / `ThemePacks` / `ThemeMedia`; Zapla `ThemeCheck` currently validates package `30 MB` and video `20 MB` byte caps only):**

| Field | Min | Max | Default | Unit | Format |
|---|---|---|---|---|---|
| Package zip size | `—` | `30,000,000` | `—` | bytes | 1, 2 |
| Zip entry count | `1` | `512` | `—` | entries | 1, 2 |
| Video file size (`.mp4`/`.webm`) | `—` | `20,000,000` | `—` | bytes | 1, 2 |
| `decor` count | `0` | `4` | `0` | items | 1 (caps >4 silently), 2 (rejects >4) |
| `decor[].file` byte size | `—` | `1,500,000` | `—` | bytes | 2 |
| `decor[].file` dimensions | `1×1` | `1920×1080` | `—` | px | 2 |
| `decor[].motion.speed` | `0.02` (`0` for `parallax`) | `1.0` | `0.12` (`0.2` for `parallax`) | cycles/s (factor for `parallax`) | 2 |
| `decor[].motion.amplitude` (`drift`) | `0` | `0.15` | `0.08` (`0` if `none`) | screen ratio | 2 |
| `decor[].motion.amplitude` (`breathe` / `parallax`) | `0` | `0.25` | `0.08` (`0` if `none`) | scale/alpha or shift | 2 |
| `decor[].motion.amplitude` (`rotate`) | `0` | `360` | `12` (`0` if `none`) | deg | 2 |
| `decor[].motion.phase` | `0` | `1.0` | `0` | cycles | 2 |
| `icons` entries (`apps` + `dock`) | `0` | `48` | `0` | entries | 2 |
| `icons` file size (`.webp`/`.png`) | `—` | `131,072` (`128 KB`) | `—` | bytes | 2 |
| `icons` dimensions | `1×1` | `256×256` | `—` | px | 2 |
| `icons.cornerRadius` | `0` | `48` | `18` | dp | 2 |
| `icons.strokeWidth` | `1.0` | `3.5` | `1.8` | dp | 2 |
| `particles.count` | `0` | `40` | `18` | particles | 2 |
| `particles.sizeMin` | `1.0` | `16.0` | `2.0` | dp | 2 |
| `particles.sizeMax` | `sizeMin` | `24.0` | `max(sizeMin, 6.0)` | dp | 2 |
| `particles.speed` | `0.05` | `2.0` | `0.35` | rate | 2 |
| `particles.angle` | `-180` | `180` | `-90` | deg | 2 |
| `particles.drift` | `0` | `1.0` | `0.25` | factor | 2 |
| `particles.sprite` byte size (`.webp`/`.png`) | `—` | `131,072` (`128 KB`) | `—` | bytes | 2 |
| `particles.sprite` dimensions | `1×1` | `64×64` | `—` | px | 2 |
| `transitions.durationMs` | `0` | `600` | `220` | ms | 2 |
| `transitions.staggerMs` | `0` | `80` | `0` | ms | 2 |

Paths must stay under `media/`; paths containing `..`, `\` or `//` are rejected. Unknown top-level keys are ignored in `format: 1`.

## theme.json

| Field | Type | Required | Meaning |
|---|---|---|---|
| `format` | number | yes | `1` or `2` (`2` enables `icons`, `decor[].motion`, `particles`, `transitions`, `micro`). |
| `id` | text | yes | 2–32 characters: `a-z`, `0-9` and `-`. Must be unique on the TV. |
| `name` | `{ "tr": "…", "en": "…" }` or text | yes | The name shown in the theme picker. |
| `author`, `license` | text | no | Shown in the picker. The license must cover every file in `media/`. |
| `skeleton` | `vitrin` · `pano` · `sakin` · `kokpit` · `ufuk` · built-in only: `anadolu` and the other coded scenes | yes | The layout. See below. |
| `colors.text` | colour | no | Main text. |
| `colors.muted` | colour | no | Secondary text. Default: `text` at 70 %. |
| `colors.accent` | colour | no | Highlights, second hand, gauges. |
| `colors.surface` | colour | no | Card fill. Use alpha (`#AARRGGBB`) for glass. |
| `fonts.text`, `fonts.clock` | font | no | A built-in font or `media/*.ttf` / `media/*.otf`. |
| `fonts.clockWeight` | 100–900 | no | Weight of the clock digits. |
| `background.type` | `color` · `photos` · `video` | no | See *Background*. |
| `cards.material` | `glass` · `frost` · `metal` · `paper` · `solid` | no | Card style. |
| `cards.radius` | 0–48 | no | Corner radius in px (on a 1920×1080 screen). |
| `focus.effect` | `glow` · `scale` · `lift` · `line` | no | What the focused item does. |
| `focus.color` | colour | no | Focus ring colour. Default: `accent`. |
| `decor` | list | no | Up to 4 overlay images: `{ "file", "zone", "blend", "opacity" }`. |
| `slots` | object | no | Where each part of the screen goes. See *Slots*. |

Colours are `#RRGGBB` or `#AARRGGBB`. Built-in fonts: `outfit`, `manrope`, `spacegrotesk`, `playfair`,
`jetbrainsmono`, `cormorant`.

Unknown fields are ignored. Missing fields take the skeleton's default. A wrong value rejects the whole theme with a reason
that names the field (for example `accent must be a colour like #RRGGBB or #AARRGGBB`). For the examples in
`examples/themes/`, `./gradlew :home:testDebugUnitTest` shows that reason. On the TV a broken theme is skipped and
the reason is logged under the `SedirHome` tag (`adb logcat -s SedirHome`).

### Background

| Field | Meaning |
|---|---|
| `type: "video"` | A looping video, `file`. `poster` (an image) shows while it loads and if it can't play. |
| `type: "photos"` | `files`: one or more images. The next one is shown every 2 hours. |
| `type: "color"` | A flat colour, `color`, or a vertical gradient from `color` to `color2`. |
| `focusX`, `focusY` | 0–1. The point of the media placed at the centre of the screen. Use it to move a face or an object. |
| `scale` | 0.5–3. 1 = the media just covers the screen. |
| `cropBottom` | 0–0.9. Hides the bottom part of the media behind `color` with a soft edge (for example, a floor reflection). |
| `dim` | 0–1. Darkens the background so the text stays readable. |

`color` is also shown in any gap the media leaves when you move it with `focusX` / `focusY`.

### Slots

Each part of the screen is a slot. A slot takes these fields:

| Field | Meaning |
|---|---|
| `show` | `false` hides the part. |
| `zone` | Where it sits. Must be one of the skeleton's zones, otherwise the default is used. |
| `style` | Depends on the slot (below). |
| `size` | `s`, `m` or `xl` (clock, brand). |
| `max` | How many items (apps). |

| Slot | Styles | What it shows |
|---|---|---|
| `brand` | — | The home name the user chose (default "Sedir"; hidden if they leave it empty). |
| `clock` | `digital`, `dial` | The time and date. `dial` is an analogue clock (Pano). |
| `weather` | `forecast`, `compact` | `forecast`: now, the next 3 days and a detail strip. `compact`: now only. |
| `music` | — | The music player card. |
| `shortcuts` | — | Features the user pinned from the control centre. Empty and hidden until they pin one (on Pano it shows how). |
| `system` | — | Pano only: RAM and storage gauges. |
| `today` | — | Pano only: sleep timer and next alarm. |
| `apps` | `banner` | The row of apps, then *All apps*. |
| `bar` | `wave`, `dock`, `none` | The bottom bar. `wave`: voice, the music's sound wave, volume, brightness, full screen. `dock`: a row of labelled feature keys. Default by skeleton: Vitrin `wave`, Pano and Kokpit `dock`, Sakin `none`. A dock may list its keys in order with `"keys": ["dim", "sleep", "|", "alarm"]`; `"|"` draws a divider between groups. Ids: dim, sleep, light, alarm, music, today, catalog, cast, clean, theme, apps, settings. Set it explicitly; a theme never inherits another theme's bar. |

The control centre (the ☰ button and the remote's Menu key) is always there, whatever the theme. It lists every
feature: light, screen dimming, sleep timer, alarm, music, today, Zapla catalog (when Zapla is installed), Chromecast, upkeep, theme, apps, settings.

## Skeletons and zones

All positions are on a 1920×1080 canvas.

### Vitrin: a big stage

```
[⌂  Ana Sayfa  Uygulamalar                    name  ☰]
 left-top                              right-top
 left-middle         (stage)           right-middle
[bottom-1 ...........................................]
[bottom-2 ...........................................]
 mic   ~~~~~~~~~ sound wave ~~~~~~~~~   volume  brightness  ⛶
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `left-top` | 72, 150, 620, 260 | clock |
| `left-middle` | 92, 430, 520, 190 | music |
| `right-top` | 1365, 126, 503, 222 | weather |
| `right-middle` | 1365, 372, 503, 250 | shortcuts |
| `bottom-1` | 80, 560, 1760, 110 | — |
| `bottom-2` | 80, 694, 1760, 128 | apps |

Put a `brand` in a zone (for example `left-top`) to make the home name a large headline. Without a zone it sits
small in the top right.

### Pano: tiles

```
[⌂  Ana Sayfa  Uygulamalar                    name  ☰]
[ tile-1   ][ tile-2   ][ tile-3   ]
[ tile-4   ][ tile-5   ][ tile-6   ]
[apps ..............................................]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `tile-1` | 80, 144, 560, 290 | clock |
| `tile-2` | 680, 144, 560, 290 | weather |
| `tile-3` | 1280, 144, 560, 290 | shortcuts |
| `tile-4` | 80, 464, 560, 250 | music |
| `tile-5` | 680, 464, 560, 250 | system |
| `tile-6` | 1280, 464, 560, 250 | today |
| `apps` | 80, 760, 1760, 150 | apps |

### Sakin: calm

```
                     N A M E                         ☰

                     21:47
               Perşembe, 4 Aralık
              ☁ 8°C  Parçalı bulutlu

            [ music ....................... ]
     [apps ..................................]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `top` | 0, 58, 1920, 60 | brand |
| `center` | 0, 250, 1920, 420 | clock (with date and weather) |
| `music` | 470, 640, 980, 164 | music |
| `apps` | 160, 860, 1600, 130 | apps (centred) |

### Kokpit: dashboard

```
[⌂  Ana Sayfa  Uygulamalar                    name  ☰]
[ dash (clock + system gauges)      ][ weather     ]
[apps .............................................]
        [dock bar: controls & shortcuts]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `dash` | 80, 140, 1160, 470 | clock, system |
| `weather` | 1280, 140, 560, 470 | weather |
| `apps` | 80, 668, 1760, 150 | apps |

### Ufuk: sky over a sea (horizon at y 667)

```
[ day arc ][      home name      ][  weather + music ][☰]
[                  clock  +  date                       ]
------------------- horizon (y 667) ---------------------
      ( app buoys floating on the sea surface )
          [dock bar: thin-line keys]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `sky` | 0, 0, 1920, 667 | sky (coded) |
| `arc` | 110, 130, 300, 150 | daylight arc |
| `weather` | 1410, 150, 400, 220 | weather, music |
| `center` | 0, 400, 1920, 240 | clock |
| `apps` | 0, 716, 1920, 210 | apps (buoys) |
| `dock` | 200, 944, 1520, 100 | dock bar |

### Anadolu: a concert poster wall, a string of tile medallions, a kilim dock (built-in, drawn in code)

```
[ arched clock + date ][ weather ][ 45 sleeve ][☰]
==== five-coloured string with 5 tile medallions ====
[      kilim band: 9 keys in 3 groups, ram's horns    ]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `wall` | 0, 0, 1920, 500 | clock, weather, music |
| `string` | 0, 500, 1920, 328 | apps (medallions) |
| `dock` | 0, 828, 1920, 252 | kilim dock |

The Background key picks one of three prints (orange-brown, purple-mustard, petrol-cream); it is kept in `anadolu_baski`.

### Disko: a velvet curtain, a mirror ball, a lit glass dance floor (built-in, drawn in code)

```
[ mini floor + track ][ mirror ball ][ chrome clock + date ][ weather ]
[ ☰ KONTROL ]
================ chrome skirting (y 566) =================
   perspective floor, 15 × 3 glass tiles; apps as lenses on the front row
================ chrome lip (y 905), bulb strip ============
        [ 2 · 3 · 4 lacquer tile keys sunk in the step ]
```

| Zone | x, y, w, h | Default slot |
|---|---|---|
| `wall` | 0, 0, 1920, 566 | clock, weather, music |
| `floor` | 0, 566, 1920, 339 | apps (lenses) |
| `dock` | 0, 905, 1920, 175 | lacquer step dock |

The Background key cycles four floor and velvet colours (Gün batımı, Gece mavisi, Altın çağ, Kadife); it is kept in `disko_variant`.

## Format 2 extensions (custom icons, animated layers, particles & choreography)

> **Stage 1c status (Format 2 live):** Schema validation (1a), `DecorLayerView` motion, `ParticleView`, lifecycle pause (`onPause`/`Asleep`/`Screensaver`), `"Hafif efektler"` / `"Reduced effects"` gating (1b), custom `icons` (`apps`/`dock` + `fallbackTint`), `transitions` and `micro` (1c) are enabled (`ThemePack.FORMAT_2_RUNTIME = true`).

When `"format": 2`, a theme can declare rich visual and animated layers using data only (exact bounds in the *Limits & defaults* table above):

- **`decor[].blend` & `decor[].motion`**: Format 2 `decor[].file` accepts `.png`, `.webp`, `.jpg`/`.jpeg` only (`GIF` and `BMP` are rejected). `blend` must be `normal`, `screen`, `add` or `multiply`. `motion` accepts `kind` (`none` · `drift` · `breathe` · `rotate` · `parallax`), `speed`, `amplitude` and `phase`.
- **`icons`**: `{ "style": "line"|"filled"|"duotone"|"custom", "cornerRadius", "strokeWidth", "fallbackTint", "apps": { "<pkg>": "media/..." }, "dock": { "<dockKey>": "media/..." } }`. Allowed `dock` keys: `light`, `dim`, `sleep`, `alarm`, `music`, `today`, `catalog`, `cast`, `clean`, `wall`, `theme`, `apps`, `settings`.
- **`particles`**: `{ "kind": "dust"|"ember"|"bokeh"|"petal"|"snow", "count", "sizeMin", "sizeMax", "speed", "angle", "drift", "color", "color2", "sprite" }`.
- **`transitions`**: `{ "panel": "fade"|"slide"|"scale"|"rise"|"instant", "curve": "linear"|"ease-out-cubic"|"overshoot-soft", "durationMs", "staggerMs" }`.
- **`micro`**: `{ "clock": "none"|"tick-glow"|"breathe", "card": "none"|"breathe"|"tilt-glow"|"ambient-shimmer", "dock": "none"|"wave-pulse"|"glow-step" }`.

## The built-in themes

The five themes that ship with Sedir are good starting points. Copy one and change it:

- [`heykel`](../home/src/main/assets/themes/heykel/theme.json): Vitrin, a looping statue video moved with `focusY` and `cropBottom`.
- [`afis`](../home/src/main/assets/themes/afis/theme.json): Vitrin, photos, the home name as a headline.
- [`kokpit`](../home/src/main/assets/themes/kokpit/theme.json): Pano, a dial clock and gauges on metal cards.
- [`sinema`](../home/src/main/assets/themes/sinema/theme.json): Sakin, a projector-beam video.
- [`safak`](../home/src/main/assets/themes/safak/theme.json): Ufuk, a procedural sky over a sea following real solar twilight (`Gunes` + `Ufuk`).
- [`anadolu`](../home/src/main/assets/themes/anadolu/theme.json): Anadolu, a 70s Anatolian psych poster in code (`Anadolu`): Shrikhand clock on an arc, tile medallions on a string, a kilim dock.

For a theme outside the app, start from the examples in [`examples/themes/`](../examples/themes/README.md):
[`murekkep`](../examples/themes/murekkep/theme.json) is a Sakin theme with no media at all (a gradient
background and built-in fonts), so it is the smallest complete package to copy.

## Make a theme with an AI assistant

Copy this page and the prompt below into an AI assistant (ChatGPT, Claude, Gemini…). Replace the part in brackets.

```
You are helping me make a theme for Sedir, an open-source Android TV home screen.
The theme format is described in the document I pasted above (THEME-SPEC.md). Follow it exactly.

The theme I want: [describe the mood, colours, background, e.g. "a quiet forest at dawn, dark green and
warm gold, big clock in the middle, a looping video of fog in the trees"].

Give me:
1. A complete theme.json (format 1). Choose the skeleton that fits best and say why in one sentence.
2. The list of media files it expects in media/, with the size and format of each (video: H.264 MP4,
   1920×1080, under 20 MB, loops without a jump; images: JPG, 1920×1080).
3. Where I can get free media with a license that allows sharing (and the license name to put in "license").
Check: every colour is #RRGGBB or #AARRGGBB, every path starts with media/, the text stays readable on the
background (use "dim" if needed), and the id uses only a-z, 0-9 and -.
```

Then put `theme.json` and the `media/` folder in a zip and rename it to `<id>.sedirtema` (or put the folder in
`examples/themes/` and run `./gradlew packThemes`). In the Zapla phone app, open *Settings* › *Send theme to Sedir* (*Ayarlar* › *Sedir'e tema gönder*) and pick the file — the TV checks it, installs it, and switches to it (or tells you which field failed). For local ADB testing on a debug build without the phone app, see [examples/themes/README.md](../examples/themes/README.md#install-it).

## Sharing a theme

Themes are shared in the `sedir-themes` repository: one folder per theme, with `theme.json`, `media/`, a
screenshot (`preview.jpg`, 1920×1080) and the license of every file. Only share media you're allowed to share.
