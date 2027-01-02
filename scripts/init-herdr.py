"""Initialize Herdr V3 from a fresh Artificialcode clone."""
import argparse
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
SPACE_NAME = "Artificialcode"


def which(name):
    search = os.pathsep.join((
        os.environ.get("PATH", ""),
        str(Path.home() / ".local/bin"),
        str(Path.home() / ".opencode/bin"),
    ))
    return shutil.which(name, path=search)


def desktop_spaces(app):
    result = subprocess.run([app, "ls"], cwd=ROOT, capture_output=True, text=True)
    if result.returncode:
        return None
    try:
        return json.loads(result.stdout).get("spaces", [])
    except json.JSONDecodeError as error:
        raise RuntimeError("Herdr returned invalid workspace data") from error


def wait_for_desktop(app, timeout):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        spaces = desktop_spaces(app)
        if spaces is not None:
            return spaces
        time.sleep(0.25)
    raise RuntimeError("Herdr Desktop did not become available; open it and retry")


def initialize(root=ROOT, *, timeout=30):
    root = Path(root).resolve()
    app = which("herdr-app")
    if not app:
        raise RuntimeError("Missing herdr-app; install Herdr Desktop first")
    spaces = desktop_spaces(app)
    if spaces is not None:
        named = [space for space in spaces
                 if (space.get("name") or "").casefold() == SPACE_NAME.casefold()]
        if any(Path(space.get("folder", "")).expanduser().resolve() != root for space in named):
            raise RuntimeError(
                f"{SPACE_NAME} already exists at another path; rename that space before retrying")
        if named:
            raise RuntimeError(f"{SPACE_NAME} is already initialized at {root}")

    subprocess.Popen([app], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                     start_new_session=True)
    wait_for_desktop(app, timeout)
    python = sys.executable
    subprocess.run([python, ".herdr/bootstrap.py", "--apply"], cwd=root, check=True)
    subprocess.run([python, "scripts/doctor.py"], cwd=root, check=True)
    return "Herdr V3 initialized"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--timeout", type=float, default=30)
    args = parser.parse_args()
    try:
        print(initialize(timeout=args.timeout))
    except (OSError, RuntimeError, subprocess.CalledProcessError) as error:
        raise SystemExit(str(error))


if __name__ == "__main__":
    main()
