# Web planning and verification

Architect: use `/project` to agree on **every page** before implementation.
Number views P01, P02, … and sketch them in the terminal. Include the primary
task, navigation and return path, labels, buttons, expected result, validation,
loading, empty, error and success states, keyboard order and mobile changes.
Show the cross-page journey and which milestone tests each outcome. Example:

```text
P01 · Tasks                      [New task] → P02
┌───────────────────────────────────────────────┐
│ Search tasks [_________________] [Clear]      │
│ Today · 2                  [Sort by due date] │
│ □ Draft outline                [Edit] → P02   │
└───────────────────────────────────────────────┘
Phone: stack search and sort. Empty: offer New task.
Failed save: keep the input, focus the error, allow retry.
```

Get human feedback and explicit permission for an isolated interactive draft
and local Chrome checks. Developer writes only `.workspace/drafts/SLUG/`:
`frontend/` contains final-quality static files with relative links and local
assets; `design.json` describes the same pages. Use predictable navigation,
clear primary buttons, visible labels, accessible contrast and focus. Give
immediate feedback without shifting layout. Use purposeful transitions (press
100–160 ms, dropdown 150–250 ms, modal 200–300 ms). Respect reduced motion;
avoid hover-only controls. Include touch and keyboard alternatives.

Example for a single-page project:

```json
{
  "rules": "System sans; #172234 on white; 8px spacing; 120ms press. Reduce motion to color only.",
  "pages": [{
    "id": "P01", "title": "Tasks", "path": "index.html?fixture=tasks",
    "regions": {"header": "Title", "form": "Task and Add button", "#items": "Saved tasks"},
    "instructions": "Add inserts a task, clears and refocuses the field. Stack controls on phones. Retain input on error.",
    "flows": [{
      "name": "Add a task and show it in the list",
      "steps": [{"fill": "#task", "value": "Call Sam"}, {"click": "#add"}, {"visible": "#items", "text": "Call Sam"}]
    }]
  }],
  "milestones": [{"goal": "Persist tasks across reloads and test invalid input and write errors.", "pages": ["P01"]}]
}
```

Use unique page IDs and local HTML paths (query or hash routes allowed).
Regions are CSS selectors with short labels. Include each page in at least one
milestone. Record each action as a journey with an observable end; read-only
pages can have empty flows. `click`, `fill` with `value`, `select` with an option
`value`, `visible` with optional `text`, and `hidden` take CSS selectors.
`press` takes Enter, Escape, Space, Tab, ArrowDown or ArrowUp. Each flow starts
fresh. By default each runs at all widths. Exercise enabled controls at each
width where they appear, including controls revealed in menus and dialogs.
Use stable, unique control IDs. Keep navigation in the same tab under the
local preview path. Chrome rejects external destinations and popups.
For a phone-only menu use `"widths": [375]` inside its flow and provide the
equivalent desktop journey with `"widths": [768, 1440]`. Use region selectors
that work across all three sizes. Use stable sample data, dates,
images and fonts. No external calls, private data, secrets, dependency installs,
test files or build tools in the draft. The server exposes relative files under
a temporary local path. Use an explicit fixture URL to reproduce the mockup
after integration. Normal app use must connect to the actual implementation.

Chrome exercises the journeys and captures the initial and ending states at
375, 768 and 1440 CSS pixels. Debugger compares the draft against the agreed
wireframes and checks for missing states or misleading tests. Architect shares
the local preview links (30 minutes), goals, files to replace and digest.
Review feedback leads to another draft. Only explicit human approval promotes
the exact reviewed source into `applications/SLUG/app/`.

The controller writes `output/SLUG/v001/` and later numbered versions. Use
`Design-Rules.pdf` once, a skeletal PDF per page for layout and action notes,
and `design-manifest.json` for the precise journeys and milestones. `frontend/`
and PNGs are for reproducible comparisons. Read only relevant sections. Writers
cannot change baselines. Keep the reviewed HTML/CSS, attach real behavior and
write functional tests for the normal entry point, persistence and failures
using the approved app runner. Run any approved loopback integration inside
those tests, with temporary data and cleanup. Visual checks use the static
fixture entry points; they cannot prove a backend works. All pages run on the
last milestone. A changed browser, reference or stale evidence requires inspection.
