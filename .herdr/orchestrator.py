"""Level B: one approved project, persistent OpenCode sessions."""
import argparse
import fcntl
import json
import os
import re
import shutil
import subprocess
import sys
import uuid
from contextlib import contextmanager
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ROLES = json.loads(Path(__file__).with_name("workspace.json").read_text())
STATE = ROOT / ".workspace/sessions/team.json"


def binary(name):
    path = os.pathsep.join([os.environ.get("PATH", ""), str(Path.home() / ".local/bin"),
                            str(Path.home() / ".opencode/bin")])
    found = shutil.which(name, path=path)
    if not found:
        raise SystemExit(f"Missing executable: {name}")
    return os.path.abspath(found)


def api(method, path, body=None):
    cmd = [binary("opencode"), "api", method, "/api/" + path]
    if body is not None:
        cmd.extend(["--data", json.dumps(body)])
    result = subprocess.run(cmd, cwd=ROOT, capture_output=True, text=True, timeout=30)
    if result.returncode:
        raise ValueError(f"OpenCode {method} {path}: {(result.stderr or result.stdout)[:300]}")
    if method == "patch" and not result.stdout.strip():
        return None  # session.update returns HTTP 204
    return json.loads(result.stdout)["data"]


def save(state):
    tmp = STATE.with_suffix("." + uuid.uuid4().hex)
    with tmp.open("x") as stream:
        json.dump(state, stream, indent=2)
    tmp.replace(STATE)


@contextmanager
def locked():
    STATE.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
    if STATE.resolve() != STATE:
        raise ValueError("Unsafe workspace state path")
    with STATE.with_suffix(".lock").open("a") as lock:
        fcntl.flock(lock, fcntl.LOCK_EX)
        yield json.loads(STATE.read_text()) if STATE.exists() else {
            "sessions": {}, "tasks": {}, "paused": False}


def validate(state, role):
    sid = state["sessions"][role]
    session = api("get", "session/" + sid)
    if (session["location"]["directory"] != str(ROOT) or session.get("parentID")
            or session["agent"] != ROLES[role]["agent"] or session["id"] != sid):
        raise ValueError(f"{role} session identity changed; check its location and agent")
    return session


def provision(existing=()):
    with locked() as state:
        sessions = state["sessions"]
        if set(existing).difference(sessions):
            raise ValueError("Unregistered role tabs: save work and close stale role tabs before setup")
        if state.get("pending"):
            raise ValueError("Interrupted permission change; run orchestrator.py close")
        for role, config in ROLES.items():
            if role not in sessions:
                provider, ref = config["model"].split("/")
                model, variant = ref.split("#")
                body = dict(title="Artificialcode · " + role, agent=config["agent"],
                            model=dict(providerID=provider, id=model, variant=variant),
                            location=dict(directory=str(ROOT)), permissions=[])
                sessions[role] = api("post", "session", body)["id"]
                save(state)
            info = validate(state, role)
            if role == "Developer":
                expected = grants(state["app"], role) if state.get("app") else []
                if info["permissions"] != expected:
                    raise ValueError("Developer permission mismatch; run orchestrator.py close")
            print(role, info["model"])
        return sessions


def scope(name):
    path = ROOT / "applications" / name
    if not re.fullmatch("[a-z][a-z0-9]*(-[a-z0-9]+)*", name) or path.resolve() != path:
        raise ValueError("Expected a local application slug")
    return path


def grants(name, role):
    rules = []
    if role == "Developer":
        # OpenCode matches internal edits relative to the validated session root.
        project = scope(name).relative_to(ROOT).as_posix()
        rules.append(dict(action="edit", resource=project + "/*", effect="allow"))
        for pattern in ("*.env*", "*.keystore", "*.jks", "*.pem", "*/.opencode/*", "*/opencode.json*"):
            rules.append(dict(action="edit", resource=pattern, effect="deny"))
    return rules


def running(state):
    return [t["role"] for t in state["tasks"].values()
            if t["status"] in ("running", "unconfirmed")]


def gate(state, role):
    active = running(state)
    if state.get("pending") or state["paused"] or role in active or len(active) >= 2:
        raise ValueError("Paused or worker capacity reached")
    if role != "Researcher" and not state.get("app"):
        raise ValueError("Design approval required")
    if role != "Researcher" and ("Developer" in active or
            (role == "Developer" and any(r != "Researcher" for r in active))):
        raise ValueError("Finish the active development or inspection task first")


def refresh(state, active):
    for key, task in state["tasks"].items():
        sid = state["sessions"][task["role"]]
        if task["status"] not in ("running", "unconfirmed") or sid in active:
            continue
        page = api("get", f"session/{sid}/message?order=desc&limit=100")
        last = next((m for m in page if m["type"] == "assistant"), None)
        user = next((m for m in page if m["type"] == "user"), None)
        if not user or user["id"] != task["message"] or not last or page.index(last) > page.index(user):
            task.update(status="unconfirmed", report="Unconfirmed delivery or no reply; inspect tab")
            continue
        text = "\n".join(c["text"] for c in last["content"] if c["type"] == "text").strip()
        header, _, evidence = text.partition("\n")
        done = last.get("finish") == "stop" and header.strip() == "DONE " + key and evidence.strip()
        task.update(status="done" if done else "blocked", report=text[:1200])


def dispatch(state, args, active):
    role, key = args.role, args.key
    if key in state["tasks"] or not re.fullmatch("[A-Za-z0-9-]{1,64}", key):
        raise ValueError("Use a new alphanumeric task ID; hyphens allowed")
    gate(state, role)
    session = validate(state, role)
    sid = session["id"]
    if role != "Researcher" and state["sessions"]["Developer"] in active:
        raise ValueError("Developer is busy")
    if sid in active:
        raise ValueError("Worker busy or awaiting permission")
    if role == "Researcher" and (session["model"]["providerID"] != "opencode"
                                 or not session["model"]["id"].endswith("-free")):
        raise ValueError("Choose a free OpenCode research model before sending")
    target = "Public research only" if role == "Researcher" else "Scope: applications/" + state["app"]
    text = (f"{target}. Task {key}. {args.brief}\n"
            f"First line of final reply must be exactly DONE {key} or BLOCKED {key}. "
            "Then give evidence, checks, issues in under 150 words. No delegation.")
    mid = "msg_" + uuid.uuid4().hex
    state["tasks"][key] = dict(role=role, message=mid, status="running")
    if role == "Developer":
        state.pop("verification", None)
    save(state)  # Reserve before sending, even if the server response is lost.
    api("post", f"session/{sid}/prompt", dict(id=mid, text=text))
    print("Queued", key, "for", role, "— now run wait")


def wait():
    # Release the lock while waiting so a human can pause queued work.
    with locked() as state:
        pending = [state["sessions"][role] for role in running(state)]
    for sid in pending:
        subprocess.run([binary("opencode"), "api", "post",
                        f"/api/experimental/session/{sid}/wait"], check=True, timeout=600)


def approve(state, args, active):
    path = scope(args.app)
    if running(state) or state.get("app") or state.get("pending") or state["paused"]:
        raise ValueError("Finish and close the previous scope first")
    if (args.app == "waktu") != (args.runner == "waktu"):
        raise ValueError("Use the native Waktu runner only for waktu")
    sid = validate(state, "Developer")["id"]
    if sid in active:
        raise ValueError("Developer is busy")
    if not path.exists():
        if args.app == "waktu":
            raise ValueError("Waktu missing")
        subprocess.run([sys.executable, "scripts/new-app.py", args.app, "--apply"],
                       cwd=ROOT, check=True)
    if not (path / "app").is_dir():
        raise ValueError("Missing app directory")
    state["pending"] = args.app
    save(state)
    api("patch", "session/" + sid, {"permissions": grants(args.app, "Developer")})
    state.pop("pending")
    state.update(app=args.app, runner=args.runner)
    save(state)


def close(state, active):
    sid = validate(state, "Developer")["id"]
    if any(t["status"] == "running" for t in state["tasks"].values()) or any(
            worker in active for role, worker in state["sessions"].items() if role != "Architect"):
        raise ValueError("Workers still running")
    if "unconfirmed" in (t["status"] for t in state["tasks"].values()) and os.getenv("OPENCODE_SESSION_ID"):
        raise ValueError("Inspect unconfirmed work and close from Verify once all workers have stopped")
    state["pending"] = state.get("app") or state.get("pending") or "close"
    save(state)
    api("patch", "session/" + sid, {"permissions": []})
    state["tasks"].clear()
    for key in ("app", "runner", "verification", "pending"):
        state.pop(key, None)
    save(state)


def check(state, active=()):
    if (not state.get("app") or state.get("pending") or state["paused"]
            or "Developer" in running(state) or state["sessions"]["Developer"] in active):
        raise ValueError("Need an approved, stable application")
    path = scope(state["app"]) / "app"
    if path.resolve() != path:
        raise ValueError("Unsafe build directory")
    cmd = {"node": ["node", "--test"],
           "python": [sys.executable, "-B", "-m", "unittest", "discover", "-s", "tests"],
           "waktu": [sys.executable, str(ROOT / "scripts/verify.py"), "waktu"]}[state["runner"]]
    state.pop("verification", None)
    save(state)
    result = subprocess.run(cmd, cwd=path, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                            text=True, errors="replace", timeout=600)
    output = result.stdout
    code = result.returncode
    if state["runner"] == "node" and not re.search(r"tests [1-9]\d*", output):
        code = code or 1
    if state["runner"] == "python" and not re.search(r"Ran [1-9]\d* tests?", output):
        code = code or 1
    state["verification"] = {"command": cmd, "exit": code}
    save(state)
    print("\n".join(output.splitlines()[-40:]))
    print("Verification exit:", code)
    return code


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="action", required=True)
    for name in ("status", "pause", "resume", "close", "check", "wait"):
        sub.add_parser(name)
    approval = sub.add_parser("approve")
    approval.add_argument("app")
    approval.add_argument("runner", choices=["python", "node", "waktu"])
    job = sub.add_parser("send")
    job.add_argument("role", choices=list(ROLES)[1:])
    job.add_argument("key")
    job.add_argument("brief")
    args = parser.parse_args()
    if args.action == "wait":
        wait()
    with locked() as state:
        if set(state["sessions"]) != set(ROLES):
            raise ValueError("Run bootstrap --apply first")
        if os.getenv("OPENCODE_SESSION_ID") not in (None, state["sessions"]["Architect"]):
            raise ValueError("Use the registered Architect session or a local shell")
        active = api("get", "session/active")
        refresh(state, active)
        save(state)
        if args.action == "send":
            return dispatch(state, args, active)
        if args.action == "approve":
            approve(state, args, active)
        elif args.action == "check":
            return check(state, active)
        elif args.action == "close":
            close(state, active)
        elif args.action in ("pause", "resume"):
            state["paused"] = args.action == "pause"
        save(state)
        summary = {k: v for k, v in state.items() if k not in ("sessions", "tasks")}
        recent = list(state["tasks"])[-4:]
        summary["tasks"] = {k: {f: x for f, x in v.items() if f != "message"}
                             for k, v in state["tasks"].items() if k in recent or v["status"] in ("running", "unconfirmed")}
        print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (KeyError, ValueError, OSError, subprocess.SubprocessError) as error:
        raise SystemExit(str(error))
