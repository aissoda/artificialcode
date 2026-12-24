# Project Template

A reusable starting point for AI-assisted development in this repository. It
keeps **agent operating assets** separate from **application assets**, so
instructions, guardrails, and tooling never get tangled with product code.

## Structure

```
project-template/
├── agent/                  # How agents work on this project
│   ├── AGENTS.md           # Agent operating instructions
│   ├── guardrails.md       # Safety and scope rules
│   ├── README.md
│   └── tools/              # Helper scripts and operating assets
│       └── README.md
└── app/                    # The application itself
    ├── README.md
    ├── config/             # Configuration templates (no secrets)
    ├── docs/               # Project documentation
    ├── src/                # Application source
    └── tests/              # Automated tests
```

## Usage

1. Copy the template to a new project directory:

   ```bash
   cp -r project-template /path/to/<project-name>
   ```

2. Replace the placeholders in:
   - `app/README.md` — project name, purpose, run/test commands
   - `agent/AGENTS.md` — project objective, scope, verification commands
   - `agent/guardrails.md` — project-specific safety rules

3. Keep the separation:
   - `agent/` describes **how** agents work (instructions, guardrails, tools).
   - `app/` contains **what** is being built (source, tests, docs, config).

4. Delete this `README.md` usage section or keep it as reference; the template
   directory itself stays unchanged.

## Rules of thumb

- No application-specific assumptions belong in the template — placeholders
  only.
- Agent tooling lives in `agent/tools/`; application tooling lives in `app/`.
- Treat `agent/` as authoritative configuration: change it deliberately, with
  user approval, not as part of routine coding.
- Never commit secrets. Use environment variables or local, untracked config.
