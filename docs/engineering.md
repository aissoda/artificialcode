# Engineering

Use one primary session. Locate symbols before loading large files. Run checks
in Verify, inspect changes in Git and keep long-running processes in Runtime.
Keep local notes and redacted logs under `.workspace/{tasks,logs,reports}/`.
Target 40 lines for initial failures and 200 tokens for routine reports.

Run `python3 scripts/verify.py` for the development environment. For Waktu,
follow the [Android prerequisites](../applications/waktu/app/README.md).
With JDK 17 and Android SDK configured, `python3 scripts/verify.py waktu`
runs the native Gradle unit tests, lint and debug assembly. `--release` adds
release and Android test assembly. Device tests and signing are separate.

For new projects, follow the app-specific instructions and add a named check
to `scripts/verify.py`. Unknown targets fail. Review significant changes
independently. Get design approval for migrations or cross-module changes.
