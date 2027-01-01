"""Reconcile an open Herdr Desktop window. Preview unless --apply is given."""
import argparse
import fcntl
import json
import os
import re
import subprocess
import tempfile
from pathlib import Path
import coordinator
import orchestrator as team
from orchestrator import adopt_debugger, binary, provision, ROLES

ROOT = Path(__file__).resolve().parents[1]
NAME = "Artificialcode"
TABS = (*ROLES, "Verify", "Git", "Runtime")
RETIRED = {"Researcher": "researcher", "QA": "qa", "Reviewer": "reviewer"}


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


def migrate(apply, rollback, tabs, settle):
    """Retain V1 session identities; never close a terminal or replay an old grant."""
    if not team.STATE.exists():
        raise ValueError("No registry; use normal bootstrap")
    backup = team.STATE.with_name("team.v1.json")
    with coordinator.exclusive(), team.locked() as state:
        if (any(state.get(k) for k in ("tasks", "app", "roadmap", "checking", "maintenance",
                                       "writer", "watch", "pending", "paused", "incident"))
                or any(m["status"] in coordinator.OPEN for m in state.get("mail", []))):
            raise ValueError("Close the current scope and resolve pending work before migration")
        if backup.resolve() != backup or backup.is_symlink():
            raise ValueError("Unsafe registry backup")
        saved = json.loads(backup.read_text()) if backup.exists() else None
        if rollback and not saved:
            raise ValueError("No V1 registry backup")
        original = saved["registry"]["sessions"] if saved else state["sessions"]
        agents = {**{r: cfg["agent"] for r, cfg in ROLES.items()}, **RETIRED}
        if set(original) != set(agents) or len(set(original.values())) != len(agents):
            raise ValueError("Expected six distinct registered sessions")
        current = {r: original[r] for r in ROLES}
        if state["sessions"] not in (original, current):
            raise ValueError("Session bindings changed; inspect the registry")

        def idle():
            active = team.api("get", "session/active")
            for role, sid in original.items():
                if not re.fullmatch(r"ses_[a-zA-Z0-9]+", sid) or sid in active:
                    raise ValueError(f"Need an idle {role} session")
                info = team.api("get", "session/" + sid)
                if (info["id"] != sid or info["agent"] != agents[role] or info.get("parentID")
                        or info["location"]["directory"] != str(ROOT) or info.get("permissions")
                        or team.api("get", f"session/{sid}/permission")):
                    raise ValueError(f"Check {role} identity, grants and requests")

        def inspect():
            desktop = tabs()
            result = {}
            for role in RETIRED:
                match = [t for t in desktop if t["name"] == role]
                if not match:
                    continue
                terms = match[0]["terminals"]
                if (len(match) != 1 or len(terms) != 1 or terms[0].get("app") != "opencode"
                        or terms[0].get("status") not in ("idle", "done") or terms[0].get("sub_agents")
                        or match[0].get("active")):
                    raise ValueError(f"Inspect {role} tab first; must be idle, unselected and unsplit")
                result[role] = (match[0]["id"], match[0]["settled"])
            return result

        idle()
        before = inspect()
        layout = saved["tabs"] if saved else before
        if any(name not in layout or layout[name][0] != tid for name, (tid, _) in before.items()):
            raise ValueError("Desktop bindings changed; inspect before continuing")
        target = original if rollback else current
        changes = {r: (tid, layout[r][1] if rollback else True) for r, (tid, _) in before.items()}
        print("Target sessions:", ", ".join(target), "| change tab visibility:",
              ", ".join(r for r in changes if changes[r] != before[r]) or "none")
        if not apply:
            print("Preview only. Add --apply to update this idle checkout.")
            return
        if not saved:
            # Publish a complete, private backup without replacing a prior one.
            with tempfile.NamedTemporaryFile(mode="w", dir=backup.parent) as stream:
                json.dump(dict(registry=state, tabs=layout), stream, indent=2)
                stream.flush()
                os.fsync(stream.fileno())
                os.link(stream.name, backup)
        for role, (tid, value) in changes.items():
            if value != before[role][1]:
                settle(tid, value)
        if inspect() != changes:
            raise ValueError("Could not confirm visibility; inspect Desktop and retry")
        idle()
        state["sessions"] = target
        team.save(state)
        print("Registry updated. Session histories and model choices preserved.")


def reconcile(apply, adopt=None, *, migration=None):
    app = binary("herdr-app")

    def inspect():
        return missing(json.loads(subprocess.check_output([app, "ls"]))["spaces"])

    if migration:
        def tabs():
            space, _ = inspect()
            return space["tabs"] if space else []

        def settle(tid, value):
            subprocess.run([app, "do", "tab.settle" if value else "tab.unsettle", "--id", tid],
                           check=True, timeout=10, stdout=subprocess.DEVNULL)
        return migrate(apply, migration == "rollback", tabs, settle)
    if team.STATE.exists():
        with team.locked() as state:
            if set(state["sessions"]) - set(ROLES):
                raise ValueError("Legacy sessions detected. Preview bootstrap.py --migrate")
    space, todo = inspect()
    if not space:
        print("Create local space:", NAME, ROOT)
    if todo:
        print("Missing tabs:", ", ".join(todo))
    if not apply:
        print("Preview only. Use --apply to create." if todo else "All six tabs present")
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
    print(f"{NAME}: all six tabs present")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("--apply", action="store_true")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--migrate", dest="migration", action="store_const", const="migrate",
                      help="Keep the three V2 sessions and settle retired Desktop tabs")
    mode.add_argument("--rollback", dest="migration", action="store_const", const="rollback",
                      help="Restore V1 role bindings and tab visibility before reverting the code")
    mode.add_argument("--adopt-debugger", metavar="SESSION_ID",
                        help="Use the verified idle Build session in the Debugger tab with --apply")
    args = parser.parse_args()
    try:
        with Path(__file__).open() as lock:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            reconcile(args.apply, args.adopt_debugger, migration=args.migration)
    except subprocess.CalledProcessError:
        raise SystemExit("Herdr command failed. Check Desktop is open and preview again.")
    except (OSError, ValueError, KeyError) as error:
        raise SystemExit(str(error))
