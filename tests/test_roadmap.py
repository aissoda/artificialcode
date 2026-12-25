import io
import json
import os
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".herdr"))
import orchestrator as team


class Roadmap(unittest.TestCase):
    """Exercise the CLI with real local checks and simulated OpenCode sessions."""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(tmp.cleanup)
        root = Path(tmp.name)
        self.tests = root / "applications/demo/app/tests"
        self.tests.mkdir(parents=True)
        self.file = root / "team.json"
        self.sessions = {role: "ses_" + role for role in team.ROLES}
        for p in (patch.object(team, "ROOT", root), patch.object(team, "STATE", self.file),
                  patch.object(team, "api", self.api), patch.object(team, "wait", self.finish),
                  patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Architect")):
            p.start()
            self.addCleanup(p.stop)
        team.save(dict(sessions=self.sessions, tasks={}, paused=False))
        self.permissions = []
        self.jobs = []
        self.messages = {}
        self.replies = {}
        self.failures = set()
        self.pause_after = None
        self.lost = None

    @property
    def state(self):
        return json.loads(self.file.read_text())

    def cli(self, *args):
        with patch.object(sys, "argv", ["orchestrator.py", *args]), \
                patch("sys.stdout", new_callable=io.StringIO) as out:
            result = team.main()
            self.assertIn(result, (None, 0), out.getvalue())
            return out.getvalue()

    def api(self, method, path, body=None):
        if path == "session/active":
            return [self.sessions[r] for r in self.pending]
        sid = path.split("/")[1]
        role = sid[4:]
        if method == "patch":
            self.permissions = body["permissions"]
        elif method == "post":
            self.assertNotIn("model", body)
            self.jobs.append((role, body["text"]))
            self.assertLessEqual(len(self.pending), 2)
            if role == self.lost:
                raise TimeoutError
        elif "/message?" in path:
            return self.messages.get(role, [])
        else:
            return dict(id=sid, location=dict(directory=str(team.ROOT)),
                        agent=team.ROLES[role]["agent"], permissions=self.permissions)

    @property
    def pending(self):
        return [t["role"] for t in self.state["tasks"].values()
                if t["status"] == "running" and
                self.messages.get(t["role"], [{}])[-1].get("id") != t["message"]]

    def finish(self):
        self.assertTrue(self.pending)
        for key, task in self.state["tasks"].items():
            role = task["role"]
            if task["status"] != "running" or role not in self.pending:
                continue
            if role == "Developer":
                passed = key not in self.failures
                (self.tests / "test_total.py").write_text(
                    "import unittest\nclass Totals(unittest.TestCase):\n"
                    f"    def test_total(self): self.assertTrue({passed})\n")
                evidence = "Changed tests/test_total.py"
                if key.endswith("-D3"):
                    evidence = "Strategy: trace rounding at input. " + evidence
            else:
                evidence = "PASS: totals covered"
            text = self.replies.get(key, f"DONE {key}\n{evidence}")
            self.messages[role] = [
                dict(type="assistant", finish="stop", content=[dict(type="text", text=text)]),
                dict(type="user", id=task["message"])]
            if key == self.pause_after:
                team.save(dict(self.state, paused=True))

    def approve(self, *milestones):
        self.cli("approve", "demo", "python", *milestones)
        self.assertTrue(self.permissions)

    def test_manual_inspection_gate(self):
        state = dict(self.state, app="demo")
        for role in ("QA", "Reviewer"):
            for check in ({}, {"exit": 1}):
                state["verification"] = check
                with self.assertRaises(ValueError):
                    team.gate(state, role)
            state["verification"] = {"exit": 0}
            team.gate(state, role)

    def test_red_then_green_advances_and_revokes(self):
        self.approve("Add totals", "Export CSV")
        self.failures = {"M1-D0"}
        output = self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], [
            "Developer", "Developer", "QA", "Reviewer", "Developer", "QA", "Reviewer"])
        self.assertIn("test_total", self.jobs[1][1])
        for _, text in self.jobs[2:4]:
            self.assertIn("Ran 1 test", text)
            self.assertNotIn("Export CSV", text)
            self.assertNotIn("Traceback", text)
        self.assertIn("Export CSV", self.jobs[4][1])
        self.assertIn("M2", output)
        self.assertEqual(self.permissions, [])
        self.assertNotIn("roadmap", self.state)
        self.assertNotIn("verification", self.state)

    def test_repairs_share_a_bound_and_change_strategy(self):
        self.approve("Add totals")
        self.replies["M1-Q0"] = "BLOCKED M1-Q0\nFIX: rounding"
        self.replies["M1-V0"] = "BLOCKED M1-V0\nFIX: negative input"
        self.failures = {f"M1-D{i}" for i in range(1, 6)}
        with self.assertRaisesRegex(ValueError, "exhausted"):
            self.cli("run")
        repairs = [text for r, text in self.jobs if r == "Developer"][1:]
        self.assertEqual(len(repairs), 5)
        self.assertIn("rounding", repairs[0])
        self.assertIn("negative input", repairs[0])
        self.assertIn("Strategy:", repairs[2])
        self.assertTrue(all(len(text) < 1100 for text in repairs))
        self.assertEqual(len(self.jobs), 8)
        self.assertFalse(self.permissions)

    def test_strategy_evidence_required_after_two_repairs(self):
        self.approve("Add totals")
        self.failures = {"M1-D0", "M1-D1", "M1-D2"}
        self.replies["M1-D3"] = "DONE M1-D3\nSame fix again"
        with self.assertRaisesRegex(ValueError, "strategy"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 4)
        self.assertFalse(self.permissions)

    def test_conflicting_verdict_does_not_pass(self):
        self.approve("Add totals", "Export CSV")
        self.replies["M1-Q0"] = "DONE M1-Q0\nPASS: addition works\nSTOP: data loss"
        with self.assertRaisesRegex(ValueError, "M1-Q0"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 3)
        self.assertFalse(self.permissions)

    def test_old_research_id_cannot_stand_in_for_developer(self):
        old = dict(role="Researcher", status="done", report="DONE M1-D0\npublic docs")
        team.save(dict(self.state, tasks={"M1-D0": old}))
        with self.assertRaises(ValueError):
            self.approve("Add totals")
        self.assertFalse(self.permissions)

    def test_blocked_developer_stops_and_revokes(self):
        self.approve("Add totals")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nNeed dependency approval"
        with self.assertRaisesRegex(ValueError, "dependency"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.permissions)

    def test_run_permission_only_for_lead(self):
        config = json.loads((ROOT / ".opencode/opencode.jsonc").read_text())
        rule = dict(action="shell", resource="python3 .herdr/orchestrator.py run", effect="allow")
        self.assertEqual([name for name, agent in config["agents"].items()
                          if rule in agent.get("permissions", [])], ["lead"])

    def test_pause_resume_and_manual_bypass(self):
        self.approve("Add totals")
        self.pause_after = "M1-D0"
        self.cli("run")
        self.assertEqual(len(self.jobs), 1)
        self.assertTrue(self.permissions)
        self.cli("resume")
        for args in (("send", "Developer", "D8", "extra work"), ("check",)):
            with self.assertRaises(ValueError):
                self.cli(*args)
        self.cli("run")
        self.assertEqual(len(self.jobs), 3)

    def test_ambiguous_verdict_stops(self):
        self.approve("Add totals", "Export CSV")
        self.replies["M1-V0"] = "DONE M1-V0\nRelease blocker: data loss"
        with self.assertRaisesRegex(ValueError, "M1-V0"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 3)

    def test_lost_second_dispatch_never_duplicates(self):
        self.approve("Add totals")
        self.lost = "Reviewer"
        with self.assertRaises(TimeoutError):
            self.cli("run")
        self.messages["Reviewer"] = []
        with patch.object(team, "api", side_effect=lambda m, p, b=None:
                          [] if p == "session/active" else self.api(m, p, b)):
            with self.assertRaisesRegex(ValueError, "nconfirmed"):
                self.cli("run")
        self.assertEqual(len(self.jobs), 3)

    def test_reject_blank_milestone_before_grant(self):
        with self.assertRaises(ValueError):
            self.approve("  ")
        self.assertFalse(self.permissions)
