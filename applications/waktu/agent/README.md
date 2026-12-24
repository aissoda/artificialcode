# Agent Area

This directory holds everything an AI agent needs to work on the project:
operating instructions, safety guardrails, helper tools, and other operating
assets. It is intentionally separate from `app/` so that agent configuration can
be reviewed and changed independently of product code.

## Contents

| Path | Purpose |
|------|---------|
| `AGENTS.md` | Project-specific agent instructions and scope |
| `guardrails.md` | Safety, scope, and change-discipline rules |
| `tools/` | Helper scripts and operating assets used by agents |

## Conventions

- Instructions are written as direct, testable rules — not background prose.
- Guardrails default to the safe choice: no destructive commands, no secrets,
  no unapproved dependencies or network access.
- Tools are small, documented, and safe by default (dry-run unless `--apply`).
- Changes to this directory are deliberate and require user approval; routine
  coding tasks modify `app/` only.

## Checklist for a new project

- [ ] `AGENTS.md` objective and scope filled in
- [ ] Verification commands (build/test/lint) recorded
- [ ] Guardrails reviewed for the project's risk profile
- [ ] Any project-specific tools documented in `tools/README.md`
