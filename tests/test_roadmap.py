import io
import json
import os
import shutil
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
        self.debug_permissions = []
        self.transfers = []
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

    def api(self, method, path, body=None, *, page=False):
        if path == "session/active":
            return [self.sessions[r] for r in self.pending]
        sid = path.split("/")[1]
        role = sid[4:]
        if method == "patch":
            if role == "Debugger":
                self.debug_permissions = body["permissions"]
            else:
                self.permissions = body["permissions"]
            self.transfers.append((role, bool(body["permissions"])))
            self.assertFalse(self.permissions and self.debug_permissions)
        elif method == "post":
            self.assertNotIn("model", body)
            self.jobs.append((role, body["text"]))
            self.assertLessEqual(len(self.pending), 2)
            if role == self.lost:
                raise TimeoutError
        elif "/message?" in path:
            return {"data": self.messages.get(role, [])}
        else:
            return dict(id=sid, location=dict(directory=str(team.ROOT)),
                        agent=team.ROLES[role]["agent"],
                        permissions={"Debugger": self.debug_permissions,
                                     "Developer": self.permissions}.get(role, []))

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
            if role in ("Developer", "Debugger"):
                if role == "Debugger":
                    self.assertTrue(self.debug_permissions)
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
                dict(type="assistant", finish="stop", agent=team.ROLES[role]["agent"],
                     content=[dict(type="text", text=text)]),
                dict(type="user", id=task["message"])]
            if key == self.pause_after:
                team.save(dict(self.state, paused=True))

    def approve(self, *milestones):
        self.cli("approve", "demo", "python", *milestones)
        self.assertTrue(self.permissions)

    def test_manual_inspection_gate(self):
        state = dict(self.state, app="demo", runner="python")
        (self.tests / "test_example.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n    def test_ok(self): pass\n")
        with patch("builtins.print"):
            self.assertEqual(team.check(state), 0)
        passed = state["verification"]
        for role in ("QA", "Reviewer"):
            for check in ({}, {"exit": 1}, {"exit": 0}):
                state["verification"] = check
                with self.assertRaises(ValueError):
                    team.gate(state, role)
            state["verification"] = passed
            team.gate(state, role)
        (self.tests.parent / "totals.py").write_text("total = 0")
        for role in ("QA", "Reviewer"):
            with self.assertRaises(ValueError):
                team.gate(state, role)

    def test_debugger_takes_disagreement_and_preserves_reason(self):
        self.approve("Add totals", "Export CSV", "--recover")
        self.replies["M1-Q0"] = "BLOCKED M1-Q0\nFIX: " + "covered " * 36 + "negative totals lost"
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], [
            "Developer", "QA", "Reviewer", "Debugger", "QA", "Reviewer", "Developer", "QA", "Reviewer"])
        self.assertIn("negative totals lost", self.jobs[3][1])
        self.assertIn("Add totals", self.jobs[3][1])
        self.assertIn(("Debugger", True), self.transfers)
        self.assertFalse(self.debug_permissions or self.permissions)
        self.assertEqual(self.state["last_recovery"]["app"], "demo")

    def test_second_failed_check_escalates_then_rechecks(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1"))
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Developer", "Debugger", "QA", "Reviewer"])

    def test_missing_evidence_is_not_a_repair(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-Q0"] = "BLOCKED M1-Q0\nEVIDENCE: Browser result missing"
        with self.assertRaisesRegex(ValueError, "Browser result missing"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 3)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_debugger_no_progress_stops(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1", "M1-X1", "M1-X2"))
        with self.assertRaisesRegex(ValueError, "progress"):
            self.cli("run")
        self.assertEqual([r for r, _ in self.jobs].count("Debugger"), 2)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_debugger_cannot_be_dispatched_manually(self):
        self.approve()
        with self.assertRaises(ValueError):
            self.cli("send", "Debugger", "D1", "unscheduled edit")

    def test_pre_upgrade_pending_registry_can_only_close(self):
        self.sessions.pop("Debugger")
        self.permissions = team.grants("demo", "Developer")
        team.save(dict(self.state, sessions=self.sessions, pending="demo"))
        with self.assertRaisesRegex(ValueError, "bootstrap"):
            self.cli("resume")
        self.cli("close")
        self.assertFalse(self.permissions)
        self.assertNotIn("pending", self.state)

    def test_close_revokes_other_writer_despite_identity_drift(self):
        self.debug_permissions = team.grants("demo", "Debugger")
        team.save(dict(self.state, app="demo", runner="python", writer="Debugger"))
        def changed(method, path, *args, **kwargs):
            info = self.api(method, path, *args, **kwargs)
            if path == "session/ses_Developer":
                info["agent"] = "build"
            return info
        with patch.object(team, "api", changed), self.assertRaisesRegex(ValueError, "Developer"):
            self.cli("close")
        self.assertFalse(self.debug_permissions)
        self.assertTrue(self.state["pending"])
        self.cli("close")
        self.assertNotIn("pending", self.state)

    def test_close_checks_actual_revocation(self):
        self.approve("Add totals")
        def ignored(method, path, *args, **kwargs):
            if method != "patch":
                return self.api(method, path, *args, **kwargs)
        with patch.object(team, "api", ignored), self.assertRaisesRegex(ValueError, "Developer"):
            self.cli("close")
        self.assertTrue(self.state["pending"])

    def test_approval_refuses_stale_grants_even_without_recovery(self):
        for rules in (self.debug_permissions, self.permissions):
            rules.extend(team.grants("demo", "Developer"))
            for args in ((), ("Add totals",)):
                with self.assertRaisesRegex(ValueError, "permission mismatch"):
                    self.approve(*args)
            rules.clear()
        self.assertFalse(self.transfers)

    def test_recheck_inspector_identity_and_grants_before_advancing(self):
        for change in (dict(agent="build"), dict(permissions=[{"effect":"allow"}])):
            self.approve("Add totals")
            self.pause_after = "M1-V0"
            self.cli("run")
            self.cli("resume")
            def changed(method, path, *args, **kwargs):
                info = self.api(method, path, *args, **kwargs)
                if path == "session/ses_QA":
                    info.update(change)
                return info
            with patch.object(team, "api", changed), self.assertRaisesRegex(ValueError, "QA"):
                self.cli("run")
            self.assertFalse(self.permissions)

    def test_switched_agent_reply_cannot_pass_after_switching_back(self):
        self.approve("Add totals")
        def finish():
            self.finish()
            if "Reviewer" in self.messages:
                self.messages["Reviewer"][0]["agent"] = "build"
        with patch.object(team, "wait", finish), self.assertRaisesRegex(ValueError, "M1-V0"):
            self.cli("run")
        self.assertFalse(self.permissions)

    def test_grant_drift_during_manual_scope_blocks_developer(self):
        self.approve()
        self.debug_permissions.append(dict(action="edit", resource="*", effect="allow"))
        with self.assertRaisesRegex(ValueError, "Debugger"):
            self.cli("send", "Developer", "D1", "Add totals")
        self.assertFalse(self.jobs)

    def test_safe_diagnosis_resumes_without_duplicate_implementation(self):
        self.approve("Add totals", "--recover")
        self.pause_after = "M1-D0"
        self.cli("run")
        state = self.state
        state["tasks"]["T-M1-D0"] = dict(role="Debugger", status="done", stopped=True,
                                          report="DONE T-M1-D0\nPASS: wait expired, reply confirmed")
        team.save(state)
        self.cli("resume")
        self.assertIn("M1 passed", self.cli("run"))
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "QA", "Reviewer"])

    def test_failed_or_ambiguous_timeout_diagnosis_stops_before_checks(self):
        for report in ("BLOCKED T-M1-D0\nunsafe", "DONE T-M1-D0\nSTOP: data loss",
                       "DONE T-M1-D0\nuncertain"):
            self.approve("Add totals", "--recover")
            self.pause_after = "M1-D0"
            self.cli("run")
            state = self.state
            state["tasks"]["T-M1-D0"] = dict(role="Debugger", status="blocked" if
                report.startswith("BLOCKED") else "done", report=report, stopped=True)
            team.save(state)
            self.cli("resume")
            with patch.object(team, "check", side_effect=AssertionError("unsafe host check")), \
                    self.assertRaisesRegex(ValueError, "T-M1-D0"):
                self.cli("run")
            self.assertFalse(self.permissions)

    def test_paraphrased_defects_with_handoff_only_edits_stop(self):
        self.approve("Add totals", "--recover")
        for i, defect in enumerate(("wrong sum", "addition is wrong", "incorrect amount")):
            self.replies[f"M1-Q{i}"] = f"BLOCKED M1-Q{i}\nFIX: {defect}"
        def finish():
            writing = "Debugger" in self.pending
            self.finish()
            if writing:
                (self.tests.parent / "handoff.md").write_text(str(len(self.jobs)))
        with patch.object(team, "wait", finish), self.assertRaisesRegex(ValueError, "progress"):
            self.cli("run")
        self.assertEqual([r for r, _ in self.jobs].count("Debugger"), 2)

    def test_browser_evidence_goes_to_both_readers(self):
        self.approve("Add totals", "--recover", "--browser", "tests/recovery.html")
        with patch("browser_check.run", return_value="PASS: CSP blocked") as browser:
            self.cli("run")
        browser.assert_called_once()
        for _, text in self.jobs[1:]:
            self.assertIn("PASS: CSP blocked", text)

    def test_interrupted_transfer_forces_close(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-Q0"] = "BLOCKED M1-Q0\nFIX: wrong total"
        def lost(method, path, *args, **kwargs):
            result = self.api(method, path, *args, **kwargs)
            if method == "patch" and path.endswith("ses_Debugger"):
                raise TimeoutError
            return result
        with patch.object(team, "api", lost), self.assertRaises(TimeoutError):
            self.cli("run")
        self.assertTrue(self.state["pending"])
        self.assertTrue(self.debug_permissions)
        with self.assertRaises(ValueError):
            self.cli("run")
        self.cli("close")
        self.assertFalse(self.debug_permissions or self.permissions)

    def test_debugger_recovers_only_missing_approved_developer_access(self):
        import rescue
        self.approve("Add totals", "--recover")
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Developer"), self.assertRaises(ValueError):
            rescue.control("pause")
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Debugger"):
            self.permissions.clear()
            rescue.control("recover")
            self.assertEqual(self.permissions, team.grants("demo", "Developer"))
            rescue.control("pause")
            self.assertTrue(self.state["paused"])
            with self.assertRaises(ValueError):
                rescue.control("recover")
            self.assertTrue(self.state["paused"])
            with self.assertRaises(ValueError):
                rescue.control("tools", ".herdr/bootstrap.py")
        self.cli("resume")
        self.cli("run")
        with self.assertRaises(ValueError):
            rescue.control("recover")
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_maintenance_requires_verify_and_blocks_approval(self):
        import rescue
        with patch.dict(os.environ, {}, clear=True):
            for target in (".herdr/orchestrator.py", ".herdr/rescue.py", ".opencode/opencode.jsonc",
                           "applications/demo/app/test.py", "*"):
                with self.assertRaises(ValueError):
                    rescue.control("tools", target)
            rescue.control("tools", "scripts/doctor.py")
            self.assertEqual(self.debug_permissions, [
                dict(action="edit", resource="scripts/doctor.py", effect="allow")])
            with self.assertRaises(ValueError):
                self.approve("Add totals")
            self.cli("close")
            self.assertFalse(self.debug_permissions)

    def test_persistent_timeout_requests_one_read_only_diagnosis(self):
        self.approve("Add totals", "--recover")
        self.lost = "Developer"
        with self.assertRaises(TimeoutError):
            self.cli("run")
        state = self.state
        team.timeout_diagnosis(state, "M1-D0", ["ses_Developer"])
        team.timeout_diagnosis(state, "M1-D0", ["ses_Developer"])
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
        self.assertFalse(self.debug_permissions)
        self.assertIn("read-only", self.jobs[-1][1])

    def test_no_recovery_on_stop_or_unknown_permissions(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-Q0"] = "BLOCKED M1-Q0\nSTOP: unresolved security risk"
        with self.assertRaisesRegex(ValueError, "security"):
            self.cli("run")
        self.assertNotIn(("Debugger", True), self.transfers)
        self.approve("Add totals", "--recover")
        self.debug_permissions.append(dict(action="edit", resource="*", effect="allow"))
        with self.assertRaisesRegex(ValueError, "mismatch"):
            self.cli("run")
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_recovery_stops_for_same_failure_despite_handoff_edits(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1", "M1-X1", "M1-X2"))
        def finish():
            self.finish()
            (self.tests.parent / "handoff.md").write_text(str(len(self.jobs)))
        with patch.object(team, "wait", finish), self.assertRaisesRegex(ValueError, "progress"):
            self.cli("run")
        self.assertEqual([r for r, _ in self.jobs].count("Debugger"), 2)

    def test_browser_contract_is_in_implementation_brief(self):
        self.approve("Add totals", "--recover", "--browser", "tests/recovery.html")
        self.pause_after = "M1-D0"
        self.cli("run")
        self.assertIn("tests/recovery.html", self.jobs[0][1])
        self.assertIn("#output", self.jobs[0][1])

    def test_browser_failure_and_missing_check_are_distinct(self):
        import browser_check
        self.approve("Add totals", "--recover", "--browser", "tests/recovery.html")
        with patch("browser_check.run", side_effect=[
                browser_check.BrowserFailure("FAIL: wrong label", defect=True),
                browser_check.BrowserFailure("Chrome missing")]), \
                self.assertRaisesRegex(ValueError, "Chrome missing"):
            self.cli("run")
        self.assertIn("wrong label", self.jobs[1][1])
        self.assertEqual(len(self.jobs), 2)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_debugger_budget_cannot_restart_after_pause(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1", "M1-X1"))
        self.pause_after = "M1-X1"
        self.cli("run")
        self.assertTrue(self.debug_permissions)
        self.cli("resume")
        with patch.object(team.time, "time", return_value=self.state["roadmap"]["deadline"] + 1), \
                self.assertRaisesRegex(ValueError, "budget"):
            self.cli("run")
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_old_diagnostic_id_does_not_block_new_assignment(self):
        team.save(dict(self.state, tasks={"T-M1-D0": dict(role="Researcher", status="done")}))
        with self.assertRaises(ValueError):
            self.approve("Add totals", "--recover")

    def test_changed_source_before_review_closes_roadmap(self):
        self.approve("Add totals")
        self.pause_after = "M1-D0"
        self.cli("run")
        self.cli("resume")
        self.assertEqual(team.check(self.state), 0)
        (self.tests / "test_total.py").write_text("raise AssertionError")
        with self.assertRaisesRegex(ValueError, "changed"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.permissions)

    def test_changed_source_after_review_cannot_advance(self):
        self.approve("Add totals", "Export CSV")
        source = self.tests.parent / "totals.py"
        source.write_text("total = 1")
        self.pause_after = "M1-V0"
        self.cli("run")
        source.write_text("total = 0")
        self.cli("resume")
        with self.assertRaisesRegex(ValueError, "changed"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 3)
        self.assertFalse(self.permissions)

    def test_change_between_dispatches_drains_first_reader_before_close(self):
        self.approve("Add totals")

        def change_after_qa(method, path, body=None, **kwargs):
            result = self.api(method, path, body, **kwargs)
            if method == "post" and path == "session/ses_QA/prompt":
                (self.tests.parent / "totals.py").write_text("total = 0")
            return result

        with patch.object(team, "api", change_after_qa), self.assertRaisesRegex(ValueError, "changed"):
            self.cli("run")
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "QA"])
        self.assertFalse(self.pending)
        self.assertFalse(self.permissions)

    def test_changes_during_tests_invalidate_verification(self):
        state = dict(self.state, app="demo", runner="python", roadmap={})
        (self.tests / "test_change.py").write_text(
            "from pathlib import Path\nimport unittest\nclass Tests(unittest.TestCase):\n"
            "    def test_ok(self): Path('totals.py').write_text('total = 1')\n")
        with self.assertRaisesRegex(ValueError, "changed"):
            team.check(state)
        self.assertNotIn("verification", self.state)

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

    def test_verify_existing_work_before_development_then_continue(self):
        (self.tests / "test_existing.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n    def test_ok(self): pass\n")
        self.approve("Existing totals", "Export CSV", "--verify-first")
        self.assertTrue(json.loads(self.cli("status"))["roadmap"]["verify_first"])
        self.assertIn("M1 passed (0 repairs)", self.cli("run"))
        self.assertEqual([r for r, _ in self.jobs], ["QA", "Reviewer", "Developer", "QA", "Reviewer"])
        for _, brief in self.jobs[:2]:
            self.assertIn("Ran 1 test", brief)
            self.assertIn("Existing totals", brief)
            self.assertNotIn("Developer:", brief)
        self.assertIn("Export CSV", self.jobs[2][1])
        self.assertFalse(self.permissions)

    def test_verify_existing_failure_sends_criteria_to_first_repair(self):
        (self.tests / "test_total.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n"
            "    def test_total(self): self.fail('rounding mismatch')\n")
        self.approve("Existing totals", "--verify-first")
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "QA", "Reviewer"])
        brief = self.jobs[0][1]
        self.assertIn("Task M1-D1", brief)
        self.assertIn("Existing totals", brief)
        self.assertIn("rounding mismatch", brief)
        self.assertNotIn("Repair M1-D0", brief)

    def test_verify_first_requires_existing_project_and_criteria(self):
        for args in [("demo", "python"), ("missing", "python", "Existing totals")]:
            with self.assertRaisesRegex(ValueError, "verify-first"):
                self.cli("approve", *args, "--verify-first")
            self.assertFalse(self.permissions)
            self.assertNotIn("app", self.state)

    def test_verify_first_checks_grant_before_host_tests(self):
        self.approve("Existing totals", "--verify-first")
        self.permissions.append(dict(action="edit", resource="*", effect="allow"))
        with patch.object(team, "check", side_effect=AssertionError("ran host tests")), \
                self.assertRaisesRegex(ValueError, "permission mismatch"):
            self.cli("run")
        self.assertFalse(self.jobs)
        self.assertFalse(self.permissions)

    @patch("builtins.print")
    def test_python_needs_an_executed_pass(self, _print):
        state = dict(self.state, app="demo", runner="python")
        suite = self.tests / "test_skip.py"
        skipped = ("import unittest\nclass Tests(unittest.TestCase):\n"
                   "    @unittest.skip('pending')\n    def test_pending(self): pass\n")
        suite.write_text(skipped)
        self.assertNotEqual(team.check(state), 0)
        self.assertIn("No passing tests", state["verification"]["detail"])
        suite.write_text(skipped + "    def test_ok(self): pass\n")
        self.assertEqual(team.check(state), 0)

    @unittest.skipUnless(shutil.which("node"), "Node is optional")
    @patch("builtins.print")
    def test_node_needs_an_executed_pass(self, _print):
        state = dict(self.state, app="demo", runner="node")
        suite = self.tests / "skip.test.cjs"
        skipped = "const test = require('node:test'); test.skip('pending', () => {});\n"
        suite.write_text(skipped)
        self.assertNotEqual(team.check(state), 0)
        self.assertIn("No passing tests", state["verification"]["detail"])
        suite.write_text(skipped + "test('ok', () => {});\n")
        self.assertEqual(team.check(state), 0)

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

    def test_inline_verdict_conflict_stops(self):
        self.approve("Add totals")
        self.replies["M1-Q0"] = "DONE M1-Q0\nPASS: totals work; STOP: data loss"
        with self.assertRaisesRegex(ValueError, "M1-Q0"):
            self.cli("run")
        self.assertFalse(self.permissions)

    def test_truncation_cannot_hide_a_blocker(self):
        self.approve("Add totals")
        self.replies["M1-V0"] = "DONE M1-V0\nPASS: " + "x" * 1200 + "\nSTOP: data loss"
        with self.assertRaisesRegex(ValueError, "M1-V0"):
            self.cli("run")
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

    def test_missing_grant_stops_initial_assignment(self):
        self.approve("Add totals")
        self.permissions.clear()
        with self.assertRaisesRegex(ValueError, "permission mismatch"):
            self.cli("run")
        self.assertFalse(self.jobs)
        self.assertNotIn("app", self.state)

    def test_wider_grant_blocks_repair_and_revokes(self):
        self.approve("Add totals")
        self.failures.add("M1-D0")
        self.pause_after = "M1-D0"
        self.cli("run")
        self.permissions.append(dict(action="edit", resource="*", effect="allow"))
        self.cli("resume")
        with self.assertRaisesRegex(ValueError, "permission mismatch"):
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
        with patch.object(team, "api", side_effect=lambda m, p, b=None, **kw:
                          [] if p == "session/active" else self.api(m, p, b, **kw)):
            with self.assertRaisesRegex(ValueError, "nconfirmed"):
                self.cli("run")
        self.assertEqual(len(self.jobs), 3)

    def test_reject_blank_milestone_before_grant(self):
        with self.assertRaises(ValueError):
            self.approve("  ")
        self.assertFalse(self.permissions)
