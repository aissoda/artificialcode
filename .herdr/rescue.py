"""Independent Herdr diagnostics; mutations always use the team's lock and registry."""
import argparse
import json
import os
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TOOLS = (".herdr/bootstrap.py", ".herdr/history.py", "scripts/doctor.py")


def status():
    # Keep the local checkpoint readable even when controller imports or the API fail.
    registry = ROOT / ".workspace/sessions/team.json"
    if registry.resolve() != registry or not registry.is_file():
        raise ValueError("Missing or unsafe registry; inspect Desktop and bootstrap")
    state = json.loads(registry.read_text())
    summary = {key: state[key] for key in ("app", "runner", "paused", "pending", "writer",
                                         "maintenance", "incident", "scheduler_error", "last_recovery") if key in state}
    summary["verification_in_progress"] = bool(state.get("checking"))
    plan = state.get("roadmap")
    if plan:
        summary.update(milestone=plan["index"]+1, recover=plan.get("recover", False),
                       browser=plan.get("browser"), repairs=plan["repairs"],
                       debug_count=plan.get("debug_count", 0))
    summary["tasks"] = {k: v["status"] for k, v in list(state["tasks"].items())[-5:]}
    summary["check"] = state.get("verification", {}).get("detail")
    print(json.dumps(summary, indent=2), flush=True)
    import orchestrator as team
    active = team.api("get", "session/active")
    for role, sid in state["sessions"].items():
        info = team.validate(state, role)
        print(role, "busy" if sid in active else "idle",
              "grants", len(info.get("permissions") or []),
              "requests", len(team.api("get", f"session/{sid}/permission")))
    spaces = json.loads(subprocess.check_output([team.binary("herdr-app"), "ls"], timeout=10))["spaces"]
    for space in spaces:
        if space["folder"] == str(ROOT) and not space["machine"]:
            print("Local terminals:", {tab["name"]: [t.get("status") for t in tab["terminals"]]
                                        for tab in space["tabs"]})


def control(action, target=None, *, watch=False):
    import orchestrator as team
    with team.locked() as state:
        sessions = state["sessions"]
        caller = os.getenv("OPENCODE_SESSION_ID")
        if caller and (caller != sessions.get("Debugger") or action == "tools"):
            raise ValueError("Use Verify or the registered Debugger; tools require Verify")
        debug = team.validate(state, "Debugger")
        if action == "pause":
            state["paused"] = True
            if state.get("v3") and state.get("writer"):
                team.transfer(state, None)
            team.save(state)
            return
        if state.get("v3"):
            raise ValueError("Use /control resume in Architect for an approved V3 checkpoint")
        active = team.api("get", "session/active")
        team.refresh(state, active)
        team.save(state)
        if (state["paused"] or state.get("pending") or state.get("maintenance")
                or team.running(state) or any(sid in active and sid != caller for sid in sessions.values())):
            raise ValueError("Paused, busy or unsettled; inspect status. Never retry an uncertain assignment")
        developer = team.validate(state, "Developer")
        if debug.get("permissions"):
            raise ValueError("Debugger already has access; inspect and close")
        if action == "tools":
            if target not in TOOLS or state.get("app") or developer.get("permissions"):
                raise ValueError("Maintenance needs one allowed tool and a closed app scope")
            if (team.ROOT / target).resolve() != team.ROOT / target:
                raise ValueError("Unsafe tool path")
            state["pending"] = "maintenance"
            team.save(state)
            rules = [dict(action="edit", resource=target, effect="allow")]
            team.api("patch", "session/" + debug["id"], {"permissions": rules})
            state["maintenance"] = target
            state.pop("pending")
            team.save(state)
            return
        if (action != "recover" or not state.get("app") or not state.get("roadmap", {}).get("recover")
                or state.get("writer", "Developer") != "Developer" or state["roadmap"].get("blocked")
                or any(t["status"] == "limited" for t in state["tasks"].values())):
            raise ValueError("Need an open approved recovery roadmap; no new scope granted")
        if any(team.api("get", f"session/{sid}/permission") for sid in sessions.values()):
            raise ValueError("Check pending permission requests before recovery")
        if not developer.get("permissions"):
            state["pending"] = state["app"]
            team.save(state)
            team.api("patch", "session/" + developer["id"],
                     {"permissions": team.writer_grants(state, "Developer")})
            developer = team.validate(state, "Developer")
            state.pop("pending")
        team.verify_writer(state, "Developer", developer)
        state.pop("incident", None)
        if watch:
            # Bind scheduling to the same approval while its lock is held.
            state["watch"] = state["roadmap"].setdefault("id", team.uuid.uuid4().hex)
            state.pop("scheduler_error", None)
        team.save(state)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("status", "pause", "tools", "recover"))
    parser.add_argument("target", nargs="?", choices=TOOLS)
    args = parser.parse_args()
    if args.action == "status":
        return status()
    control(args.action, args.target, watch=args.action == "recover")
    if args.action == "recover":
        import coordinator
        coordinator.launch()
        print("Reconciled. Coordinator requested; finish this turn so work can continue.")
    elif args.action == "tools":
        print("Exclusive maintenance:", args.target, "— close from Verify when idle")


if __name__ == "__main__":
    try:
        main()
    except (KeyError, ValueError, OSError, ImportError, SyntaxError, subprocess.SubprocessError) as error:
        raise SystemExit(str(error))
