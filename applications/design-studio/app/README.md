# Open Studio (design-studio)

Dependency-free desktop browser editor using native ES modules and SVG.

## Prerequisites and local launch

Requires a modern browser and Node.js. From this directory run `python3 -m
http.server 8000`, then open `http://localhost:8000/`. Serving over HTTP is
recommended because browser modules and local storage are more predictable
than `file://`. No build, install, or lint step is needed.

## Tests

Run `node --test` from this directory. Tests cover model limits, the shared
document controller (including undo/redo during transient previews), persistence,
invalid inputs, nested auto-layout reflow and explicit SVG clipping. For browser storage recovery checks,
start the local server and open `/tests/recovery.html`, then run its harness;
it uses a temporary namespaced storage key and cleans it afterward.
The document model also has a 10,000-deep nested-frame regression; project
imports stage rendering before changing the active document or autosave.

## Browser acceptance checklist

1. Start with the empty canvas; create a frame, rectangle, ellipse and text.
2. Select and drag objects; use the text layer's explicit **Edit** button
   (keyboard reachable) to edit text. Rename layers and use up/down controls
   to reorder them.
3. Make several edits, use Undo and Redo (or Ctrl/Cmd+Z and Ctrl/Cmd+Shift+Z).
   During an active drag, trigger Undo then Redo and confirm only committed
   positions are used. Verify no-op Undo/Redo do not rewrite storage.
4. Reload and confirm the design restores from local storage.
5. Export JSON, make another edit, then Open the exported JSON and verify the
   prior design returns. Try a malformed JSON file and confirm current work stays.
6. Export SVG, open it in a browser, and compare object positions/colors with
   the canvas. Confirm there are no selection outlines in the export and
   objects beyond the 900×600 artboard are clipped in editor and export.
7. Start a drag, choose Open, and confirm old pointer events cannot move the
   imported project. Try an invalid file and confirm design and autosave remain.
   Enter a blank layer name, reload, and verify the prior valid name persists.
   Include XML control characters in text and inspect the exported SVG.
8. Damage the saved project JSON and reload: the warning must be visible and
   the damaged bytes must remain untouched after raw download, confirmed
   import, and confirmed Reset. Cancel recovery and verify design/storage stay
   unchanged. If browser storage access is denied, verify the memory-only warning
   stays visible and JSON export still downloads.
9. Check the 10,000-layer limit: a 10,001st create/import is rejected and the
   last valid saved project remains reloadable.
10. Select a frame and set horizontal/vertical flow, alignment, gap, and padding.
     Enable “Add inside selected frame” to create nested frames/children. Resize
     the parent, reorder its children, verify reflow, then Undo and compare the
     editor positions with exported SVG.
     Move/reflow a parent around a Free-position nested frame and verify its
     existing and newly-added descendants stay attached to the displayed frame.
     Try dragging an auto-positioned child/frame: it should not preview, commit,
     or create history; use sibling reorder or parent layout controls instead.
11. Use the recovery browser harness, which verifies its inline-script CSP
    canary stays blocked. It mounts the actual editor only with an explicit
     in-memory storage adapter, drives Open with a 10,000-deep project through a
     dispatched file-input change, and awaits the handler's returned promise. It
     injects one staging fault, checks the design is unchanged and the fault
     causes zero writes, then confirms a subsequent Open succeeds.

## Limits, QA fixes and pending checks

This editor supports basic shapes/text and nested frames with horizontal or
vertical auto layout, start/center/end/stretch cross-axis alignment, gap and
padding. Reorder controls move siblings only; canvas and SVG always paint a
frame before its descendants. Stretch preserves nested-frame padding minimums.
Resizing a parent recomputes child positions. Layout does not distribute or
resize main-axis child sizes. Stretch-controlled cross-axis dimensions cannot
be manually resized (the edit is ignored without history). Auto-positioned
children are not draggable; change their parent layout or reorder siblings.
Selection, drag movement, keyboard resize, direct name/text edits, and simple
layer order are supported.
The Design System controls create reusable components from selected source
objects, add linked instances, define a width variant, and store shared color or
spacing variables. Source edits propagate to instances; instance overrides and
variant overrides resolve in both canvas and SVG. Variables use `$name` tokens.
Nested component links, circular variable references, invalid frame-instance
overrides, invalid variant values, and malformed shared-variable names are
rejected before render or persistence, even when a variable is unused.
Save, Open, and canvas/SVG resolution validate the same version-1 project shape;
an invalid override cannot replace the visible design or autosave.
Prototype click-target links are editable and saved with their source object;
preview navigation stays transient. Selected frames export as PNGs sized to the
frame artboard and clipped at its boundaries.
Frames are visual white rectangles; they do not clip, constrain, or own other
objects. No multi-select, snapping, zoom, pointer resize handles, typography
panel, or advanced layout. Text editing uses the browser prompt.
QA fixes include drag commits only once after a nonzero pointer-up (cancel and
click do not commit), editor shortcuts leave text/input editing alone, strict
bounded JSON validation, and SVG output clipped to the full 900×600 editor
viewport rather than a first-frame crop. Long layer lists scroll within their
panel; desktop columns remain reachable down to 650px viewport width.

Invalid saved project data produces a visible recovery warning and is not
silently replaced during startup. Committed records are validated before
history or local storage; SVG text strips XML 1.0-illegal code points.

Storage access is acquired lazily inside a protected provider call. If access
throws, editing stays available in memory-only mode and the ongoing warning
explains that reload will lose changes; normal JSON export remains available.
Storage is explicitly classified as available, damaged (readable invalid bytes),
or unavailable (access/write failure).
If storage is readable but contains invalid project bytes, that state is
permanently read-only for the session. Raw recovery download is informational;
it never authorizes writes. Import and Reset can change the in-memory design
after confirmation, but neither writes to the damaged key. The regular JSON
export contains the current in-memory design, not corrupt stored bytes. A valid
import is parsed before any confirmation; if there are unsaved in-memory edits,
replacement requires confirmation. Reset always requires confirmation. Cancel
leaves the committed design and storage unchanged.

Run `node --test` locally. Acceptance checklist above remains pending manual
browser execution; Architect owns the official repository check. No browser
automation or official check result is claimed.

Display rebrand only: persisted storage key, version-1 project format, and
`design-studio` application slug are unchanged. The header reflects saved,
damaged-read-only, or memory-only storage state. A raw damaged-storage download
is informational; it never unlocks writes. JSON export backs up the current
in-memory design.
