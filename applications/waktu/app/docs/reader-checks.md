# Reader and knowledge device checks

## WKT-R3-FULL host evidence (2026-12-24)

The R3 host suite passed with 34 suites and 187 tests. `NavigationTest`,
`KnowledgeLogicTest` and `QiraahLaunchDecisionTest` cover direct Quran/planner
launch payloads, saved search query/origin return, dock clearing, repeated
targets, legacy restore, and the distinction between a user reader close and a
programmatic invalid-chapter reset. A null or invalid chapter resets the reader
index without invoking the search-return callback; a user close invokes that
callback when a search origin is active.

The following checks remain device-gated and must be recorded below when an
emulator or physical device is available:

| Area | Host | Device |
|---|---|---|
| Knowledge ↔ Quran search return and direct chapter launch | PASS | BLOCKED — no adb target |
| Planner date + entry-id launch and same-day sibling reveal | PASS | BLOCKED — no adb target |
| Back priority through tools/focus/dialogs, then search return | PASS | BLOCKED — no adb target |
| 8 themes × light/dark/System, EN/MS, 320–840 dp and 200% type | PASS (logic/contrast) | BLOCKED — no adb target |
| TalkBack, rotation/process recreation and reader controls | PASS (host logic) | BLOCKED — no adb target |

Repeatable pass for WKT-13/14/15 once a device or emulator is available. Compilation is not a
device pass. Run P0 first when adb is available, then P1, then P2. Install the debug APK and record
pass/fail per row.

Setup:

```sh
adb install -r build/outputs/apk/debug/Waktu-debug.apk
# Optional, disposable test installs only (this erases all app data):
# adb shell pm clear com.waktu.app
```

## P0 — navigation and focus

| # | Steps | Expected |
|---|---|---|
| P0.1 | Open Qira'ah. Switch Knowledge ↔ Quran, rotate, leave and return. | Selected tab survives rotation and route changes; both labels readable in EN/MS. |
| P0.2 | Open a surah. Check the bottom dock. | Knowledge/Quran tab row stays visible; text and toolbar sit above the measured dock, no clipping at 200% type. |
| P0.3 | Tap centre in normal reading. | Nothing changes (centre tap is focus-only). |
| P0.4 | Enter focus. | Tab row and app dock disappear; system bars hide; only the low-opacity focus control remains at the current ayat. |
| P0.5 | Centre tap in focus, then scroll. | Four controls appear at 80%; a deliberate scroll hides them; text does not resize. |
| P0.6 | Press Back once with tools open, then again. | First Back hides tools; second exits focus at the same ayat; tab row, app dock and system bars return. |
| P0.7 | Rotate in focus and while normal. | Position holds; bars/dock state is consistent; no overlay across the cutout. |
| P0.8 | Enable TalkBack and activate "Show reading tools". | Controls reveal without a centre tap; exit control reads as "Exit focus mode". |

## P1 — position and bookmarks

| # | Steps | Expected |
|---|---|---|
| P1.1 | Scroll to a new ayat, background the app, reopen Qira'ah. | Resume row returns to the saved ayat and offset. |
| P1.2 | Force-stop (`adb shell am force-stop com.waktu.app`) and relaunch. | Same resume position; no prayer/alarm data changed. |
| P1.3 | Bookmark a page, open another page, return via the index. | Saved page opens its first ayat; star state matches the page. |
| P1.4 | Save 2:2 and 2:10; open Saved. | Canonical order (2:2 before 2:10); toggling removes only that ayat. |
| P1.5 | Resume from chapter 2's first ayat and from 114:6. | Boundary positions open correctly; no off-by-one. |
| P1.6 | Change text size and rotate while at 2:255. | Same ayat, no jump; setting persists after restart. |

## P2 — accessibility, language, storage

| # | Steps | Expected |
|---|---|---|
| P2.1 | Set font scale 200% and language EN, then MS; portrait and landscape. | Tab labels and six Knowledge panes wrap or reflow without clipping; dock remains reachable. |
| P2.2 | Inspect contrast for toolbar icons at 80%, focus control, pane labels. | Essential controls ≥3:1, text ≥4.5:1; low-opacity exit is not the only exit cue (Back and TalkBack action work). |
| P2.3 | Enable remove animations. | Focus reveal/hide is immediate; no opacity animation dependency. |
| P2.4 | Knowledge: import a `.txt`, open it, delete it. | Text is copied locally, provenance shown, item and stored text removed; no network. |
| P2.5 | Corrupt `files/knowledge/store.json` via `run-as com.waktu.app` (debug only), reopen. | "Saved knowledge could not be read" appears with Retry; existing notes are not deleted; fixing the file allows Retry to recover. |
| P2.6 | Kill the app during a save, relaunch. | Store is either the old or new complete state; no empty store replaces notes. |
