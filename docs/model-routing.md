# Model routing and privacy

[Workspace settings](../.herdr/workspace.json) select the initial model and
reasoning level for each registered session.

| Tab | OpenCode profile | Default | When used |
| --- | --- | --- | --- |
| Architect | `lead` | `openai/gpt-6.2-sol#high` | Planning, user decisions, review after Debugger edits |
| Developer | `developer` | `openai/gpt-6-luna#medium` | Representative screens, implementation, QA and ordinary repairs |
| Debugger | `debugger` | `openai/gpt-6.3-astra#high` | Independent review, stall diagnosis and automatic recovery |

Bootstrap preserves existing model choices. Automated Debugger review requires
the configured Astra high model. `python3 scripts/doctor.py` checks local
availability and can align the idle Debugger when the scope is closed.
It makes no inference request. Availability does not establish remaining quota.
Outside Herdr, Build defaults to Luna. `architect` and `expert` are separate
read-only consultants; expert requires explicit approval.

The coordinator runs locally. It sends the relevant criterion and brief
results to an agent. Full evidence stays in `.workspace/evidence/` for
selective inspection. `/pstatus usage` reports recorded worker usage by role
and milestone. Direct chats, separate relay turns and missing measurements
are excluded. V3 checks recorded input, output and reasoning tokens between
turns; one turn can exceed the remaining allowance. The task turn limit and
expiry also apply when token counts are unavailable.

Project permissions are in [OpenCode settings](../.opencode/opencode.jsonc).
Skills load on demand and cannot extend permissions. Agents and plugins may
receive source, instructions and metadata. Never include secrets or sensitive
logs. Get explicit approval before sending private material to an external
provider or changing providers. Avoid persistent grants and `--auto`.
Host tests can access the machine as your user. Review trusted code first.
