# Agent Guardrails

Safety and scope rules for agents working on this project. When in doubt, choose
the safer option and ask.

## Scope

- Work only inside this project directory unless the user explicitly says
  otherwise.
- `app/` is the working area for implementation tasks.
- `agent/` is authoritative configuration: do not edit it without explicit user
  approval.
- Never modify other projects under `applications/`.

## Destructive actions

Do not run destructive or irreversible commands without explicit approval, for
example:

- `rm -rf`, mass deletes, or deleting untracked work
- force-pushing, history rewrites, or branch deletion
- database drops, migrations against real data, or data backfills
- overwriting files that contain uncommitted user or agent work

Prefer reversible operations. Back up or commit before risky changes.

## Secrets and data

- Never commit secrets, tokens, keys, or credentials.
- Use environment variables or local, untracked config files.
- Do not print secrets in logs or reports.
- Do not send project data to external services without approval.

## Dependencies and infrastructure

- Do not add libraries, services, or infrastructure without approval.
- Prefer the standard library and existing dependencies.
- Record any approved dependency and its purpose in project documentation.

## Change discipline

- One logical change per task; keep diffs focused and reviewable.
- Preserve existing behavior unless the task requires changing it.
- Reconcile with concurrent work before editing shared files.
- Do not mark work complete on unverified changes.

## Verification

- Run the project's build/test/lint commands before reporting done.
- Report failures and skipped checks honestly.
- If a check cannot run, say why and what was verified instead.
