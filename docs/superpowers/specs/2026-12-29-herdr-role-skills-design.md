# Herdr role skills

Make the current 75 OpenCode skill IDs available on demand across the six
registered agents. Keep the approved local mapping independent of the
coordinator branch. Use exact per-agent permissions and short selection
instructions. Architect (`lead`) plans, Developer implements, Researcher
uses public inputs, Reviewer inspects changes, QA assesses evidence, and
Debugger diagnoses. Share cross-cutting skills only where useful.

## Approaches

The user selected a local mapping. Extending the coordinator PR would
couple this to another workflow. Bundling copies would require maintaining
support files, licenses and plugin dependencies. The local mapping relies
on locally installed skills; a fresh clone may have a smaller inventory.

## Constraints

`/hskills [role]` lists assignments without reading project files or calling
a service, including in Researcher. Distinguish explicit-only skills and
shell tabs. A skill provides guidance only. Preserve all other permissions,
approvals, models, session grants and existing local edits. No new installs,
uploads, provider requests, subdelegation or running skill scripts.
