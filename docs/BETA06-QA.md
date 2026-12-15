# Beta 06 TV interface checks

The signed release was exercised on an Android TV emulator with D-pad events in Turkish and English. This is a software test. A physical remote, panel brightness, viewing distance and OEM standby behavior still need device checks.

## Navigation contract

1. Home opens on apps. Down reaches the dock. Keep frequent actions here. Settings is also available with the Menu key.
2. Settings starts with Theme, Background and Import theme from phone. Preview with Up or Down. OK applies the selection. Back discards the preview.
3. Control centre follows appearance choices. Hold OK on an eligible control to change its dock shortcut. Music controls belong in the player.
4. Personalisation, section visibility, display and smart bulb options follow. Alarm management and product information come last.
5. A photo replaces the painted scene on full-screen themes. Choose Theme background to recover the scene.

## Results

- Captured all 19 bundled home screens in both languages. Recorded app to dock to Settings, theme selection, photo previews and Back in both languages.
- Inspected 13 consecutive gallery previews on Statue. All showed distinct photos. Confirmed a saved photo after relaunch. Also checked custom backgrounds on Rooftop, Warehouse, Disco, Turntable, Anatolia, Mixtape, Synapse and Dawn.
- Dawn initially destabilised the emulator. Rechecked both locales after switching the sky layer to software on the emulator.
- Focused settings text (#14121A on #F1D3A4) has 12.9 to 1 contrast. Secondary text (#D2D2D7 against a light estimate of the dark row, #26252A) has 10.1 to 1. These checks do not guarantee contrast over every moving image.
- 195 unit tests passed. Debug lint reported 0 errors and 152 warnings. Signed distribution APK and bundle built. The APK signing certificate matches beta 05.
