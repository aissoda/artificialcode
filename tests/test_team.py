import argparse
from fnmatch import fnmatchcase
import json
import os
import subprocess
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
                         ["Architect", "Developer", "Debugger"])
        self.assertEqual([v["model"].split("#")[1] for v in self.team.ROLES.values()],
                         ["high", "medium", "high"])
        self.assertEqual(self.team.ROLES["Debugger"]["model"], "openai/gpt-6.3-astra#high")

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
                self.assertEqual(saved[sessions["Debugger"]]["model"],
                                 dict(providerID="openai", id="gpt-6.3-astra", variant="high"))
                saved[sessions["Developer"]]["model"]["variant"] = "high"
                self.assertEqual(t.provision(), sessions)
                self.assertEqual(sum(c.args[0] == "post" for c in api.call_args_list), 3)
                self.assertTrue(all(s["location"]["directory"] == directory and
                                    s["permissions"] == [] for s in saved.values()))
                self.assertEqual(saved[sessions["Developer"]]["model"]["variant"], "high")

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
        for role in ("Developer", "Debugger", "Researcher"):
            with self.assertRaises(ValueError):
                self.team.gate(self.state, role)

    def test_idle_is_not_success(self):
        task = dict(role="Developer", status="running", message="msg_1")
        self.state["tasks"]["D1"] = task
        with patch.object(self.team, "api", return_value={"data": []}):
            self.team.refresh(self.state, {})
        self.assertIn("Developer", self.team.running(self.state))

    def test_reconcile_original_turn_after_followup(self):
        task = dict(role="Developer", status="unconfirmed", message="msg_original")
        self.state["tasks"]["M1-D0"] = task
        messages = [
            dict(type="idle"),
            dict(type="assistant", finish="stop", content=[dict(type="text", text="Handoff")]),
            dict(type="user", id="msg_followup"),
            dict(type="idle"),
            dict(type="assistant", finish="stop", content=[
                dict(type="text", text="DONE M1-D0\nAdded recovery tests")]),
            dict(type="assistant", finish="tool-calls", content=[]),
            dict(type="user", id="msg_original")]
        with patch.object(self.team, "api", return_value={"data": messages}):
            self.team.refresh(self.state, {})
        self.assertEqual(task["status"], "done")
        self.assertIn("recovery tests", task["report"])

    def test_followup_cannot_supply_missing_or_blocked_result(self):
        task = dict(role="Developer", message="msg_original")
        self.state["tasks"]["D1"] = task
        followup = [dict(type="assistant", finish="stop", content=[
            dict(type="text", text="DONE D1\nUnrelated reply")]), dict(type="user", id="msg_new")]
        blocked = dict(type="assistant", finish="stop", content=[
            dict(type="text", text="BLOCKED D1\nMissing dependency")])
        for original, expected in [([], "unconfirmed"), ([blocked], "blocked")]:
            task["status"] = "running"
            history = followup + original + [dict(type="user", id="msg_original")] + followup
            with patch.object(self.team, "api", return_value={"data": history}):
                self.team.refresh(self.state, {})
            self.assertEqual(task["status"], expected)

    def test_long_turn_crosses_message_page(self):
        task = dict(role="Developer", status="running", message="msg_original")
        self.state["tasks"]["D1"] = task
        pages = [
            dict(data=[dict(type="assistant", finish="stop", content=[
                dict(type="text", text="DONE D1\nImplemented")])], cursor={"next": "x+/="}),
            dict(data=[dict(type="user", id="msg_original")])]
        with patch.object(self.team, "binary", return_value="opencode"), \
                patch.object(subprocess, "run", side_effect=[
                    subprocess.CompletedProcess([], 0, json.dumps(p)) for p in pages]) as calls:
            self.team.refresh(self.state, {})
        self.assertEqual(task["status"], "done")
        url = calls.call_args.args[0][-1]
        self.assertIn("cursor=x%2B%2F%3D", url)
        self.assertNotIn("order=", url)

    def wait_with(self, outcomes, *, active=True, permission=False, paused=False):
        t = self.team
        self.state.update(paused=paused, tasks={"D1": dict(
            role="Developer", message="msg_original", status="running")})
        def request(method, path, **kwargs):
            self.assertEqual(method, "get")
            if path == "session/active":
                return ["ses_Developer"] if active else []
            if path == "session/ses_Developer/permission":
                return [{"id": "req"}] if permission else []
            self.assertIn("session/ses_Developer/message?", path)
            return {"data": [
                dict(type="assistant", finish="stop", content=[
                    dict(type="text", text="DONE D1\nAdded tests")]),
                dict(type="user", id="msg_original")]}

        def command(args, **kwargs):
            self.assertEqual(args[-1], "/api/experimental/session/ses_Developer/wait")
            outcome = outcomes.pop(0)
            if outcome == "confirmed":
                self.state["tasks"]["D1"].update(status="done", report="DONE D1\nAdded tests")
                t.save(self.state)
                raise subprocess.TimeoutExpired(args, 600)
            if outcome == "expired":
                raise subprocess.TimeoutExpired(args, 600)
            result = subprocess.CompletedProcess(args, int(bool(outcome)), "", outcome)
            if kwargs.get("check"):
                result.check_returncode()
            return result

        with tempfile.TemporaryDirectory(dir=ROOT) as folder, \
                patch.object(t, "STATE", Path(folder)/"team.json"), \
                patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Architect"), \
                patch.object(t, "binary", return_value="opencode"), \
                patch.object(t, "api", request), patch.object(subprocess, "run", command):
            t.save(self.state)
            t.wait()
            self.assertFalse(outcomes)
            return json.loads(t.STATE.read_text())["tasks"]["D1"]

    def test_timeout_retries_only_wait_for_active_worker(self):
        result = self.wait_with(["[cause]: TimeoutError: The operation timed out.", "expired", ""])
        self.assertEqual(result["message"], "msg_original")
        self.assertEqual(result["status"], "running")

    def test_timeout_reconciles_idle_result_without_retry(self):
        self.assertEqual(self.wait_with(["expired"], active=False)["status"], "done")

    def test_concurrent_confirmation_stops_wait_for_unrelated_activity(self):
        self.assertEqual(self.wait_with(["confirmed"], permission=True)["status"], "done")

    def test_pause_and_permission_stop_timeout_retry(self):
        self.wait_with(["expired"], paused=True)
        with self.assertRaisesRegex(ValueError, "permission"):
            self.wait_with(["expired"], permission=True)

    def test_wait_limit_and_non_timeout_errors(self):
        with self.assertRaisesRegex(ValueError, "still active"):
            self.wait_with(["expired"] * 3)
        with self.assertRaises(subprocess.CalledProcessError):
            self.wait_with(["Unauthorized"])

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
        task = dict(role="Debugger", status="running", message="msg_1")
        self.state["tasks"]["Q1"] = task
        messages = [{"type": "assistant", "finish": "stop",
                     "content": [{"type": "text", "text": "DONE Q1\nChecks passed"}]},
                    {"type": "user", "id": "msg_1"}]
        with patch.object(self.team, "api", return_value={"data": messages}):
            self.team.refresh(self.state, {})
        self.assertEqual(task["status"], "done")
        self.assertIn("Checks passed", task["report"])
        task["status"] = "running"
        messages[0]["content"][0]["text"] = "DONE Q1"
        with patch.object(self.team, "api", return_value={"data": messages}):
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
                     "applications/design-studio/agent/guardrails.md", "output/design-studio/v001/app.js",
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
            sessions = {r: dict(id=sid, permissions=[]) for r, sid in self.state["sessions"].items()}
            def update(method, path, body):
                if method == "patch":
                    sessions[path.split("_")[-1]].update(body)
            with patch.object(t, "ROOT", root), patch.object(t, "STATE", statefile), \
                    patch.object(t, "validate", side_effect=lambda state, role: sessions[role]), \
                    patch.object(t, "api", side_effect=update) as api:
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
