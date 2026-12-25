# Waktu handoff — WKT-R4 checkpoint (2026-12-25)

Owner: worker `w1:p4`, reports to PM `w1:p2`. Development root is
`artificialcode/applications/waktu/app`; the compatibility symlink under
`applications/waktu` is not a development path. The `.superpowers` ledger is
outside the authorized app root and was not modified.

## WKT-R4 implementation evidence

| Area | Result | Evidence |
|---|---|---|
| A+B — shell wave and dock | PASS (host) | Fixed shell wave begins at 40% viewport; selectors remain transparent with header-only indicators. Dock retains measured safe-area placement, 90% themed fill, opaque content, focus hiding and Quran-paper underlap. |
| C+D — Knowledge/Quran | PASS (host) | Pager-owned long-press drag targets visible cells, latches edge paging and commits global reorder; six-pane normalization migrates legacy four-pane data. One vertical landing scroll owner preserves inline Notes and dock clearance. Search/drawer, localized page position, Search Surah and reader clearance are wired. |
| E — timetable type | PASS (host) | Added `WaktuType.time = 20.sp`; only displayed timetable times use it, while prayer names retain existing roles. |
| F — Fardhu volume | PASS (host) | Simple cog `AlarmOptionsDialog` has independent 0–100 draft volume, Save/Cancel semantics and existing per-prayer persistence callback; regression test covers all five obligatory prayers and mute. |
| G — theme swatches | PASS (host) | Eight swatches use sharp overlapping rear primary/front pastel squares with selected state and existing accessible hit targets. |

## WKT-R4 host verification

Non-clean command from the actual development root:

`JAVA_HOME=/home/amjad/.local/share/waktu/jdk-17 ./gradlew --offline lintDebug assembleDebug assembleRelease assembleDebugAndroidTest --console=plain`

- **BUILD SUCCESSFUL**, 127 tasks.
- **Tests:** 34 suites, **192 tests**, 0 failures, 0 errors, 0 skipped
  (`testDebugUnitTest` passed separately after the final code changes).
- **Lint:** **0 errors, 30 warnings, 1 hint**. Obvious R4 regressions were
  removed; remaining warnings are existing dependency/UseKtx/plurals/API and
  Compose frequently-changing-value categories.
- **Debug APK:** `build/outputs/apk/debug/Waktu-debug.apk`, 25,768,454 bytes,
  SHA-256 `bbbc017d1465d9f0a5a68ef18b90fa8c75455238d35e1b1d4de269426bb30a08`.
- **Unsigned release:** `build/outputs/apk/release/Waktu-release-unsigned.apk`,
  9,974,302 bytes, SHA-256
  `18130349e23313997a98b7cf2d5619215d4ff93c7f392ea360ecdf0e8b519101`.
- Preserved signed RC was absent locally after assembly. Downloads source was
  verified against the expected SHA-256 before copying, then restored locally:
  `build/outputs/apk/release/Waktu-release-signed.apk`, 10,015,157 bytes,
  SHA-256 `26c9ad633473d5074686d0d2bd826dee4a9d87b953395d5e308144872264f9e8`.
  No signing or overwrite occurred.

## R4 device gate

`/home/amjad/Android/Sdk/platform-tools/adb devices -l` has no attached
device/emulator. Visual screenshots, TalkBack, rotation, API matrix, alarm
delivery, compass and final device interaction remain **BLOCKED**, not claimed
as accepted.

---

# Waktu handoff — WKT-R3-FULL local RC (2026-12-24)

Owner: worker `w1:p4`, session `ses_d5a284406ffeJjhr1nEy0e0alr`, reports to
PM `w1:p2`. This record covers the WKT-R3-FULL implementation, host QA and
local release-candidate preparation. No APK was published, installed, or copied
to Downloads.

## WKT-R3-FULL implementation evidence

| Area | Result | Evidence |
|---|---|---|
| A — typography and controls | PASS (host) | `ui/Theme.kt` WaktuType roles are 20/17/16/15/14/13/11 sp; reader font controls and Arabic rendering remain separate. Settings uses FilterChip controls; prayer names/times use the 17 sp tab role. |
| B — dock | PASS (host) | `WaktuApp.kt` retains measured safe-inset clearance, anchored capsule geometry, translucent themed fill, opaque icons/text and focus-mode hiding. |
| C — selectors and waves | PASS (host) | Shared selectors, static asymmetric pastel separation and duplicate-header/action removal are implemented for the requested screens; Qiraah paper/focus/Back behavior is preserved. |
| D — Knowledge and Notes | PASS (host) | Four equal Knowledge cards, reorder persistence/hidden-slot mapping, Notes CRUD/filter/completion persistence and legacy store handling are covered by repository/view-model tests. |
| E — navigation/search | PASS (host) | Drawer/search routing, direct Quran chapter and planner entry targets, one saved query+origin return context, Back priority, dock clearing, request consumption and repeat/restore tests pass. Invalid Quran launches now perform a programmatic reader reset without invoking search Back. |

## WKT-DBG-A–G checklist evidence

| Checklist areas | Result | Evidence/limitation |
|---|---|---|
| 01–02, 08, 20 — build, lifecycle, permissions, API/lint | PASS (host) / BLOCKED (device) | Clean JVM/lint/build checks pass; no adb device/emulator is attached for API matrix, lifecycle and permission runtime checks. |
| 03–04, 16–17 — timetable, place/time, persistence | PASS (host) / BLOCKED (device) | Existing unit/regression coverage passes; physical timezone, location and interruption scenarios remain device-only. |
| 05–07 — alarms/audio/notifications | PASS (host) / BLOCKED (device) | Existing alarm/audio tests pass; physical delivery, reboot, idle and lock-screen checks require a device. |
| 09–13 — calendar/planner/qibla/reader/Knowledge/Notes | PASS (host) / BLOCKED (device) | Host tests cover planner, reader logic, reorder, Notes and search transitions; Qibla sensor, TalkBack and visual/device interaction remain blocked. |
| 14–15, 18–19 — themes, layout, accessibility, stress/privacy | PASS (host) / BLOCKED (device) | Theme contrast, navigation and persistence tests pass; 320–840 dp, 200% type, rotation, TalkBack, battery/leak and stress runs require a device. |

## Version compatibility

`build.gradle.kts` remains `versionCode = 1`, `versionName = "0.1.0"`.
No persisted preference or DataStore key migrations were introduced by R3;
legacy route, theme, planner, reader and alarm data are read in place. The
local RC requires a matching application ID and signing certificate for
in-place testing. Upgrade behavior has not been verified on a device.

## Final host verification and local RC

Command from `applications/waktu/app`:

`JAVA_HOME=/home/amjad/.local/share/waktu/jdk-17 ./gradlew clean testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest --console=plain`

- **BUILD SUCCESSFUL**, 135 tasks.
- **Tests:** 34 suites, **187 tests**, 0 failures, 0 errors, 0 skipped.
- **Lint:** **0 errors, 32 warnings**; no suppressions or dependency upgrades.
- **Signed RC:** `build/outputs/apk/release/Waktu-release-signed.apk`,
  10,015,157 bytes, SHA-256
  `26c9ad633473d5074686d0d2bd826dee4a9d87b953395d5e308144872264f9e8`.
- **Debug APK:** `build/outputs/apk/debug/Waktu-debug.apk`, 24,885,555 bytes,
  SHA-256 `3d72a79418747574ff220e70e971d473daa38df075b4f356294e0087de3a959b`.
- **Unsigned release:** `build/outputs/apk/release/Waktu-release-unsigned.apk`,
  9,959,206 bytes, SHA-256
  `cf34c81d4555009021a98257c92cbcda9aed97a9f4cfba85d6f911570fbc8cd9`.
- `scripts/sign-release.sh` verified v2/v3 signatures with one signer.
  Certificate DN: `CN=Waktu Release, OU=Waktu, O=Waktu, L=Kuala Lumpur,
  ST=Kuala Lumpur, C=MY`; certificate SHA-256
  `db5349cbd494c2902e6580b2bfaff9797f07a6a07afbaa80009efe53b6fae257`.

## Device acceptance gate

`/home/amjad/Android/Sdk/platform-tools/adb devices -l` lists no
device/emulator. Runtime switching, direct search launches, TalkBack, rotation,
API coverage, alarms, compass and screenshot evidence remain **BLOCKED**, not
claimed as accepted. Downloads remains untouched.

---

# Waktu handoff — WKT-UI-R2.1 checkpoint (2026-12-24)

Owner: worker `w1:p4`, session `ses_d5a284406ffeJjhr1nEy0e0alr`, reports to PM
`w1:p2`. Scope was `applications/waktu/app/`; the only write outside the app
was the user-authorized copy of the verified debug APK to
`/mnt/c/Users/Amjad/Downloads/Waktu-debug.apk`.

## R2 current scope (A–G)

- **A. Icons:** `WaktuApp.kt`, `KnowledgeScreen.kt` and `QiraahScreen.kt` no
  longer use monograms or placeholder glyphs. Added Lucide-style outline vectors
  in `src/main/res/drawable/`: `ic_home`, `ic_qiraah`, `ic_salah`,
  `ic_settings`, `ic_browse`, `ic_notes`, `ic_recents`, `ic_learnings`,
  `ic_baitulhikmah`, `ic_muktayat`, `ic_sound_on/off`, `ic_alert_on/off`,
  `ic_vibrate_on/off`, `ic_toggle_on/off`, `ic_drag`, `ic_focus_enter/exit`,
  `ic_bookmark`, `ic_bookmark_filled`, `ic_bookmark_plus`, `ic_chevron_left/right`.
  Removed superseded `ic_gear`, `ic_muted`, `ic_sound`. Dark launcher PNGs,
  `mipmap-anydpi-v26/ic_launcher.xml` and notification
  `ic_launcher_foreground.xml` were preserved.
- **B. Floating dock:** `WaktuApp.kt` uses a floating bottom-centre four-item
  dock with true semicircular ends (`RoundedCornerShape(percent = 50)`), 16 dp
  side margins, 12 dp above the safe bottom inset, subtle tonal/shadow
  elevation and no border. Every destination has a proper icon and label;
  selected item uses accent color, medium/semibold weight and `Role.Tab`
  selectable semantics. Its measured height is reported to screens for content
  clearance, and it hides while Qiraah reader focus is active.
- **C. Shared header selector:** `ui/WaktuTabSelector.kt` is borderless and
  transparent with 20 sp labels, selected semibold accent vs secondary medium,
  faint tinted vertical separators only (no underline), 48 dp minimum rows and
  accessible selected `Tab` semantics. Applied to Salah (Adzan/Qibla), Qiraah
  (Knowledge/Quran), AzanHome Expanded (Time/Alarm) and Settings View
  (Simple/Expanded), Language, Theme and Display mode.
- **D. Simple timetable:** `ui/AzanHome.kt` uses a single horizontal row on
  normal-width phones: the prayer name is stacked above its 20 sp semibold time
  on the left and five 48 dp controls appear to the right in order Sound, Alert,
  Vibrate, prayer switch and gear. The layout wraps the controls below only
  when measured width/font scale cannot fit the row (compact widths or large
  type); 48 dp targets are retained in both layouts. Simple view uses reduced
  outer/card horizontal insets (8 dp / 4 dp) while Expanded keeps its original
  spacing. Each inline control updates its own state immediately with
  checked/on-off semantics and icons; Sound uses `playsSound` so zero volume
  never shows audible-on; Sound/Alert/Vibrate are disabled when the row is OFF
  or the master switch is muted, while the gear stays available. Master mute is
  labeled “Mute All”; the mute section no longer includes an Open Settings
  button. Expanded layout is preserved.
- **D1. Per-prayer recording and advance alert:** `alarm/AlarmSettingsStore.kt`
  performs atomic DataStore edits (`toggleSound`, `toggleVibrate`,
  `setAlertEnabled`, `setLead`, `setPrayer`, `setReminder`,
  `useAzanRecording`) using the latest stored state to avoid lost rapid edits.
  Sound and vibration toggle only their own component and preserve volume/other
  options. A persisted `SoundKind` (legacy chime vs azan recording) preserves
  the sound choice across sound off/on, vibration changes, row/master mute and
  restart. Explicitly selecting an azan file calls `useAzanRecording` so that
  prayer/all surfaces use the recording, converting chime rows (including muted
  remembered modes) to azan without changing volume/lead. Volume 0 remains
  silent (`playsSound == false`) and persisted across alert/vibration/mute and
  restart until a deliberate Sound enable restores a positive volume (100 when
  saved volume was 0). Alert toggles only the early notification: disabling
  sets lead to 0 while official reminder remains and remembers the last
  positive lead (1–30 min); enabling restores that memory or prompts minutes
  when none was chosen; setting a minute choice persists it.
  `alarm/AzanAudioStore.kt` keeps the legacy shared recording as fallback and
  adds per-prayer overrides (`AzanAudioRecords`), keeps persisted URI grants
  while any shared/per-prayer selection references them, and releases only
  unreferenced grants. `PrayerAlarmService.kt` and preview resolve the target
  prayer's recording. The Simple gear dialog now offers only the local recording
  picker and advance-alert minutes, while Expanded retains legacy modes/volume.
- **E. Quran reader:** `QiraahScreen.kt` draggable tools/exit now use matching
  pill-shaped elevated capsules, proper 32 dp outline icons in 48 dp buttons and
  clamping after resize. Opacity helpers in `QiraahReaderLogic.kt`: focus exit
  idle 55% / active 100%; focus tools 100%; normal tools 80% idle / active 100%.
  Surah artwork and fallback are centered within the full row at 74% width.
  First-verse Bismillah is split for display only into a centered opening line,
  one blank line, then the remaining ayah on the right, handling both diacritic
  variants in `uthmani.txt`; Al-Fatihah keeps its numbered first ayah and
  At-Tawbah has no added opening. Quran assets, verse identities, bookmarks and
  page anchors are unchanged.
- **F. Visual refinements:** Settings segmented choices use the shared selector;
  Knowledge pane monograms are replaced by icons; Hijri calendar prev/next are
  48 dp accessible icon buttons with content descriptions, and date cells have
  selected/date semantics, 12 dp corners and larger vertical padding; planner
  date/add/edit actions have 48 dp targets, rounded tonal entry cards and
  refined dialog spacing with full-width title field; Qibla page/card headings
  use refined hierarchy and spacing. Collection filter chips are retained.
  EN/MS `strings_waktu.xml` parity is 251 unique keys each; target sizes and
  dark/light theming preserved.
- **G. Tests:** Added `alarm/AzanAudioRecordsTest.kt` (fallback, per-prayer
  overrides, URI references/removal, state lookup) and cases in
  `PreferenceRestartTest.kt` for immediate persisted sound/vibration toggles,
  alert-only toggle with remembered positive lead, explicit lead changes and
  restart, plus R2.1 regressions for preserved legacy chime across sound/vibrate/
  row/master mute/restart, explicit recording replacing chime, shared recording
  conversion including muted rows, and zero-volume silence/deliberate enable.
  `ui/QiraahReaderLogicTest.kt` covers all 114 chapters / 112 displayed
  Bismillah splits with exact rejoined text, markers, opacity helpers, clamping
  and surface behavior.

## R2.1 actual verification (2026-12-24)

Command from `applications/waktu/app`:

`JAVA_HOME=/home/amjad/.local/share/waktu/jdk-17 ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain`

- **BUILD SUCCESSFUL** in 1m 16s (103 tasks).
- **Focused test pass:** `./gradlew --offline clean testDebugUnitTest --tests '*PreferenceRestartTest' --console=plain` also passed (after refreshing Gradle/KSP snapshot cache).
- **Tests:** 32 suites, **172 tests**, 0 failures, 0 errors, 0 skipped
  (R2 baseline 168; +4 R2.1 regressions).
- **Lint:** **0 errors, 28 warnings** (unchanged baseline categories): 19
  UseKtx, 2 PluralsCandidate, 2 GradleDependency, 2 FrequentlyChangingValue,
  and one each AndroidGradlePluginVersion, ObsoleteSdkInt, InlinedApi. No
  UnusedResources and no suppressions.
- **Debug APK:** `build/outputs/apk/debug/Waktu-debug.apk`, 24,780,449 bytes,
  SHA-256 `9750c9688af61133f348aa9d8dfde35b518f235c84bbf736a6d8d6a67b37ba6a`.
- **Unsigned release APK:** `build/outputs/apk/release/Waktu-release-unsigned.apk`,
  9,919,982 bytes, SHA-256
  `440f467dd63c29935ad5cc8d39c77a0b71af2aec9fa2fcea445ff054befae873`
  (unsigned, not copied to Downloads).

## Current Downloads delivery (debug only)

`/mnt/c/Users/Amjad/Downloads/Waktu-debug.apk` was overwritten only after
verifying the existing file was still the prior R2 build (SHA-256
`e31ac5599a2e84d855ecca39a5b3adb5046f82810928a3eebd4ff94e090728d6`,
25,419,074 bytes). The verified R2.1 debug APK was copied with user
authorization. Source and destination match exactly: **24,780,449 bytes**,
SHA-256
`9750c9688af61133f348aa9d8dfde35b518f235c84bbf736a6d8d6a67b37ba6a`.
No unsigned or signed release was copied. Older `Waktu.apk` notes under the
historical sections are separate historical builds, not this checkpoint.

## Outstanding device-only checks

`adb devices -l` lists no device/emulator. Host build, tests and lint passed,
but these remain unverified on hardware: launcher masks/launch on a real
launcher; Compose visual layout in light/dark, compact widths and 200% type;
TalkBack labels, 48 dp touch targets, focused/selected semantics and draggable
reader capsules; rotation/process restart of navigation, planner, settings,
reader controls and saved bookmarks; Qibla sensor release on tab disposal;
real/preview per-prayer azan audio, persisted URI grants, missing-file fallback,
vibration, zero-volume/zero-lead behavior and system-volume isolation; advance
alert delivery/cancellation, reboot/screen-off delivery, and locked-screen
notification behavior.

# Superseded R1 handoff (historical; not current)

Owner: worker `w1:p4`, reports to PM `w1:p2`. Scope was `applications/waktu/app/`;
the only write outside the app was the user-authorized copy of the verified debug
APK to `/mnt/c/Users/Amjad/Downloads/Waktu-debug.apk`.

## Current scope

- **Navigation/Qiraah (A):** `src/main/kotlin/com/waktu/app/WaktuApp.kt` and
  `ui/{SalahScreen,QiblaTabScreen,QiraahScreen}.kt`. Home | Qiraah | Salah | Settings
  routes, legacy adzan/qibla/salah restoration, saved Qibla tab, Qibla composition
  disposal when hidden, and Qiraah background/theme restoration.
- **Timetable/alarms (B):** `ui/{Screens,AzanHome,AlarmSettingsViewModel}.kt`,
  `alarm/{AlarmSettingsStore,PrayerAlarmService,AlarmIntents}.kt`, and
  `data/preferences/AppearanceStore.kt`. Settings → View → Adzan timetable exposes
  Simple (default) and Expanded, persisted. Expanded retains the original Time/Alarm
  selector and Optional/Fardu labels. Simple has a working 48 dp per-prayer switch
  beside a 48 dp gear for every time (`AzanHome.kt` `TimeRow`), plus the universal
  mute control above rows. Row switches reflect each prayer's own OFF/enabled config
  and are disabled while the master is muted, so a global mute cannot accidentally
  re-enable a row; the gear stays enabled for deliberate configuration. The row
  switch uses `onToggleAlarm`/`setPrayer`, restoring the remembered non-OFF mode;
  gear state descriptions report row config (including Off), separate from the
  global Muted state. Per-prayer volume 0–100, vibration and lead 0–30 persist and
  reach preview/real delivery with `MediaPlayer.setVolume`; system volume is never
  changed.
- **Home planner (C):** `data/preferences/PlannerStore.kt` and
  `ui/{Agenda,HomeTabScreen,CalendarViewModel}.kt`. Fully local/offline, date-keyed
  JSON in Preferences DataStore with nonblank-title validation, add/edit/delete,
  optional time/all-day ordering, date isolation, restart persistence, and preserved
  calendar/prayer display.
- **Launcher icon (D):** `src/main/res/drawable-xxxhdpi/ic_launcher_waktu_dark.png`
  and `ic_launcher_waktu_monochrome.png`, `res/mipmap-anydpi-v26/ic_launcher.xml`,
  and `res/values/colors.xml` background `#01434C`. Artwork is centered inside the
  adaptive 66 dp safe zone using the supplied Dark source; previews showed no mask
  clipping or distortion. Notification `res/drawable/ic_launcher_foreground.xml` is
  untouched. No new dependencies or services.
- **Strings/tests:** `src/main/res/values/strings_waktu.xml` and
  `values-ms/strings_waktu.xml` remain EN/MS-parity (241 keys each); 25 confirmed
  unused superseded keys were removed from both locales without suppressions.
  `adzan_alarm_toggle` now reads “%1$s reminder”/“Peringatan %1$s” for the row
  switches. Added focused OFF→restore test in
  `src/test/kotlin/com/waktu/app/PreferenceRestartTest.kt`
  (`individualOffRestoreKeepsNonFullModeVolumeAndLeadAcrossRestart`: AZAN, lead 17,
  volume 0, individual off, master mute/unmute does not re-enable it, restore and
  restart preserve all options).

## Actual verification (2026-12-24)

Command from `applications/waktu/app`:

`JAVA_HOME=/home/amjad/.local/share/waktu/jdk-17 ./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --console=plain`

- **BUILD SUCCESSFUL** (103 tasks, 1m 1s).
- **Tests:** 31 suites, **160 tests**, 0 failures, 0 errors, 0 skipped (159 before
  R1; +1 focused restore test).
- **Lint:** **0 errors, 28 warnings** — reduced from 53 by removing the 25 unused
  resource warnings; no suppressions. Remaining are existing 19 UseKtx,
  2 PluralsCandidate, 2 GradleDependency, 2 FrequentlyChangingValue, and one each
  InlinedApi, AndroidGradlePluginVersion, ObsoleteSdkInt.
- **Debug APK:** `build/outputs/apk/debug/Waktu-debug.apk`, 25,371,895 bytes,
  SHA-256 `89da81e28bc6d6939ba0288a928202bba2227b788a1bd681f12104cd4443cac2`.
- **Unsigned release APK:** `build/outputs/apk/release/Waktu-release-unsigned.apk`,
  9,901,098 bytes, SHA-256 `2faf9d224c270ef818682f9f391f4500d1c0694e2aac7f00be9bf29be5eb4fa2`
  (not signed, not copied to Downloads).

## Current Downloads delivery (debug only)

`/mnt/c/Users/Amjad/Downloads/Waktu-debug.apk` was copied from the verified
`build/outputs/apk/debug/Waktu-debug.apk` with explicit user authorization. Source
and destination match exactly: **25,371,895 bytes**, SHA-256
`89da81e28bc6d6939ba0288a928202bba2227b788a1bd681f12104cd4443cac2`. This replaces
the older `Waktu-debug.apk` recorded in historical notes below (old SHA-256
`23fc0f...`); older `Waktu.apk` delivery/hash notes below are historical builds,
not this checkpoint's artifact. No signed release or unsigned release was copied.

## Outstanding device-only checks

`adb devices -l` lists no device/emulator. Host build, tests and lint passed, but
these remain unverified: launcher masks/launch on a real launcher; Compose visual
layout in light/dark and at 200% type/narrow screens; TalkBack labels and 48 dp
touch targets for the Simple row switch/gear and universal mute; rotation/process
restart of navigation/planner/settings; Qibla sensor release when leaving the tab;
real/preview alarm audio, vibration, zero-volume/zero-lead delivery and system-volume
isolation; reboot and screen-off reminder delivery.

# Historical build checkpoints (pre-WKT-UI; not current delivery)


Resume here before starting or reassigning work. Verify current Herdr identities,
inspect existing files and reconcile outstanding work with the worker first.

## WKT-9 task (historical)

**WKT-9 review — hold release:** PM verified offline clean build, lint, debug/release assembly and Android test APK assembly (135 tasks); 107 JVM tests in 20 suites passed without failures/errors/skips. Eight instrumentation cases compile but have not run; adb lists no device. Downloads remains the signed WKT-8 release below.

Worker `w1:p4` owns the next corrections: prevent reads, edits and alarm cancellation against transient empty places during migration; retry failed legacy preference reads without marking migration complete; do not treat an invalid legacy zone as confirmation of the fallback zone; preserve the user's default when selecting a new active zone and avoid duplicates from concurrent selections. Verify last-place deletion persists across restart, then PM reviews before signing. Usage snapshot (input/output/reasoning/cache read/cache write): PM 533,826/25,898/634/8,046,945/0; worker 7,393,065/316,717/284,228/49,071,952/0.

**WKT-8 delivered:** `C:\Users\Amjad\Downloads\Waktu.apk`, SHA-256 `ca29f13d6510bd48d6948ab85726e8561248a7de05a3086853bc8e85605648e8`, same verified signing certificate as WKT-7. Includes per-kind modes, independent advance reminders, local recording selection and preview. PM corrected an additional master-toggle upgrade path that overwrote existing prayer choices. Final offline clean build, lint, debug/release assembly passed; 107 JVM tests across 20 suites, no failures/errors/skips. Source and delivered APK hashes match. ADB device list empty; no phone upgrade or alarm/audio proof.

**Next:** worker `w1:p4` assigned WKT-9 named registered places, default/active/favourites, migration from previously selected/favourite zones, and integration tests. PM review saved place lifecycle, current zone and alarm consistency before signing. Remaining calendar, GPS, UI/localization and hardware gates below still open. PM/worker usage counters (input/output/reasoning/cache read/cache write): 527,833/24,453/634/7,330,815/0 and 7,218,435/292,742/267,137/41,960,157/0. No remaining provider quota measurement.

## Earlier WKT-8 review

**WKT-8 review, before release:** PM reran offline `clean testDebugUnitTest lintDebug assembleDebug assembleRelease`: build passed; 20 suite reports, 102 tests, no failures/errors/skips. Downloads hash independently confirmed `609914528c2a20bc700d55749144d9da55784bf22852928f921c9bff94b1f127`: this is the expected WKT-7 delivery below, not an unexplained edit. Do not overwrite during review.

Worker `w1:p4` owns corrections: preserve existing audible chimes when upgrading (never silently convert enabled chime to missing full recording), honor legacy three-part persisted delivery claims when checking a lead-zero event, handle denied/lost audio focus, and clean up document grants while retaining a working recording on invalid replacement. Next PM action: verify upgrade regression tests and fresh build; on-device upgrade/audio, offline screen-off delivery, and dismissal are still unverified. Session counters input/output/reasoning/cache-read/cache-write at review: PM 515,976/22,200/615/6,315,321/0; worker 7,059,325/279,790/256,100/37,919,705/0.

**Latest delivery — WKT-7:** PM ran an offline clean build, lint, both APK builds and unit test task (104 tasks; 19 suite reports, 92 tests, zero failures/errors/skips). PM signed and replaced `C:\Users\Amjad\Downloads\Waktu.apk` after confirming the previous file's expected digest and same signer. Delivered SHA-256 `609914528c2a20bc700d55749144d9da55784bf22852928f921c9bff94b1f127`, certificate SHA-256 `db5349cbd494c2902e6580b2bfaff9797f07a6a07afbaa80009efe53b6fae257`. Includes independent display mode, Room v1→v2 migration, persistent delivery claim, cache revalidation, seven-day schedule and offline refill. No phone listed by adb. No Android migration, installation, audio delivery, or reboot test claimed. Current reminder sound is the original chime.

**Next:** WKT-8 assigned to `w1:p4`: independent per-prayer modes, optional times, pre-reminders, actual local recording selection, preview/dismiss and exception-path cleanup. PM to verify tests and existing-install behavior before next signed update. Earlier remaining product gaps below still apply. Session counters at dispatch, input/output/reasoning/cache read/cache write: PM 511,800/20,854/603/5,801,204/0; worker 6,532,080/228,111/219,595/25,330,697/0. Provider quota not available.

## Previous checkpoint

**Current checkpoint (supersedes earlier entries below):** WKT-6 produced the first signed APK, `/mnt/c/Users/Amjad/Downloads/Waktu.apk`, SHA-256 `4cebeae9103ef918b05df4b41032389c1c841007d59e856b4ed62765fff2b028`. PM matched the source/destination hashes and verified APK v2/v3 signatures. The worker reported 79 JVM tests and 9 lint warnings for that build. No device connected. It is a working build artifact, not evidence of reliable on-phone delivery.

- **Changes since that APK:** independent Follow system / Light / Dark preference alongside the palette, English and Malay mode labels, and settings state no longer reset by alarm status changes. `testDebugUnitTest lintDebug assembleDebug assembleRelease` passed offline (81 tests in that snapshot, zero failed/skipped). The Downloads APK does not yet include these changes.
- **In progress:** worker `w1:p4` owns alarm and Room changes (WKT-7): persist delivery claims, reconcile against official cached trigger before delivery, seven-day offline refill, revocable exact-alarm access. PM next: review data migration, duplicate/dismissal behavior, build/test evidence and manifest; run integrated clean build before signing a replacement. Do not copy a mid-edit artifact.
- **Remaining product gaps:** optional prayer/pre-reminder modes and licensed full azan, registered named/default places and live accurate zone mapping, confirmed/provisional calendar occasions and day selection, full bilingual UI and reference composition. Review each against original scope. Add instrumentation coverage; install and exercise when a device becomes available. Physical screen-off/closed-process alarm, reboot, permission denial, compass orientation and accessibility remain open.
- **Usage checkpoint** (session input/output/reasoning/cache-read/cache-write): PM 407,911 / 19,249 / 595 / 5,414,870 / 0; worker 6,389,808 / 213,402 / 197,666 / 21,665,224 / 0. Worker pane 124.5K (62%) context; provider quota unknown.

## Earlier milestones

- PM: `w1:p2`, integration and `app/docs/`. Worker: `w1:p4`, WKT-2 build and source.
- Template copied into `~/vibedev/applications/waktu/`; `diff -qr project-template applications/waktu` initially returned 0.
- Android build root: `app/`. WKT-1 accepted as a build milestone. PM ran `JAVA_HOME="$HOME/.local/share/waktu/jdk-17" ANDROID_HOME="$HOME/Android/Sdk" ./gradlew --offline --no-daemon lintDebug testDebugUnitTest assembleDebug assembleRelease`: successful, 97 tasks; unit tests NO-SOURCE. Debug APK and unsigned release APK exist, `aapt2` confirmed `com.waktu.app` min 26/target 37. `adb devices -l` found no device. No runtime verification.
- Keep the working pins: JDK 17, Gradle 9.6.0, AGP 9.5.3 (deviation from 9.4.1; reassess if Kotlin plugin compatibility causes issues), Kotlin 2.5.0, compile SDK 37.1, Compose BOM 2026.12.00, Navigation 3 1.2.2.
- Next action: worker implementing WKT-2. PM review the first usable zone selection → official fetch → offline display path, require actual test counts and evidence that corrupted updates preserve cached data. Inspect parser against August `Ogos` and December `Dis`. No release delivery until WKT-6.

## Remaining gates, in order

1. WKT-2: official zone directory, JAKIM validation, manual locations and offline Room cache. Independently compare WLY01 and an East Malaysian zone; check usage conditions and future-year availability. Malformed data never replaces valid rows.
2. WKT-3: deterministic dated AlarmManager alarms, licensed local sound, permission status, dismissal, reboot, zone-change and duplicate suppression. Prove delivery with app closed, screen off and network disabled on a phone.
3. WKT-4: registered/favourite zones, safe GPS confirmation, countdown, settings, persistent Calendar | Azan Times | Settings navigation; reference composition with Sage/Sky/Lavender in light and dark.
4. WKT-5: sourced Malaysian Hijri calendar and true-north Qibla compass, handling uncertain data and sensor accuracy explicitly.
5. WKT-6: clean build, unit/instrumentation/device results, permissions and limitations, signed installable APK. Verify signature and SHA-256 before and after copying to `/mnt/c/Users/amjad/Downloads/Waktu.apk`. Preserve existing unrelated files.

## Source evidence

Worker R1: Perak Mufti [Zon 2 PDF](https://mufti.perak.gov.my/images/waktu_solat/2026/Zon%202%202026.pdf)
and [JAKIM PRK02 year response](https://www.e-solat.gov.my/index.php?r=esolatApi/takwimsolat&period=year&zone=PRK02)
matched on 2026-01-01: Imsak 06:00, Subuh 06:10, Syuruk 07:21, Zohor 13:22, Asar 16:45, Maghrib 19:17, Isyak 20:32;
Hijri 1447-07-11. Dhuha was not a PDF column. One zone/date, not nationwide verification.

PM compared all 365 dated rows in each Mufti WP 2026 timetable ([Kuala Lumpur/Putrajaya](https://muftiwp.gov.my/images/falak/takwim/jadual-waktu-solat/KL-dan-Putrajaya/JADUAL_WAKTU_SOLAT_2026_WP_KL_PUTRAJAYA.pdf), [Labuan](https://muftiwp.gov.my/images/falak/takwim/jadual-waktu-solat/Labuan/JADUAL_WAKTU_SOLAT_2026_WP_LABUAN.pdf)) against JAKIM annual responses WLY01 and WLY02. Date-keyed comparison passed: 730 rows, all seven printed times matched to the minute. Source publications may share underlying almanac data. Dhuha and Hijri dates were not covered by this comparison. No PDF bundled.

## Usage tracking

PM pane at WKT-1 dispatch showed 94,712 context tokens (24%). This is context occupancy, not cumulative billing or remaining provider quota. At each milestone and before context compression or interruption, record the visible usage, task owner, verified outputs, blockers, and exact next action here.

Prior SDK license blocker resolved in worker session; PM confirmed SDK license file and working build.

OpenCode session counters at the license checkpoint (entire sessions, not this task alone):

| Session | Input | Output | Reasoning | Cache read | Cache write |
|---|---:|---:|---:|---:|---:|
| PM | 253,521 | 12,590 | 595 | 3,649,408 | 0 |
| Worker | 1,035,964 | 16,561 | 13,515 | 1,645,952 | 0 |

Refresh these fields from `session_v2` in the read-only local OpenCode database using the verified session IDs. Provider quota remaining is unavailable.

WKT-2 dispatch snapshot (same column order): PM 300,767 / 13,368 / 595 / 3,868,288 / 0; worker 1,724,064 / 29,029 / 26,023 / 3,921,280 / 0. Worker reported context occupancy 84.3K (42%) at WKT-1 handoff.

## Checkpoint 2026-12-15 — WKT-15 Knowledge + WKT-13/14 reader integration (worker)

Owner: worker pane (reports to PM `w1:p2`). No edits to Downloads, no signing, no AI/RAG.

Landed source:
- `app/src/main/kotlin/com/waktu/app/data/knowledge/KnowledgeModels.kt` — local models, plain-text rules, deterministic search.
- `app/src/main/kotlin/com/waktu/app/data/knowledge/KnowledgeRepository.kt` — JSON metadata + app-private text files, import/delete/collections/notes/learnings.
- `app/src/main/kotlin/com/waktu/app/ui/KnowledgeViewModel.kt` — screen state, import, search, CRUD, reader.
- `app/src/main/kotlin/com/waktu/app/ui/KnowledgeScreen.kt` — six panes in two rows (grid/list), search, layout switch, reader, dialogs, EN/MS.
- `app/src/main/res/values/strings_knowledge.xml`, `values-ms/strings_knowledge.xml`.
- `app/src/test/kotlin/com/waktu/app/data/knowledge/KnowledgeLogicTest.kt` — text, search, serialization (8 tests).
- Reader: `ui/QiraahScreen.kt` fixes — Knowledge|Quran selection persisted (`tabQuran`), focus enters quiet (tools hidden), canonical saved-ayat order, "Show reading tools" accessibility action, localized `read_tools`.
- `WaktuApp.kt` — dock height measured via `onSizeChanged` (replaces fixed 84 dp), passed to Home/Adzan/Qibla/Settings/Qira'ah; dock hidden while reader reports focus, restored on exit at the same ayat.

Evidence (all with JDK 17, Gradle no-daemon):
- `compileDebugKotlin`: pass. Duplicate `knowledge_title` resolved by reusing `values/reader.xml` keys.
- `testDebugUnitTest`: 125 tests / 24 suites, 0 failures, 0 skipped.
- `lintDebug`: 0 errors, 74 warnings (49 unused resources incl. pending keys, UseKtx, plurals, version/SDK).
- `assembleDebug` 20,040,064 B; `assembleRelease` unsigned 3,601,667 B; `assembleDebugAndroidTest` 450,124 B.
- `QuranEditionTest`: SHA-256 matches packaged Tanzil Uthmani 1.1 assets; 114 surahs, 6236 ayat, pages 1..604, anchors verified.

Unverified (no device/emulator): tab persistence across process death, dock meas. reflow at 200% type/landscape, focus-mode Back ordering vs NavDisplay, system-bar restore, bookmark/resume after rotation, accessibility actions with TalkBack, reduced-motion appearance.

Next actions: device pass of the above; if Back is intercepted by NavDisplay, hoist reader focus/close handling into a single QiraahScreen-level BackHandler; confirm TalkBack reads the six panes and reader toolbar.

## Checkpoint 2026-12-15 — WKT-15F storage durability (worker)

Owner: worker, reports to PM `w1:p2`. No signing, no Downloads writes.

Fixes in `data/knowledge/KnowledgeRepository.kt`:
- Corrupt/unreadable `store.json` now throws `KnowledgeStorageException`; it is never treated as an empty store, so notes cannot be silently replaced. A `.bak` left by an interrupted replace is read instead of failing.
- Writes go to `store.json.tmp`, fsync, then atomic move (backup fallback). New state is published only after the replace succeeds; failures delete the temp file and propagate.
- Import writes text first, then metadata; a metadata failure removes the new text and returns new `KnowledgeImportFailure.STORAGE`.
- Document delete persists metadata removal first, then deletes text; a failed delete leaves only an unreferenced file that `load()` sweeps. Load also clears stale temp files.
- One process-wide mutex per store directory plus a fresh disk read before every mutation/ search prevents separate repository instances from overwriting each other.
- Constructor now takes an internal `(File, Clock, KnowledgeFileOps)` for JVM failure tests; `(Context, Clock)` remains for the app.
- ViewModel catches storage failures, holds a `loadFailed` state with localized message and Retry; import/delete/open/search show localized failures.

New tests `test/.../knowledge/KnowledgeRepositoryTest.kt` (7): corrupt read fails closed and preserves bytes, legacy/unknown keys retained, failed replace keeps previous store and no temp, failed import removes text, failed delete keeps document and text, two instances share writes, orphan sweep keeps referenced text.
New strings EN/MS: `knowledge_storage_failed`, `knowledge_store_unreadable`, `knowledge_import_failed_storage`, `knowledge_retry`.
Device matrix prepared in `app/docs/reader-checks.md` (P0 navigation/focus/Back, P1 position/bookmarks, P2 a11y/lang/storage).

Evidence: `testDebugUnitTest` 132 tests / 25 suites, 0 failures; `lintDebug` 0 errors / 74 warnings; `assembleDebug` 20,042,212 B; `assembleRelease` unsigned 3,603,815 B; `assembleDebugAndroidTest` 450,124 B.

Not covered: cross-process writes (single-process app only), actual atomic-move support on each device filesystem, and every row in `reader-checks.md` — no device/emulator. Next: PM acceptance, then run P0 rows first when hardware is connected.

## Checkpoint 2026-12-15 — WKT-15F backup-preserving fallback (worker)

Owner: worker, reports to PM `w1:p2`. No signing, no Downloads writes.

- `KnowledgeStoreReplacer` extracted with injectable atomic-move/rename seams. Backup fallback now deletes a backup only when the primary exists (stale copy). If only `store.json.bak` remains, it is left in place until the new primary is installed; a failed publish keeps the sole backup byte-identical.
- New deterministic tests: failed fallback from a sole backup throws, leaves the backup untouched and reopens with the legacy note; successful fallback installs the primary and removes the backup.
- Renamed unknown-field test to `unknownFieldsDoNotHideKnownLegacyNotes` with a comment: unknown fields are ignored, not round-tripped.
- `docs/reader-checks.md`: P0→P1→P2 order stated; data clear is commented out as optional for disposable installs only; P1.4 uses 2:2 and 2:10.

Evidence: 134 tests / 25 suites, 0 failures; lint 0 errors / 74 warnings; debug 20,042,212 B; release unsigned 3,603,815 B; androidTest 450,124 B. Device rows still unverified (no adb target).

## Checkpoint 2026-12-15 — WKT-AZAN and Knowledge landing reorder (worker)

Owner: worker, reports to PM `w1:p2`. No release signing, no Downloads writes, no AI/RAG, no Azan prayer reorder. The corrected scope is applied: Azan Time/Alarm keeps all eight prayers chronological; long-press reorder belongs only to the six Knowledge landing panes.

Landed source:
- `app/src/main/kotlin/com/waktu/app/ui/AzanHome.kt` — compact brand/date/Hijri/location header, themed mosque-and-moon countdown hero, Time | Alarm panel immediately after it. Time lists all eight prayers chronologically; Alarm has master switch/status, per-entry summary and switch, separate edit dialog for mode plus 0/1/5/10/15/20/30-minute lead, preview, zone/audio warnings, and a consolidated location selector (current area, favourites, saved places, state/area picker, detect, manage).
- `app/src/main/kotlin/com/waktu/app/ui/Screens.kt` — Home now renders `AzanHomeContent`; visible refresh and home provenance removed; actionable errors/warnings remain. Settings alarm card keeps recording/test/schedule/next alarm and gains collapsible official data-source disclosure; per-prayer controls removed. Cross-screen UI helpers made `internal`; dead mode/lead cycle helpers removed.
- `app/src/main/kotlin/com/waktu/app/ui/AlarmSettingsViewModel.kt` — exposes timetable `sourceDay`, accepts timetable repository/clock, adds `setReminder(prayer, mode, lead)` with one sync request.
- `app/src/main/kotlin/com/waktu/app/alarm/AlarmSettingsStore.kt` — lead options now include 1 minute (`0,1,5,10,15,20,30`); stored data and alarm gating unchanged.
- `app/src/main/res/values/strings_waktu.xml`, `values-ms/strings_waktu.xml` — EN/MS parity for new Azan labels (253 keys each).
- Knowledge reorder: `data/preferences/KnowledgeOrderStore.kt` (DataStore, corruption-safe, normalized `pane_order`), `ui/KnowledgeViewModel.kt` (`paneOrder`, `movePane`, pure `reorderPanes`), `ui/KnowledgeScreen.kt` (six-pane lazy grid, long-press drag, haptic start, z-order/elevation feedback, custom accessibility move-earlier/move-later actions, tap still opens, order shared by grid/list, hint text). Quran chapters/ayat untouched.
- Tests: `AlarmSettingsTest` zero/one/thirty-minute leads; `KnowledgePaneOrderTest` normalization/append/serialization; `KnowledgePaneReorderTest` earlier/later/invalid moves.

Scope correction: no long-press gesture, order preference or test was added to Azan prayer rows. The six Knowledge pane identities are persisted; default remains Recents, Browse, Learnings, BaitulHikmah, Muktayat, Notes.

Evidence (JDK 17, Gradle no-daemon, app dir):
`./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest` → BUILD SUCCESSFUL.
- Unit: 142 tests / 27 suites, 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors / 48 warnings.
- Debug: `build/outputs/apk/debug/Waktu-debug.apk`, 19,208,304 B, SHA-256 `58ecb5edfd31e4db60ec2702985c93508402025bea2387f3aef2bdba9ab0b88a`.
- Release unsigned: `build/outputs/apk/release/Waktu-release-unsigned.apk`, 3,644,387 B, SHA-256 `f138ba9fe767362ed5d2de10c336fb46879242606b360b86ad305b98fd13bc55`.
- androidTest: `build/outputs/apk/androidTest/debug/Waktu-debug-androidTest.apk`, 450,124 B, SHA-256 `0125e9c323b1aaf7b8d77573e2729ecc43737dda71415e1e2829269b18bbdc68`.
- Resource parity: `strings_knowledge`, `strings_waktu`, `reader` all EN/MS matched.
- `adb devices` found no device/emulator.

Unverified (device-only): long-press drag/drop feel and scroll interaction in a real grid, order after process death/restart, TalkBack announcement of custom move actions, icon/swipe conflict with Navigation 3 Back, 200% type and landscape reflow, actual alarm/audio delivery, missing-audio navigation, ambiguous/denied location, offline/midnight transitions, and the full `reader-checks.md` P0/P1/P2 matrix.

Next: PM acceptance/review; when an authorized device is available run P0 then P1/P2, starting with Knowledge pane reorder persistence and Azan Time/Alarm switches before alarm delivery checks. No signing or Downloads replacement performed.

Measured usage: `rtk gain` reports 403 commands, 152.2K input / 73.0K output tokens, 79.2K saved (52.0%) across its global scope; this is wrapper evidence, not task-specific billing.

## Checkpoint 2026-12-15 — WKT-AZAN lead range 0–30 (worker)

Owner: worker, reports to PM `w1:p2`. No signing, no Downloads writes. Knowledge pane reorder remains Qira’ah-only; Azan rows remain chronological.

- `alarm/AlarmSettingsStore.kt`: lead options now every whole minute `0..30` (0 = off), `MAX_LEAD_MINUTES = 30`, shared `isValidLead`, storage validation via that range, and `encodePreReminders`. Existing saved leads remain valid; official-time alarm (lead 0) and separate advance alarm (lead > 0) semantics are unchanged.
- `ui/AzanHome.kt`: edit dialog shows the selected lead value and a horizontal chip picker over all 31 minutes, auto-positioned near the saved value; dialog content still scrolls vertically for narrow/200% text.
- `alarm/AlarmSettingsTest.kt`: exhaustive 0..30 validity, −1/31 rejection, non-preset 2/17/29 stored round-trip, malformed/out-of-range stored rejection; existing 7-minute stored value now accepted.

TDD evidence: new tests first failed to compile on missing `isValidLead`/`encodePreReminders`; after implementation one old preset-rejection assertion failed, corrected to the new contract, targeted test passed.

Host gates: `./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest` → BUILD SUCCESSFUL.
- Unit: 144 tests / 27 suites, 0 failures/errors/skipped.
- Lint: 0 errors / 48 warnings.
- Debug APK: 19,208,304 B, SHA-256 `23fc0f774b81359ce8531c6277a6f53f11b5c3b0ad3f58029001de883cb53b7a`.
- Unsigned release: 3,644,387 B, SHA-256 `abaa08335768a3cb7eb1d0deb96ca5192cfc7b0c5e789d506c4419ef811d8bbc`.
- androidTest: 450,124 B, SHA-256 `0125e9c323b1aaf7b8d77573e2729ecc43737dda71415e1e2829269b18bbdc68`.

Device-only gap: no adb target, so the 31-minute picker at 200% type, narrow width, landscape, TalkBack, and actual 2/17/29-minute alarm delivery remain unverified. Next: targeted device check of the editor and advance alarms after acceptance.

## Delivery 2026-12-15 — debug APK refreshed in Downloads

User instructed the latest debug APK be placed in Windows Downloads. Copied `build/outputs/apk/debug/Waktu-debug.apk` to `/mnt/c/Users/Amjad/Downloads/Waktu-debug.apk`; destination SHA-256 matches source `23fc0f774b81359ce8531c6277a6f53f11b5c3b0ad3f58029001de883cb53b7a` (19,208,304 B). No release signing.

## Checkpoint 2026-12-15 — WKT-HOME-QIRAAH Home, Settings, theme scope and Quran reader (worker)

Owner: worker, reports to PM `w1:p2`. No release signing and no Downloads writes. Alarm semantics, saved places, timetable data, Knowledge pane reorder, Quran Uthmani text, bookmarks and reading position are preserved.

Changed files (under `app/`):
- `src/main/kotlin/com/waktu/app/ui/HomeTabScreen.kt` — removed navigation buttons, selected-date JAKIM zone line and bottom source footnote. Month navigation, date selection, Gregorian/Hijri and selected-day details remain.
- `src/main/kotlin/com/waktu/app/ui/HijriMonthCard.kt` — removed cached-month day-count sidenote and month-card source footnote; navigation, day grid, partial/gap notices remain.
- `src/main/kotlin/com/waktu/app/WaktuApp.kt` — Home callbacks removed; selected theme + computed dark state passed to Qiraah; dead calendar route removed.
- `src/main/kotlin/com/waktu/app/ui/Screens.kt` — deleted dead calendar/Home navigation composables and old provenance; Settings heading is now Theme/Tema with palette row separated from a System/Light/Dark row, both horizontally scrollable at large type; data-source card retains Tanzil attribution and adds calligraphy credits. Stored keys unchanged.
- `src/main/kotlin/com/waktu/app/ui/QiraahScreen.kt` — Knowledge stays on the app-selected palette and light/dark mode. Only the Quran layer is wrapped in a nested scoped `WaktuTheme(theme, darkTheme=false)` with a white surface; no preference is written, so leaving Quran restores the selected appearance. Quran index uses larger 20 sp names and complete 960×742 calligraphic surah images at the existing name position. Reader uses calligraphy for every surah boundary, seamless verse flow with appended `۝` + Arabic-Indic ayah numbers, no dividers and no inline chapter/verse/page labels. Save/add dialog shows `chapter:verse · Page`. Detached dock and focus-exit control are independently draggable, resize-clamped and separately defaulted (dock bottom-centre, exit top-end). Reader-only brightness slider (25–100%) dims the reading surface without touching system brightness and resets on exit. Existing font/contrast, page bookmarks, saved ayat, resume anchor/offset, focus and Back behaviour retained.
- `src/main/kotlin/com/waktu/app/ui/QiraahReaderLogic.kt` — pure theme-scope decision, Arabic-Indic verse markers, brightness clamp, drag-bound clamp, asset naming and calligraphy aspect.
- `src/main/res/values/reader.xml`, `values-ms/reader.xml` — brightness, drag labels, save reference and surah image descriptions.
- `src/main/res/values/strings_waktu.xml`, `values-ms/strings_waktu.xml` — Theme/Appearance headings and Tanzil/calligraphy attribution; dead Home/calendar keys removed. `strings_waktu` EN/MS parity 253/253, `reader` 19/19, `strings_knowledge` 82/82.
- `src/test/kotlin/com/waktu/app/ui/QiraahReaderLogicTest.kt` — marker formatting, Quran light-scope, brightness/NaN clamp, drag clamp, asset naming/aspect.
- `src/test/kotlin/com/waktu/app/ui/SurahCalligraphyManifestTest.kt` — 114 unique files, numbers 1..114, dimensions 960×742, SHA-256 match, CC BY-SA 4.0/attribution metadata and Commons provenance.
- `src/main/assets/quran/surah/001.png`…`114.png`, `manifest.json`, `LICENSE.txt` — complete licensed set; manifest records per-file Commons URL, artist, licence and hash. `docs/quran-surah-calligraphy.md` records source, licence, adaptation and rejected incomplete/unlicensed options.

Calligraphy decision: Wikimedia Commons `Surah N of 114.svg` (complete 114), artist RNRCTG, CC BY-SA 4.0, `https://commons.wikimedia.org/wiki/Category:SVG_surah_headers` and `https://creativecommons.org/licenses/by-sa/4.0/`. QUL was rejected (113 files, surah 1 absent, page licence unconfirmed); Figma/Pinterest/blog options were rejected for authentication/reproducibility or unclear licensing. Bundled 960×742 PNG renders preserve aspect ratio and are displayed with `ContentScale.Fit`; attribution is in Settings data source. Full licence text is bundled.

Theme approach: local nested theme scope only; no appearance-store write. `quranSurfaceDark(quran=true, selectedDark)` returns false, while Knowledge remains under the global selected theme. Returning to Knowledge restores the already-selected dark/light state.

Evidence (`./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest`): BUILD SUCCESSFUL.
- 152 tests / 29 suites, 0 failures, 0 errors, 0 skipped.
- Lint 0 errors / 52 warnings (25 UnusedResources, 19 UseKtx, 2 PluralsCandidate, 2 FrequentlyChangingValue, 1 InlinedApi, 1 AGP version, 1 Gradle dependency, 1 ObsoleteSdkInt).
- Debug APK 24,724,382 B SHA-256 `7750722903251e7ccaca1c6b639f0a93af09553da3688fb6153358178902e50c`.
- Unsigned release APK 9,852,641 B SHA-256 `44bb8b773fa908749798389a181ac7560c35e4482df0928ca8855912283f7b73`.
- androidTest APK 450,124 B SHA-256 `0125e9c323b1aaf7b8d77573e2729ecc43737dda71415e1e2829269b18bbdc68`.
- APK packaging check: 114 surah PNGs + manifest + licence present.
- `adb devices` found no device/emulator.

Phone-only gaps: EN/BM and light/dark visual checks; dark Knowledge → Quran → same dark Knowledge; large type/TalkBack; calligraphy rendering/no clipping across densities and scroll performance; dock/exit drag and rotation clamping/non-overlap; focus exit/Back/system bars; brightness restore; bookmark/saved-ayat/page/resume after process death; saved reading position after rotation; Knowledge long-press reorder/tap regression. All host checks passed, but none of these runtime rows were executed.

Next: PM review. If accepted, produce a separately authorized signed release; do not overwrite Downloads without explicit instruction.

## PM review 2026-12-15 — WKT-HOME-QIRAAH accepted on host evidence

Reviewer: PM `w1:p2`. All worker claims reproduced independently: 152 tests / 29 suites with 0 failures, errors or skips; lint 0 errors / 52 warnings; debug and release digests matched the worker report; the debug APK carries 114 unique 960×742 calligraphy PNGs plus `manifest.json` and `LICENSE.txt`, with every per-file SHA-256 matching the manifest and no duplicate payloads; no Tanzil link remains anywhere in the Quran layer while Tanzil and calligraphy attribution live in the Settings data-source notices in both languages; Home shows no cache sidenote, zone label, source footnote or navigation buttons; Settings reads Theme/Tema with System | Light | Dark on one row.

One defect found in review and fixed by the PM because the worker pane stopped accepting prompts: the Knowledge|Quran `PrimaryTabRow` in `ui/QiraahScreen.kt` rendered outside the scoped light theme, so in dark mode the tab strip stayed dark directly above the paper-white Quran surface. The strip is now wrapped in the same scope, `WaktuTheme(theme, QiraahReaderLogic.quranSurfaceDark(quran, darkTheme))`, so the whole Quran layer is light and the Knowledge layer keeps the selected mode. No preference is written; `quranSurfaceDark(false, selectedDark)` returns the selected mode unchanged, so Knowledge appearance is untouched.

Gates after the fix (`./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease`): BUILD SUCCESSFUL; 152 tests / 29 suites, 0 failures, 0 errors, 0 skipped; lint 0 errors / 52 warnings; debug APK 25,327,587 B SHA-256 `f88a36111bc7f111c0fb1eb7c684ea6842f9b389d82ec0a472e72c3938b414ee`, debug-signed (CN=Android Debug, cert SHA-256 `ccd20788bad0893243abf85d7aa837e93974898d39bddbb150e1cd91f4359231`); unsigned release APK 9,852,641 B SHA-256 `ace65d8315dc052188c3f4055a5749ebfbdbf5ab5f02ce9ae443b7e21c95d657`. The debug APK grew from 24,724,382 B because the debug build splits into 14 dex files and the added scope shifted class bucketing; contents were re-audited (591 entries, 119 assets, 14 dex, no unexpected payload).

Still open, device only: dark Knowledge → Quran → dark Knowledge, tab strip and reader at 200% type and landscape, calligraphy rendering across densities, drag and clamp across rotation, control overlap, brightness restore, TalkBack, focus system-bar exit and Back, bookmarks/position after process death, and Knowledge reorder regression.

### Correction verified — Tanzil redirect absent from Quran UI (2026-12-15)

User-reported stale location `QiraahScreen.kt:97` was rechecked. In the current source, line 97 is the Quran `Tab` inside the Knowledge/Quran strip; there is no `TextButton`, `LocalUriHandler`, `uri` binding, or `Tanzil Project ↗` label anywhere in `QiraahScreen.kt` or the Quran index/reader/focus layers. `grep` over `src/main` finds Tanzil only in the Settings attribution strings, and the packaged debug DEX contains no `Tanzil Project`/`tanzil.net` literal while retaining the `quran_tanzil_uthmani_1_1` prefs key.

Attribution location: **Settings → Data source (collapsible card) → Quran text attribution**, then **Surah calligraphy attribution**. EN/MS strings `settings_quran_credits_title` / `settings_quran_credits_body` state the Tanzil Uthmani edition, Tanzil Project, publisher terms and URLs `https://tanzil.net/` and `https://tanzil.net/docs/terms`. Packaged `quran-data.xml`, `uthmani.txt`, prefs key, bookmarks, saved ayat and reading position are unchanged.
## 2026-12-24 — R3 themes (host accepted)

Sakura, Peach, Lagoon, Sand and Moonlight join the existing themes. PM reviewed
the preference keys, light/dark mappings, EN/MS labels, Settings swatch controls
and tests. Verified 175 tests across 33 suites, no failures/errors/skips, lint
0 errors/28 warnings. Debug `Downloads/Waktu-R3-Themes-debug.apk` matches
`dc72e4bb44bc04131203ffb28ab192810073e5fba14d5e9f860e8b568bd7434c`;
`Waktu-debug.apk` remains R2.1. Unsigned release SHA-256
`7a4353d1c33c9dba6b54510a23513951a7077816b62264f32de503756e3515bb`.
No Android targets connected. Verify switching, relaunch, system mode, large
text, EN/MS and reader contrast on device. Other R3 features are separate.

## 2026-12-25 — R4 final host checkpoint

R4 A–G implementation is complete on branch `wkt-r4-2026-12-25`. The shell
wave/dock, Knowledge pager and Notes flow, Quran search label, timetable time
role, per-Fardhu volume draft/save/cancel path, and overlapping theme swatches
were updated without changing saved preference formats.

Final corrections include four-row non-scroll list-mode pager layout, pager-owned
long-press drag with real-cell hit testing and edge paging, dark-mode swatch
layer reversal, and real DataStore volume save/reload coverage. Quran reader
tool bounds re-clamp when measured bounds or dock placement changes; final verse
content keeps `bottomPadding + 24.dp` outside focus and 96.dp in focus for dock
and navigation clearance.

Host evidence (non-clean; signed RC preserved):
- `JAVA_HOME=/home/amjad/.local/share/waktu/jdk-17 ./gradlew --offline testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest --console=plain` — BUILD SUCCESSFUL.
- 34 suites / 193 tests / 0 failures / 0 errors / 0 skipped.
- Lint: 0 errors / 30 warnings / 1 hint; remaining warnings are existing
  dependency, UseKtx, plurals, API and frequently-changing-value categories.
- Debug APK: 25,768,454 B, SHA-256
  `3ed833c5d127e816747559dbe21a1d21a12c67496621055c596a80df3fbf84b0`.
- Unsigned release: 9,974,302 B, SHA-256
  `39bd556471a54bf649ab292f2359ef8941d02d2d6a645d963fc8850f0d7bb6de`.
- Signed RC was restored locally from the verified existing Downloads artifact
  without signing or overwriting Downloads: 10,015,157 B, SHA-256
  `26c9ad633473d5074686d0d2bd826dee4a9d87b953395d5e308144872264f9e8`.

Device acceptance remains blocked: `adb devices -l` reports no attached device
or emulator. Runtime screenshots, TalkBack, rotation, large-type, alarm/audio,
Quran tool overlap, and drag interaction remain device-only gaps.

### Final two-source corrections

- `ui/AzanHome.kt`: simple Fardhu volume `Slider` now uses the same formatted
  `alarm_volume` label as its visible text and accessibility content description.
- `ui/QiraahScreen.kt`: non-focus Quran list bottom padding is now
  `bottomPadding + 96.dp`, matching the draggable toolbar clearance; focus
  remains 96.dp.

Final non-clean verification after these corrections:
- 34 suites / 193 tests / 0 failures / 0 errors / 0 skipped.
- Lint: 0 errors / 30 warnings / 1 hint.
- Debug APK: 25,768,454 B, SHA-256
  `2f0f3e1b489ffcec6e7c7033c19dfca2d76010f56e7a53bc31161be09570c0f6`.
- Unsigned release: 9,974,302 B, SHA-256
  `8beb964e274f5a5807c38bbf92e4c2b5df0bbb0879b4c09fd9a8d51872a59a62`.
- The preserved signed RC was restored locally after verifying the Downloads
  source hash: 10,015,157 B, SHA-256
  `26c9ad633473d5074686d0d2bd826dee4a9d87b953395d5e308144872264f9e8`.

