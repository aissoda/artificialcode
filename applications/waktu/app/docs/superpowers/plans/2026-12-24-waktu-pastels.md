# Waktu R3 — Pastel themes implementation plan

**Goal:** Add Sakura, Peach, Lagoon, Sand and Moonlight to the existing three themes.
**Owner:** w1:p4 implements and verifies in `applications/waktu/app`; w1:p2 reviews.
**Design:** Approved 24 December 2026. Use the existing Kotlin/Compose appearance store,
theme resolver and Settings callbacks. No new dependencies or separate theme state.

| Name | Stored key | Accent seed | Pastel | Light background | Dark background |
|---|---|---|---|---|---|
| Sakura | sakura | #C77D94 | #F8D5DF | #FFF7F9 | #26171D |
| Peach | peach | #D88F6D | #FFDCC8 | #FFF8F4 | #281B16 |
| Lagoon | lagoon | #409E9A | #BFEAE5 | #F3FBFA | #102322 |
| Sand | sand | #B09568 | #EFE0C5 | #FCF9F3 | #241F16 |
| Moonlight | moonlight | #7989B8 | #D5DCF5 | #F6F7FC | #151A2A |

### 1. Preference compatibility and palette coverage

- [ ] Extend `src/test/kotlin/com/waktu/app/data/preferences/PreferencesSanitizeTest.kt`
  to check eight distinct keys, each mapping to its named theme, and Sage fallback
  for missing/unknown values. Run the focused test and confirm the new cases fail first.
- [ ] Under `src/main/kotlin/com/waktu/app`, extend `data/preferences/AppearanceStore.kt`
  and `ui/Theme.kt`. Keep Sage default and all legacy keys and palettes. Extend
  `colorsFor` for both light and dark per theme; retain System mode. Update exhaustive
  mappings in `ui/Screens.kt` and both EN/MS `src/main/res/values*/strings.xml` together.
- [ ] Verify all 16 schemes including foreground/background pairs. Use deeper or
  lighter accent variants where necessary for text (4.5:1) and controls (3:1).
  Check actual rendered surface roles, not just the seed colours.

### 2. Selection and appearance

- [ ] In `ui/Screens.kt`, show eight labelled swatch buttons in two columns,
  four rows in table order after Sage, Sky, Lavender. Use a checkmark, outline
  and accessible selected state. Allow wrapping/stacking on narrow screens or
  large fonts. Preserve 48dp targets and call the existing `setTheme` path.
- [ ] Verify theme changes reach existing navigation, Knowledge panes, calendar,
  prayer artwork, cards, buttons and active indicators. Use coordinated shades
  for each family. Preserve the Quran paper surface, focus and reader font.
  Keep the separate R3 layout, wave, glass and Notes work out of this theme task.

### 3. Evidence for PM review

- [ ] Run focused tests, then JDK 17 `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`.
  Compare with R2.1 (172 tests, 0 lint errors, 28 warnings). Report counts, failures,
  changed paths, APK paths and SHA-256 hashes to w1:p2.
- [ ] On Android if available, verify switching, relaunch persistence, system mode
  changes, large type, EN/MS, existing selections and reader contrast. Supply
  screenshots or explicitly list blocked checks. Leave Downloads APK for PM review.
