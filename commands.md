# Herdr V3 commands

Start in **Artificialcode → Architect**. Use the existing registered tabs.
Each command runs in the current session.

| Command | What it does |
| --- | --- |
| `/project <idea or project name>` | Plan, revise representative screens or approve a reviewed version in Architect. |
| `/pstatus` | See progress, checks and the next action. Available in Architect and Debugger. |
| `/control pause` · `/control resume` · `/control close` | In Architect, pause and revoke V3 writer access, continue a valid approval, or close once idle. |
| `/fix [symptom or request]` | Diagnose in Architect or Debugger. In Debugger, explicitly request recovery or a project-local Herdr repair. Diagnosis alone is read-only. |

## Examples

```text
/project Build a task list where I can add a task, edit it and find it tomorrow.
/project Continue task-list. Check the existing plan and handoff first.
/pstatus issues
/control pause
/fix The browser test is stuck after submitting the form.
```

`/pstatus issues` shows failures and remaining work. `/pstatus messages` shows
recent exchanges. `/pstatus usage` shows recorded use by role and milestone.
`/pstatus release` checks the candidate and lists any human-only checks.
`/pstatus skills Developer` shows configured skills. `/pstatus help` shows this guide.

## Ask another role

During a V3 assignment each role can ask either peer or both for advice.
The writer gives up access until the replies arrive. After two failed
Developer repairs, Debugger takes over automatically within the same scope.
Architect reviews any Debugger edits. For unexplained inactivity Debugger
checks Developer's progress and advises Architect before work continues.
`/control resume` is only for an open, paused scope.

In any registered tab, use plain language: “Ask Developer which assignment
ID arrived” or “Ask both other roles what blocked the draft.” The coordinator
delivers the question to the named tab or both peers and returns each answer
to the sender. `/pstatus messages` shows recent exchanges in all three tabs.
Use short, public-safe questions. These consultations are read-only, not
assignments, approvals or replacement receipts.

The Developer receives assignments automatically. Leave active turns alone.
Wait until the scope closes before starting a conversation in Developer.
For a local report without model use, open **Verify** and run
`python3 .herdr/rescue.py status`. Use **Git** for inspecting changes and
**Runtime** for running the app. [Walkthrough](USER-README.md) · [Recovery](.herdr/README.md)
