# Herdr milestones Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Automate approved milestones with bounded repairs and concise evidence.

**Architecture:** Extend the existing approval and dispatch gates. Drive the
persisted roadmap through the same locked controller, releasing locks to wait.

**Tech Stack:** Python 3 standard library, OpenCode V2, Herdr.

**Spec:** `docs/superpowers/specs/2026-12-26-herdr-milestones-design.md`

## Global Constraints

Keep current models, two independent workers, sole scoped writer, human
approval and revocation. No dependencies, live grants or edits to apps.

## Review Focus

- Missing, red or stale checks must block both readers.
- Unconfirmed delivery must never duplicate a task.
- A pause between batches must prevent dispatch.
- Mixed review and test failures must share the five repairs.
- A blocked review or missing evidence must prevent progression.

---

### Task 1: Approved roadmap and repair loop

**Files:** `.herdr/orchestrator.py`, `tests/test_roadmap.py`, `.opencode/opencode.jsonc`,
`.opencode/agents/{lead,developer,qa,reviewer}.md`, `.opencode/commands/{project,delegate,review,handoff,resume}.md`,
`AGENTS.md`, `.herdr/README.md`, `USER-README.md`.

**Interfaces:** `approve SLUG RUNNER [MILESTONE ...]` stores `state["roadmap"]`.
`run` calls `step(state, active)` between waits. Reuse `dispatch`, `check`,
`refresh`, `close`. Legacy `send` still requires green checks for inspections.

- [ ] Add real temporary runner tests and simulate the remote workers.
  Assert `roles == ["Developer", "Developer", "QA", "Reviewer"]` after a
  failure and fix; `len(repairs) == 5` on exhaustion. Cover all five risks,
  reassessment, second milestone, partial dispatch, compact evidence and cleanup.
- [ ] Run `python3 scripts/verify.py`. Expect failure on missing controller gates.
- [ ] Implement approval, review gate, compact diagnostics, bounded `run`,
  interruption recovery, worker contracts, command permissions and guides.
- [ ] Run `python3 scripts/verify.py` and `git diff --check`. Expect OK and exit 0.
- [ ] Commit only the controller, regression coverage, related instructions and guides.
