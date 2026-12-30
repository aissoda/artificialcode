# Herdr Recovery Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Finish approved local work under Architect direction and defer human testing to sign-off.

**Architecture:** Extend the existing coordinator and persistent roadmap. The registered Architect rules on repairs and design choices after read-only Debugger review of conflicts. Keep exclusive access, automated evidence and independent reviews.

**Tech Stack:** Python standard library, OpenCode sessions, Node tests.

**Spec:** User-approved design in this conversation, summarized above.

## Global Constraints

One approval per scope. No new permissions, dependencies, deployment or inferred authorization. No duplicate work on resume. Work in the live checkout.

## Review Focus

- Hung child processes must terminate with evidence.
- A missing receipt must never cause a second prompt.
- Busy advisory recipients must not starve an unrelated milestone.
- A conflict raised during exclusive recovery must receive read-only review on the approved maximum model.
- Manual steps must survive repairs without replacing proof.

### Task 1: Restore automated verification

**Files:** `.herdr/orchestrator.py`, `.herdr/coordinator.py`, `.herdr/rescue.py`, `tests/test_roadmap.py`, app restart test and handoff.

- [ ] Reproduce the hanging Node test and test timeout, scheduling and transport recovery.
- [ ] Register cleanup before assertions. Return failed checks on process group timeout. Prefer watched work to advisory mail; retry transient communication only with durable reservations.
- [ ] Run `python3 -B -m unittest discover -s tests` and verify the restart failure exits promptly. Leave the untracked app in place.

### Task 2: Delegate decisions and defer acceptance

**Files:** `.herdr/{orchestrator.py,coordinator.py,workspace.json}`, `.opencode/agents/`, `.opencode/commands/`, `tests/test_roadmap.py`, `AGENTS.md`, `commands.md`.

- [ ] Exercise conflict order, model identity, recovery boundaries, progress and final checklist in simulated sessions.
- [ ] Route watched repairs through Architect; require matching Debugger advice before conflict resolution. Preserve hard stops and outstanding criteria. Collect manual steps and expose them on verified completion.
- [ ] Align worker instructions and docs. Run `python3 -B -m unittest discover -s tests`, inspect diff, commit controller paths only. Resume via registered Architect and inspect live evidence.
