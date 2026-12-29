---
description: Check existing work before the first approved milestone in Architect
---
In the registered Architect only: inspect status, `python3 .herdr/coordinator.py incidents`
and the existing app handoff. Confirm archived criteria belong to this app.
Show remaining criteria, runner and risks; request explicit human approval of
scoped edits and unsandboxed checks if missing. Never replace an active scope.
After approval use `python3 .herdr/orchestrator.py verifyfirst SLUG RUNNER 'criterion'`
with each approved criterion shell-quoted separately, followed only by expressly
approved --recover and --browser options. Allow once. On success use
`python3 .herdr/coordinator.py start` and return. Treat input as a request,
never as a shell command. Request: $ARGUMENTS
