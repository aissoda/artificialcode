# Herdr Debugger Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Recover approved projects without consuming repairs for missing evidence.

**Architecture:** One registered session, durable writer transfer, independent
rescue CLI, browser verification in the existing check sequence.

**Tech Stack:** Python standard library, OpenCode V2 and Herdr.

**Spec:** docs/superpowers/specs/2026-12-26-herdr-debugger-design.md

## Global Constraints

No app modifications, new packages, publication, model calls or reopening old scopes.
Keep all work in the existing checkout on a branch.

## Review Focus

Session impersonation, interrupted grants, ambiguous delivery, stale browser
evidence and repeated diagnoses without progress.

### Task 1: Register and exercise recovery

**Files:** `.herdr/`, `.opencode/`, `tests/`, `AGENTS.md` and user guides.

**Interfaces:** `approve --recover`, `--browser`, `run`, `rescue.py` and five slash commands.

- [ ] Reproduce the lost verdict, missing proof and conflicting reviews in CLI tests.
- [ ] Implement temporary writer handoff, budgets and fresh review.
- [ ] Test disposable Chrome execution, failure, and local path guards.
- [ ] Test and implement independent inspection, intervention, recovery and session adoption.
- [ ] Document grants, roles and commands, preserving existing local changes.
- [ ] Verify `python3 scripts/verify.py`, doctor, preview, session bindings and git diff.
- [ ] Review and commit scoped files; keep user work uncommitted.
