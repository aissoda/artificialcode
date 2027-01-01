# Herdr V2 operations

For normal use open **Artificialcode → Architect** and type `/project`.
See the [four commands](../commands.md) or [web planning contract](web.md).
Run the following shell commands from the checkout root in **Verify**.

## Upgrading from six roles

Finish existing work and close the old scope first. Verify there are no
outstanding grants or permission prompts. Leave the old tabs idle, unselected
and unsplit. Keep an independent backup of valuable local work. Open Desktop
and check that the tab names correspond to the correct sessions.

```sh
python3 .herdr/bootstrap.py --migrate
python3 .herdr/bootstrap.py --migrate --apply
python3 scripts/doctor.py
python3 .herdr/bootstrap.py
python3 .herdr/rescue.py status
```

Review the first command's preview before applying. Migration takes the
coordinator and registry locks, checks all six bindings, saves the initial
registry and tab state to `.workspace/sessions/team.v1.json` and settles the
old Researcher, QA and Reviewer tabs. Their terminals and OpenCode history
remain available. Only Architect, Developer and Debugger stay registered.
If interrupted, inspect the layout and preview again. Retry with the same
bindings. Never copy a registry from another machine.

For rollback while V2 is still installed, close work and preview
`python3 .herdr/bootstrap.py --rollback`. Use `--rollback --apply` to restore
the old bindings and the visibility of surviving tabs. This preserves recent
history and never replays old grants. Then restore the matching pre-V2 project
settings and controller together from Git before starting V1. Inspect any
missing tabs manually. Rollback does not remove application code or designs.

## Desktop setup and recovery

For a fresh checkout follow [setup](../README.md#first-setup). The expected
layout is three registered sessions and Verify, Git and Runtime shells.
`python3 .herdr/bootstrap.py` previews missing tabs. With `--apply` it adds
them without sending commands to existing terminals. Only one local space
named Artificialcode should point at this checkout. Resolve conflicting tab
names, paths or unregistered sessions before retrying.

Closing a space can terminate terminals. Closing a window can leave them
running. Check `hc ls --table` and Desktop first. The controller addresses
sessions by the IDs in `.workspace/sessions/team.json`; Desktop cannot
guarantee which chat you selected manually inside a tab. Reselect the
registered session or use `opencode --session ID` in a stopped role terminal.
For an existing idle Build session in a manually created Debugger tab,
verify its identity before `python3 .herdr/bootstrap.py --apply --adopt-debugger SESSION_ID`.
This selects the restricted Debugger profile and retains its chat.

## Approval and scope

Architect is the `lead` profile. Use **Allow once** for `draft`, `approve`
and `verifyfirst`. Authorize only the exact project, checks and recovery you
reviewed. Tests run on the host as your account and can execute arbitrary
code. OpenCode file permissions and snapshots do not sandbox host processes.

Web work proceeds in two scopes. First agree on terminal wireframes, then
authorize isolated mockup access and local Chrome. For example:

```sh
python3 .herdr/orchestrator.py draft my-app 'P01 Tasks: add a task, see it in the list, retry failed saves. Stack controls on phones.'
python3 .herdr/coordinator.py start
```

Developer may edit `.workspace/drafts/my-app/frontend/` and `design.json`.
The controller checks the preview and Debugger reviews it against the
wireframe. After closure, `python3 .herdr/orchestrator.py preview` serves
the frozen sample site on loopback for 30 minutes. Check every page, goal
and replacement. Revisions require another draft review. With explicit
approval of the exact version, substitute the returned digest below:

```sh
python3 .herdr/orchestrator.py approve my-app node --design PREVIEW_DIGEST --recover
python3 .herdr/coordinator.py start
```

This can create a missing project, publish the local reference under
`output/my-app/v001/`, copy the reviewed frontend and grant edits inside
`applications/my-app/app/`. Replaced files are backed up under
`.workspace/backups/my-app/v001/`. Only approve replacements you intend.
If a replacement or saving the approval fails, the controller rolls back
the publication. After a crash or concurrent edit, inspect the app, backups
and saved version before retrying. Preserve all unrelated edits.
Reference PDFs are skeletal. The browser compares layout and exact PNGs at
375, 768 and 1440 pixels with the same Chrome version. Use deterministic
fixtures and fonts, plus separate app tests for real behavior. Check changed
browser versions, baselines and environments before requesting a new review.
Never replace a reference to silence a failing comparison.

After closure, request fresh approval to check existing files first. Use
the saved reference digest from `status` → `designs`:

```sh
python3 .herdr/orchestrator.py verifyfirst my-app node --design REFERENCE_DIGEST --recover
python3 .herdr/coordinator.py start
```

For non-web work, use `approve my-app python 'Persist entries across restart'
'Total entries by month'` with the same Python prefix and coordinator start.
The built-in runners are Python unittest under `app/tests/`, `node --test`
in `app/`, and the Waktu Gradle checks. Python and Node require a passing
test. `verifyfirst` starts with a check in place of the initial edit.
Omit `--recover` to withhold exclusive Debugger recovery.

## What the coordinator checks

1. Developer writes tests and implementation, reports changes and hands off
   with checks pending. The controller runs the app suite, any additional
   approved harness and the relevant design journeys. The last milestone
   repeats design checks across all pages. A hung native check is terminated
   after ten minutes. Keep generated artifacts out of the source tree.
2. A failing check or `FIX` goes directly to Developer. Repair two requires
   a revised `Strategy:` in the reply. Drafts allow two repairs. For apps,
   approved recovery transfers the exclusive writer grant after two routine
   repairs or on an explicit recovery finding. Without it, the Developer
   limit is five repairs per milestone. Debugger may start up to five repairs
   within one hour per milestone, stopping early on repeated lack of progress.
3. On green checks, Debugger reviews read-only on Astra high. Architect
   reviews any milestone in which Debugger wrote code, including repairs
   outstanding when a project reopens. Recheck after every repair.
   `DECISION` directs in-scope conflicts to Architect with Debugger
   advice. A ruling alone never passes a milestone. Critical risk, missing
   authority, conflicting reports or exhausted limits stop the run.
4. `EVIDENCE` requests one recheck and review for missing proof. Check the
   full `.workspace/evidence/<project>/` record before requesting this.
   For Node, print `EVIDENCE case-name: observations` on one line per probe.
   Briefs show up to four records, each at most 512 characters. Full runner
   output and any harness observations stay local. Keep secrets out of logs.
5. Project snapshots include untracked files, with exclusions for `.git`,
   `node_modules`, `.venv`, `__pycache__` and Waktu build caches. Keep inputs
   and tooling stable. Changed source, evidence from any milestone or references invalidate
   verification. `/status release` checks the latest completed candidate
   and lists human-only steps immediately before explicit sign-off.

An optional additional `--browser tests/recovery.html` requires explicit
approval and a trusted static page under `app/tests/`. Use a single direct
click handler on an enabled `button#run`. Write `PASS: description` lines
or `FAIL: reason` to `#output` before it returns or resolves. Use relative
assets. The driver injects a script; a restrictive CSP may block it. Chrome
uses a fresh profile and loopback origin. The controller validates every
line before shortening the report. This extra harness is independent of
the automatic web design checks.

## Interruptions and diagnosis

Use `/status issues`, then `/fix` for diagnosis. A local lock serializes
coordinators. No login hook is installed. The controller checks original
message IDs, retries transient transport failures with backoff and leaves
uncertain deliveries for inspection. Never replay an uncertain assignment.
On a watched recovery run, a confirmed empty read-only ChatGPT quota failure
can suspend access and retry only that review after five minutes. A second
limit pauses the run with access revoked. Use `/control resume` after quota
returns. A deliberate pause stops new work and leaves grants in place.

```sh
python3 .herdr/rescue.py status
python3 .herdr/coordinator.py incidents
python3 .herdr/orchestrator.py status
```

If the coordinator stopped, inspect worker tabs and permissions. For an
open, idle recovery scope, `python3 .herdr/rescue.py recover` reconciles
confirmed turns and can restore a missing Developer grant. To continue
after a pause use `python3 .herdr/orchestrator.py resume` and start the
coordinator once. An interrupted permission change can leave access active.
After workers stop, use `python3 .herdr/orchestrator.py close` and confirm
revocation in `rescue.py status`. If revocation fails, restore the affected
identity or connection and retry close. If the registry is lost, revoke
old writer grants in OpenCode before setting up new sessions.

## Maintenance and history

Use `/fix <request>` in Debugger for an explicit local Herdr repair. Review
patches and test commands with **Allow once**. Keep maintenance separate
from an active coordinator. Automated reviews and advisories are read-only.
For a separate single-file grant from Verify with all scopes closed, use
`python3 .herdr/rescue.py tools scripts/doctor.py`. The other eligible files
are `.herdr/bootstrap.py` and `.herdr/history.py`. Revoke the grant with
`close` once idle and inspect the diff before running modified tools.

`/status messages` shows recent Architect–Debugger exchanges. `/status usage`
reports recorded worker usage. The private registry retains up to 20 closed
scopes. To review recent chat locally use `python3 .herdr/history.py Architect
--limit 40`. Inspect the text for sensitive data. Only share reviewed decisions
in [history](../docs/history.md) and project specifics in `app/docs/handoff.md`.
For private transfer between trusted machines, export to ignored `.workspace/`
with `opencode session export ID > .workspace/private-session.json`. Import
separately on the receiving machine with `opencode session import
.workspace/private-session.json --directory "$PWD"`. Keep the new clone's own
team IDs. History and chat exports never confer authority.
