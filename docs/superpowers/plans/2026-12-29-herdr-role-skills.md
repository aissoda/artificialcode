# Herdr role skills Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Assign all 75 local skill IDs by role and expose `/hskills [role]`.

**Architecture:** Exact OpenCode permissions under the six workspace agent IDs.
Use a self-contained command for lookup and test the listing against the rules.

**Tech Stack:** OpenCode V2 JSONC, Markdown, Python unittest.

**Spec:** docs/superpowers/specs/2026-12-29-herdr-role-skills-design.md

## Global Constraints

Preserve the user's local plugin edit, application, models, non-skill permissions,
role boundaries and current sessions. Use local registration only.

## Review Focus

- `lead` is the Herdr Architect, distinct from `architect`.
- Future downloads have no implicit skill access.
- Researcher can list assignments without file access.
- Explicit-only skills need accurate labels.
- Guidance must respect controller checks and approvals.

### Task 1: Map and verify registered roles

**Files:** `tests/test_role_skills.py`, `.opencode/opencode.jsonc`,
`.opencode/agents/{lead,developer,researcher,qa,reviewer,debugger}.md`,
`.opencode/commands/hskills.md`, `README.md`.

**Interfaces:** `.herdr/workspace.json` maps labels to agent IDs.
The command lists each role's exact IDs, with `*` marking explicit use.

- [ ] Test role examples, default deny, 75 distinct IDs, lookup parity,
  explicit-only labels, public Researcher and scope instructions:
  `self.assertEqual(listed[role], allowed)`; `self.assertEqual(len(union), 75)`.
- [ ] Run `python3 -m unittest discover -s tests -p test_role_skills.py`.
  Expected: missing skill rules and command.
- [ ] Add exact `skill` allows, role guidance, lookup and usage documentation.
- [ ] Run `python3 scripts/verify.py`. Expected: all tests pass. Compare
  loaded agents against the local registry and confirm `/hskills` registration.
- [ ] Commit scoped changes only; exclude the existing OpenDesign plugin edit.
