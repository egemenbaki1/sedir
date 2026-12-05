---
name: Sedir
description: Phone remote for the living-room TV, player, music, lights and home screen, set like a hi-fi catalogue page.
colors:
  anodised-black: "#121212"
  raised-panel: "#1D1D1F"
  panel-pressed: "#2A2A2D"
  hairline: "#2A2A2C"
  field-well: "#161617"
  nav-black: "#0C0C0C"
  warm-ink: "#E8E4DC"
  secondary-ink: "#9A958C"
  hint-ink: "#8C8880"
  tick-grey: "#4A4844"
  braun-orange: "#FF6A13"
  on-orange: "#140A03"
  indicator-green: "#3DBE5E"
typography:
  headline:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "22sp"
    fontWeight: 600
    fontFeature: "tnum"
  title:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "17sp"
    fontWeight: 600
    fontFeature: "tnum"
  dial-ok:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "18sp"
    fontWeight: 700
    fontFeature: "tnum"
  input:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    fontFeature: "tnum"
  body:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "15sp"
    fontWeight: 500
    fontFeature: "tnum"
  value:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "15sp"
    fontWeight: 600
    fontFeature: "tnum"
  key-label:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "14sp"
    fontWeight: 600
    fontFeature: "tnum"
  note:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
    lineHeight: "+3dp"
    fontFeature: "tnum"
  label:
    fontFamily: "Inter Tight, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    fontFeature: "tnum"
rounded:
  field: "1dp"
  key: "12dp"
  strip: "14dp"
  dialog: "16dp"
  pill: "24dp"
spacing:
  gutter: "8dp"
  page: "20dp"
  strip-inset: "16dp"
  heading-above: "30dp"
  heading-below: "12dp"
components:
  key:
    backgroundColor: "{colors.raised-panel}"
    textColor: "{colors.warm-ink}"
    typography: "{typography.key-label}"
    rounded: "{rounded.key}"
    padding: "0 10dp"
    height: "56dp"
  key-pressed:
    backgroundColor: "{colors.panel-pressed}"
  key-primary:
    backgroundColor: "{colors.braun-orange}"
    textColor: "{colors.on-orange}"
    typography: "{typography.key-label}"
    rounded: "{rounded.key}"
    height: "56dp"
  index-cell:
    textColor: "{colors.warm-ink}"
    typography: "{typography.body}"
    padding: "0 4dp"
    height: "48dp"
  index-cell-selected:
    textColor: "#FFFFFF"
  input:
    backgroundColor: "{colors.field-well}"
    textColor: "{colors.warm-ink}"
    typography: "{typography.input}"
    rounded: "{rounded.key}"
    padding: "14dp"
  now-playing-strip:
    backgroundColor: "{colors.raised-panel}"
    rounded: "{rounded.strip}"
    padding: "12dp 10dp 6dp 16dp"
  play-button:
    backgroundColor: "{colors.braun-orange}"
    textColor: "{colors.on-orange}"
    rounded: "{rounded.pill}"
    size: "48dp"
  play-button-idle:
    backgroundColor: "{colors.panel-pressed}"
    textColor: "{colors.secondary-ink}"
  nav-bar:
    backgroundColor: "{colors.nav-black}"
    textColor: "{colors.secondary-ink}"
    typography: "{typography.label}"
  nav-bar-active:
    textColor: "{colors.warm-ink}"
  dialog:
    backgroundColor: "{colors.raised-panel}"
    textColor: "{colors.warm-ink}"
    rounded: "{rounded.dialog}"
---

# Design System: Sedir

Source of truth: `phone/src/main/java/app/sedir/phone/Hifi.java` (tokens and components), `HubActivity.java` (shell, now-playing strip, dial), `res/values/styles.xml` (`SedirDialog`), `res/drawable/dialog_bg.xml`, `res/drawable/i_*.xml`, `assets/fonts/intertight.ttf`. Platform: native Android, Java Views, dark only.

## Overview

**Creative North Star: "The Hi-Fi Catalogue Page"**

Every device in the living room reads like one precise page from an audio-equipment catalogue: matte anodised black, warm off-white ink, hairline rules, tabular figures, and a single Braun orange that marks the one thing that matters on screen. Every adjustable value is a calibrated tick scale with one orange needle. The app is used one-handed on the couch in a dim room while the eyes stay on the TV, so the system is dark, quiet and high-contrast where touch happens.

Density is moderate: large 56dp keys and a 300dp dial for the remote, denser numbered index grids for settings. Flat surfaces, no shadows, no gradients. The category default of rounded grey cards, emoji keys and Material sliders is what this system replaces.

**Key Characteristics:**
- One accent (orange) with a strict job list; green only for "connected".
- The Scale (tick ruler + orange needle) is the only value control.
- Inter Tight everywhere, tabular figures on every text view.
- One line-icon family: 24-unit viewport, 1.75 stroke, round caps and joins.
- Keys sit on a 4-column grid with 8dp gutters.

## Colors

A near-black, warm-neutral palette with one hot accent and one status green.

### Primary
- **Braun Orange** (braun-orange): the needle of every Scale, the active play/pause button, primary keys (e.g. Send), the active tab icon, the toggle "on" state, selected index rules and index numbers, a changed setting value until it is seen, the text cursor and selection highlight (orange at 40% alpha), the dialog accent, and the attention lamp (not paired / pair again / player asks to pair).
- **On Orange** (on-orange): ink and icons placed on an orange fill.

### Secondary
- **Indicator Green** (indicator-green): a 7dp lamp meaning "connected". Never text, never fill, never a button.

### Neutral
- **Anodised Black** (anodised-black): window and status bar background; OK label ink on the dial.
- **Raised Panel** (raised-panel): keys, now-playing strip, dial face, dialogs.
- **Panel Pressed** (panel-pressed): pressed dial arrows; idle play button fill.
- **Hairline** (hairline): rules, field strokes, unselected index underline, nav-bar top rule, dialog stroke.
- **Field Well** (field-well): text input fill, one step darker than the panel.
- **Nav Black** (nav-black): bottom navigation bar and system navigation bar.
- **Warm Ink** (warm-ink): primary text, icons on keys, the dial's OK disc, the lit part of a Scale.
- **Secondary Ink** (secondary-ink): notes, sub-labels, inactive tab icons and labels, idle now-playing text, unselected index numbers, toggle "off" block, the hollow "unknown" lamp ring.
- **Hint Ink** (hint-ink): input hint text only.
- **Tick Grey** (tick-grey): unlit Scale ticks, dial ring ticks, toggle "off" slot, "not connected" lamp. Decorative only; never carries text.

### Named Rules
**The One Needle Rule.** Orange marks the single active, primary or changed thing. If two unrelated orange elements compete on one screen, one of them is wrong.

**The Green Means Connected Rule.** Green appears only as the connection lamp. Every other success state stays in ink.

**The Gate-Board Rule.** A changed setting value turns orange when sent and stays orange until the user leaves the tab; then it returns to warm ink.

## Typography

**Font:** Inter Tight (variable, `assets/fonts/intertight.ttf`, instantiated at weights 400 / 500 / 600 / 700); falls back to `sans-serif` / `sans-serif-medium` below API 26.

**Character:** One condensed grotesk at four weights. Font padding is off and `tnum` is set on every TextView, so times, percentages and index numbers never jitter.

### Hierarchy
- **Headline** (600, 22sp): device name in the header.
- **Title** (600, 17sp): section headings; 30dp above, 12dp below, no eyebrow or kicker.
- **Dial OK** (700, 18sp): the OK label on the dial, anodised-black on warm ink.
- **Input** (400, 16sp): text fields.
- **Body** (500, 15sp): row labels, index cells, toggle labels; now-playing title at 600.
- **Value** (600, 15sp): tabular readouts on the right of value rows (brightness, warmth, volume).
- **Key label** (600, 14sp): text on keys.
- **Note** (400, 13sp, +3dp line spacing, secondary ink): explanations under controls; 13sp/500 for the connection sub-label.
- **Label** (500, 12sp): bottom-nav labels; 12sp/400 for now-playing time and list sub-lines.

### Named Rules
**The Tabular Rule.** Every number is set in tabular figures.

**The No-Eyebrow Rule.** Headings stand alone; spacing (30dp above, 12dp below) does the grouping.

## Layout

- **Page:** single scrolling column, 20dp side padding, 32dp bottom padding; scrollbars hidden.
- **Frame (every tab, fixed):** header (20dp sides, 18dp top, 16dp bottom: name left, lamp + status right) → now-playing strip (16dp side margins, 8dp below) → tab body → hairline → bottom nav (5 equal cells).
- **4-column key grid:** `row()` gives equal cells with an 8dp gutter and 8dp top margin. `spans()` puts keys on the same grid by cell count; a 1-2-1 row (rewind / play-pause / forward, volume down / mute / up) is corrected so its outer keys are exactly one column wide and its edges line up with 4-up rows.
- **Index grids:** `grid(perRow)` uses the same 8dp gutter with a column count fitted to the content: 2 (track lists), 3 (themes), 4 (presets), 5 (playback speeds), 7 (weekdays).
- **Dial:** square, at most 300dp, centred on the vertical axis; arrow cells 26% and OK 36% of its diameter, arrows at 33% reach.
- **Dialogs:** `SedirDialog`, 20dp inset from the screen edge.

## Elevation & Depth

Flat. No shadows anywhere. Depth is tonal: nav-black (#0C0C0C) < anodised-black < field-well < raised-panel < panel-pressed. Pressed states darken or lighten the fill (ripple at 13% white on panels, 20% black on orange); they never lift.

**The Flat Panel Rule.** Separation comes from a one-step tonal change or a 0.75dp hairline, never a shadow.

## Shapes

Gently rounded rectangles for things you press (12dp keys, 14dp strip, 16dp dialog), full circles for the dial, the OK disc, the play button (24dp radius on 48dp), lamps (7dp) and colour swatches (36dp disc in a 48dp cell). Index cells have no shape at all: just a bottom rule. The toggle is a 44 x 24dp slot with 5dp radius and a squared 3dp-radius block, read as a slide switch, not a pill.

## Components

### Keys
- **Shape:** 12dp radius, min height 56dp, 10dp side padding; icon 22dp, label 8dp after the icon.
- **Quiet (default):** raised-panel fill, warm-ink icon and label; ripple 13% white.
- **Primary:** orange fill, on-orange ink; ripple 20% black. Used for the screen's one main action.
- **Marked (live state on a quiet key):** 1.25dp orange stroke, fill unchanged (e.g. light on / off).
- **Held keys** (arrows, volume, rewind/forward, delete) repeat while pressed: first repeat after 420ms, then every 110ms.
- **Bare key:** a 22dp secondary-ink icon in a 48dp cell, circular ripple, no panel; for secondary and destructive list actions.

### Index cells (chips)
- **Style:** no fill; 15sp/500 label centred, min height 48dp, 0.75dp hairline underneath. Labels of the form "07  Vitrin" put the index number in secondary ink.
- **Selected:** the underline becomes a 2dp orange rule, the number turns orange, the name turns white.

### Inputs / Fields
- **Style:** field-well fill, 1dp hairline stroke, 12dp radius, 14dp padding, 16sp/400, single line, hint in hint-ink.
- **Focus:** orange cursor and selection handles, orange 40% selection highlight.

### Toggle
- **Style:** full-width row, min 52dp, label left (15sp/500), slide switch right.
- **Off:** tick-grey slot outline, secondary-ink block on the left. **On:** orange outline and block on the right. Listener fires only on user taps.

### Navigation
- **Style:** 5 equal cells on nav-black under a hairline; 24dp icon over a 12sp/500 label, 10dp vertical padding.
- **Inactive:** secondary-ink icon and label. **Active:** orange icon, warm-ink label.

### Now-playing strip
- **Position:** fixed under the header on every tab.
- **Active:** title 15sp/600 warm ink, time "m:ss / m:ss" 12sp secondary ink plus "paused"/"loading"; 48dp orange play/pause; a seek Scale (40dp) that seeks on release. Polled every 1.5s.
- **Idle:** stays in place, title in secondary ink, play button panel-pressed with a secondary-ink icon and disabled, Scale shows bare ticks with no needle.

### Lamps
7dp disc. Green = connected; orange = needs pairing; hollow secondary-ink ring = connecting / no answer; tick-grey = not connected.

### Dialogs
`SedirDialog`: raised-panel, 16dp radius, 1dp hairline stroke, 20dp inset, warm/secondary ink, orange accent for buttons.

### Scale (signature)
A calibrated tick ruler replacing every slider (seek, brightness, warmth, dim, TV setting values, alarm volume). 50 intervals across the width (6dp end padding): minor ticks 10dp tall, major ticks 18dp every fifth interval (every 10%), 1dp stroke. Ticks left of the needle are lit in warm ink, the rest tick-grey. The needle is a 2.5dp orange line, 30dp tall, round caps. Height 44dp (40dp in the strip). Tap or drag anywhere sets the value; the parent stops intercepting during the drag; each 10% boundary crossed fires a `CLOCK_TICK` haptic; release reports the final value. Modes: idle (ticks only), read-only, input on/off.

### Dial (Remote D-pad)
A raised-panel disc with 72 ticks round its edge (5° apart; the four axis ticks major, 2dp and 12dp long; minor 1dp, 7dp). Arrow keys are 28dp warm-ink line icons on the axes; pressed shows a panel-pressed circle. The centre OK is a warm-ink disc with 18sp/700 anodised-black "OK", pressed to pure white. All five repeat while held.

### Icons
One family in `res/drawable/i_*.xml`: 24dp viewport, 1.75 stroke, round caps and joins, no fill, tinted at runtime (22dp in keys, 24dp in nav, 28dp on the dial).

### Motion and haptics
No animated transitions: tab switches swap visibility, states change instantly. Every tap fires `KEYBOARD_TAP` (keys, held keys on press, chips, swatches, toggles, nav, play). Scales fire `CLOCK_TICK` per 10% step. Material ripple is the only press feedback beyond colour.

### Accessibility
- Targets: keys 56dp, index cells / swatches / play button / bare keys 48dp, toggle rows 52dp.
- Every icon-only control carries a content description (arrows, Back, Home, Menu, Keyboard, Play / pause, tab names).
- Contrast (approx.): warm ink on anodised black 14.6:1; secondary ink on anodised black 6.3:1, on raised panel 5.6:1; on-orange on orange 6.8:1; orange on anodised black 6.5:1. Tick grey (about 2:1) is decorative only; the needle carries the value.
- Language follows the app setting (Turkish or English) through `Hifi.t()`.

### Cited adaptations (finish review, 2026-12-02)
- **Volume is three keys, not a Scale.** The TV home API steps volume (`volup` / `voldown` / `mute`) and cannot report an absolute level, so a needle would show an unknown value. Revisit when Sedir Home exposes `GET /volume`.
- **Remote D-pad keys are icons, not words.** The user looks at the TV; arrow shapes read faster than labels.
- **Selection cells are underlined index cells** (orange rule when selected), not a leading bar.

## Do's and Don'ts

### Do:
- **Do** use the Scale for every value whose level is known; leave the needle off (idle) when there is nothing to show.
- **Do** put keys on the 4-column grid with 8dp gutters; use 1-2-1 spans for a central action between two stepping keys.
- **Do** give each screen at most one orange primary key; mark live state on quiet keys with the 1.25dp orange frame instead.
- **Do** set every number in tabular figures and every text view through `Hifi.text()`.
- **Do** keep the now-playing strip in the same place on every tab, quiet when idle.
- **Do** fire `KEYBOARD_TAP` on every tap.

### Don't:
- **Don't** use green for anything other than the connection lamp.
- **Don't** add shadows, gradients or filled rounded grey cards around content groups; group with headings, spacing and hairlines.
- **Don't** use Material sliders, switches or emoji/glyph icons; use Scale, Toggle and the `i_*` line icons.
- **Don't** mark selection with a one-sided leading bar; use the underline index cell.
- **Don't** put eyebrows or kickers above headings.
- **Don't** draw text in tick grey.
