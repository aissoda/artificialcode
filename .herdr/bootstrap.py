"""Reconcile an open Herdr Desktop window. Preview unless --apply is given."""
import argparse
import fcntl
import json
import subprocess
from pathlib import Path
from orchestrator import adopt_debugger, binary, provision, ROLES

ROOT = Path(__file__).resolve().parents[1]
NAME = "Artificialcode"
TABS = (*ROLES, "Verify", "Git", "Runtime")


def missing(spaces):
    matches = []
    for space in spaces:
        named = (space["name"] or "").casefold() == NAME.casefold()
        local = space["machine"] in (None, "")
        folder = space["folder"]
        here = local and folder and Path(folder).expanduser().resolve() == ROOT
        if named and not here:
            raise ValueError("Artificialcode name already used on another machine or path")
        if here:
            matches.append(space)
    if len(matches) > 1 or (matches and matches[0]["name"] != NAME):
        raise ValueError("Ambiguous workspace; check existing spaces for this folder")
    current = matches[0] if matches else None
    names = {t["name"] for t in current["tabs"]} if current else set()
    if current and any(sum(t["name"] == n for t in current["tabs"]) > 1 for n in TABS):
        raise ValueError("Ambiguous duplicate tab names")
    if current and set(ROLES).difference(names) and any(
        term.get("app") == "opencode"
        for tab in current["tabs"] if tab["name"] not in TABS
        for term in tab.get("terminals", [])
    ):
        raise ValueError("Unassigned OpenCode tab; check session bindings before retrying")
    return current, [name for name in TABS if name not in names]


def reconcile(apply, adopt=None):
    app = binary("herdr-app")

    def inspect():
        return missing(json.loads(subprocess.check_output([app, "ls"]))["spaces"])

    space, todo = inspect()
    if not space:
        print("Create local space:", NAME, ROOT)
    if todo:
        print("Missing tabs:", ", ".join(todo))
    if not apply:
        print("Preview only. Use --apply to create." if todo else "All nine tabs present")
        return
    if adopt:
        if "Debugger" in todo:
            raise ValueError("Adoption requires an existing Debugger tab")
        adopt_debugger(adopt)
    sessions = provision(set(ROLES).difference(todo))
    for name in todo:
        command = (["tab.new", "--space", space["id"], "--name", name] if space else
                   ["space.new", "--name", NAME, "--tab", name])
        if name in ROLES:
            command.extend(["--argv", json.dumps([binary("opencode"), "--session", sessions[name]])])
        subprocess.run([app, "do", *command, "--folder", str(ROOT), "--focus", "false"],
                       check=True, stdout=subprocess.DEVNULL)
        space, remaining = inspect()
        if not space or name in remaining:
            raise ValueError(f"Could not confirm {name}; inspect Herdr before retrying")
    space, remaining = inspect()
    if remaining:
        raise ValueError("Layout changed during setup; preview again")
    for index, name in enumerate(TABS, 1):
        tab = next(t for t in space["tabs"] if t["name"] == name)
        if name in todo:
            subprocess.run([app, "do", "tab.move", "--id", tab["id"], "--index", str(index)],
                           check=True, stdout=subprocess.DEVNULL)
    print(f"{NAME}: all nine tabs present ({space['id']})")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--adopt-debugger", metavar="SESSION_ID",
                        help="Use the verified idle Build session in the Debugger tab with --apply")
    args = parser.parse_args()
    try:
        with Path(__file__).open() as lock:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            reconcile(args.apply, args.adopt_debugger)
    except subprocess.CalledProcessError:
        raise SystemExit("Herdr command failed. Check Desktop is open and preview again.")
    except (OSError, ValueError, KeyError) as error:
        raise SystemExit(str(error))
