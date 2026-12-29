# Artificialcode

New here? Read the [user guide](USER-README.md) for the full walkthrough from
setup through a reviewed, release-ready app.
Type `/hcommands` in Architect for [commands by role](commands.md).
Use `/verifyfirst` when resuming existing work after closure.

Open Herdr Desktop and select **Artificialcode → Architect**. Describe the
app there. Approve the design and allow the scoped `approve` command once.
A local background coordinator runs approved milestones in order. Failed checks go back to
Developer; passing checks go to QA and Reviewer. Researcher handles public
questions. For stalls, open **Debugger** and use `/debug-status` or `/debug-herdr`.
Approve `--recover` for automated escalation and `--browser tests/recovery.html`
for a trusted Chrome harness. Verify, Git and Runtime are utility shells.
`/project`, `/status`, `/pause`,
`/resume`, `/delegate`, `/review` and `/handoff` are available in Architect.

### Find a skill

Type `/hskills` in Architect for the [role catalog](.opencode/commands/hskills.md),
or `/hskills Developer` to filter it. Other filters are Architect, Researcher,
Reviewer, QA and Debugger. Use the task brief to request a specific skill:
“Use `gestures` for the approved swipe interaction.” A trailing `*` means
explicit request only. Verify, Git and Runtime are shells.

Roles load relevant guidance on demand. The catalog maps 75 IDs from this
machine. Other installations need their own skills and plugins. New IDs
require an explicit role assignment. Skill access preserves existing
restrictions on files, commands, delegation, network and external services.
The local runtime blocks the built-in `browser` skill; QA uses evidence
from the approved harness. No skill authorizes a new test run or upload.

## Set up a clone

Use a POSIX host with Python 3.9+, Git, OpenCode V2 and Herdr Desktop with
both CLIs. Tested on macOS with OpenCode 2.6.7, hc 0.1.23 and herdr-app
0.1.21. Sign into your own providers, verify model access, review the local
configuration and open Herdr Desktop. From the checkout root run:

```sh
python3 scripts/verify.py
python3 scripts/doctor.py
python3 .herdr/bootstrap.py
python3 .herdr/bootstrap.py --apply
```

Setup resolves this clone's path and creates six local OpenCode sessions
using [the team settings](.herdr/workspace.json). Reapplying preserves model
changes. The [reviewed session history](docs/history.md) travels with Git.
Raw chats, login credentials and outstanding approvals stay on each machine.
Local provider access, global settings, plugins and toolchains can differ.

Preview an app with `python3 scripts/new-app.py my-app`. Repeat with
`--apply` to create `applications/my-app/`. This creates a project layout;
choose the framework and register checks separately.

See [Desktop recovery](.herdr/README.md), [engineering](docs/engineering.md)
and [model routing and privacy](docs/model-routing.md).
