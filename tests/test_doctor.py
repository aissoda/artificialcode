import io
import json
import re
import runpy
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".herdr"))
import orchestrator as team


class Doctor(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(temp.cleanup)
        registry = Path(temp.name) / "team.json"
        state = dict(sessions={r: "ses_" + r for r in team.ROLES}, tasks={}, paused=False)
        registry.write_text(json.dumps(state))
        self.high = dict(providerID="openai", id="gpt-6.3-astra", variant="high")
        self.session = dict(id="ses_Debugger", agent="debugger", location=dict(directory=str(ROOT)),
                            model=dict(self.high, variant="max"), permissions=[])
        self.active = []
        self.writes = []
        self.apply = True
        self.catalog = []
        for role in team.ROLES:
            model = team.role_model(role)
            self.catalog.append(dict(providerID=model["providerID"], id=model["id"],
                                     enabled=True, variants=[{"id": model["variant"]}]))
        agents = []
        for file in (ROOT / ".opencode/agents").glob("*.md"):
            provider, model = re.search(r"(?m)^model: (\S+)/(\S+)$", file.read_text()).groups()
            agents.append(dict(id=file.stem, mode="primary", model=dict(providerID=provider, id=model)))
        for p in (patch.object(team, "STATE", registry), patch.object(team, "api", self.request),
                  patch.object(team, "binary", lambda name: name),
                  patch.object(subprocess, "check_output", return_value=json.dumps(agents)),
                  patch.object(subprocess, "call", return_value=0), patch("sys.stdout", new=io.StringIO())):
            p.start()
            self.addCleanup(p.stop)

    def request(self, method, path, body=None):
        if method == "get":
            return {"model": self.catalog, "session/active": self.active,
                    "session/ses_Debugger": self.session.copy(),
                    "session/ses_Debugger/permission": []}[path]
        self.writes.append((method, path, body))
        if self.apply:
            self.session.update(body)

    def doctor(self):
        with patch.object(sys, "path", sys.path.copy()):
            runpy.run_path(str(ROOT / "scripts/doctor.py"), run_name="__main__")

    def test_corrects_max_once_without_changing_registry(self):
        original = team.STATE.read_bytes()
        self.doctor()
        self.assertEqual(self.session["model"], self.high)
        self.doctor()
        self.assertEqual(self.writes, [("post", "session/ses_Debugger/model", {"model": self.high})])
        self.assertEqual(team.STATE.read_bytes(), original)

    def test_requires_confirmed_high_after_update(self):
        self.apply = False
        with self.assertRaisesRegex(SystemExit, "astra#high"):
            self.doctor()
        self.assertEqual(len(self.writes), 1)

    def test_refuses_busy_wrong_or_privileged_session_and_active_scope(self):
        self.active.append("ses_Debugger")
        with self.assertRaises(SystemExit):
            self.doctor()
        self.active.clear()
        for change in (dict(agent="lead"), dict(permissions=[{}]), dict(location=dict(directory="/"))):
            with patch.dict(self.session, change), self.assertRaises(SystemExit):
                self.doctor()
        team.save(dict(json.loads(team.STATE.read_text()), app="demo"))
        with self.assertRaises(SystemExit):
            self.doctor()
        self.assertFalse(self.writes)

    def test_no_session_creation_before_bootstrap(self):
        team.STATE.unlink()
        self.doctor()
        self.assertFalse(team.STATE.exists())
        self.assertFalse(self.writes)

    def test_legacy_registry_reports_migration_before_model_changes(self):
        state = json.loads(team.STATE.read_text())
        state["sessions"].update(QA="ses_QA", Researcher="ses_Researcher", Reviewer="ses_Reviewer")
        team.save(state)
        with self.assertRaisesRegex(SystemExit, "bootstrap.py --migrate"):
            self.doctor()
        self.assertFalse(self.writes)

    def test_missing_browser_is_reported_separately_from_team_setup(self):
        with patch("browser_check.chrome", return_value=None):
            self.doctor()
        self.assertIn("Web previews unavailable", sys.stdout.getvalue())
        self.assertIn("Chrome", sys.stdout.getvalue())

    def test_no_max_fallback_when_high_is_unavailable(self):
        for model in self.catalog:
            if model["id"] == self.high["id"]:
                model["variants"] = [{"id": "max"}]
        with self.assertRaisesRegex(SystemExit, "astra#high"):
            self.doctor()
        self.assertFalse(self.writes)

    def test_stale_max_configuration_cannot_replace_high(self):
        self.session["model"] = self.high
        for model in self.catalog:
            if model["id"] == self.high["id"]:
                model["variants"].append({"id": "max"})
        with patch.dict(team.ROLES["Debugger"], model="openai/gpt-6.3-astra#max"):
            with self.assertRaisesRegex(SystemExit, "astra#high"):
                self.doctor()
        self.assertFalse(self.writes)
