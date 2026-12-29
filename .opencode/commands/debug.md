---
description: Diagnose an app or Herdr stall in the registered Debugger tab
---
For a direct request in Architect, run `python3 .herdr/coordinator.py relay`
once, then finish with only `HERDR: ` and a diagnostic question for Debugger
(600 characters total). In Debugger inspect `python3 .herdr/rescue.py status`
and diagnose read-only. Use relay to return the finding to Architect if idle,
ending with only `HERDR: ` and the finding. Never relay assigned tasks or
advisories. No grants, secrets or raw logs. Topic: $ARGUMENTS
