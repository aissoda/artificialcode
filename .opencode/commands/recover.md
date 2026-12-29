---
description: Reconcile an approved recovery roadmap from Debugger
---
In the registered Debugger tab inspect `python3 .herdr/rescue.py status`.
If the previous controller exited and the recovery scope is settled, request
`python3 .herdr/rescue.py recover` once. Respect pause and unresolved work.
The coordinator continues after this turn. Do not relay the task again. $ARGUMENTS
