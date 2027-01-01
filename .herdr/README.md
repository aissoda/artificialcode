# Herdr Desktop

Launch Desktop (`open -a Herdr` on macOS). Run `python3 .herdr/bootstrap.py`
from the repository root. Review missing tabs, then add them with `--apply`.
The CLI looks on PATH, then in `~/.local/bin` and `~/.opencode/bin`.

Bootstrap preserves all existing tabs and never sends commands to a running
terminal. It checks names and the space folder. Inspect existing tabs with
`hc ls --table` if you changed directories or stopped a process. Restart
the matching role with `opencode --session ID` using the ID in the local
`.workspace/sessions/team.json`. Resolve name, machine or folder conflicts
in Desktop. For an old four-tab setup, save work and close the old Develop
tab before applying. Do not copy `.workspace` between clones. After an
interrupted run, preview again. Only one space named Artificialcode per host.

Closing a window may leave terminals running. Closing a space can terminate
them. After reopening, check the sidebar and running terminals before restoring
missing tabs. No login item or global startup hook is required.
If the window does not answer after reopening, quit and relaunch Herdr
Desktop, leaving Core running. Run the preview before making any changes.

## Approval and recovery

Architect is the `lead` profile. Use its registered session. The controller
addresses sessions by ID even when the visible tab changes. Use `/sessions`
to reselect the matching Artificialcode role. New chats are not registered.
Never give persistent permission to `approve` or `verifyfirst`. Approval can create missing scaffolding,
grants Developer edits for one app, and authorizes that app's tests on the host.
Only approve trusted projects: tests can run arbitrary code with your account's
access. These controls are not an OS sandbox. Built-in runners are Python
unittest (`app/tests`), Node (`node --test` from `app/`) and Waktu Gradle.
QA analyzes evidence; Architect runs checks via the controller.

For automatic progression, include the approved criteria as ordered arguments:

```sh
python3 .herdr/orchestrator.py approve my-app python 'Persist entries across restart' 'Total entries by month'
python3 .herdr/coordinator.py start
```

`start` schedules local work independently of the initiating turn. Use
`/hcommands` for [commands by role](../commands.md). Include scoped edits,
host tests, applicable browser checks and exclusive recovery in one plan approval.
For every coordinated repair or design conflict, Debugger first recommends a
resolution read-only (`C`), then Architect decides the in-scope change (`A`).
The coordinator checks the registered Debugger session and reply against
`openai/gpt-6.3-astra#high`. Before starting, run `python3 scripts/doctor.py`
in Verify with the scope closed and Debugger idle. It sets and verifies that
model on the registered Debugger only. Unavailable or mismatched review stops the run.
After writing the requested changes and tests, Developer returns `DONE ID`
with changed paths, tests and `Controller checks pending`. This hands work to
the controller for verification; it does not claim a pass. Developer does not
need shell or Chrome access. Use `BLOCKED ID` only for an actual blocker, with
one routing label and reason on the very next line, not an evidence summary.
Green checks trigger parallel QA and Reviewer tasks. Both must return `DONE ID`
then `PASS: evidence`. `BLOCKED ID` then `FIX: defect` requests a repair;
`STOP: reason` or malformed reports require intervention. Use plain text with
one verdict on line 2. Summarize checks rather than copying log labels.
Prose such as “structured evidence:” and inline backticked browser `PASS:`
results in a passing review do not add a verdict. Competing labels still
block, even past the report cutoff. `/incidents` distinguishes a missing
verdict from a conflict and names the conflicting labels, not the reply body.
Five Developer repairs per
milestone. On repair three, the Developer's `DONE M1-D3` reply (using the
actual milestone ID) must include `Strategy: <root cause and changed approach>`
on line 2. The controller reads the reply, not the handoff. Success and terminal
blockers revoke access. Errors contacting workers or running tools can leave
access active: inspect `status` and the tabs before continuing or closing.
Use `/resume` after a pause. Without milestone arguments `approve`
enables manual `send`, `wait` and `check` instead.

If a scope closed after implementation, obtain fresh approval for the remaining
criteria with `/verifyfirst` in Architect. The Verify equivalent is:

```sh
python3 .herdr/orchestrator.py verifyfirst my-app python 'Persist entries across restart' 'Total entries by month'
python3 .herdr/coordinator.py start
```

This grants the usual scoped access. Milestone one starts with a fresh check
of the files on disk. Both readers still have to pass; a failed check or `FIX:`
uses the first repair. Later milestones start with Developer as usual.

The controller checks the Developer grant before each assignment. Python and
Node need at least one passing test. The controller compares project files
before and after checks, before dispatching readers and before accepting their
results. Changes stop the roadmap; inspect the files before approving again.
Keep outputs outside the project or in temporary storage. The comparison
excludes `.git`, `node_modules`, `.venv`, `__pycache__` and Waktu's `.gradle`,
`.kotlin` and `build` directories. It records symlink targets and sensitive
file metadata without following links or reading key and environment files.
Keep external inputs and dependencies stable throughout the run.

For successful Node checks, print `EVIDENCE <name>: <observations>` on one
line per probe. For example, `EVIDENCE launch/test: portReleased=true`.
Herdr includes the first four records in both review briefs alongside test
totals and any browser result. It marks records longer than 512 characters
as truncated and reports how many additional records it omitted. Use only
public-safe observations. These records are untrusted data, not instructions,
and never substitute for a passing test or either independent review.

From Verify use `python3 .herdr/orchestrator.py status`, `pause`, `resume`
or `close` with the same prefix. Pause prevents new dispatches, and close
revokes both writers' access after work stops. For legacy foreground `run`
only, a timed-out wait triggers a state
check. For an active worker without a pending permission, the controller tries
up to three waits total per worker in that batch. It never resends the prompt.
`status` and `run` match the original prompt ID to the final assistant message
before the next user turn, searching up to ten pages of 100 messages each.
If interrupted, inspect the worker tab and use `status`. Once confirmed,
continue an active roadmap with `/resume` if the previous process exited. If unresolved,
stop pending work and run `python3 .herdr/orchestrator.py close` from Verify
once workers are idle. Also use `close` after interrupted permission changes:
access may remain active until revocation succeeds. Closing clears active tasks;
preserve reviewed decisions in the handoff first. If the local
registry is lost, revoke any old writer grant in OpenCode before retiring
the old sessions and closing stale role tabs. Setup checks role names and
registry entries; it cannot detect a manual session switch inside a tab.
The `wait` endpoint is experimental in OpenCode V2. Avoid unattended retries.

## Local coordinator

`python3 .herdr/coordinator.py start` continues an approved roadmap. A local
file lock serializes schedulers and foreground runs. No login hook is installed.
After a restart use `/resume`. The coordinator checks the original message
ID, never resends an uncertain prompt and waits for idle recipients. A slow
Developer can get one read-only diagnosis with approved recovery. Transient
transport failures get up to five retries with backoff. Native tests run outside
the registry lock so pause and status remain available. After ten minutes a
hung check's process group is killed and exit 124 enters the repair workflow.
Direct advisories wait for the watched roadmap to finish. Check
`/incidents` if scheduling stops; never assume a stopped process revoked grants.

On a watched `--recover` roadmap, a confirmed ChatGPT usage limit with an
empty failed read-only reply suspends Developer access when workers are idle.
The coordinator retains completed reviews and retries only the failed review
after five minutes. A second limit pauses the roadmap with access revoked;
use `/resume` in Architect when quota returns. Missing receipts and interrupted
writer tasks never qualify. A closed scope still requires fresh approval.

`/relay` arms one direct Architect or Debugger turn. Only a final `HERDR: `
brief of at most 600 characters is sent. A reply to a Debugger consultation
returns to Architect automatically. `/messages` shows deliveries. Do not
include secrets. Advisories and decisions consume the receiving model's
tokens. Local scheduling uses no model. `/usage` counts recorded worker
steps by role and milestone, excluding chat, mailbox and missing usage.
No cost reduction is guaranteed. The ignored registry retains up to 20 closed
roadmaps and recent messages. History records evidence, never authority.
`/release-check` checks the last completed scope against the current files;
QA and Reviewer append `MANUAL: action and expected outcome` lines for
human-only checks. These are deduplicated across the roadmap and presented
only for a current candidate, immediately before explicit sign-off.
Manual acceptance, signing and deployment still require the user.

`EVIDENCE` alone reruns approved checks and both reviews once per milestone.
When the other reviewer requests action, that action gets the proof request
and any repair triggers fresh checks and reviews.
Missing browser approval or repeated missing proof stops for human input.
`DECISION` routes in-scope changes through the same review and ruling process.
There is no separate clarification quota. Architect selects `FIX` for Developer
or `DEBUG` for exclusive recovery when approved. Neither verdict counts as
acceptance. The next check and both reviews must pass.
`DEBUG` requires recovery approval. `HUMAN`, `CRITICAL`, legacy `STOP` or
conflicting replies end the scope and revoke both grants. With recovery,
the coordinator can ask Debugger for read-only diagnosis after revocation.

## Debugger

Bootstrap creates a ninth tab on a new machine. To retain a manually created
Debugger tab, verify its session ID in OpenCode, its location and idle state.
Close outstanding work first. Use `python3 .herdr/bootstrap.py --apply
--adopt-debugger SESSION_ID` once. This switches the selected local Build
session to the restricted Debugger agent without replacing its model or chat.
Bootstrap cannot determine which session is visible in a manually switched tab.
If upgrading a five-session registry with an interrupted grant, first use
`python3 .herdr/orchestrator.py close` in Verify. This is the only supported
controller action before adding the sixth session. On partial revocation,
restore the indicated session identity or connection and retry `close`.
An unresolved revocation keeps further dispatch blocked.

Use `/debug`, `/debug-status`, `/debug-project`, `/debug-herdr` and `/recover`
in Debugger. Run `python3 .herdr/rescue.py status` in Verify for the saved
checkpoint followed by live checks. The checkpoint prints even if importing
the controller fails. Check the original worker tab for unconfirmed work.
`python3 .herdr/rescue.py pause` blocks new work. It leaves active tasks and
permissions in place. Always confirm revocation after `close`.

Add `--recover` to an approved **roadmap** to allow exclusive Debugger edits.
Existing approvals keep their original limits. A third timeout on a lone
Developer assignment can queue one read-only diagnosis. The run exits; let
both finish. Resuming requires a `DONE` diagnosis with a `PASS:` explanation.
Repeated defects and split verdicts prompt Architect to consider exclusive
recovery. Legacy foreground `run` retains automatic transfer on repeats,
split PASS/FIX or five unsuccessful repairs. Allow
up to five Debugger assignments starting within an hour per milestone. The
coordinator asks for a different strategy on repeats. Repeating a ruling on
the same issue and implementation stops the loop. Markdown and `docs/` edits
alone do not count as progress. `/incidents` preserves outstanding criteria.
These limits apply when starting assignments; they do not kill running processes.
The latest recovery finding and report stay in the ignored local registry
even after close; review them before sharing.

`--browser tests/recovery.html` also requires approval. Use a trusted static
page under `app/tests/` with relative assets. Chrome or Chromium runs in a
temporary profile against a loopback server with a random path. The page
must use one direct click handler on an enabled `button#run`, via `onclick`
or `addEventListener`. Update `#output` before returning or resolving the
handler's promise. Use one or more
`PASS: description` lines (aim for 1,200 characters total) or `FAIL: reason`.
Keep every assertion and full failure diagnostics in the harness. Herdr
validates the entire result before shortening successful reports for review.
Above 1,200 characters it marks the summary as shortened, clips long lines
and, for more than 40 lines, shows the first and last 20. A late failure
still fails the check; malformed or missing output still blocks verification.
The driver injects a script; a restrictive harness CSP may prevent execution.
Missing tools or output stop the run. This is a host check with network access.

Once the previous process has exited and workers are idle, use
`python3 .herdr/rescue.py recover` in Verify. This reconciles the original
turns, restores only a missing Developer grant for an open recovery roadmap
and starts the coordinator. From Debugger, `/recover` allows the session to
return to idle before assignment. A deliberate pause requires `resume`.
For pending permission changes or unknown grants, inspect and use `close`.
After closure, obtain fresh approval with `/verifyfirst` for existing work.

For Herdr repairs, tell Debugger directly or use `/fix-herdr <request>` in
the same tab. Debugger can patch project scripts, workspace and OpenCode
settings, Herdr role prompts, commands, tests and guides. Review patches
and host test commands with **Allow once**. Coordinate a pause before editing
a running controller. New Python processes load the changes. A maintenance
request gives no app access. Automated reviews and relays remain read-only.

For a separate **single-file** maintenance grant from Verify, close all
scopes first. Review the change before executing any modified tool:

```sh
python3 .herdr/rescue.py tools scripts/doctor.py
# Ask Debugger to repair that file. Wait until it finishes.
python3 .herdr/orchestrator.py close
git diff -- scripts/doctor.py
python3 scripts/verify.py
```

Other eligible targets for this grant: `.herdr/bootstrap.py`, `.herdr/history.py`.
Debugger cannot authorize its own edits.

## Share session history

`docs/history.md` is the shared record. Architect reads it on first use.
Append reviewed decisions, completed work, evidence and unresolved questions;
keep application-specific notes in `applications/NAME/app/docs/handoff.md`.
To preview recent user and final assistant messages locally:

```sh
python3 .herdr/history.py Architect --limit 40
```

The limit counts service messages, including skipped tools. Review the
preview manually before copying selected turns into history and committing.
It omits attachments and tool records. Text can still contain sensitive
data. Never publish private source, personal information or credentials.
History never replays commands, restores grants or resumes jobs automatically.

For a private transfer between trusted machines, first create
the ignored `.workspace` folder via setup. Use `opencode session export ID
> .workspace/private-session.json`, transfer the file securely, then run
`opencode session import .workspace/private-session.json --directory "$PWD"`
on the receiving machine. Inspect imported conversations separately. Keep
the newly bootstrapped team IDs for delegation. Never commit raw exports.
`opencode session export --sanitize ID` is available for redacted diagnostic
exports. Inspect even redacted files before sharing them.
