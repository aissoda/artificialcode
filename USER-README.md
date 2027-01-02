# Build an app with Herdr V3

After cloning, initialize the workspace:

```sh
cd artificialcode
python3 scripts/init-herdr.py
```

Then open **Artificialcode → Architect**.
Use this tab for the whole project. You can also open **Debugger** directly
for help with Herdr.

## 1. Plan the experience

```text
/project Build a task tracker for my team. I want to add, assign and
complete tasks on my phone, and see overdue items first on desktop.
```

Architect asks about decisions that affect the product. For example, should
teammates be able to see unassigned work? It records the answers in a
blueprint with requirements, architecture, user journeys, design details,
dependencies and named acceptance tests.

## 2. Try the design

Authorize **planning only**. Debugger reviews the proposal. For web projects,
Developer builds representative screens with sample data in an isolated
directory. Local Chrome checks them at phone, tablet and desktop widths.
Automatic repairs stay in that directory. The application stays untouched.

Architect presents review findings and local links that last 30 minutes.
Assess the initial screens and give feedback, for example, “Keep the Add
button visible on phones.” Full interactions are tested during development.
Each revised proposal goes through review again.

## 3. Approve development once

Review the project, digest, tasks, replacements, runner, browser checks,
automatic recovery and the limits on turns, tokens and time. Use **Allow
once** for the matching command. Approve only trusted work: tests can run
code written during development with your account's access.

The approved plan lives in `applications/<project>/plan/v001/` (then `v002/`,
etc.). The exact preview files go into `applications/<project>/app/` and
comparison images stay under `output/<project>/`.

Developer connects real functionality, adds tests and handles routine repairs.
The local coordinator runs those tests, compares the approved pages and sends
the results for independent review. After two failed Developer repairs,
Debugger gets exclusive write access to the same scope automatically.
Architect reviews those changes. The last milestone checks every page and
every named acceptance test. The preview uses sample
data; app tests and review must also demonstrate real behavior.

For non-web work, agree directly on the milestones and native runner. Waktu
uses its [Android checks](docs/engineering.md). A migration, a change in design,
new permissions or a critical risk can require your input.

## 4. Check progress or recover

Use `/pstatus` or `/pstatus issues`. Routine work continues without prompting you.
`/control pause` revokes V3 writer access. A running test may finish.
`/control resume` continues an open approval. `/control close` revokes writer
access when idle. Confirm revocation before leaving interrupted work.

If work goes quiet, the supervisor checks for activity. After five minutes of
unexplained idle time, Debugger checks Developer and advises Architect.
Quota limits trigger a wait and retry within the approved budget. For a
persistent stall use `/fix` with the symptom. For closed work use
`/project Continue <name>` and review the next version.
Never resend an assignment if you are unsure whether it arrived.

## 5. Accept the result

Architect presents the last verification and any steps that only you can
test. Run the app using its README. Review the results, the handoff at
`applications/<project>/app/docs/handoff.md` and `/pstatus release` before
signing off. Changed files invalidate the check. Installs, credential access,
irreversible changes, signing, pushing and publishing require separate approval.

See [commands](commands.md), [Desktop recovery](.herdr/README.md) and
[model routing](docs/model-routing.md). Keep raw conversations, local paths
and private data out of shared handoffs.
