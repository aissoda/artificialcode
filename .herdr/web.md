# Herdr V3 blueprint

Architect owns the specification. Read the handoff, existing plan and applicable
project instructions. Identify the people, problem, success criteria, access
levels, workflows, scope, exclusions and constraints. Group unresolved decisions
by their impact. State reasonable assumptions and defaults. Use up to three
design directions only when there is a meaningful choice.

Save one proposal at `.workspace/proposals/SLUG.json`. Use a new positive version
for each development approval. The proposal grants no rights. Example:

```json
{
  "version": 1,
  "runner": "node",
  "overview": "Teachers start a practice round on one device. No accounts, scoring or network storage.",
  "architecture": "Static HTML with an ES module. Keep the current round in memory. Use textContent for names. No external requests.",
  "requirements": {"R1":"A teacher can start a local practice round with the pointer or keyboard."},
  "acceptance": {
    "A1":{"requirement":"R1","test":"starts_round","outcome":"Start sets the active round and displays Ready."}
  },
  "rules":"System sans, white background, dark text. Focus visible. 120ms press feedback, no movement with reduced motion.",
  "tokens":{"--space":"8px","--ink":"#171717"},
  "preview":["P01"],
  "pages":[{
    "id":"P01","title":"Practice","path":"index.html",
    "instructions":"Primary Start button below the title; full width on phones. Announce Ready in a live region.",
    "regions":{"main":"Round","button":"Start"},"critical":["button"],"links":[],
    "flows":[
      {"name":"Start","steps":[{"click":"button"},{"visible":"#status","text":"Ready"}]},
      {"name":"Keyboard","steps":[{"press":"Tab"},{"press":"Enter"},{"visible":"#status","text":"Ready"}]}
    ]
  }],
  "tasks":[{"id":"T1","goal":"Start a practice round","needs":[],"checks":["A1"],"pages":["P01"]}],
  "budget":{"minutes":120,"turns":30,"tokens":300000}
}
```

## Scope and evidence

- `overview` includes the product brief, roles, journeys, business rules, risks
  and exclusions. `architecture` describes stack, storage, boundaries, data
  lifecycle, security, integration and failure recovery. Include `contracts`
  (API and schema details) and `decisions` (options and rationale) where useful.
- Use `python`, `node` or `waktu` (only for Waktu). Non-web plans omit
  `pages`, `preview`, `rules` and `tokens`; tasks still have `pages: []`.
  Acceptance names must match passing unittest methods, Node TAP test titles
  or Android debug unit test names. Use simple unique names without spaces.
  Include integration and regression coverage. Every requirement has acceptance
  checks, every check has one owning task. Order vertical slices by `needs`.
  Include shared changes and navigation destinations in the affected pages.
- Use `P01` etc., local HTML paths with optional fixture query/hash, `links`
  to other page IDs, stable CSS selectors for `regions`, and a subset of
  selectors in `critical`. Describe labels, UI hierarchy, responsiveness,
  transitions, keyboard focus, accessible names, permissions, loading, empty,
  errors with retained input, success and return paths. Specify CSS custom
  properties on `:root` using the exact values in `tokens`.
- Assign each page's behavior to a task where its journeys can complete.
  Use `click`, `fill`/`select` with `value`, or `press` (Enter, Escape, Tab,
  Space, ArrowDown, ArrowUp). End with `visible` and optional `text`, or
  `hidden`. `widths` may select a subset of 375, 768, 1440 per journey.
  Exercise visible controls including revealed controls. Use `flows: []`
  only for read-only screens. Test real integrations outside the fixture.

## Review and delivery

1. Obtain limited planning authorization including local Chrome and automatic
   sample-only repairs. Run `python3 .herdr/orchestrator.py review SLUG` and
   `python3 .herdr/coordinator.py start`. Developer builds only representative
   views with reusable static assets in the assigned isolated `frontend/`.
   Initial layout, labels and tokens are checked before full interactions.
   Debugger consolidates findings. Architect independently reviews any
   Debugger edits. Revise and review again for material changes.
2. Run `python3 .herdr/orchestrator.py preview` to present the reviewed plan,
   links (30 minutes), scope, replacements, budget and digest. Only with the
   user's development approval run `python3 .herdr/orchestrator.py build SLUG DIGEST`
   then `python3 .herdr/coordinator.py start`. This authorizes the app template
   for a new slug, app edits, local checks and automatic recovery. Tests can
   execute arbitrary code as the user. Installs, publishing and external data
   sharing need separate consent.
3. The controller freezes `applications/SLUG/plan/vNNN/`, promotes reviewed
   assets and stores visual references under `output/SLUG/`. Each task uses
   the native suite and relevant page journeys. The last task checks every
   acceptance name and all pages. Compare geometry within one CSS pixel and
   critical regions exactly. Elsewhere allow channel differences up to 8 and
   at most 0.01% larger differences. New views and interaction states become
   baselines after independent review. These need explicit review against the
   written design. Only sampled initial states have human-reviewed screenshots.
4. Run the release check before presenting the combined manual list and
   requesting explicit human sign-off. Keep all evidence local. Never
   replace approved references to make tests pass.
