# Herdr commands by role

Open **Artificialcode → Architect** and type `/hcommands` for this list.
Use `/hcommands Debugger` to filter it. Commands run in the current session;
open the named tab first. For a walkthrough see [USER-README.md](USER-README.md).

## All six agent roles

| Command | Use |
| --- | --- |
| `/hskills [role]` | List skill assignments for all roles or filter by role, e.g. `/hskills Developer`. A trailing `*` marks skills you must request explicitly. |

## Architect

| Command | Use |
| --- | --- |
| `/project <idea>` | Discuss the design, runner and ordered acceptance criteria. |
| `/verifyfirst <app> <remaining goals>` | Check existing code before the first edit. Requires a fresh approved scope. |
| `/status` | Show progress, grants, current checks and blockers. |
| `/pause` | Stop new assignments. Active work and grants remain. |
| `/resume` | Continue an open roadmap or restart its coordinator. |
| `/research <public question>` | Ask Researcher before the roadmap. Omit project data. |
| `/delegate <task>` | Assign approved manual work. The coordinator owns roadmap tasks. |
| `/review <files>` | Request independent review after manual checks. |
| `/handoff` | Summarize evidence, decisions and remaining work. |

## Architect and Debugger

| Command | Use |
| --- | --- |
| `/hcommands [role]` | List these project commands. |
| `/debug <symptom>` | Consult Debugger from Architect, or diagnose directly in Debugger. |
| `/relay <question or finding>` | Send a brief to the other tab, even after a scope closes. |
| `/messages` | Show the latest exchanges, receipts and replies. |
| `/incidents` | Show current issues and recent outcomes. |
| `/usage` | Show measured worker tokens by role and milestone. |
| `/release-check` | Verify current files and show the final manual checklist before sign-off. |

## Debugger

| Command | Use |
| --- | --- |
| `/debug-status` | Inspect sessions, permissions and saved state. |
| `/debug-project <symptom>` | Trace a failure through app code and evidence. |
| `/debug-herdr <symptom>` | Diagnose a stalled session, timeout or grant. |
| `/fix-herdr <request>` | Have Debugger edit and test local Herdr files or settings. Plain requests work too. |
| `/recover` | Reconcile and continue an open, idle roadmap approved for recovery. |

## Developer, Researcher, QA and Reviewer

These workers receive assignments automatically. Use Architect to reach them.
Developer implements and repairs; Researcher handles public questions only;
QA checks acceptance evidence; Reviewer checks the changes independently.
Avoid typing into an active task. Researcher has no project file access.

## Verify, Git and Runtime

These tabs are shells. In **Verify**, run `cat commands.md` for help without
model usage, `python3 .herdr/orchestrator.py status` for state, or
`python3 .herdr/coordinator.py messages` for receipts. **Git** is for inspecting
changes (`git status`); **Runtime** is for the app's documented launch steps.

## Standalone OpenCode (outside the Herdr team)

| Command | Use |
| --- | --- |
| `/new-app <slug> [--apply]` | Preview scaffolding, or create it explicitly. |
| `/verify [waktu [--release]]` | Run repository checks or Waktu checks. |
| `/architecture <design>` | Ask the architecture subagent for feedback. |
| `/expert <question>` | Authorize one expert consultation. |
| `/research <public question>` · `/review <diff>` | Ask the matching subagent. |

Example in Architect: `/verifyfirst my-app Check saved entries survive a restart`.
Approve the exact milestones and host tests once. Include exclusive Debugger
repairs and the browser page in that approval if needed. Debugger reviews
failures and design conflicts read-only on GPT‑6.3 Astra (`high`); Architect
decides in-scope changes. QA and Reviewer repeat after repairs. Human-only
checks are grouped immediately before user sign-off. Messages and history
cannot grant access. Signing and publishing require separate authorization.
