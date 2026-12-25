import argparse
from fnmatch import fnmatchcase
import tempfile
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".herdr"))


class Team(unittest.TestCase):
    def setUp(self):
        import orchestrator as team
        self.team = team
        self.state = {"sessions": {role: "ses_" + role for role in team.ROLES},
                      "tasks": {}, "paused": False}

    def test_roles(self):
        self.assertEqual(list(self.team.ROLES),
                         ["Architect", "Developer", "Researcher", "Reviewer", "QA"])
        self.assertEqual([v["model"].split("#")[1] for v in self.team.ROLES.values()],
                         ["high", "medium", "low", "high", "medium"])

    def test_history_excludes_private_data(self):
        import history
        messages = [
            {"type":"assistant", "finish":"stop", "content":[
                {"type":"tool", "output":"SECRET"}, {"type":"reasoning", "text":"SECRET"},
                {"type":"text", "text":"Ready"}]},
            {"type":"user", "text":"Design this", "files":["SECRET"]},
            {"type":"synthetic", "text":"SECRET"}]
        self.assertEqual(history.transcript(messages), "### User\n\nDesign this\n\n### Assistant\n\nReady\n")
        messages[1]["text"] = "token=abc"
        with self.assertRaises(ValueError):
            history.transcript(messages)

    def test_relocated_provision(self):
        t = self.team
        with tempfile.TemporaryDirectory(dir=ROOT) as directory:
            root = Path(directory)
            saved = {}
            def request(method, path, body=None):
                if method == "post":
                    sid = "ses_" + body["agent"]
                    saved[sid] = dict(body, id=sid)
                    return saved[sid]
                return saved[path.split("/")[-1]]
            with patch.object(t, "ROOT", root), patch.object(t, "STATE", root / ".workspace/sessions/team.json"), \
                    patch.object(t, "api", side_effect=request) as api, patch("builtins.print"):
                sessions = t.provision()
                saved[sessions["QA"]]["model"]["variant"] = "high"
                self.assertEqual(t.provision(), sessions)
                self.assertEqual(sum(c.args[0] == "post" for c in api.call_args_list), 5)
                self.assertTrue(all(s["location"]["directory"] == directory and
                                    s["permissions"] == [] for s in saved.values()))
                self.assertEqual(saved[sessions["QA"]]["model"]["variant"], "high")

    def test_approval_scope(self):
        for name in ("../other", "ab/*", "APP", "", "."):
            with self.assertRaises(ValueError):
                self.team.scope(name)
        self.assertEqual(self.team.scope("my-app"), ROOT / "applications/my-app")

    def test_gates(self):
        with self.assertRaises(ValueError):
            self.team.gate(self.state, "Developer")
        self.state.update(app="demo", paused=True)
        with self.assertRaises(ValueError):
            self.team.gate(self.state, "Developer")
        self.state["paused"] = False
        self.team.gate(self.state, "Developer")
        self.state["tasks"]["A"] = dict(role="Developer", status="running")
        for role in ("Developer", "QA", "Reviewer"):
            with self.assertRaises(ValueError):
                self.team.gate(self.state, role)
        self.team.gate(self.state, "Researcher")

    def test_idle_is_not_success(self):
        task = dict(role="Developer", status="running", message="msg_1")
        self.state["tasks"]["D1"] = task
        with patch.object(self.team, "api", return_value=[]):
            self.team.refresh(self.state, {})
        self.assertIn("Developer", self.team.running(self.state))

    def test_existing_tab_requires_registry(self):
        with tempfile.TemporaryDirectory(dir=ROOT) as folder, \
                patch.object(self.team, "STATE", Path(folder)/"team.json"), \
                patch.object(self.team, "api", side_effect=AssertionError):
            with self.assertRaises(ValueError):
                self.team.provision({"Architect"})

    def test_lost_approval_response(self):
        import json
        t = self.team
        with tempfile.TemporaryDirectory(dir=ROOT) as folder, \
                patch.object(t, "STATE", Path(folder)/"team.json"), \
                patch.object(t, "validate", return_value={"id":"ses_Developer"}), \
                patch.object(t, "api", side_effect=TimeoutError):
            with self.assertRaises(TimeoutError):
                t.approve(self.state, argparse.Namespace(app="waktu", runner="waktu"), {})
            restored = json.loads(t.STATE.read_text())
            self.assertEqual(restored["pending"], "waktu")
            with self.assertRaises(ValueError):
                t.gate(restored, "Researcher")

    def test_active_developer_blocks_checks(self):
        self.state.update(app="demo", runner="python")
        with self.assertRaises(ValueError):
            self.team.check(self.state, {"ses_Developer"})

    def test_evidence(self):
        task = dict(role="QA", status="running", message="msg_1")
        self.state["tasks"]["Q1"] = task
        messages = [{"type": "assistant", "finish": "stop",
                     "content": [{"type": "text", "text": "DONE Q1\nChecks passed"}]},
                    {"type": "user", "id": "msg_1"}]
        with patch.object(self.team, "api", return_value=messages):
            self.team.refresh(self.state, {})
        self.assertEqual(task["status"], "done")
        self.assertIn("Checks passed", task["report"])
        task["status"] = "running"
        messages[0]["content"][0]["text"] = "DONE Q1"
        with patch.object(self.team, "api", return_value=messages):
            self.team.refresh(self.state, {})
        self.assertEqual(task["status"], "blocked")

    def test_scoped_permissions(self):
        rules = self.team.grants("design-studio", "Developer")

        # OpenCode checks internal edits relative to the session directory.
        def effect(path):
            return next((r["effect"] for r in reversed(rules)
                         if r["action"] == "edit" and fnmatchcase(path, r["resource"])), "deny")

        self.assertEqual(effect("applications/design-studio/app/tests/model.test.js"), "allow")
        for path in ("applications/design-studio-copy/app/tests/model.test.js",
                     "applications/waktu/app/README.md", ".herdr/orchestrator.py",
                     "applications/design-studio/app/.env.local",
                     "applications/design-studio/app/signing.jks",
                     "applications/design-studio/.opencode/agents/lead.md",
                     "applications/design-studio/opencode.jsonc"):
            with self.subTest(path=path):
                self.assertEqual(effect(path), "deny")
        self.assertFalse(any(r["action"] == "edit" for r in self.team.grants("demo", "QA")))

    @patch("builtins.print")
    def test_approve_dispatch_verify_revoke(self, _print):
        t = self.team
        with tempfile.TemporaryDirectory(dir=ROOT) as folder:
            root = Path(folder)
            app = root / "applications/demo/app"
            (app / "tests").mkdir(parents=True)
            statefile = root / "team.json"
            args = argparse.Namespace(app="demo", runner="python", role="Developer",
                                      key="D1", brief="Add a test")
            with patch.object(t, "ROOT", root), patch.object(t, "STATE", statefile), \
                    patch.object(t, "validate", return_value={
                        "id":"ses_Developer", "permissions": t.grants("demo", "Developer")}), \
                    patch.object(t, "api") as api:
                t.approve(self.state, args, {})
                self.assertEqual(self.state["app"], "demo")
                self.assertTrue(api.call_args.args[-1]["permissions"])
                self.assertNotEqual(t.check(self.state), 0)
                t.dispatch(self.state, args, {})
                self.assertNotIn("verification", self.state)
                self.assertEqual(api.call_args.args[1], "session/ses_Developer/prompt")
                self.assertNotIn("model", api.call_args.args[-1])
                self.state["tasks"]["D1"]["status"] = "done"
                with self.assertRaises(ValueError):
                    t.dispatch(self.state, args, {})
                (app / "tests/test_ok.py").write_text(
                    "import unittest\nclass Test(unittest.TestCase):\n"
                    "    def test_ok(self): self.assertTrue(True)\n")
                self.assertEqual(t.check(self.state), 0)
                t.close(self.state, {})
                self.assertEqual(api.call_args.args[-1], {"permissions":[]})
                self.assertNotIn("app", self.state)

    def test_no_stale_results_after_close(self):
        t = self.team
        self.state.update(app="demo", runner="python", verification={"exit":0})
        self.state["tasks"]["Q1"] = dict(status="done", role="QA")
        with patch.object(t, "validate", return_value={"id":"ses_Developer"}), \
                patch.object(t, "api"), patch.object(t, "save"):
            t.close(self.state, {})
        self.assertNotIn("verification", self.state)
        self.assertEqual(self.state["tasks"], {})
