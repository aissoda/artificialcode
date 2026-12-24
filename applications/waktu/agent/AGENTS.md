# Waktu Android

## Project

- Work in `applications/waktu/` within the `artificialcode` repository.
- Read `app/README.md` for setup and `app/docs/handoff.md` for the active
  release and outstanding device checks.

## Scope

- You may create and modify files under `app/` to complete assigned tasks.
- Do not modify files outside this project directory.
- Do not change `agent/` (this instructions area) unless the user explicitly
  approves it.
- Do not touch other projects under `applications/`.

## Working rules

1. Read `agent/guardrails.md` before starting work.
2. Keep changes small, focused, and reviewable.
3. Application code goes in `app/`; agent tooling goes in `agent/tools/`.
4. Prefer simple, maintainable solutions; do not add dependencies,
   abstractions, or infrastructure without a demonstrated need.
5. Never overwrite another agent's or the user's changes without reconciling
   them first.

## Verification

From `app/` with JDK 17 and the Android SDK configured, run
`./gradlew testDebugUnitTest lintDebug assembleDebug` for host verification.
For release preparation, include `assembleRelease assembleDebugAndroidTest`.
Report on-device results separately from APK assembly.

Run the relevant checks before reporting a task complete, and report exactly
what was run and what the results were.

## Reporting

Every completion report states:

- Task ID and status
- Summary and files modified
- Tests/checks run and results
- Remaining issues
- Decisions requiring user or PM attention

## Escalation

Stop and ask the user when:

- Requirements are ambiguous or conflict with each other
- A change would alter architecture, scope, or public behavior significantly
- A destructive, irreversible, or production-impacting action is needed
- Secrets, credentials, or sensitive data are involved
