"""Check local tools and agents, and align the idle Debugger without inference."""
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(root / ".herdr"))
import browser_check
import orchestrator as team
from orchestrator import ROLES, api, binary

DEBUGGER_MODEL = "openai/gpt-6.3-astra#high"


def align_debugger():
    if not team.STATE.exists():
        return "not registered yet; bootstrap will use " + DEBUGGER_MODEL
    with team.locked() as state:
        sessions = state["sessions"]
        if set(sessions) - set(ROLES):
            raise ValueError("Legacy registry. Preview python3 .herdr/bootstrap.py --migrate first")
        if "Debugger" not in sessions:
            return "not registered yet; bootstrap will use " + DEBUGGER_MODEL
        sid = sessions["Debugger"]
        if not re.fullmatch(r"ses_[A-Za-z0-9]+", sid) or list(sessions.values()).count(sid) != 1:
            raise ValueError("Invalid or shared Debugger session")
        session = team.inspect_session(state, "Debugger")
        target = team.role_model("Debugger")
        if session.get("model") == target:
            return "already using " + DEBUGGER_MODEL
        if (any(state.get(k) for k in ("app", "roadmap", "checking", "pending", "maintenance", "paused"))
                or team.running(state) or api("get", f"session/{sid}/permission")
                or sid in api("get", "session/active")):
            raise ValueError("Run doctor again with a closed scope and an idle Debugger")
        api("post", f"session/{sid}/model", {"model": target})
        team.require_debug_model(team.inspect_session(state, "Debugger"))
        return "updated and verified " + DEBUGGER_MODEL


if ROLES["Debugger"]["model"] != DEBUGGER_MODEL:
    raise SystemExit(f"Debugger: .herdr/workspace.json must specify {DEBUGGER_MODEL}")

for name in ("git", "hc", "herdr-app", "opencode"):
    print(name, binary(name))
node, chrome = shutil.which("node"), browser_check.chrome()
if node and chrome:
    print("Web preview tools:", node, chrome)
else:
    print("Web previews unavailable: Node and Chrome or Chromium required")
agents = json.loads(subprocess.check_output([binary("opencode"), "debug", "agents"], cwd=root))
loaded = {a["id"]: a for a in agents}
for file in sorted((root / ".opencode/agents").glob("*.md")):
    model = loaded.get(file.stem, {}).get("model") or {}
    ref = f"{model.get('providerID')}/{model.get('id')}"
    if f"model: {ref}\n" not in file.read_text():
        raise SystemExit(f"Unexpected model for {file.stem}: {ref}")
    print(file.stem, ref)
catalog = {(m["providerID"], m["id"]): {v["id"] for v in m["variants"]}
           for m in api("get", "model") if m.get("enabled") and m.get("variants")}
for role, settings in ROLES.items():
    model, variant = settings["model"].split("#")
    if variant not in catalog.get(tuple(model.split("/", 1)), set()):
        raise SystemExit(f"{role}: unavailable model or reasoning level {settings['model']}")
    if loaded[settings["agent"]]["mode"] not in ("primary", "all"):
        raise SystemExit(f"{role}: agent cannot be selected in a tab")
    print(role, settings["model"])
if subprocess.call([binary("herdr-app"), "ls"], stdout=subprocess.DEVNULL):
    raise SystemExit("Desktop unavailable. Quit and reopen Herdr, then retry.")
try:
    print("Debugger session:", align_debugger())
except (KeyError, ValueError, OSError, subprocess.SubprocessError) as error:
    raise SystemExit(f"Cannot confirm Debugger {DEBUGGER_MODEL}: {error}")
print("Desktop reachable. Model quota and inference not tested.")
