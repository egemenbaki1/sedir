# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users
Households with an Android TV box (e.g. Xiaomi Mi Box S, Chromecast with Google TV) who want one phone app to run the living room: the TV, what plays on it, the home screen, the lights and the alarms. They sit on the couch in front of the TV, often in a dim room, holding the phone in one hand while watching the TV. Audience is worldwide from day one (English default, Turkish fully translated).

## Product Purpose
Sedir is a personal home · phone · TV control centre made of three apps that work together on the local network:
- **Sedir** (phone): remote (D-pad, keyboard, volume, media keys), sending links, videos and whole TV series to the TV, an ad-blocking browser, player control, music, light, screen, theme, alarms, photo album, and every home screen setting.
- **Sedir TV** (TV): player and cast receiver.
- **Sedir Home** (TV): the home screen (launcher) with many themes, a music wall, clock and weather, screensaver album, night mode, smart-bulb scenes and alarms.
Success = "I never reach for the TV remote or open another app; everything in my living room is one thumb away."

## Positioning
Free, open source (GPL-3.0), no accounts, no cloud: the phone talks to the TV directly. One pairing covers the player and the home screen. The home screen publishes its settings as a schema, so every TV setting is on the phone automatically.

## Operating Context
- Phone: one-handed, dim living room, eyes mostly on the TV; glance-and-tap. Remote keys must work without looking (big, stable positions, haptics, press-and-hold repeat).
- TV: 1080p panel viewed from 2–3 m, D-pad remote; Mi Box S has 2 GB RAM.
- Same Wi‑Fi; TV found by mDNS; pairing by QR code or 4-digit code shown on the TV.

## Capabilities and Constraints
- Native Android Views in Java (no Compose); phone minSdk 24, TV minSdk 26. Manrope bundled (OFL).
- Home screen API on :8787 (token), player API on :8686 (token). Protocol documented in `docs/PROTOCOL.md`.
- Smart bulb: Tuya local protocol 3.3; the user supplies the device id and local key (never shipped in code).
- Must not be marketed or designed around piracy; demo content must be own or openly licensed media.

## Brand Commitments
- Name: **Sedir** (the traditional couch facing the TV). Apps: Sedir, Sedir TV, Sedir Home. Chosen 2026-12-02.
- The previous phone remote look (emoji icons, plain dark cards, keycap buttons) was rejected by the owner as low quality; do not reuse it.
- Owner's standing design preferences for the home screen: premium, calm, everything dark (nothing bright), readable from the couch, no mixed icon styles, no stock look.

## Evidence on Hand
No users, reviews, press or metrics. Wallpapers are Wikimedia Commons photos with credits in `docs/WALLPAPER-CREDITS.md`. Do not fabricate testimonials, download counts or ratings.

## Product Principles
1. The phone is the remote first: the most common action is always one thumb away and works without looking.
2. One app, one pairing, everything: no feature of the TV exists only on the TV.
3. Trust by default: no accounts, no tracking, local network only, explicit pairing.
4. Calm, not cluttered: the product removes noise from watching; its own UI adds none.

## Accessibility & Inclusion
Phone touch targets ≥ 48 dp, works in dark rooms, follows system font size (sp). TV text readable from 2–3 m with visible D-pad focus. Full English/Turkish localization with room for longer strings.
