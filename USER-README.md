# Build an app with Herdr V2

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

Architect turns the idea into a list of pages, user journeys and testable
milestones. For the web, review a terminal sketch of every page. Confirm what
each button does, where it leads, the phone layout and how errors are handled.
For example, a failed save should keep your work and offer a retry.

## 2. Try the design

Approve the **draft only** when the sketches are right. Developer builds a
clickable version with sample data in a private draft directory. Local Chrome
tests its controls at phone, tablet and desktop widths, then Debugger reviews it.
Architect presents local links that last 30 minutes. Ask for fresh links if
needed. This stage leaves the application untouched.

Click through the important tasks and give feedback. For example:
“Keep the Add button visible on phones. Return to the filtered list after saving.”
Each revision gets a fresh review. Check the exact preview, all milestones
and the list of files that would be replaced before approving development.

## 3. Approve development once

Review the app name, preview identifier, edits, test runner, browser checks,
repair limits and whether to allow exclusive Debugger recovery. Use **Allow
once** for the matching command. Approve only trusted apps: tests execute on
your machine with your account's access. They can run code written during
the project. Choose the optional recovery permission if you want Debugger
to take over persistent failures automatically.

The exact preview files go into `applications/<project>/app/`. The controller
creates a reference in `output/<project>/v001/`:

- `Design-Rules.pdf` holds shared styling and motion instructions.
- `P01-….pdf`, `P02-….pdf`, etc. show numbered regions and interaction notes.
- `design-manifest.json`, the frontend and screenshots preserve the details
  used for automated comparisons.

Developer connects real functionality, adds tests and handles routine repairs.
The local coordinator runs those tests, compares the approved pages and sends
the results for independent review. If Debugger repairs the code, Architect
reviews it. The last milestone checks every page. The preview uses sample
data; app tests and review must also demonstrate real behavior.

For non-web work, agree directly on the milestones and native runner. Waktu
uses its [Android checks](docs/engineering.md). A migration, a change in design,
new permissions or a critical risk can require your input.

## 4. Check progress or recover

Use `/status` or `/status issues`. Routine work continues without prompting you.
`/control pause` prevents new assignments while current work can finish.
`/control resume` continues an open approval. `/control close` revokes writer
access when idle. Confirm revocation before leaving interrupted work.

For a stall, use `/fix` with the symptom. In Debugger, explicitly request
recovery of an idle, authorized run or a repair to Herdr itself. For a closed
project, use `/project Continue <name> and verify existing work first`. Review
the renewed scope. Existing files and the approved reference are reused.
Never resend an assignment if you are unsure whether it arrived.

## 5. Accept the result

Architect presents the last verification and any steps that only you can
test. Run the app using its README. Review the results, the handoff at
`applications/<project>/app/docs/handoff.md` and `/status release` before
signing off. Changed files invalidate the check. Installs, credential access,
irreversible changes, signing, pushing and publishing require separate approval.

See [commands](commands.md), [Desktop recovery](.herdr/README.md) and
[model routing](docs/model-routing.md). Keep raw conversations, local paths
and private data out of shared handoffs.
