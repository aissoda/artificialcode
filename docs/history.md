# Shared session history

Reviewed project decisions and handoffs. These are historical records.
Every checkout needs its own design approval before implementation.

## 2026-12-25 — Initial workspace

The user requested repository-local scaffolding, token-efficient development
and a selectable Artificialcode space. The initial setup used Develop, Verify,
Git and Runtime. Waktu stayed in its existing Android layout. Duit was an
example for discussing the workflow; no expense tracker was commissioned.

## 2026-12-26 — One point of contact

The user chose Level B. Discuss the architecture and app plan in Architect,
then delegate after human approval. Developer owns application edits, QA and
Reviewer inspect independently, and Researcher receives public questions only.
Use two concurrent workers at most. Keep model selection editable per session.
OpenCode's child-session UI opens the parent's panel, so each role uses a
separate top-level session. The workspace manifest records initial model and
reasoning choices. No application design or deployment is approved here.

## 2026-12-26 — Portability

The user requested shared settings and session history for fresh clones.
Keep reviewed history in Git and active conversations, permissions and
runtime identifiers local. See `.herdr/README.md` for sharing and recovery.
