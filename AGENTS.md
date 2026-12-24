# Artificialcode app development

Use this repository for app development. Each app lives in `applications/<project-name>/`.
Waktu's Android project is `applications/waktu/app/`.

- In the Vibedev workspace, follow `../AGENTS.md` and applicable policies in
  `../docs/policies/`. For new apps, adapt `../project-template/` into a new
  project directory after checking that the destination is free.
- Before editing an app, read its `agent/AGENTS.md`, `agent/guardrails.md`
  and `app/README.md`. Keep operating instructions and tools in `agent/`;
  keep code, tests, configuration, assets and product docs in `app/`.
- Run checks from the app's build directory. Report results and blocked
  checks separately. For Waktu, consult `app/docs/handoff.md` inside its
  project for release and device acceptance status.
- Keep local SDK paths, credentials, signing keys, caches and generated
  builds out of Git. Review staged paths before committing.
