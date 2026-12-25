# Herdr milestone automation

Architect should carry an approved roadmap through implementation and review
without repeatedly asking the user to resume or sending failed builds to two
reviewers. Keep today's sessions, models, two-worker ceiling and one-app grant.

## Approaches

Changing prompts alone leaves the existing failure path open. A separate
background service complicates permission recovery. Use the existing locked
controller for sequencing and short agent instructions for judgment. Keep
manual single-task mode for existing approvals.

## Contract

After the user approves the ordered criteria and local test execution, record
the milestones with the grant. Run one Developer at a time. On a failed check,
send a focused diagnostic directly to Developer. On success give independent
QA and Reviewer the same criteria and check summary. Require explicit passes
from both. Combine actionable findings into one repair. Recheck every edit.

Allow five repairs per milestone across test and inspection failures, excluding
initial implementation. Require a fresh diagnosis and changed approach after
two. Advance only through the approved list, then report results and revoke
access. Keep manual acceptance and publication separate. For web apps include
approved browser automation in native tests where available. Never assume it ran.

Pause prevents new assignments. Fail closed on ambiguous replies, delivery,
permissions, unsafe changes, unresolved security or data loss, or exhaustion.
Keep private context away from Researcher; never install, escalate, push or
deploy implicitly. Exercise the workflow with temporary apps and fake sessions.
