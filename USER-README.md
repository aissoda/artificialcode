# Build an app with Artificialcode and Herdr

This is the practical path from a fresh checkout to an app that is ready for
your release process. You talk to **Architect** in Herdr. Architect coordinates
Developer, QA, Reviewer, Researcher and Debugger through the repository's controller.

> **What “shippable” means here:** the approved scope is implemented, checks
> pass, QA accepts the evidence and review findings are handled. Packaging,
> signing, installation, publishing and deployment remain human release steps.

## 1. Set up the workspace

On a POSIX machine, install Python 3.9+, Git, OpenCode V2 and Herdr Desktop
with its `hc` and `herdr-app` CLIs. Sign into your own model providers and make
sure the models in the table below are available to your account.

From the repository root, with Herdr Desktop open:

```sh
python3 scripts/verify.py
python3 scripts/doctor.py
python3 .herdr/bootstrap.py
python3 .herdr/bootstrap.py --apply
```

- `scripts/verify.py` tests the development environment, not your future app.
- `scripts/doctor.py` checks the required tools, agent files and model availability.
  With the scope closed and Debugger idle, it sets the registered Debugger to
  **GPT-6.3 Astra High** and verifies the selection. It never selects Max, changes
  other tabs, or tests live inference or quota. Before bootstrap there is no
  session to update.
- `bootstrap.py` previews missing tabs. Re-running it with `--apply` creates
  the local OpenCode sessions and adds only the missing tabs.

Open **Herdr → Artificialcode → Architect**. A complete workspace has nine
tabs:

| Tab | Default model / mode | Purpose |
|---|---|---|
| Architect | GPT-6.2 Sol, high | Plans and delegates |
| Developer | GPT-6 Luna, medium | Implements the approved app |
| Debugger | GPT-6.3 Astra, high | Diagnoses stalls and takes over approved repairs |
| Researcher | DeepSeek V4.1 Flash Free, low | Public questions only |
| Reviewer | GPT-6.2 Sol, high | Independent review of named changes |
| QA | GPT-6 Luna, medium | Compares requirements with actual check evidence |
| Verify | Local shell | Checks and recovery commands |
| Git | Local shell | Inspect changes; commit when ready |
| Runtime | Local shell | Run the app and long-running processes |

You can change a session's model in its tab. Reapplying bootstrap preserves
that choice. New clones use the shared defaults in `.herdr/workspace.json`.
Credentials, approvals and raw conversations stay local to each machine.

## 2. Describe and approve the project

In **Architect**, describe the problem, intended users, platform, must-have
behaviour, constraints and how you will accept the result. For example:

```text
/project A small expense tracker for one person. It should run locally,
work offline, and let me add an expense and see a monthly total.
Acceptance: amounts survive restart and totals are correct for the month.
```

Architect discusses the design, slug, test runner, milestones, risks and
acceptance criteria with you. It does not create or change app files before
you approve that design. Read the proposal before saying yes, and ask for
changes if the scope is too broad.

After design approval, Architect requests permission to run the approval
command for the chosen app:

```sh
python3 .herdr/orchestrator.py approve my-app node 'Save expenses locally; verify restart' 'Show monthly totals; test month boundaries'
```

Each quoted item is one approved milestone (up to 400 characters). Include
its constraints and acceptance criteria. Approve only the first item if you
want to stop there. The runner is `python`, `node` or `waktu`. Use `waktu` only for the
existing `waktu` app. **When OpenCode asks to allow this command, choose
“Allow once”.** It:

- creates `applications/my-app/` from the template if it does not exist;
- lets Developer edit only the approved application directory, excluding
  sensitive file patterns and other projects;
- lets Architect run that app's tests through the controller.

Do not save a permanent allow for `approve`. Only approve a project whose code
you trust: its tests will execute on your machine with your account's access.

You can inspect the scaffold separately if you want to preview it first:

```sh
python3 scripts/new-app.py my-app
python3 scripts/new-app.py my-app --apply
```

The scaffold places instructions in `agent/` and product code in `app/`,
including `app/README.md`, `app/docs/handoff.md`, `app/src/` and `app/tests/`.
It provides a layout, not a framework.

**Runner constraint:** the built-in automatic checks support Python
`unittest` and Node's built-in test runner for new apps, plus Waktu's Gradle
checks. Other frameworks need controller support before they can use this
approval flow.

## 3. Build, check and review

Type `/hcommands` for the [command list by role](commands.md).
After approval, Architect starts this command once for the list:

```sh
python3 .herdr/coordinator.py start
```

The local coordinator runs in the background and moves through the list in order.
Architect remains available. Use `/status` to follow progress, `/incidents`
for blockers and `/usage` for recorded worker tokens. After a restart, use
`/resume` for an open roadmap. No global service is installed.
You can follow along in their tabs. Leave those sessions and app files
alone while it runs so the reviews match the tested code.

1. **Developer implements one milestone.** It reads the app instructions,
   writes focused tests before behaviour and reports changed paths plus any
   blockers.
2. **The controller checks the app** after every Developer assignment:
   - Node: `node --test` from `applications/<slug>/app`.
   - Python: `python3 -B -m unittest discover -s tests` from `app/`.
   - Waktu: `python3 scripts/verify.py waktu` (Gradle unit tests, lint and
     debug assembly).

   Node and Python must exit successfully with at least one passing test.
   A suite that skips every test goes back to Developer.
3. **Debugger reviews failures and design conflicts read-only** on GPT‑6.3
   Astra (`high`). Architect decides the in-scope design and repair strategy.
   After a pass, QA checks acceptance evidence and Reviewer independently
   inspects the changes for regressions, security risks and missing tests.
4. **Architect assigns repairs.** The controller combines both reviews into
   one repair request. Each milestone gets five Developer repairs, excluding the
   first implementation. After two unsuccessful repairs, Developer must
   reassess the cause and explain a different strategy on the third.
5. **Two passes advance the roadmap.** Both readers must pass the latest
   checked work. Developer updates `app/docs/handoff.md` during each assignment.
   The last approved milestone ends the run and revokes edit access. A human
   decision, malformed verdicts, changed writer permissions or exhausted
   repair budget also ends the run and closes the grant once workers are idle.
   If project files change during checks or review, inspect the changes before
   approving another run. Keep test outputs in temporary storage.

For web apps, include browser tests in the approved native suite using
available tools. The controller launches an installed Chrome or Chromium for an
explicitly approved `--browser` check. It never installs a browser.
QA and Reviewer collect human-only checks as the work progresses. Architect
presents one checklist after the final automated checks and both reviews,
immediately before user sign-off. `/release-check` also shows that list for
the current verified files. Completing a roadmap never grants release approval.

**Manual mode only:** omitting milestones from `approve` keeps the older
one-assignment workflow. These are Architect's commands for one passing cycle:

```sh
python3 .herdr/orchestrator.py status
python3 .herdr/orchestrator.py send Developer D1 'approved milestone and acceptance tests'
python3 .herdr/orchestrator.py wait
python3 .herdr/orchestrator.py check
python3 .herdr/orchestrator.py send QA Q1 'criteria and actual check results'
python3 .herdr/orchestrator.py send Reviewer V1 'files, diff and risks'
python3 .herdr/orchestrator.py wait
python3 .herdr/orchestrator.py close
```

Use a new task ID for each assignment. At most two independent workers run at
once, and Developer finishes before QA or Reviewer inspect the next change.
Researcher is only for public questions, through `send Researcher R1 '...'`.

Useful Architect shortcuts are `/project`, `/status`, `/pause`, `/resume`,
`/delegate`, `/review`, `/research`, `/handoff` and `/verify`. Pausing stops
new assignments without cancelling work already running.

## 4. Finish and hand off

Before calling the project shippable, confirm that:

- every approved acceptance criterion is covered by a check or QA evidence;
- the latest checks pass, and QA and Reviewer examined those current changes;
- untested platform, accessibility, device or edge-case conditions are listed;
- `applications/<slug>/app/docs/handoff.md` and `app/README.md` explain how to
  run the app and what remains for a human;
- you have run the app and checked the user-facing result yourself.

Confirm the roadmap closed, or ask Architect to close a manual scope. `close` revokes both
writers' access and clears active tasks. Local history retains evidence and
the remaining criteria. `/release-check` checks for file drift. Closing does not
delete the app or its handoff. If you run it yourself for recovery, use the
**Verify** shell:

```sh
python3 .herdr/orchestrator.py status
python3 .herdr/orchestrator.py close
```

### Your release step

The automated workflow ends at a verified, reviewed app, not a published one.
Inspect the changes and make a local commit from the **Git** tab:

```sh
git status
git diff
git add applications/my-app
git commit -m "Add my-app"
```

Pushing, creating releases, adding dependencies, signing and deployment need
your explicit approval and credentials. For the existing Waktu Android app,
device tests, signing and release checks are separate from its local check;
use `python3 scripts/verify.py waktu --release` only when you are ready for
the additional release and Android-test assembly.

## Pause, recovery and history

**To automate recovery**, ask Architect to include `--recover` in the approval.
For an existing web app with a trusted browser harness, a Verify example is:

```sh
python3 .herdr/orchestrator.py verifyfirst my-app node 'Restore saved entries after restart' --recover --browser tests/recovery.html
python3 .herdr/coordinator.py start
```

The browser option runs the named page under `app/` after every passing native
check. It uses a fresh Chrome profile and clicks an enabled `button#run`.
Use one direct click handler that completes synchronously or returns a
promise for the whole check. Before the handler finishes, write
`PASS: description` lines or `FAIL: reason` to `#output`. Missing evidence
stops for a check. Omit this option for apps without that harness.

With recovery approved, Architect can assign exclusive Debugger repairs,
especially for repeated failures or a split PASS/FIX review. The controller
revokes the previous writer first, then reruns checks and both reviews after
a fix. Up to five Debugger assignments can start within one hour per milestone;
repeating the same strategy on unchanged code and failure stops earlier.
Both read-only reviews and repair decisions consume model usage.

**To consult Debugger**, type `/debug <symptom>` in Architect. The reply
returns automatically. In either tab, `/relay <finding>` contacts the other
role. Use `/messages` to check delivery. Messages cannot authorize changes.

**To change Herdr**, tell **Debugger** directly in its existing tab, or use
`/fix-herdr <request>`. It can edit the project controller, settings and
role instructions and run tests. Review edits and test commands with **Allow
once**. Automated reviews and advisory messages stay read-only.

**If Architect stalls**, open **Debugger**. Use `/debug-status` to see active
workers and permissions, `/debug-herdr` for coordination, `/debug-project` for
app failures or `/debug` for general diagnosis. `/recover` reconciles an idle
approved recovery scope and restarts the coordinator. To reconcile and continue
directly from Verify, use `python3 .herdr/rescue.py recover`. See
[maintenance and recovery](.herdr/README.md#debugger) for interrupted grants.

- To stop starting new work, use `/pause` in Architect (or
  `python3 .herdr/orchestrator.py pause`); `/resume` continues the same
  approved scope. In Verify, use `python3 .herdr/orchestrator.py resume`
  then `python3 .herdr/coordinator.py start` if the previous run stopped.
  Pause leaves the edit grant active. After closure a new approval is required.
- The background coordinator checks worker activity independently of Architect.
  It matches the original reply even after follow-up messages. If the run
  exits, ask Architect to check `status` and continue the active roadmap
  with `/resume` once confirmed. Avoid resending work or copying replies.
  If delivery remains unconfirmed, inspect the worker tab and use `close`
  from Verify only after all workers stop.
- If the scope already closed, type `/verifyfirst my-app` in Architect.
  Review and approve the remaining criteria. The first milestone starts with tests,
  then QA and review on success. The normal repair limit still applies.
- `docs/history.md` holds reviewed decisions shared through Git. Architect
  reads it on first use, but it is context, not approval for new work. Raw
  conversations are private and are never replayed or used to restore
  permissions automatically.
- Preview recent messages locally, then manually select anything worth
  recording:

  ```sh
  python3 .herdr/history.py Architect --limit 40
  ```

  Inspect before copying: messages can contain sensitive information. For
  private full-session transfer between trusted machines, and for Desktop
  recovery, see [.herdr/README.md](.herdr/README.md).

## Important limits

- Checks run directly on your host; this is **not an OS sandbox**. Approve
  only code and providers you trust.
- Architect, Reviewer, QA, Debugger and Developer can read repository files they are
  given access to. Researcher and public questions must never contain private
  source, credentials, paths or secrets.
- Adding dependencies, destructive changes, credential access, pushes,
  deployment and model changes are human decisions.
- Model availability, quota and live inference vary by account and provider.
  `doctor.py` does not exercise them.
