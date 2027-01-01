---
description: Pause, resume or close a project in Architect
---
Only in the registered Architect session. Accept exactly pause, resume or close;
otherwise explain the choices. Use `python3 .herdr/orchestrator.py status` first.
For pause run `python3 .herdr/orchestrator.py pause` (in-flight work can finish).
For resume run `python3 .herdr/orchestrator.py resume`, then only for an open
approved roadmap run `python3 .herdr/coordinator.py start` once. Never replay
an assignment or renew permission. For close ensure workers are idle, run
`python3 .herdr/orchestrator.py close` and confirm revocation. Report pending
work or failures. Never execute the argument as shell text. Action: $ARGUMENTS
