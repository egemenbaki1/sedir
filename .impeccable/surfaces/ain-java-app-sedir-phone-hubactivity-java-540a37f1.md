---
version: 1
slug: "ain-java-app-sedir-phone-hubactivity-java-540a37f1"
primary_target: "phone/src/main/java/app/sedir/phone/HubActivity.java"
related_targets: []
---

Scope: Sedir phone app shell (Remote, Play, Music, Home, Settings tabs). Mode: Operate.
Audience/job: one-handed on the couch in a dim room, eyes on the TV; control the TV, player, lights, home screen.

## Direction contract
THESIS: The living room's devices read like one precise hi-fi catalogue page: every adjustable value is a calibrated tick scale with a single orange needle. Refuses the category default of rounded grey cards, emoji keys and Material sliders.
OWN-WORLD: Matte anodised black ground #121212, raised panel #1D1D1F, hairline #2A2A2C, warm off-white ink #E8E4DC, secondary ink #8C8880, one Braun orange #FF6A13 (needle, primary key, active tab, changed state), indicator green #3DBE5E only for "connected". Inter Tight, tabular figures everywhere. Line icons, 1.75 stroke, square caps, one family.
STORY: The user sees which TV is connected and what plays, steers with the D-pad without looking, adjusts any value on a scale, and finds every home screen setting on the phone.
FIRST VIEWPORT: Top: room + device name left, green connected lamp right. Now-playing strip with orange play/pause and a seek scale under it (same position on every tab). Centre: D-pad ring on the vertical axis, off-white OK. Below: 4-column row Back / Home / Menu / Keyboard, then media row and volume row. Bottom navigation, 5 tabs, orange active.
FORM: Hi-fi catalogue (own grounded list #5); seed:9ef148a1438bbb6f. Raises: Labanotation symmetry on one axis; Crouwel single 4-column cell grid; gate-board changed state holds orange until seen; Ikeda tabular figures; botanical-folio fixed now-playing position; doujin dense numbered theme grid.
FINISH: unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance

## Cited adaptations (finish review, 2026-12-02)
- Volume stays three keys (down / mute / up) instead of a SES tick scale: the TV home API (`/k?c=volup|voldown|mute`) changes the stream volume step by step and cannot report an absolute level, so a needle would show a value nobody knows. Revisit when Sedir Home exposes `GET /volume`.
- Remote D-pad keys are icons, not words: the user is looking at the TV, and the arrow shapes read faster than labels.
- Selection cells are underlined index cells (orange rule when selected), not a leading bar, to respect the no one-sided border bar floor.
