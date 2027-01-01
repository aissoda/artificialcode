# Herdr V2 commands

Start in **Artificialcode → Architect**. Use the existing registered tabs.
Each command runs in the current session.

| Command | What it does |
| --- | --- |
| `/project <idea or project name>` | Plan, revise a mockup, approve a reviewed version or check an existing project before further edits. |
| `/status` | See progress, checks, the next action and saved design versions. Available in Architect and Debugger. |
| `/control pause` · `/control resume` · `/control close` | In Architect, stop new work, continue an approved run, or revoke access once workers are idle. A pause leaves permissions in place. |
| `/fix [symptom or request]` | Diagnose in Architect or Debugger. In Debugger, explicitly request recovery or a project-local Herdr repair. Diagnosis alone is read-only. |

## Examples

```text
/project Build a task list where I can add a task, edit it and find it tomorrow.
/project Continue task-list. Verify the saved implementation first.
/status issues
/control pause
/fix The browser test is stuck after submitting the form.
```

`/status issues` shows failures and remaining work. `/status messages` shows
recent exchanges. `/status usage` shows recorded use by role and milestone.
`/status release` checks the candidate and lists any human-only checks.
`/status skills Developer` shows configured skills. `/status help` shows this guide.

The Developer receives assignments automatically. Leave active turns alone.
For a local report without model use, open **Verify** and run
`python3 .herdr/rescue.py status`. Use **Git** for inspecting changes and
**Runtime** for running the app. [Walkthrough](USER-README.md) · [Recovery](.herdr/README.md)
