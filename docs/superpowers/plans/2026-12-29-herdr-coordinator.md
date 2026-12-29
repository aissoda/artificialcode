# Herdr coordinator implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Remove manual relays and keep approved development moving.

**Architecture:** A single local runner advances the existing locked controller.
Store coordination records in its atomic, machine-local registry. OpenCode
commands select role-safe actions.

**Tech Stack:** Python standard library, OpenCode V2, unittest.

**Spec:** docs/superpowers/specs/2026-12-29-herdr-coordinator-design.md

## Global Constraints

Keep explicit approvals, one writer and two workers. No live dispatch in tests.

## Review Focus

Lost replies, concurrent runners, stale approvals, ambiguous verdicts, private logs.

### Task 1: Deliver and verify the coordinator

**Files:** `.herdr/{orchestrator,coordinator,rescue}.py`, `.opencode/`,
`tests/test_roadmap.py`, `commands.md`, user and operator guides.

**Interfaces:** consume the existing session registry and task IDs; expose
start, relay, verifyfirst, messages, incidents, usage and release-check.

- [ ] Test duplicate/busy/lost messages, restricted callers and closed scopes.
- [ ] Test recovery routes, archival, measured tokens, restart and command discovery.
- [ ] Run `python3 -B -m unittest discover -s tests -p test_roadmap.py` and confirm failures.
- [ ] Implement the controller, background loop and bounded history.
- [ ] Update role policies, commands and guides.
- [ ] Run `python3 scripts/verify.py` and `git diff --check`; require both green.
- [ ] Commit feature paths only and review the branch.
