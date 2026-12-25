"""Check required local tools and the loaded project agents without inference."""
import json
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(root / ".herdr"))
from bootstrap import binary
from orchestrator import ROLES, api

for name in ("git", "hc", "herdr-app", "opencode"):
    print(name, binary(name))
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
print("Desktop reachable. Model quota and inference not tested.")
