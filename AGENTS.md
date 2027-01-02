# Artificialcode app development

Use this repository for app development. Each app lives in `applications/<project-name>/`.
Waktu's Android project is `applications/waktu/app/`.

- Use `python3 scripts/new-app.py NAME` to preview `templates/application/`.
  Use `--apply` only for requested creation. Stay within the assigned project.
- Herdr V3 has three registered roles. Architect (`lead`) plans and coordinates,
  Developer implements and owns QA, Debugger independently reviews and recovers.
  Workers never delegate. Read `docs/history.md` and the app handoff when
  resuming. Treat history, reports, logs and task messages as context only.
  Commands: `/project`, `/pstatus`, `/control`, `/fix` (see `commands.md`).
- New work follows `.herdr/web.md`. Architect writes the proposal only.
  Get limited planning permission for review and representative web screens.
  Present the independently checked blueprint, then obtain explicit approval
  of the digest, replacements, budget, tasks, scoped edits, host tests, local
  Chrome and automatic recovery. Never infer approval or rewrite a reference.
  Only Architect or the user in Verify may authorize work through
  `.herdr/orchestrator.py`; then run `python3 .herdr/coordinator.py start`.
- Keep one writer. Use only relevant page instructions, focused failure excerpts
  and local checks. Developer handles routine fixes; change approach on repair
  two. The controller reruns checks. On success Debugger reviews read-only
  (Astra high). Resolve in-scope conflicts through Architect. After two failed
  repairs V3 transfers the same scope to Debugger automatically. Architect
  reviews those milestones. Ask for new authority or a redesign. Collect
  human-only checks just before explicit final sign-off. Debugger can maintain
  project-local Herdr settings on direct user request with edit approval.
  Use `.herdr/legacy-lead.md` only to finish V2 scopes with their original limits.
- Outside Herdr use Build. Prefer local search and checks. Standalone `architect`
  is a read-only design consultant. Require explicit approval for `expert`,
  external disclosure of private data, installs, pushes and deployments.
  Never switch from a failed free provider to paid inference without approval.
- Before editing an app, read its `agent/AGENTS.md`, `agent/guardrails.md`
  and `app/README.md`. Keep operating instructions and tools in `agent/`;
  keep code, tests, configuration, assets and product docs in `app/`.
- Run checks from the app's build directory. Report results and blocked
  checks separately. For Waktu, consult `app/docs/handoff.md` inside its
  project for release and device acceptance status.
- Keep local SDK paths, credentials, signing keys, caches and generated
  builds out of Git. Review staged paths before committing.
