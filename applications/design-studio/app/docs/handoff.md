# design-studio handoff

## D2 — milestone 1

Implemented Forma Studio as a dependency-free native-module browser editor.
Document model is version 1 with immutable committed edits and undo/redo.
Includes basic frame, rectangle, ellipse and text objects, layer naming/order,
local autosave with visible storage errors, validated project JSON, and SVG
export with escaped text/color attributes. Invalid import does not replace the
active document. Frames are visual background rectangles, not clipping groups.

Evidence: `node --test` covers edits/history, persistence helpers, JSON round
trip/rejection, and SVG rendering. Run from `app/`. Local launch and a manual
browser checklist are documented in `app/README.md`.

Pending: Architect's official repository checks and practical browser
acceptance checklist are not verified here. Known limits are documented in
`app/README.md` (including no resize handles, zoom, multi-select, or grouping).

## D3 — QA Q1 / Reviewer V1 fixes

Drag now previews without document history mutation; pointer-up commits one
move only when nonzero, while click/pointer-cancel creates no snapshot. The
pure drag transition helper has regression coverage for click, cancel, move
and single-step undo. Shortcuts ignore editable controls, preserving native
text-input undo; arrows move and Shift+arrows resize on canvas context.
Imported records now reject unknown fields, unsupported types, bad/duplicate
IDs, unsafe colors, invalid/oversized text and names, and non-finite or
out-of-range dimensions. Invalid import runs no persistence operation.
Standalone SVG uses the full 900×600 editor viewport instead of first-frame
bounds. Layer list scroll and narrower desktop reachability were addressed.

Tests added/updated in `app/tests/model.test.js`; not run in this environment
(no shell/test-runner tool). Manual browser acceptance and Architect's official
check are still pending; see the exact checklist and launch commands in
`app/README.md`.

## D4 — Reviewer V2 blockers

Committed model operations now validate the entire resulting record set;
blank names and invalid geometry reject before history/storage writes. Layer
name errors stay in the input and show status feedback. Invalid/unreadable
local project data now raises a visible startup recovery message instead of
silently loading an empty design. SVG text removes XML 1.0-illegal code points
before escaping.

Added a keyboard-accessible explicit text-layer Edit action. Drag preview is
transient; gesture state is pointer-ID-scoped, cleared on import/competing
actions, and imported async reads are epoch-checked so stale gestures or reads
cannot overwrite current state. Invalid imports preserve the document and
autosave. Canvas overflow is clipped to the fixed 900×600 viewport.

Focused regressions added for invalid rename/geometry persistence, invalid
stored data, illegal XML text and stale gesture state. Tests remain unrun here
(no shell/test runner available). Browser checks—including invalid-name reload,
text edit, import during gesture and out-of-artboard clipping—and Architect's
official check are pending, not claimed as verified.

## D5 — Open Studio M1 reliability gate

Visible product text is now Open Studio; application slug, storage key, and
version-1 JSON format remain unchanged. Added `DocumentController` as the
browser action seam: `current` is authoritative committed state, preview is
separate, export reads committed state, and apply/undo/redo persist only
semantic changes. Undo/redo during a preview therefore cannot consume preview
coordinates; no-op history does not write.

Unreadable startup storage is write-protected until explicit valid import or
confirmed Reset, preserving the original bad data for recovery. Local JSON
export provides backup. Both commit and deserialize enforce the 10,000 object
cap (10,001 fails before persistence). SVG export now declares an explicit
900×600 clip path matching editor clipping. Default export names use Open Studio.

Tests added at the controller seam for Undo/Redo during preview, no-op history
with damaged storage, explicit recovery, 10,000/10,001 boundaries and SVG clip
declaration. Not run here (no shell/test runner). Browser acceptance and
Architect's official check remain pending; no M2 work started.

## M1-D0 — Deep imports and staged rendering

Strategy: make hierarchy passes iterative and make the controller accept a
detached render stage before installing a candidate document or writing storage.

Root cause: layout and paint traversal were recursive and overflowed on 10,000
nested frames; import/recovery committed controller state and autosave before
the browser render ran. Layout and parent-first paint ordering now use explicit
stacks. App render builds detached canvas/layer fragments; controller import,
Reset, history, and normal document actions stage the fragments before state or
autosave changes. Validation, cancellation, and render-stage failures return
without writes. Added deep Node and browser tests plus atomic failure tests.
Checks remain pending; no Node/browser run is claimed here.

## M1-D1 — Open-handler browser regression

Strategy: exercise the product boundary in a same-origin editor iframe, rather
than only testing traversal and controller recovery in isolation. Drive the
visible Open button and file input, then inspect mounted canvas and persisted
autosave after success and injected staging failure.

Root cause: the prior browser harness proved model traversal and a controller
exception path, but never mounted a deep import through the actual Open handler;
it could not catch file-selection, confirmation, DOM staging, or visible-state
regressions. The recovery harness now opens a 10,000-frame JSON project through
the UI, verifies all frames paint and autosave, then injects `createElementNS`
failure and confirms the existing canvas and autosave remain unchanged. Browser
and Node checks remain pending; no execution is claimed here.

## M1-D0 — Safe Open-handler harness

Strategy: require a named in-memory adapter before editor startup and load it as
an external script under a CSP that blocks inline scripts; await the actual Open
handler promise rather than using elapsed time.

Root cause: the previous `srcdoc` bootstrap was inline and could be blocked by
browser content policy; it also relied on a prototype storage interceptor
instead of an explicit adapter. The app now refuses test-mode startup without
the adapter. The harness mounts the real editor with inline scripts blocked,
opens the 10,000-frame project, injects exactly one staging fault, verifies
unchanged canvas/autosave and zero writes, then confirms a subsequent Open
renders and writes successfully. Browser and Node checks remain pending; no
execution is claimed.

## M1-D1 — One-shot staging fault repair

Strategy: make the injected staging fault one-shot, then explicitly count the
unchanged-design redraw before testing a later successful Open.

Root cause: the failure stub threw for every rectangle until the awaited Open
handler returned. Its recovery path rerendered the existing 10,000-frame
document through the same stub, so the handler rejected before the atomicity
assertions. The test now throws only on the first rectangle creation, verifies
all 10,000 prior rectangles are recreated, confirms unchanged design/autosave
and zero failed writes, then verifies subsequent import success. Checks remain
pending; browser and Node runs are not claimed.

## M1-D2 — CSP enforcement regression

Strategy: retain the one-shot staging fault and add an inline execution canary
after the CSP meta tag, asserting that it stays blocked while external boot and
editor modules still start with the required memory adapter.

Root cause: the previous harness configured `script-src 'self'` but did not
prove the browser enforced that policy; a configuration-only check could pass
even if inline execution remained available. The harness now asserts the
canary does not run in both the missing-adapter and adapter-backed frames, while
the latter must complete editor startup and retain the deep-import/fault
recovery checks. Browser and Node runs remain pending; none are claimed.

## M3 — Design systems

Strategy: keep reusable definitions and tokens as optional version-1 document
extensions; resolve component sources, variants, instance overrides, and tokens
through one shared design-resolution pass consumed by both canvas and SVG.

Added reusable component definitions with source object links, instances with
per-instance overrides, named property variants, and `$name` shared variables
for colors and frame spacing. Source edits refresh linked component snapshots;
variant and instance overrides resolve with source defaults. Validation rejects
overlapping/nested component links and circular/unknown variable references.
Legacy version-1 projects with no design-system data remain valid and serialize
without extra keys. Added model and browser-harness coverage for propagation,
overrides, variants, variable resolution, link persistence and SVG parity, plus
Design System controls. Chrome/browser and Node checks remain pending; no
execution is claimed.

## M1-D1 — Design-system regression repair

Strategy: repair the regression assertions to target named resolved objects and
the actual component snapshot schema, without relaxing validation or behavior.

Root cause: the spacing-token test asserted the first resolved object was the
tokenized rectangle even though a frame was inserted first, and the component
cycle check read a nonexistent `component.objects` field instead of
`component.sourceObjects`. Updated both assertions to inspect the intended
object/snapshot. The reported test failure is addressed; rerun `node --test` and
the Chrome browser harness before treating this repair as verified.

## M1-D2 — Legacy history compatibility

Strategy: make design-system operations and history transitions normalize absent
history arrays at their boundary, and preserve optional design-system data
through Undo/Redo.

Root cause: component/variant operations spread `doc.past` directly even though
legacy/version-1 document-shaped inputs may not carry controller history arrays.
The browser reported `doc.past is not iterable`. These operations now treat
missing history as empty, and Undo/Redo retain component and variable metadata.
Added a regression using a legacy document without `past`/`future`; checks remain
pending until Node and Chrome harness runs complete.

## M1-D0 — Frame component validation

Strategy: validate complete component/instance/variant graphs before model
commit, serialization, controller apply, and shared design resolution, rather
than allowing a frame-shaped instance to bypass object checks.

Root cause: instance creation copied frame-only layout fields onto an
`instance` record, while overrides and variant patches were not checked against
their source frame. This allowed invalid projects to reach save/reopen or
render. Instance records now contain only instance-safe fields; component
graphs, variant references, root overrides, resolved colors, and frame spacing
are validated before persistence/render. Controller apply validates before
installing state. Added Node atomicity tests and browser coverage driving editor
controls to create an auto-layout component, insert an instance, switch variants,
reopen valid JSON, and confirm rejected edits leave autosave unchanged. Chrome
and Node checks remain pending; no execution is claimed.

## M1-D1 — Define token before frame instance

Strategy: preserve strict missing-token rejection and fix the harness fixture to
declare its shared color token before creating an instance that references it.

Root cause: the recovery browser scenario called `addInstance(..., {fill:
'$brand'})` before adding the `brand` variable. Validation correctly rejected
the unresolved reference; the test setup order was invalid, not frame-instance
validation. The harness now defines `brand` after component creation and before
instance creation, and a Node regression explicitly checks both rejection of an
undefined token and success after definition. Chrome/Node reruns remain pending.

## M1-D2 — Effective frame overrides and reopen proof

Strategy: validate the fully merged source + variant + instance override before
commit/render, resolve Free-frame movement from the derived object set, and make
the browser reopen assertion select a visibly different valid variant.

Root cause: separately valid frame overrides could combine into invalid geometry;
derived Free-frame IDs were missing from the layout origin map; and the browser
assertion only reread autosave, so it could pass without a successful Open. The
merged override is now validated, layout origins include resolved instance
objects, and the harness opens a distinct Wide variant and verifies its rendered
width and persisted links. Added Node regressions for combined padding/width and
Free-frame SVG position. Chrome and Node checks remain pending.

## M1-D3 — Local child expansion correction

Strategy: preserve the coordinate-space marker during component expansion:
translate legacy absolute descendants once, but leave parent-local descendants
relative until the Free-layout pass applies their displayed parent origin.

Root cause: instance expansion translated every source descendant by the
instance delta, then Free-layout translated `local:true` children by the
displayed frame origin again. The earlier test covered only a legacy absolute
child and missed the editor-created local case. Expansion now avoids the first
translation for local descendants. The regression checks local and legacy
children in the same frame and verifies canvas/SVG positions. Existing merged
override and changed-variant reopen assertions remain. Node and Chrome reruns
remain pending.

## M1-D0 — Autosave/reopen validation parity

Strategy: route serialization, canvas/SVG resolution, and deserialization through
the same full-project validator, then exercise invalid overrides through both
controller apply and the actual editor Open flow.

Root cause: validation focused on design-system links and could treat malformed
containers inconsistently at different boundaries. Project validation now checks
all object records, links, variables, variants, and override structures before
render or save; `overrides: []` is rejected. Added a Node test proving controller
state and storage remain unchanged, plus a real-editor browser Open rejection
assertion before the distinct-variant save/reopen check. `tests/recovery.html`
retains its `#run` harness and PASS/FAIL output. Node and Chrome execution remain
pending; no success is claimed.

## M1-D0 — Shared variable-name validation

Strategy: apply the same variable-name predicate in variable creation and full
project validation, which is already shared by render, serialize/save, and Open.

Root cause: `setVariable` rejected malformed names, but `validateDesignSystem`
only checked that stored names were strings and unique. An unused `bad name`
could therefore pass render/save validation and later produce inconsistent
reopen behavior. Full-project validation now rejects it at every boundary.
Added Node atomicity/valid-round-trip checks and a real-editor Open regression
that verifies an unused malformed variable causes no visible change or autosave
write. `tests/recovery.html` continues reporting PASS/FAIL through `#output`.
Node and Chrome runs remain pending.

## M1-D1 — Optional variables in browser fixture

Strategy: preserve optional version-1 variable arrays and initialize the
browser fixture before inserting the deliberately invalid unused variable.

Root cause: the UI-created component project did not define any variables, so
its serialized project correctly omitted the optional `variables` field. The
regression attempted `.push()` on `undefined` before exercising validation.
The harness now initializes an empty array, then performs the same Open and
zero-write assertions. No product validation was relaxed. Chrome/Node reruns
remain pending.

## M1-D0 — Prototype navigation and frame PNG export

Strategy: store navigation targets on validated source objects so normal project
save/reopen and object history retain links; keep preview state entirely in the
editor, and export frame PNGs by rasterizing clipped frame-specific SVG.

Added editable target-to-frame links, transient preview navigation, and PNG
export at selected-frame dimensions. Full-project validation rejects missing or
non-frame destinations. Preview does not call controller apply or persist.
Model regressions cover link round-trip and frame-sized clipped SVG; the
real-editor browser harness uses controls to link, preview with zero writes,
reopen, then captures PNG dimensions, color, and artboard-edge pixels. Checks
remain pending; no Chrome or Node run is claimed.

## M1-D1 — SVG preview click test compatibility

Strategy: dispatch a bubbling browser click event on the SVG hotspot instead
of calling the HTML-only `.click()` convenience method.

Root cause: the browser regression selected an SVG element and invoked
`.click()`, which is not exposed by the harness browser's SVGElement
implementation. The test failed before it could verify preview navigation.
It now asserts the hotspot exists and dispatches a bubbling `MouseEvent`;
the production navigation handler remains unchanged. Chrome and Node checks
remain pending.

## M1-D0 — Prototype PNG harness CSP and timeout repair

Strategy: allow only blob-backed images in the isolated editor iframe CSP,
retain `script-src 'self'` so inline scripts stay blocked, and bound the
browser's PNG wait so a stalled export becomes a visible harness failure.

Root cause: PNG export rasterizes a generated SVG via a blob URL, but the
recovery iframe CSP permitted only same-origin image loads. The browser check
could therefore hang waiting for an image that CSP blocked. The harness now
adds `img-src 'self' blob:` without relaxing script policy, verifies that
policy and blocked inline canary, and rejects a PNG wait after five seconds
with a `FAIL:` reason written by the existing `#run` handler. The real-editor
check now reopens the linked project before testing preview and PNG dimensions,
color, and clipping. Checks remain pending; no browser or Node success claimed.

## M1-D1 — Layout-resolved PNG export dimensions

Strategy: resolve the selected frame through the same layout pass used by its
SVG export, then verify raster dimensions and edge clipping with an actual
nested Stretch frame and artwork extending past its artboard.

Root cause: the PNG command sized its canvas from the persisted frame record,
while `exportFrameSvg` used layout-resolved geometry. Stretch can change a
nested frame's displayed width, so canvas scaling and artboard dimensions
diverged. The command now uses `layoutObjects(controller.current)` for the
selected frame. Added a model regression and expanded the real-editor harness
fixture to a nested Stretch frame with differently colored overflowing art;
it checks resolved dimensions, interior color, and the clipped edge. Node and
Chrome checks remain pending; prior reported runs are not independently verified.

## M2-D4 — Stretch resize repair

Strategy: identify dimensions controlled by a parent's `stretch` alignment at
the shared document update seam, so UI keyboard actions and model callers get
the same no-op result rather than saving values the layout pass will mask.

Root cause: only movement was treated as layout-managed; `updateObject` and
`resizeObject` still committed stretched cross-axis changes. The model now
preserves those controlled dimensions, while allowing main-axis edits, and
semantic no-op detection prevents history/autosave writes. Added a vertical
stretch regression for Shift+Right-equivalent width edits and main-axis resize.
Node/browser checks remain pending.

## M2-D3 — Managed-child drag repair

Strategy: treat parent layout as authoritative and reject movement at both
pointer-start and the document move/drag seam, rather than compensating for
masked coordinates after pointer-up. This prevents preview drift and history
entries, including for a Free frame managed by an auto-layout parent.

Root cause: the prior repair propagated descendant deltas but still let a drag
preview mutate stored coordinates for layout-managed frames. The derived layout
masked the frame position while applying the inverse delta to legacy children.
Managed items now cannot start a pointer gesture, and model move/drag operations
are no-ops. Added a regression for no history on managed-frame drag. Checks
remain pending; no Node/browser run is claimed.

## M2-D2 — Nested free-frame movement

Strategy: keep legacy child coordinates absolute but propagate a positioned
Free-frame delta to its descendants; mark newly-created nested objects as
parent-local so their location is based on the frame's displayed origin.

Root cause: the layout pass only updated children for non-Free frames, and the
UI seeded new descendants from stored parent coordinates. The pass now translates
legacy absolute descendants when their Free frame is repositioned and resolves
local child coordinates relative to the displayed frame. Added regressions for
parent movement/reflow with legacy and newly-created children. Checks remain
pending; no Node/browser run is claimed.

## M2-D1 — Auto-layout repair

Strategy: constrain reorder operations to the selected object's sibling set,
then use a shared hierarchy-aware render ordering for canvas and SVG. Clamp
stretch cross-size to preserve nested-frame padding plus a positive inner area.

Root cause: flat global layer swaps allowed a child to precede its opaque parent;
stretch used available cross-space directly even when smaller than nested frame
padding requirements. Added regressions for sibling-only reorder, parent-before-
child render order, and nested stretch minimums. Checks remain pending; no Node
or browser run is claimed here.

## M1-D2 — Recovery UI repair

Strategy: remove all download-as-authorization language and make storage state
visible in the persistent header. Raw download remains informational and
damaged storage remains permanently read-only across import and Reset.

Root cause: stale UI text implied raw download permitted replacement, and the
header label stayed “Saved locally” in unavailable state. Updated the raw action
feedback and header to report saved, damaged-read-only, or memory-only state;
the removed controller download marker is no longer referenced. Node and
browser harness assertions check zero writes to damaged storage after download,
import, and Reset. Verification remains pending in this environment.

## M1-D0 — Damaged storage read-only repair

Strategy: remove raw-download authorization entirely. A damaged autosave remains
in `damaged` state for the full session; import and Reset update only memory and
JSON export, never the damaged storage key. Available and unavailable states
retain their own write behavior.

Removed duplicate app-level persistence after controller actions. Added Node
and browser-harness assertions that raw download, edits/history, import,
cancellation, and Reset cause zero damaged-key writes. The harness uses a
temporary namespaced real browser localStorage key and removes it afterward.
Tests and browser harness remain unrun here; Architect owns the official check.

## M2-D0 — Auto layout

Added nested frame membership via `parentId` and frame layout settings in the
existing version-1 object schema: horizontal/vertical/free positioning, gap,
padding, and start/center/end/stretch alignment. A pure layout pass computes
derived child positions for the canvas and SVG; committed child geometry remains
the source so Undo/Redo and reordering are deterministic. Resizing a frame
reflows children. Existing v1 objects lacking these optional fields remain valid
and default to free positioning.

Added model regressions for nested frames, resizing/reflow, child reorder,
Undo, SVG parity, and legacy v1 import. Browser controls expose layout settings
and “Add inside selected frame.” Tests and browser acceptance were not run here;
Architect owns official verification.

## M1-D1 — Repair

Strategy: preserve the permanent read-only invariant and align the 10,000-layer
recovery assertion with it; recovery into memory is not a persistence action.
Root cause: one stale test assertion still expected a write after damaged-state
Reset, despite prior assertions and implementation requiring zero writes. The
assertion now checks zero after import, edit/history, Reset, and the 10,000-layer
case. No implementation authorization was weakened. Node and browser runs remain
pending in this environment.

## M1-D0 — Recovery architecture

Storage now has explicit `available`, `damaged`, and `unavailable` states.
Damaged raw autosave bytes remain permanently read-only for the session;
download, import and Reset cannot authorize or perform writes. Import and Reset
change memory only. Unavailable storage keeps editing and JSON export in memory.
Browser actions no longer follow controller writes with a second persistence
call, and exactly one Reset handler is active.

Added `tests/recovery.html` / `tests/recovery-browser.js` as an in-browser
recovery harness for actual browser storage persistence, denial, raw backup,
cancellation and confirmed recovery. Node regressions cover state transitions,
write failure, cancellation, Undo with preview, and layer boundary. Neither
Node nor browser harness was run here; Architect owns official verification.

## M1-D0 — Safe recovery

Added controller regressions for denied storage access, failed autosave writes,
cancelled dirty import, the 10,000/10,001-layer boundary, and Undo while a drag
preview is active. Failure coverage asserts the original unreadable autosave
bytes remain unchanged, current in-memory JSON remains exportable, and cancel
does not change document/storage/write count.

Verification not performed: this environment has no Node test runner or browser
automation access, so `node --test` and the requested in-browser preservation
check remain pending. No claim is made that actual browser storage behavior was
verified; Architect owns the official check.

## D6 — V4 storage/recovery fixes

`DocumentController.restore` now accepts a lazy storage provider and resolves
the browser `localStorage` property inside its protected startup path. Denied
access remains usable memory-only, with persistent warning and ordinary current
project JSON export. Readable-but-invalid stored bytes remain preserved; a
separate raw recovery download is exposed for inspection and remains distinct
from current-design JSON export. It does not authorize any storage write.

Valid imports are parsed before confirmation. Dirty in-memory work requires
confirmation before replacement; Reset always confirms. Cancellation leaves
controller document and storage untouched. Toolbar Undo/Redo now clear preview
and rerender even when there is no history, without causing a persistence write.

Shared-controller regressions cover denied provider acquisition, recovery
confirmation/cancellation, raw versus current export, and no-op history with a
transient preview. Not run here (no shell/test runner). Browser acceptance and
Architect's official check remain pending; no M2 work started.
