# Agent Tools

Helper scripts and operating assets that support agents working on this project.
Keep tools small, documented, and safe by default.

## Adding a tool

1. Use a descriptive name: `<verb>-<object>.sh` or `<verb>-<object>.py`.
2. Add a header comment: purpose, usage, inputs, outputs, and side effects.
3. Be safe by default: dry-run unless `--apply` is passed; no secrets; no
   network access unless the tool's purpose requires it.
4. Keep it inside the project; never modify files outside this directory tree.
5. Document the tool in the inventory below.

## Inventory

| Tool | Purpose | Usage |
|------|---------|-------|
| _(none yet)_ | | |

## Rules

- Prefer standard-library and already-approved dependencies.
- Tools must be deterministic and re-runnable.
- Do not embed credentials or machine-specific paths.
- Add a short `--help` output for every tool.
