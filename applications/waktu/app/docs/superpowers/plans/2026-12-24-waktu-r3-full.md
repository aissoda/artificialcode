# Waktu R3 Full Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Finish the approved WKT-R3-FULL UI and behavior changes, run the deferred debug/QA pass, and prepare a local signed release candidate without publishing or replacing Downloads artifacts.

**Architecture:** Preserve the existing Compose navigation, DataStore stores, theme roles, and Knowledge repository. Make the UI changes in the current screens/components, adding small pure helpers and focused tests where behavior is new. Keep reader paper/focus/font controls and existing saved-data formats compatible.

**Tech Stack:** Kotlin, Jetpack Compose Material 3, Android SDK, DataStore, JUnit, Gradle, existing APK signing script.

**Spec:** `docs/tasks.md` section `WKT-R3-FULL`, PDF `/mnt/c/Users/Amjad/Downloads/reference/instruction/change instruction..pdf`, and the existing R3 pastel-theme plan.

## Global Constraints

- Sole code owner: `applications/waktu/app/`; do not edit `agent/` or shared docs.
- Complete development A–E before broad debugging.
- Preserve R2.1 behavior, eight themes, EN/MS resources, 48dp targets, TalkBack semantics, small/landscape screens, and 200% font behavior.
- No dependency upgrades, user-data resets, publishing, personal-device installation, or Downloads APK replacement.
- Keep Quran paper surface, focus mode, Back behavior, reader font controls, and Arabic rendering intact.

## Review Focus

- Existing persisted selections and legacy Knowledge/Notes data remain readable after UI changes; test legacy read/reload and completion defaults.
- Narrow screens and 200% font do not clip theme/settings/search/drawer/pane controls; verify with layout inspection and lint.
- Search handles blank, Unicode, stale/deleted targets, no-hit, Back, and drawer dismissal paths; test pure routing/query behavior.
- Reorder remains correct when panes are hidden or filtered; test filtered reorder and accessible move actions.
- Focus mode remains chrome-free and tab wave/capsule changes do not leak into reader content; inspect affected callers and run regression tests.

---

### Task 1: Typography and shared controls

**Files:** `ui/Theme.kt`, `ui/Screens.kt`, `WaktuApp.kt`, settings/control callers.

- [ ] Add/adjust centralized role typography with the requested rounded sizes: title 20sp, tabs/prayer names/times 17sp, section 16sp, body 15sp, buttons 14sp, supporting 13sp, nav labels 11sp.
- [ ] Restore existing selectable controls for language, Simple/Expanded, and display mode without changing stored values.
- [ ] Preserve the eight theme swatches and existing dropdown behavior.
- [ ] Compile and run the focused preference/navigation tests.

### Task 2: Capsule, tab wave, and header cleanup

**Files:** `WaktuApp.kt`, `ui/WaktuTabSelector.kt`, `ui/QiraahScreen.kt`, `ui/SalahScreen.kt`, relevant home/qibla headers.

- [ ] Preserve measured capsule anchoring, circular ends, insets, focus protection, and opaque icons/text.
- [ ] Add theme-tinted translucent glass fill, highlight, and safe fallback.
- [ ] Add a static layered asymmetric pastel wave below only the Qiraah and Salah tab headers; keep expanded Time/Alarm unchanged.
- [ ] Remove duplicate Knowledge/Salah/Qibla headings and Knowledge Search/Grid text actions; rename Home heading to `Assalamualaikum,`.
- [ ] Add focused tests for route/header labels where practical and run navigation tests.

### Task 3: Knowledge panes and Notes

**Files:** `ui/KnowledgeScreen.kt`, `ui/KnowledgeViewModel.kt`, `data/knowledge/*`, `data/preferences/KnowledgeOrderStore.kt`, existing tests.

- [ ] Render four equal landscape cards in a 2×2 grid with themed padding layer, rounded lower corners, upper-right icons, lower-left labels, and accessible reorder actions.
- [ ] Preserve hidden-slot reorder mapping and Muktayat drawer destination.
- [ ] Render existing Notes below the grid with add/open/edit/delete, checkbox/strikethrough, reversible completion, and All/Open/Completed filters.
- [ ] Preserve existing store format; default legacy notes incomplete and never mix with Planner.
- [ ] Add/extend tests for legacy read, save/reload, filters, storage failures, completion preservation, and filtered reorder.

### Task 4: Global search and drawer

**Files:** `WaktuApp.kt`, `ui/KnowledgeScreen.kt`, `ui/KnowledgeViewModel.kt`, `data/knowledge/*`, navigation/icon resources, tests.

- [ ] Add top-right search/menu icons matching the supplied reference and a functional left drawer with navigation, Muktayat, Notes, and existing layout choices.
- [ ] Implement global offline search across documents, learnings, notes, planner, Quran index, and app destinations.
- [ ] Route a hit directly to its target; retain query on Back; handle blank, Unicode, no-hit, stale/deleted targets, keyboard, and drawer dismissal.
- [ ] Keep reader focus chrome-free.
- [ ] Add tests for query/result routing and Back behavior before relying on UI inspection.

### Task 5: Development milestone and full host verification

- [ ] Run all A–E focused tests and the full existing unit suite.
- [ ] Report changed paths, tests, blockers, and the development checkpoint to `w1:p2` via Herdr.
- [ ] Execute the deferred WKT-DBG-A–G checks without suppressions or destructive device tests; record PASS/FAIL/BLOCKED evidence in app docs only.
- [ ] Run clean JDK17 `testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest`; parse test totals, lint breakdown, APK sizes, and hashes.
- [ ] Check `adb`; leave device checks explicitly BLOCKED if no authorized target exists.
- [ ] Run `scripts/sign-release.sh` with the existing local key only, verify certificate/signature and SHA-256, and report the local RC path without publishing or touching Downloads.
