"""Exercise the private registry and Desktop migration without changing a real session."""
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".herdr"))
import bootstrap
import orchestrator as team


class Migration(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(tmp.cleanup)
        self.registry = Path(tmp.name) / "team.json"
        self.old = {"Reviewer": "reviewer", "QA": "qa", "Researcher": "researcher"}
        self.roles = {**{k: v["agent"] for k, v in team.ROLES.items()}, **self.old}
        self.state = dict(sessions={r: "ses_"+r for r in self.roles}, tasks={}, paused=False,
                          history=[{"outcome": "past"}], mail=[{"status": "acknowledged"}])
        self.registry.write_text(json.dumps(self.state))
        self.tabs = {r: dict(id=r+"ID", name=r, settled=False, active=False, terminals=[
            dict(app="opencode", status="idle", sub_agents=[])]) for r in (*self.roles, "Personal")}
        self.tabs["QA"]["settled"] = True
        self.active, self.grants, self.requests, self.calls = [], [], [], []
        for p in (patch.object(team, "STATE", self.registry), patch.object(team, "api", self.request),
                  patch("builtins.print")):
            p.start()
            self.addCleanup(p.stop)

    def request(self, method, path):
        self.assertEqual(method, "get")
        if path == "session/active":
            return self.active
        if path.endswith("/permission"):
            return self.requests
        key = path.split("/")[-1]
        return dict(id=key, agent=self.roles[key[4:]], location=dict(directory=str(ROOT)),
                    permissions=self.grants, model=team.role_model("Debugger"))

    def toggle(self, tab, settled):
        self.calls.append((tab, settled))
        self.tabs[tab[:-2]]["settled"] = settled

    def run_migration(self, rollback=False, apply=True):
        self.assertTrue(hasattr(bootstrap, "migrate"), "Need reversible idle migration")
        bootstrap.migrate(apply, rollback, lambda: list(self.tabs.values()), self.toggle)

    def test_preview_reversible_and_idempotent_without_losing_history(self):
        self.run_migration(apply=False)
        self.assertEqual(self.calls, [])
        self.assertEqual(json.loads(self.registry.read_text()), self.state)
        self.run_migration()
        self.run_migration()
        state = json.loads(self.registry.read_text())
        self.assertEqual(state["sessions"], {r: self.state["sessions"][r] for r in team.ROLES})
        self.assertEqual(state["history"], self.state["history"])
        self.assertCountEqual(self.calls, [("ReviewerID", True), ("ResearcherID", True)])
        state["history"].append({"outcome": "new"})
        self.registry.write_text(json.dumps(state))
        self.run_migration(rollback=True)
        restored = json.loads(self.registry.read_text())
        self.assertEqual(restored["sessions"], self.state["sessions"])
        self.assertEqual(restored["history"], state["history"])
        self.assertTrue(self.tabs["QA"]["settled"])
        self.assertFalse(self.tabs["Reviewer"]["settled"])
        self.assertFalse(self.tabs["Personal"]["settled"])

    def test_rejects_unsettled_work_and_unrecognized_bindings(self):
        for change in (dict(paused=True), dict(app="demo"), dict(maintenance="tool"),
                       dict(watch="runner"), dict(checking="check"), dict(pending="demo"),
                       dict(tasks={"job": {"status": "running"}}), dict(mail=[{"status": "queued"}]),
                       dict(sessions=dict(self.state["sessions"], Reviewer="ses_QA"))):
            with self.subTest(change=change), self.assertRaises(ValueError):
                self.registry.write_text(json.dumps(dict(self.state, **change)))
                self.run_migration()
        self.registry.write_text(json.dumps(self.state))
        for items in (self.active, self.requests, self.grants):
            items.append("ses_Reviewer")
            with self.assertRaises(ValueError):
                self.run_migration()
            items.clear()
        self.tabs["Researcher"]["terminals"][0]["status"] = "busy"
        with self.assertRaises(ValueError):
            self.run_migration()
        self.assertEqual(self.calls, [])
        self.assertEqual(json.loads(self.registry.read_text()), self.state)

    def test_failed_desktop_update_preserves_registry_and_can_retry(self):
        original = self.toggle
        def interrupted(tab, settled):
            if self.calls:
                raise OSError("lost Desktop")
            original(tab, settled)
        with patch.object(self, "toggle", interrupted), self.assertRaises(OSError):
            self.run_migration()
        self.assertEqual(json.loads(self.registry.read_text()), self.state)
        self.run_migration()
        self.run_migration(rollback=True)
        self.assertFalse(self.tabs["Reviewer"]["settled"])
        self.assertFalse(self.tabs["Researcher"]["settled"])

    def test_interrupted_backup_does_not_block_migration_or_rollback(self):
        backup = self.registry.with_name("team.v1.json")
        def interrupted(data, stream, **kwargs):
            stream.write('{"registry":')
            raise OSError("no space")
        with patch.object(bootstrap.json, "dump", interrupted), self.assertRaises(OSError):
            self.run_migration()
        self.assertEqual(self.calls, [])
        self.assertFalse(backup.exists())
        self.run_migration()
        self.assertEqual(backup.stat().st_mode & 0o777, 0o600)
        self.run_migration(rollback=True)
        self.assertEqual(json.loads(self.registry.read_text()), self.state)
