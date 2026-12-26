# Model routing

Herdr sets initial models in `.herdr/workspace.json`: Architect and Reviewer
use GPT-6.2 Sol high, Developer and QA use GPT-6 Luna medium, Researcher uses
DeepSeek Flash Free low. Debugger uses GPT-6.3 Astra Fast high on direct
requests or approved recovery. Change a session's model manually as needed. The
controller preserves the selection and requires a free OpenCode model for
Researcher. Use at most two independent workers and briefs under 250 tokens.
Standalone Build defaults to Luna. The following are general commands;
in Architect discuss design, creation and verification directly.

| Command | Destination | Input |
|---|---|---|
| `/research` | DeepSeek V4.1 Flash Free | Public question |
| `/handoff` | Current session | Decisions, checks and blockers |
| `/architecture` | GPT-6.2 Sol | Design choice and constraints |
| `/review` | GPT-6.2 Sol | Named files or pasted diff |
| `/expert` | GPT-6.3 Astra | Explicitly approved escalation |
| `/new-app` | Current session | Lowercase slug, optional `--apply` |
| `/verify` | Current session | Empty, `waktu` or `waktu --release` |

Use the equivalent Python commands directly to avoid model usage. No automatic
paid fallback is configured. Stop on quota or authentication errors. Check
`opencode models` for availability; a listing does not verify inference.

Research has public web access only. Avoid private input even in prompts:
providers may receive project instructions and metadata. Never send credentials,
signing keys or sensitive logs. For private handoffs use approved local notes.
Sol and Astra can inspect repository files; supply the relevant scope explicitly.
Permissions prompt for Build edits and most shell commands. Check paths before
approval. Search, plugins and approved shell commands can expose other files;
these profiles do not isolate applications at the OS level. Avoid `--auto`.
