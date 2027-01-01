# Artificialcode

Open **Herdr → Artificialcode → Architect**. Start with `/project` and describe
what a user should be able to do. See the [walkthrough](USER-README.md) and
[four commands](commands.md).

Herdr V2 uses three persistent OpenCode sessions:

| Role | Responsibility |
| --- | --- |
| Architect | Plan the work with you, present the design and settle scope questions. |
| Developer | Build the interactive preview, implement approved behavior and write tests. |
| Debugger | Independently review changes, diagnose failures and handle authorized recovery. |

For web work, review the terminal wireframes and click through the local
mockup. The approved frontend becomes the starting code. Each approved
version gets simple page diagrams, instructions and comparison images under
`output/<project>/v001/`, `v002/`, etc. A local coordinator runs tests and
checks the design while development proceeds. Only approve trusted work:
app tests can run arbitrary code with your account's access.

## First setup

Use a POSIX host with Python 3.9+, Git, OpenCode V2 and Herdr Desktop with
`hc` and `herdr-app`. Web work needs Node with `node --test` and a current
Chrome or Chromium. Sign in to your providers, review project settings and
open Herdr Desktop. From a fresh clone, run:

```sh
python3 scripts/init-herdr.py
```

The initializer opens Herdr Desktop, creates the `Artificialcode` space,
provisions the three V2 sessions and Verify, Git and Runtime tabs, then runs
the doctor check. It refuses to touch an existing space. If Herdr already has
an `Artificialcode` space at another path, rename it first. For an existing
six-role workspace, use the [idle migration and rollback guide](.herdr/README.md#upgrading-from-six-roles).
Session IDs, local evidence, backups and permissions stay on this machine.

Each app lives in `applications/<project>/`. Preview scaffolding with
`python3 scripts/new-app.py my-app`; add `--apply` for requested creation.
See [web planning](.herdr/web.md), [operations](.herdr/README.md),
[engineering](docs/engineering.md) and [models and privacy](docs/model-routing.md).
