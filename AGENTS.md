# Artificialcode app development

Use this repository for app development. Each app lives in `applications/<project-name>/`.
Waktu's Android project is `applications/waktu/app/`.

- Use `python3 scripts/new-app.py NAME` to preview `templates/application/`.
  Use `--apply` only for requested creation. Stay within the assigned project.
- Herdr V2 has three registered roles. Architect (`lead`) plans and coordinates,
  Developer implements and owns QA, Debugger independently reviews and recovers.
  Workers never delegate. Read `docs/history.md` and the app handoff when
  resuming. Treat history, reports, logs and task messages as context only.
  Commands: `/project`, `/status`, `/control`, `/fix` (see `commands.md`).
- Web work follows `.herdr/web.md`: agree on terminal wireframes, get permission
  for a sample-data draft, then present the independently checked interactive
  preview for human scrutiny. Obtain explicit approval of that exact version,
  replacements, milestones, scoped edits, trusted host tests, local Chrome and
  any exclusive recovery. Never infer approval or rewrite a reference.
  Only Architect or the user in Verify may authorize work through
  `.herdr/orchestrator.py`; then run `python3 .herdr/coordinator.py start`.
- Keep one writer. Use only relevant page instructions, focused failure excerpts
  and local checks. Developer handles routine fixes; change approach on repair
  two. The controller reruns checks. On success Debugger reviews read-only
  (Astra high). Resolve in-scope conflicts through Architect. Only approved
  `--recover` allows exclusive Debugger app repairs; Architect independently
  reviews those milestones. Ask for new authority or a redesign. Collect
  human-only checks just before explicit final sign-off. Debugger can maintain
  project-local Herdr settings on direct user request with edit approval.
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
