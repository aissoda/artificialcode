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
        self.debug_model = team.role_model("Debugger")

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
        if path.endswith("/permission"):
            return []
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
                        model=self.debug_model if role == "Debugger" else {},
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
            if "-V" in key:
                self.assertFalse(self.debug_permissions)
                evidence = "PASS: totals covered"
            elif role == "Debugger" and "-C" in key:
                self.assertFalse(self.debug_permissions)
                evidence = "FIX: prefer integer cents"
            elif self.state.get("runner") == "draft":
                evidence = "Draft ready"
            elif role in ("Developer", "Debugger"):
                if role == "Debugger":
                    self.assertTrue(self.debug_permissions)
                passed = key not in self.failures
                (self.tests / "test_total.py").write_text(
                    "import unittest\nclass Totals(unittest.TestCase):\n"
                    f"    def test_total(self): self.assertTrue({passed})\n")
                evidence = "Changed tests/test_total.py"
                if key.endswith(("-D2", "-D3")):
                    evidence = "Strategy: trace rounding at input. " + evidence
            else:
                evidence = "PASS: totals covered"
            if "-A" in key:
                evidence = "FIX: preserve the existing API"
            header = "BLOCKED" if "-A" in key or "-C" in key else "DONE"
            text = self.replies.get(key, f"{header} {key}\n{evidence}")
            self.messages[role] = [
                dict(type="assistant", finish="stop", agent=team.ROLES[role]["agent"],
                     model=self.debug_model if role == "Debugger" else {},
                     content=[dict(type="text", text=text)]),
                dict(type="user", id=task["message"])]
            if key == self.pause_after:
                team.save(dict(self.state, paused=True))

    def approve(self, *milestones):
        self.cli("approve", "demo", "python", *milestones)
        self.assertTrue(self.permissions)

    @unittest.skipUnless(shutil.which("node") and __import__("browser_check").chrome(), "Needs Chrome + Node")
    def test_human_approval_separates_draft_from_real_app_and_pins_every_check(self):
        import coordinator as c
        from test_design import make_draft
        draft = make_draft(team.ROOT)
        self.cli("draft", "demo", "P01 Start reveals Ready; P02 Results")
        self.assertEqual([r["resource"] for r in self.permissions if r["effect"] == "allow"],
                         [".workspace/drafts/demo/frontend/*", ".workspace/drafts/demo/design.json"])
        self.cli("run")
        self.assertIn("P01 Start", self.jobs[0][1])
        self.assertFalse(self.permissions or (self.tests.parent / "index.html").exists())
        self.assertFalse(c.report(self.state, "release-check")["candidate"])
        digest = self.state["preview"]["digest"]
        for flags in [(), ("--design", "other")]:
            with self.assertRaises(ValueError):
                self.cli("approve", "demo", "python", *flags)
            self.assertFalse(self.permissions)
        self.cli("approve", "demo", "python", "--design", digest, "--recover")
        self.assertEqual((self.tests.parent / "index.html").read_bytes(),
                         (draft / "frontend/index.html").read_bytes())
        self.assertEqual(len(self.state["roadmap"]["items"]), 2)
        self.cli("run")
        self.assertIn("P01", self.jobs[2][1])
        self.assertNotIn("P02", self.jobs[2][1])
        self.assertIn("output/demo/v001", self.jobs[2][1])
        self.assertIn("P02", self.jobs[-1][1])
        record = self.state["history"][-1]
        self.assertTrue(c.report(self.state, "release-check")["candidate"])
        self.assertEqual(len(json.loads((team.ROOT / record["verification"]["evidence"]).read_text())
                             ["design"]["pages"]), 6)
        (team.ROOT / "output/demo/v001/frontend/index.html").write_text("changed")
        self.assertFalse(c.report(self.state, "release-check")["candidate"])

    @unittest.skipUnless(shutil.which("node") and __import__("browser_check").chrome(), "Needs Chrome + Node")
    def test_failed_pin_write_rolls_back_approved_frontend_before_grants(self):
        from test_design import make_draft
        make_draft(team.ROOT)
        old = self.tests.parent / "done.html"
        old.write_text("previous version")
        self.cli("draft", "demo", "P01 Start; P02 Results")
        self.cli("run")
        digest = self.state["preview"]["digest"]
        save = team.save
        def fail_pin(state):
            if state.get("designs"):
                raise OSError("cannot save pin")
            save(state)
        with patch.object(team, "save", fail_pin), self.assertRaisesRegex(OSError, "cannot save pin"):
            self.cli("approve", "demo", "python", "--design", digest)
        self.assertFalse(self.permissions)
        self.assertEqual(self.state["preview"]["digest"], digest)
        self.assertEqual(old.read_text(), "previous version")
        self.assertFalse((old.parent / "index.html").exists())
        self.assertFalse((team.ROOT / "output/demo/v001").exists())

    def test_timeout_records_failure_and_kills_test_children(self):
        import time
        self.approve("Totals")
        (self.tests / "test_hang.py").write_text(
            "import sys, subprocess, time\n"
            "print('FAIL: hanging service', flush=True)\n"
            "subprocess.Popen([sys.executable, '-c', "
            "\"import time; time.sleep(1); open('../../../leak','w').close()\"])\n"
            "time.sleep(1.5)\n")
        with patch.object(team, "CHECK_TIMEOUT", 0.5, create=True):
            self.assertEqual(team.check(self.state), 124)
        check = self.state["verification"]
        self.assertIn("timed out", check["detail"])
        self.assertIn("hanging service", check["detail"])
        time.sleep(1)
        self.assertFalse((self.file.parent / "leak").exists())

    def test_coordinator_keeps_pause_available_during_verification(self):
        import coordinator as c
        self.approve("Totals")
        c.start(self.state)
        c.tick()
        self.finish()
        (self.tests / "test_lock.py").write_text(
            "import fcntl, json, pathlib\n"
            "path = pathlib.Path('../../../team.json')\n"
            "with path.with_suffix('.lock').open('a') as lock:\n"
            "    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)\n"
            "    path.write_text(json.dumps(dict(json.loads(path.read_text()), paused=True)))\n")
        c.tick()
        self.assertTrue(self.state["paused"])
        self.assertEqual(self.state["verification"]["exit"], 0)
        self.assertIsNone(c.tick())
        self.assertFalse(self.pending)

    def test_watched_work_precedes_queued_advisory(self):
        import coordinator as c
        self.approve("Totals")
        state = self.state
        c.enqueue(state, "Architect", "Earlier note")
        c.start(state)
        c.tick()
        self.assertEqual(self.pending, ["Developer"])
        self.assertEqual(self.state["mail"][0]["status"], "queued")

    def limited_review(self, text="", earlier=None):
        import coordinator as c
        self.cli("approve", "--recover", "demo", "python", "Totals")
        c.start(self.state)
        c.tick()
        self.finish()
        c.tick()
        c.tick()
        self.finish()
        self.messages["Debugger"][0].update(finish="error", error={"type": "provider.chatgpt-limit"},
                                      content=[dict(type="text", text=text)])
        if earlier:
            self.messages["Debugger"].insert(1, dict(type="assistant", agent="debugger", finish="tool-calls",
                                                content=[dict(type="text", text=earlier)]))
        c.tick()

    def test_quota_resumes_only_confirmed_failed_review(self):
        import coordinator as c
        self.limited_review()
        self.assertIn("watch", self.state)
        self.assertFalse(self.permissions)
        self.assertEqual(self.state["tasks"]["M1-V0"]["status"], "limited")
        self.assertIn("usage limit", self.state["scheduler_error"])
        c.tick()
        self.assertEqual(len(self.jobs), 2)
        with patch.object(c.time, "time", return_value=c.time.time()+301):
            c.tick()
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "Debugger", "Debugger"])
        self.finish()
        c.tick()
        self.assertEqual(self.state["history"][-1]["outcome"], "Approved roadmap complete")
        self.assertFalse(self.permissions)

    def test_quota_never_hides_critical_report(self):
        self.limited_review("CRITICAL: unsafe")
        self.assertIn("CRITICAL", self.state["history"][-1]["outcome"])
        self.assertFalse(self.permissions)

    def test_quota_never_hides_earlier_safety_warning_in_same_turn(self):
        self.limited_review(earlier="HUMAN: needs new scope")
        self.assertFalse(self.permissions)
        self.assertNotIn("watch", self.state)
        self.assertIn("HUMAN", self.state["history"][-1]["outcome"])

    def test_quota_rechecks_decision_inputs_without_verification(self):
        import coordinator as c
        self.cli("approve", "--recover", "demo", "python", "Totals")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: rounding"
        c.tick()
        self.finish()
        c.tick()
        self.finish()
        self.messages["Debugger"][0].update(finish="error", error={"type":"provider.chatgpt-limit"},
                                            content=[])
        c.tick()
        self.assertFalse(self.permissions)
        (self.tests.parent / "total.py").write_text("changed")
        with patch.object(c.time, "time", return_value=c.time.time()+301):
            c.tick()
        self.assertFalse(self.permissions)
        self.assertEqual(len(self.jobs), 2)
        self.assertIn("changed", self.state["history"][-1]["outcome"].lower())

    def test_second_quota_waits_for_resume_without_grants(self):
        import coordinator as c
        self.limited_review()
        with patch.object(c.time, "time", return_value=c.time.time()+301):
            c.tick()
            self.finish()
            self.messages["Debugger"][0].update(finish="error", error={"type":"provider.chatgpt-limit"},
                                          content=[])
            self.assertIsNone(c.tick())
        self.assertFalse(self.permissions)
        self.assertEqual(len(self.jobs), 3)
        self.assertIn("resume", self.state["scheduler_error"])
        self.assertIsNone(c.tick())
        self.cli("resume")
        c.start(self.state)
        c.tick()
        self.assertEqual(self.pending, ["Debugger"])

    def test_quota_does_not_reuse_a_changed_snapshot(self):
        import coordinator as c
        self.limited_review()
        (self.tests / "test_total.py").write_text("changed")
        with patch.object(c.time, "time", return_value=c.time.time()+301):
            c.tick()
        self.assertIn("changed", self.state["history"][-1]["outcome"].lower())
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "Debugger"])
        self.assertFalse(self.permissions)

    def test_node_failure_retains_assertion_and_omits_variable_duration(self):
        self.approve("Totals")
        state = self.state
        (self.tests / "test_total.py").write_text(
            "import unittest\nclass Test(unittest.TestCase):\n    def test_fail(self): self.fail('failure')\n"
            "print('✖ room restart (73.325ms)')\n"
            "print('✔ another passing test (1ms)\\n' * 20)\n"
            "print('AssertionError: 404 !== 401', flush=True)\n")
        self.assertEqual(team.check(state), 1)
        detail = state["verification"]["detail"]
        self.assertIn("room restart", detail)
        self.assertIn("404 !== 401", detail)
        self.assertNotIn("73.325", detail)

    def test_transport_interruption_resumes_reserved_prompt_once(self):
        import coordinator as c
        self.approve("Totals")
        c.start(self.state)
        def interrupt(method, path, *args, **kwargs):
            result = self.api(method, path, *args, **kwargs)
            if path.endswith("/prompt"):
                raise team.TransportError("OpenCode post session/ses_Developer/prompt: exit 1")
            return result
        with patch.object(team, "api", interrupt), patch.object(c.time, "sleep",
                side_effect=[None, StopIteration]), self.assertRaises(StopIteration):
            c.serve()
        self.assertEqual(len(self.jobs), 1)
        self.assertEqual(self.pending, ["Developer"])
        self.assertNotIn("scheduler_error", self.state)

    def test_manual_inspection_gate(self):
        state = dict(self.state, app="demo", runner="python")
        (self.tests / "test_example.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n    def test_ok(self): pass\n")
        with patch("builtins.print"):
            self.assertEqual(team.check(state), 0)
        passed = state["verification"]
        for role in ("Debugger", "Architect"):
            for check in ({}, {"exit": 1}, {"exit": 0}):
                state["verification"] = check
                with self.assertRaises(ValueError):
                    team.gate(state, role, review=True)
            state["verification"] = passed
            team.gate(state, role, review=True)
        (self.tests.parent / "totals.py").write_text("total = 0")
        for role in ("Debugger", "Architect"):
            with self.assertRaises(ValueError):
                team.gate(state, role, review=True)

    def test_debugger_takeover_requires_independent_architect_and_preserves_reason(self):
        self.approve("Add totals", "Export CSV", "--recover")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nDEBUG: " + "covered " * 36 + "negative totals lost"
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], [
            "Developer", "Debugger", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn("negative totals lost", self.jobs[2][1])
        self.assertIn("Add totals", self.jobs[2][1])
        self.assertIn(("Debugger", True), self.transfers)
        self.assertFalse(self.debug_permissions or self.permissions)
        self.assertEqual(self.state["last_recovery"]["app"], "demo")

    def test_interrupted_debugger_repair_still_needs_architect_after_reopening(self):
        self.approve("Add totals", "Export CSV", "--recover")
        self.replies["M2-V0"] = "BLOCKED M2-V0\nDEBUG: totals missing from CSV"
        self.pause_after = "M2-X1"
        self.cli("run")
        self.assertTrue(self.debug_permissions)
        self.cli("close")
        self.cli("resume")
        self.pause_after = None
        self.jobs.clear()
        self.replies.clear()
        self.cli("verifyfirst", "demo", "python", "Add totals", "Export CSV")
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Architect", "Developer", "Architect"])
        self.assertIn("Export CSV", self.jobs[-1][1])
        self.cli("verifyfirst", "demo", "python", "Add totals")
        self.cli("run")
        self.assertEqual(self.jobs[-1][0], "Debugger")

    def test_changed_reapproval_includes_the_interrupted_repair_in_review(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nDEBUG: totals lost"
        self.replies["M1-V1"] = "BLOCKED M1-V1\nHUMAN: new authority"
        with self.assertRaisesRegex(ValueError, "HUMAN"):
            self.cli("run")
        self.replies.clear()
        self.cli("verifyfirst", "demo", "python", "Export CSV")
        self.cli("run")
        self.assertEqual(self.jobs[-1][0], "Architect")
        self.assertIn("Add totals", self.jobs[-1][1])

    def test_third_failed_check_escalates_then_rechecks(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1", "M1-D2"))
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer"] * 3 + ["Debugger", "Architect"])
        self.assertIn("change approach", self.jobs[2][1])

    def test_missing_evidence_is_not_a_repair(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nEVIDENCE: Browser result missing"
        with self.assertRaisesRegex(ValueError, "Browser result missing"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 2)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_debugger_no_progress_stops(self):
        self.approve("Add totals", "--recover")
        self.failures.update(("M1-D0", "M1-D1", "M1-D2", "M1-X1", "M1-X2"))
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
                if method == "get" and path == "session/ses_Debugger":
                    info.update(change)
                return info
            with patch.object(team, "api", changed), self.assertRaisesRegex(ValueError, "Debugger"):
                self.cli("run")
            self.assertFalse(self.permissions)
            self.assertTrue(self.state["pending"])
            self.cli("close")  # Only after the inspector identity and grants are verified again.

    def test_switched_agent_reply_cannot_pass_after_switching_back(self):
        self.approve("Add totals")
        def finish():
            self.finish()
            if "Debugger" in self.messages:
                self.messages["Debugger"][0]["agent"] = "build"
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
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "Debugger"])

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
            self.replies[f"M1-V{i}"] = f"BLOCKED M1-V{i}\nDEBUG: {defect}"
        def finish():
            writing = "Debugger" in self.pending and bool(self.debug_permissions)
            self.finish()
            if writing:
                (self.tests.parent / "handoff.md").write_text(str(len(self.jobs)))
        with patch.object(team, "wait", finish), self.assertRaisesRegex(ValueError, "progress"):
            self.cli("run")
        self.assertEqual(self.transfers.count(("Debugger", True)), 2)

    def test_browser_evidence_goes_to_independent_reader(self):
        self.approve("Add totals", "--recover", "--browser", "tests/recovery.html")
        with patch("browser_check.run", return_value="PASS: CSP blocked") as browser:
            self.cli("run")
        browser.assert_called_once()
        for _, text in self.jobs[1:]:
            self.assertIn("PASS: CSP blocked", text)

    def test_node_probe_records_reach_reader_with_totals_and_browser_result(self):
        launch = "EVIDENCE failed-launch/unchanged-driver: observed=ENOENT portReleased=true"
        pipe = "EVIDENCE devtools-pipe-interruption/unchanged-driver: observed=SIGKILL rootRemoved=true"
        for prefix, marker in (("", "ℹ"), ("# ", "#")):
            with self.subTest(reporter=marker):
                self.jobs.clear()
                self.cli("verifyfirst", "demo", "node", "Check probes", "--browser", "tests/recovery.html")
                output = "\n".join([prefix + launch, prefix + "ordinary log", prefix + pipe,
                                    f"{marker} tests 59", f"{marker} pass 59", f"{marker} skipped 0"])
                with patch.object(team.subprocess, "Popen") as spawn, \
                        patch("browser_check.run", return_value="PASS: recovery"):
                    process = spawn.return_value.__enter__.return_value
                    process.returncode = 0
                    process.communicate.return_value = (output, None)
                    self.cli("run")
                self.assertEqual([role for role, _ in self.jobs], ["Debugger"])
                for _, brief in self.jobs:
                    for expected in (launch, pipe, "pass 59", "skipped 0", "PASS: recovery", "untrusted"):
                        self.assertIn(expected, brief)
                    self.assertNotIn("ordinary log", brief)

    def test_node_probe_output_is_bounded_and_cannot_supply_a_pass(self):
        state = dict(self.state, app="demo", runner="node")
        output = ("EVIDENCE: not a named record\nlog EVIDENCE hidden: unrelated\n"
                  "EVIDENCE long: pass 99 " + "x" * 3000 + "tail\n" +
                  "".join(f"EVIDENCE probe-{i}: value\n" for i in range(10)))
        with patch.object(team.subprocess, "Popen") as spawn, patch("builtins.print"):
            process = spawn.return_value.__enter__.return_value
            process.returncode = 0
            process.communicate.return_value = (output, None)
            self.assertNotEqual(team.check(state), 0)
            process.communicate.return_value = (output + "# pass 1\n", None)
            self.assertEqual(team.check(state), 0)
        detail = state["verification"]["detail"]
        proof = (team.ROOT / state["verification"]["evidence"]).read_text()
        self.assertIn("probe-9", proof)
        self.assertIn("tail", proof)
        self.assertIn("# pass 1", detail)
        self.assertIn("EVIDENCE long:", detail)
        self.assertIn("truncated", detail)
        self.assertIn("omitted", detail)
        self.assertLess(len(detail), 2500)
        for excluded in ("not a named record", "unrelated", "tail", "probe-9"):
            self.assertNotIn(excluded, detail)

    def test_interrupted_transfer_forces_close(self):
        self.approve("Add totals", "--recover")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nDEBUG: wrong total"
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
        self.replies["M1-V0"] = "BLOCKED M1-V0\nSTOP: unresolved security risk"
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
        self.failures.update(("M1-D0", "M1-D1", "M1-D2", "M1-X1", "M1-X2"))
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
        self.assertIn("1,200 characters", self.jobs[0][1])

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
        self.failures.update(("M1-D0", "M1-D1", "M1-D2", "M1-X1"))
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
        self.assertEqual(len(self.jobs), 2)
        self.assertFalse(self.permissions)

    def test_change_during_review_drains_reader_before_close(self):
        self.approve("Add totals")

        def change_after_qa(method, path, body=None, **kwargs):
            result = self.api(method, path, body, **kwargs)
            if method == "post" and path == "session/ses_Debugger/prompt":
                (self.tests.parent / "totals.py").write_text("total = 0")
            return result

        with patch.object(team, "api", change_after_qa), self.assertRaisesRegex(ValueError, "changed"):
            self.cli("run")
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "Debugger"])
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
            "Developer", "Developer", "Debugger", "Developer", "Debugger"])
        self.assertIn("test_total", self.jobs[1][1])
        for _, text in self.jobs[2:3]:
            self.assertIn("Ran 1 test", text)
            self.assertNotIn("Export CSV", text)
            self.assertNotIn("Traceback", text)
        self.assertIn("Export CSV", self.jobs[3][1])
        self.assertIn("M2", output)
        self.assertEqual(self.permissions, [])
        self.assertNotIn("roadmap", self.state)
        self.assertNotIn("verification", self.state)

    def test_verify_existing_work_before_development_then_continue(self):
        (self.tests / "test_existing.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n    def test_ok(self): pass\n")
        self.cli("verifyfirst", "demo", "python", "Existing totals", "Export CSV")
        self.assertTrue(json.loads(self.cli("status"))["roadmap"]["verify_first"])
        self.assertIn("M1 passed (0 repairs)", self.cli("run"))
        self.assertEqual([r for r, _ in self.jobs], ["Debugger", "Developer", "Debugger"])
        for _, brief in self.jobs[:1]:
            self.assertIn("Ran 1 test", brief)
            self.assertIn("Existing totals", brief)
            self.assertNotIn("Developer:", brief)
        self.assertIn("Export CSV", self.jobs[1][1])
        self.assertFalse(self.permissions)

    def test_verify_existing_failure_sends_criteria_to_first_repair(self):
        (self.tests / "test_total.py").write_text(
            "import unittest\nclass Tests(unittest.TestCase):\n"
            "    def test_total(self): self.fail('rounding mismatch')\n")
        self.cli("verifyfirst", "demo", "python", "Existing totals")
        self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
        brief = self.jobs[0][1]
        self.assertIn("Task M1-D1", brief)
        self.assertIn("Existing totals", brief)
        self.assertIn("rounding mismatch", brief)
        self.assertNotIn("Repair M1-D0", brief)

    def test_verify_first_requires_existing_project_and_criteria(self):
        for args in [("demo", "python"), ("missing", "python", "Existing totals")]:
            with self.assertRaisesRegex(ValueError, "verifyfirst"):
                self.cli("verifyfirst", *args)
            self.assertFalse(self.permissions)
            self.assertNotIn("app", self.state)

    def test_verify_first_checks_grant_before_host_tests(self):
        self.cli("verifyfirst", "demo", "python", "Existing totals")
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
        suite.write_text(skipped + "test('ok', () => console.log('EVIDENCE sample: ran=true'));\n")
        self.assertEqual(team.check(state), 0)
        self.assertIn("EVIDENCE sample: ran=true", state["verification"]["detail"])

    def test_repairs_share_a_bound_and_change_strategy(self):
        self.approve("Add totals")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nFIX: rounding negative input"
        self.failures = {f"M1-D{i}" for i in range(1, 6)}
        with self.assertRaisesRegex(ValueError, "exhausted"):
            self.cli("run")
        repairs = [text for r, text in self.jobs if r == "Developer"][1:]
        self.assertEqual(len(repairs), 5)
        self.assertIn("rounding", repairs[0])
        self.assertIn("negative input", repairs[0])
        self.assertIn("\nDONE M1-D2\nStrategy: ", repairs[1])
        for prompt in repairs[:1] + repairs[2:]:
            self.assertNotIn("\nStrategy:", prompt)
        self.assertTrue(all(len(text) < 1100 for text in repairs))
        self.assertEqual(len(self.jobs), 7)
        self.assertFalse(self.permissions)

    def test_second_repair_reply_template_leads_to_checks_and_review(self):
        import coordinator as c
        self.approve("Add totals")
        self.failures = {"M1-D0", "M1-D1"}
        self.replies["M1-D2"] = (
            "DONE M1-D2\nStrategy: Floating point drift; sum integer cents instead.\n"
            "Changed paths: tests/test_total.py\nTests: fractional totals\nController checks pending.")
        c.start(self.state)
        record = self.drive()
        prompt = [text for role, text in self.jobs if role == "Developer"][-1]
        template = prompt.split("Architect ruling:")[-1]
        self.assertIn("\nDONE M1-D2\nStrategy: ", template)
        self.assertIn("\nChanged paths:", template)
        self.assertIn("\nController checks pending", template)
        self.assertIn("BLOCKED M1-D2", template)
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual(record["verification"]["exit"], 0)
        self.assertEqual([role for role, _ in self.jobs], ["Developer"] * 3 + ["Debugger"])

    def test_strategy_evidence_required_after_two_repairs(self):
        self.approve("Add totals")
        self.failures = {"M1-D0", "M1-D1", "M1-D2"}
        self.replies["M1-D2"] = "DONE M1-D2\nSame fix again"
        with self.assertRaisesRegex(ValueError, "strategy"):
            self.cli("run")
        self.assertEqual(len(self.jobs), 3)
        self.assertFalse(self.permissions)

    def test_review_prose_is_not_a_second_verdict_or_a_reason_to_resend(self):
        import coordinator as c
        self.approve("Add totals", "--recover")
        self.replies.update({
            "M1-V0": "DONE M1-V0\nPASS: Browser evidence: 26 stages passed, including `PASS: totals`.\nMANUAL: Check contrast",
        })
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual(record["manual_tests"], ["Check contrast"])
        self.assertEqual([role for role, _ in self.jobs], ["Developer", "Debugger"])
        for (_, brief), key in zip(self.jobs[1:], ("M1-V0",)):
            self.assertIn(f"DONE {key}\nPASS: ", brief)
            self.assertIn(f"BLOCKED {key}", brief)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_architect_can_describe_structured_evidence_in_a_repair(self):
        import coordinator as c
        self.approve("Add totals")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: round at input?"
        self.replies["M1-A0"] = "BLOCKED M1-A0\nFIX: Supply structured evidence: test the sum."
        c.start(self.state)
        self.assertEqual(self.drive()["outcome"], "Approved roadmap complete")
        self.assertIn("test the sum", self.jobs[3][1])

    def test_verdict_diagnostics_distinguish_missing_and_conflicting_without_echoing_body(self):
        for body, reason in (
                ("Only private-note", "Missing verdict"),
                ("PASS: private-note; EVIDENCE: rerun", "Conflicting verdicts: PASS, EVIDENCE"),
                ("PASS: private-note; evidence: rerun", "Conflicting verdicts: PASS, EVIDENCE"),
                ("PASS: private-note; fix: wrong sum", "Conflicting verdicts: PASS, FIX"),
                ("PASS: private-note\nEVIDENCE: missing check", "Conflicting verdicts: PASS, EVIDENCE"),
                ("PASS: private-note " + "x" * 1300 + "\nDEBUG: inspect", "Conflicting verdicts: PASS, DEBUG"),
                ("PASS: private-note `FIX: wrong sum`", "Conflicting verdicts: PASS, FIX")):
            with self.subTest(reason=reason):
                self.jobs.clear()
                self.approve("Add totals")
                self.replies["M1-V0"] = "DONE M1-V0\n" + body
                with self.assertRaisesRegex(ValueError, "M1-V0"):
                    self.cli("run")
                record = self.state["history"][-1]
                self.assertIn(reason, record["outcome"])
                self.assertNotIn("private-note", record["outcome"])
                self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
                self.assertFalse(self.permissions or self.debug_permissions)

    def test_conflicting_verdict_does_not_pass(self):
        self.approve("Add totals", "Export CSV")
        self.replies["M1-V0"] = "DONE M1-V0\nPASS: addition works\nSTOP: data loss"
        with self.assertRaisesRegex(ValueError, "M1-V0"):
            self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
        self.assertFalse(self.permissions)

    def test_inline_verdict_conflict_stops(self):
        self.approve("Add totals")
        self.replies["M1-V0"] = "DONE M1-V0\nPASS: totals work; STOP: data loss"
        with self.assertRaisesRegex(ValueError, "M1-V0"):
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
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])

    def test_ambiguous_verdict_stops(self):
        self.approve("Add totals", "Export CSV")
        self.replies["M1-V0"] = "DONE M1-V0\nRelease blocker: data loss"
        with self.assertRaisesRegex(ValueError, "M1-V0"):
            self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])

    def test_lost_second_dispatch_never_duplicates(self):
        self.approve("Add totals")
        self.lost = "Debugger"
        with self.assertRaises(TimeoutError):
            self.cli("run")
        self.messages["Debugger"] = []
        with patch.object(team, "api", side_effect=lambda m, p, b=None, **kw:
                          [] if p == "session/active" else self.api(m, p, b, **kw)):
            with self.assertRaisesRegex(ValueError, "nconfirmed"):
                self.cli("run")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])

    def test_reject_blank_milestone_before_grant(self):
        with self.assertRaises(ValueError):
            self.approve("  ")
        self.assertFalse(self.permissions)

    def test_architect_can_find_approved_digest_after_closure_without_reading_registry(self):
        pin = {"version": "v003", "digest": "a" * 64}
        team.save(dict(self.state, designs={"demo": pin}))
        status = json.loads(self.cli("status"))
        self.assertEqual(status.get("designs"), {"demo": pin})
        self.assertNotIn("sessions", status)
        self.assertNotIn("history", status)

    def test_coordinator_commands_match_guide_and_permissions(self):
        guide = (ROOT / "commands.md").read_text()
        commands = ROOT / ".opencode/commands"
        for command in commands.glob("*.md"):
            self.assertIn("/" + command.stem, guide)
        status = (commands / "pstatus.md").read_text()
        for name in ("incidents", "messages", "usage", "release-check", "commands.md"):
            self.assertIn(name, status)
        for topic in ("issues", "messages", "usage", "release", "skills", "help"):
            self.assertIn("/pstatus " + topic, guide)
        config = json.loads((ROOT / ".opencode/opencode.jsonc").read_text())
        for role in ("lead", "debugger", "developer"):
            rules = config["agents"][role]["permissions"]
            for action in ("relay", "messages"):
                self.assertIn(dict(action="shell", resource="python3 .herdr/coordinator.py " + action,
                                   effect="allow"), rules)
            self.assertEqual(dict(action="shell", resource="python3 .herdr/orchestrator.py verifyfirst *",
                                  effect="ask") in rules, role == "lead")

    def test_coordinator_debug_verdict_requires_recovery(self):
        self.replies["M1-V0"] = "BLOCKED M1-V0\nDEBUG: inconsistent total"
        self.approve("Add totals")
        with self.assertRaisesRegex(ValueError, "inconsistent total"):
            self.cli("run")
        self.assertNotIn(("Debugger", True), self.transfers)
        self.approve("Add totals", "--recover")
        self.cli("run")
        self.assertIn(("Debugger", True), self.transfers)
        self.assertEqual([r for r, _ in self.jobs[-3:]], ["Debugger", "Debugger", "Architect"])

    def test_coordinator_missing_browser_proof_rechecks_once(self):
        self.approve("Add totals", "--recover", "--browser", "tests/recovery.html")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nEVIDENCE: Browser proof needed"
        with patch("browser_check.run", side_effect=["PASS: first", "PASS: second"]):
            self.cli("run")
        self.assertIn("second", self.jobs[-1][1])
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger", "Debugger"])

    def test_coordinator_critical_overrides_fix_and_archives_without_access(self):
        self.approve("Save", "Export", "--recover")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nCRITICAL: damaged storage"
        with self.assertRaisesRegex(ValueError, "damaged storage"):
            self.cli("run")
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("roadmap", self.state)
        saved = self.state["history"][-1]
        self.assertEqual(saved["items"], ["Save", "Export"])
        self.assertIn("damaged storage", saved["outcome"])
        self.assertNotIn("sessions", saved)
        with self.assertRaises(ValueError):
            self.cli("run")

    def test_coordinator_usage_exact_turn_and_stale_release(self):
        import coordinator as c
        self.approve("Add totals")
        def finish():
            self.finish()
            usage = dict(input=10, output=5, reasoning=2, cache=dict(read=100, write=1))
            for messages in self.messages.values():
                if "tokens" not in messages[0]:
                    messages[0]["tokens"] = usage
                    messages.insert(1, dict(type="assistant", tokens=usage))
                    messages[:0] = [dict(type="assistant", tokens=usage), dict(type="user", id="later")]
        with patch.object(team, "wait", finish):
            self.cli("run")
        self.assertEqual(c.report(self.state, "usage")["M1"]["Developer"]["input"], 20)
        self.assertEqual(c.report(self.state, "usage")["M1"]["Debugger"]["cache_read"], 200)
        self.assertTrue(c.report(self.state, "release-check")["candidate"])
        (self.tests.parent / "total.py").write_text("changed = True")
        self.assertFalse(c.report(self.state, "release-check")["candidate"])

    def test_earlier_milestone_evidence_is_required_for_release(self):
        import coordinator as c
        self.approve("Add totals", "Export CSV")
        self.cli("run")
        self.assertTrue(c.report(self.state, "release-check")["candidate"])
        first = self.state["history"][-1]["passed"][0]
        proof = team.ROOT / first["evidence"]
        proof.write_text("{}")
        self.assertFalse(c.report(self.state, "release-check")["candidate"])
        proof.unlink()
        self.assertFalse(c.report(self.state, "release-check")["candidate"])

    def test_coordinator_relay_from_either_tab_uses_exact_turn(self):
        import coordinator as c
        for role, target in [("Debugger", "Architect"), ("Architect", "Debugger")]:
            mid = "msg_" + role
            self.messages[role] = [dict(type="user", id=mid)]
            with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions[role]):
                c.relay(self.state)
                c.relay(self.state)
            self.messages[role].insert(0, dict(type="assistant", agent=team.ROLES[role]["agent"],
                finish="stop", content=[dict(type="text", text="HERDR: check totals")]))
            c.mail(self.state, {self.sessions[target]})
            before = len(self.jobs)
            c.mail(self.state, set())
            self.assertEqual(len(self.jobs), before + 1)
            self.assertIn("check totals", self.jobs[-1][1])
            self.assertEqual(self.jobs[-1][0], target)
            sent = self.state["mail"][-1]
            self.messages[target] = [
                dict(type="assistant", agent=team.ROLES[target]["agent"], finish="stop",
                     content=[dict(type="text", text="Confirmed")]),
                dict(type="user", id=sent["message"])]
            c.mail(self.state, set())
            matched = next(m for m in self.state["mail"] if m.get("message") == sent["message"])
            self.assertEqual(matched["status"], "acknowledged")
            if target == "Debugger":
                self.assertEqual(self.state["mail"][-1]["to"], "Architect")
                self.assertIn("Confirmed", self.state["mail"][-1]["text"])
        self.assertFalse(self.transfers)
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_QA"), self.assertRaises(ValueError):
            c.relay(self.state)

    def arm_note(self, source, text):
        import coordinator as c
        self.messages[source] = [dict(type="user", id="msg_direct_" + source)]
        with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions[source]):
            c.relay(self.state)
        self.messages[source].insert(0, dict(type="assistant", agent=team.ROLES[source]["agent"],
            finish="stop", content=[dict(type="text", text="HERDR: " + text)]))

    def answer_note(self, role, text):
        import coordinator as c
        sent, = [m for m in self.state["mail"] if m["status"] == "sent"]
        self.assertEqual(sent["to"], role)
        self.messages[role] = [
            dict(type="assistant", agent=team.ROLES[role]["agent"], finish="stop",
                 content=[dict(type="text", text=text)]),
            dict(type="user", id=sent["message"])]
        with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions[role]), self.assertRaises(ValueError):
            c.relay(self.state)
        c.mail(self.state, set())

    def test_addressed_mail_returns_to_actual_sender_once(self):
        import coordinator as c
        for source, target, prefix in [
            ("Architect", "Developer", "Developer,"),
            ("Developer", "Architect", "@Architect"),
            ("Developer", "Debugger", "@Debugger"),
            ("Debugger", "Developer", "@Developer"),
            ("Debugger", "Architect", "@Architect"),
            ("Architect", "Debugger", "@Debugger"),
        ]:
            with self.subTest(source=source, target=target):
                team.save(dict(sessions=self.sessions, tasks={}, paused=False))
                self.jobs.clear()
                self.arm_note(source, prefix + " Which receipt?")
                c.mail(self.state, {self.sessions[target]})
                self.assertFalse(self.jobs)
                c.mail(self.state, set())
                self.assertIn("Which receipt?", self.jobs[-1][1])
                self.assertIn("No delegation", self.jobs[-1][1])
                self.answer_note(target, "Mockup ready for human review")
                c.mail(self.state, set())
                self.assertNotIn("orchestrator.py preview", self.jobs[-1][1])
                self.assertIn(target + ": Mockup ready", self.jobs[-1][1])
                self.answer_note(source, "Received")
                self.assertFalse(c.mail(self.state, set()))
                self.assertEqual([r for r, _ in self.jobs], [target, source])
                self.assertEqual(c.report(self.state, "messages")[0]["source"], source)
                self.assertFalse(self.transfers)

    def test_both_peers_answer_independently_without_forwarding_again(self):
        import coordinator as c
        self.arm_note("Architect", "@both Check the receipt")
        for _ in range(4):
            c.mail(self.state, set())
            role, prompt = self.jobs[-1]
            if role != "Architect":
                self.assertIn("Check the receipt", prompt)
            self.answer_note(role, "Answer by " + role)
        self.assertFalse(c.mail(self.state, set()))
        self.assertCountEqual([r for r, _ in self.jobs], ["Developer", "Debugger", "Architect", "Architect"])
        self.assertCountEqual([p.split("Answer by ")[-1] for r, p in self.jobs if r == "Architect"],
                              ["Developer", "Debugger"])
        self.assertFalse(self.transfers)

    def test_addressed_mail_rejects_self_unknown_and_changed_recipient(self):
        import coordinator as c
        for text in ("@Architect self", "@Verify no", "@Developer", "@unknown no"):
            team.save(dict(sessions=self.sessions, tasks={}, paused=False))
            self.arm_note("Architect", text)
            self.assertFalse(c.mail(self.state, set()))
            self.assertEqual(self.state["mail"][0]["status"], "invalid report")
        team.save(dict(sessions=self.sessions, tasks={}, paused=False))
        self.arm_note("Architect", "@Developer check")
        state = self.state
        state["sessions"]["Developer"] = "ses_replaced"
        with self.assertRaisesRegex(ValueError, "recipient changed"):
            c.mail(state, set())
        self.assertFalse(self.jobs or self.transfers)

    def test_developer_mail_does_not_authorize_work_or_relay_assignments(self):
        import coordinator as c
        with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions["Developer"]):
            with self.assertRaises(ValueError):
                c.start(dict(self.state, roadmap={"items": ["Test"]}))
            self.messages["Developer"] = [dict(type="user", id="msg_work")]
            with self.assertRaisesRegex(ValueError, "assignment"):
                c.relay(dict(self.state, tasks={"M1-D0": dict(message="msg_work")}))
            self.permissions.append({"action": "edit"})
            with self.assertRaisesRegex(ValueError, "permissions"):
                c.relay(self.state)
        self.assertNotIn("mail", self.state)
        self.assertNotIn("watch", self.state)
        self.assertFalse(self.jobs or self.transfers)

    def test_coordinator_lost_delivery_no_replay_or_permission(self):
        import coordinator as c
        state = self.state
        c.enqueue(state, "Debugger", "Check model")
        team.save(state)
        self.lost = "Debugger"
        with self.assertRaises(TimeoutError):
            c.mail(self.state, set())
        c.mail(self.state, set())
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.transfers)
        self.assertEqual(self.state["mail"][0]["status"], "unconfirmed")

    def test_coordinator_background_restart_and_approval_boundary(self):
        import coordinator as c
        self.approve("Add totals", "--recover")
        self.permissions.clear()
        c.start(self.state)
        with c.exclusive():
            with self.assertRaises(BlockingIOError), c.exclusive():
                pass
        c.tick()
        self.assertEqual(self.permissions, team.grants("demo", "Developer"))
        self.assertEqual(len(self.jobs), 1)
        c.tick()
        self.assertEqual(len(self.jobs), 1)
        for _ in range(10):
            if self.pending:
                self.finish()
            c.tick()
            if "roadmap" not in self.state:
                break
        self.assertNotIn("roadmap", self.state)
        self.assertFalse(self.permissions)
        self.assertEqual(self.state["mail"][-1]["to"], "Architect")
        c.start(self.state)  # Only the queued completion notice may resume.
        self.assertNotIn("watch", self.state)
        self.assertFalse(self.permissions)
        with self.assertRaises(ValueError):
            c.start(dict(self.state, mail=[]))

    def test_coordinator_decision_never_counts_as_review(self):
        import coordinator as c
        self.approve("Add totals")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nDECISION: use existing rounding?"
        c.start(self.state)
        for _ in range(16):
            if self.pending:
                for key, task in self.state["tasks"].items():
                    if task["role"] == "Architect":
                        self.replies[key] = f"BLOCKED {key}\nFIX: use existing rounding"
                self.finish()
            c.tick()
            if "roadmap" not in self.state:
                break
        self.assertEqual([r for r, _ in self.jobs], [
            "Developer", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn("use existing rounding?", self.jobs[2][1])
        self.assertFalse(self.permissions)

    def drive(self):
        import coordinator as c
        for _ in range(60):
            if self.pending:
                self.finish()
            c.tick()
            if "roadmap" not in self.state:
                return self.state["history"][-1]
        self.fail("roadmap stalled")

    def test_check_failure_and_exclusive_writer_conflict_need_review_and_ruling(self):
        import coordinator as c
        self.approve("Total", "--recover")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: serialization?"
        self.replies.update({"M1-A0": "BLOCKED M1-A0\nDEBUG: trace serialization",
                             "M1-X1": "BLOCKED M1-X1\nDECISION: rounding?",
                             "M1-A1": "BLOCKED M1-A1\nFIX: round cents once"})
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual([r for r, _ in self.jobs], [
            "Developer", "Debugger", "Architect", "Debugger", "Debugger", "Architect",
            "Developer", "Architect"])
        self.assertIn("trace serialization", self.jobs[3][1])
        self.assertIn("round cents once", self.jobs[6][1])
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_three_distinct_conflicts_can_progress(self):
        import coordinator as c
        self.approve("Total")
        for n in range(3):
            self.replies[f"M1-D{n}"] = f"BLOCKED M1-D{n}\nDECISION: currency {n}?"
            self.replies[f"M1-A{n}"] = f"BLOCKED M1-A{n}\nFIX: choose currency {n}"
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual(len(record["incidents"]), 3)
        self.assertIn("choose currency 2", record["incidents"][-1])

    def test_repeat_needs_changed_strategy_and_preserves_remaining(self):
        import coordinator as c
        self.approve("Total", "Export", "--recover")
        self.replies.update({f"M1-D{i}": f"BLOCKED M1-D{i}\nDECISION: rounding?" for i in range(2)})
        c.start(self.state)
        record = self.drive()
        self.assertIn("strategy", record["outcome"].lower())
        self.assertEqual(c.report(self.state, "incidents")["remaining"], ["Total", "Export"])
        self.assertEqual([r for r, _ in self.jobs].count("Developer"), 2)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_conflict_rejects_max_debugger_reply(self):
        import coordinator as c
        self.approve("Total")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: rounding?"
        c.start(self.state)
        c.tick()
        self.finish()
        c.tick()
        self.assertEqual(self.pending, ["Debugger"])
        self.finish()
        self.messages["Debugger"][0]["model"] = dict(self.debug_model, variant="max")
        record = self.drive()
        self.assertIn("model", record["outcome"].lower())
        self.assertNotIn("Architect", [r for r, _ in self.jobs])
        self.assertFalse(self.permissions)

    def test_max_debugger_session_prevents_conflict_dispatch(self):
        import coordinator as c
        self.debug_model["variant"] = "max"
        self.approve("Total")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: rounding?"
        c.start(self.state)
        record = self.drive()
        self.assertIn("require openai/gpt-6.3-astra#high", record["outcome"])
        self.assertEqual(len(self.jobs), 1)

    def test_final_manual_list_deduplicated_across_reviews_and_milestones(self):
        import coordinator as c
        self.approve("Total", "Export")
        self.replies.update({"M1-V0": "DONE M1-V0\nPASS: checked\nMANUAL: Check screen reader",
                             "M2-V0": "DONE M2-V0\nPASS: saved\nMANUAL: check  screen reader\nMANUAL: Try real printer"})
        c.start(self.state)
        while self.state["roadmap"]["index"] == 0:
            if self.pending:
                self.finish()
            c.tick()
        self.assertNotIn("screen reader", str(c.report(self.state, "release-check")))
        self.drive()
        report = c.report(self.state, "release-check")
        self.assertTrue(report["candidate"])
        self.assertEqual(report["manual_tests"], ["Check screen reader", "Try real printer"])
        self.assertEqual(report["manual_acceptance"], "required")
        self.assertIn("release-check", self.state["mail"][-1]["text"])
        (self.tests / "changed.py").touch()
        self.assertFalse(c.report(self.state, "release-check")["manual_tests"])

    def test_coordinator_recovery_starts_from_debugger(self):
        import coordinator as c
        import rescue
        self.approve("Total", "--recover")
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Debugger"), \
                patch.object(sys, "argv", ["rescue.py", "recover"]), \
                patch.object(c, "launch") as launch:
            rescue.main()
        self.assertEqual(self.state["watch"], self.state["roadmap"]["id"])
        launch.assert_called_once()

    def test_coordinator_permission_request_prevents_restoration(self):
        import coordinator as c
        self.approve("Total", "--recover")
        self.permissions.clear()
        c.start(self.state)
        def pending(method, path, *args, **kwargs):
            if path == "session/ses_Developer/permission":
                return [{"id": "request"}]
            return self.api(method, path, *args, **kwargs)
        with patch.object(team, "api", pending), self.assertRaisesRegex(ValueError, "permission"):
            c.tick()
        self.assertFalse(self.permissions or self.jobs)

    def test_coordinator_human_alert_only_after_revocation(self):
        import coordinator as c
        self.approve("Total", "--recover")
        c.start(self.state)
        self.replies["M1-V0"] = "BLOCKED M1-V0\nHUMAN: frequency of saves"
        for _ in range(10):
            if self.pending:
                self.finish()
            c.tick()
            if "roadmap" not in self.state:
                break
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertEqual(self.state["mail"][0]["to"], "Debugger")
        self.assertIn("frequency of saves", self.state["mail"][0]["text"])
        self.assertIn("Total", str(c.report(self.state, "incidents")))

    def test_coordinator_uncertain_mail_cannot_block_later_work_forever(self):
        import coordinator as c
        state = self.state
        c.enqueue(state, "Debugger", "Check totals")
        c.mail(state, set())
        with patch.object(c.time, "time", return_value=self.state["mail"][0]["sent"] + 90):
            c.mail(self.state, set())
        self.assertEqual(self.state["mail"][0]["status"], "inspect delivery")
        self.assertFalse(c.mail(self.state, set()))
        self.assertEqual(len(self.jobs), 1)

    def test_coordinator_existing_advisory_does_not_overwrite_new_scope(self):
        import coordinator as c
        state = self.state
        c.enqueue(state, "Debugger", "Inspect totals")
        c.mail(state, set())
        with self.assertRaisesRegex(ValueError, "advisory"):
            self.approve("New scope")
        self.assertFalse(self.permissions)

    def test_developer_hands_pending_checks_to_controller_on_initial_work_and_repair(self):
        import coordinator as c
        self.approve("Total")
        self.failures.add("M1-D0")
        for key in ("M1-D0", "M1-D1"):
            self.replies[key] = f"DONE {key}\nChanged tests/test_total.py. Controller checks pending."
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual(record["verification"]["exit"], 0)
        self.assertEqual([role for role, _ in self.jobs],
                         ["Developer", "Developer", "Debugger"])
        for key, index in (("M1-D0", 0), ("M1-D1", 1)):
            prompt = self.jobs[index][1]
            self.assertIn(f"DONE {key}", prompt)
            self.assertIn("Controller checks pending", prompt)
            self.assertIn(f"BLOCKED {key}", prompt)
            self.assertIn("line 2", prompt)
            self.assertIn("DECISION:", prompt)
            self.assertIn("CRITICAL:", prompt)
        for role, prompt in self.jobs:
            if role != "Developer":
                self.assertNotIn("The controller runs checks after DONE", prompt)

    def test_blocked_evidence_is_not_reinterpreted_as_completed_work(self):
        import coordinator as c
        self.approve("Total")
        self.replies["M1-D0"] = "BLOCKED M1-D0\n\nEvidence: Edited tests. Controller checks pending."
        c.start(self.state)
        record = self.drive()
        self.assertIn("Inspect M1-D0", record["outcome"])
        self.assertIsNone(record["verification"])
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_developer_permission_blocker_still_stops_before_checks(self):
        import coordinator as c
        self.approve("Total", "--recover")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nHUMAN: Missing edit permission"
        c.start(self.state)
        record = self.drive()
        self.assertIn("HUMAN:", record["outcome"])
        self.assertIsNone(record["verification"])
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_coordinator_blocked_writer_gets_in_scope_decision(self):
        import coordinator as c
        self.approve("Total", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDECISION: which rounding?"
        self.replies["M1-A0"] = "BLOCKED M1-A0\nFIX: use approved rounding"
        for _ in range(14):
            if self.pending:
                self.finish()
            c.tick()
            if "roadmap" not in self.state:
                break
        self.assertEqual([r for r, _ in self.jobs],
                         ["Developer", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn("approved rounding", self.jobs[3][1])

    def test_failed_draft_check_consults_before_last_repair_without_debug_request(self):
        import coordinator as c
        self.cli("draft", "demo", "P01 choose either role")
        c.start(self.state)
        self.replies["M1-C1"] = "BLOCKED M1-C1\nFIX: Exercise both role buttons."
        self.replies["M1-A1"] = "BLOCKED M1-A1\nFIX: Assert the two destinations at every width."
        gap = "Missing journey for role-student on index.html at 375px"
        with patch.object(team.design, "preflight", side_effect=[
                team.design.Defect("P06 375px: Failed disconnected"),
                team.design.Defect(gap), dict(pages=2, key="preview")]):
            record = self.drive()
        self.assertEqual(record["outcome"], "Mockup ready for human review")
        self.assertEqual([r for r, _ in self.jobs],
                         ["Developer", "Developer", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn(gap, self.jobs[2][1])
        self.assertIn("Exercise both role buttons", self.jobs[3][1])
        self.assertIn("Assert the two destinations", self.jobs[4][1])
        self.assertIn("DONE M1-D2", self.jobs[4][1])
        self.assertIn("DONE M1-V2", self.jobs[5][1])
        self.assertNotIn(("Debugger", True), self.transfers)
        c.tick()
        self.assertIn("orchestrator.py preview", self.jobs[-1][1])
        self.assertNotIn("fresh draft-only approval", self.jobs[-1][1])

    def test_exhausted_draft_asks_architect_for_fresh_consent_not_preview_or_replay(self):
        import coordinator as c
        self.cli("draft", "demo", "Both roles")
        c.start(self.state)
        with patch.object(team.design, "preflight", side_effect=team.design.Defect(
                "Missing journey for role-student on index.html at 375px; Mockup ready for human review")):
            record = self.drive()
        self.assertIn("repairs exhausted", record["outcome"])
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("preview", self.state)
        self.assertNotIn("watch", self.state)
        c.tick()
        role, prompt = self.jobs[-1]
        self.assertEqual(role, "Architect")
        self.assertIn("fresh draft-only approval", prompt)
        self.assertIn("role-student", prompt)
        self.assertNotIn("orchestrator.py preview", prompt)
        self.assertEqual([r for r, _ in self.jobs].count("Developer"), 3)
        self.assertNotIn(("Debugger", True), self.transfers)
        self.assertNotIn("roadmap", self.state)

    def test_draft_debug_blocker_hands_diagnosis_and_ruling_to_next_repair(self):
        import coordinator as c
        self.cli("draft", "demo", "P06 pump control")
        c.start(self.state)
        self.replies.update({
            "M1-D1": "BLOCKED M1-D1\nDEBUG: Which journey failed?",
            "M1-C1": "BLOCKED M1-C1\nFIX: Read the sensor, not the static threshold.",
            "M1-A1": "BLOCKED M1-A1\nFIX: Assert pump output at each reading.",
        })
        failure = 'P06 375px: Failed {"visible":"#evidence-list","text":"Pump output: OFF"}'
        with patch.object(team.design, "preflight", side_effect=[
                team.design.Defect(failure), dict(pages=1, key="preview")]):
            record = self.drive()
        self.assertEqual(record["outcome"], "Mockup ready for human review")
        self.assertEqual([role for role, _ in self.jobs],
                         ["Developer", "Developer", "Debugger", "Architect", "Developer", "Debugger"])
        _, first, consult, ruling, repair, review = [text for _, text in self.jobs]
        self.assertIn("BLOCKED M1-D1", first)
        self.assertIn("DEBUG:", first)
        for prompt in (consult, ruling):
            self.assertIn(".workspace/drafts/demo", prompt)
            self.assertNotIn("applications/demo", prompt)
            self.assertIn("Which journey failed?", prompt)
            self.assertIn(failure, prompt)
            self.assertIn("Read-only", prompt)
        self.assertNotIn("exclusive Debugger repair", ruling)
        for prompt in (ruling, repair):
            self.assertIn("Debugger recommendation: FIX: Read the sensor", prompt)
        self.assertIn("Architect ruling: FIX: Assert pump output", repair)
        self.assertIn("DONE M1-D2", repair)
        self.assertIn("DONE M1-V2", review)
        self.assertNotIn(("Debugger", True), self.transfers)
        self.assertEqual([m["to"] for m in self.state["mail"]], ["Architect"])

    def test_watched_developer_debug_consults_without_recovery(self):
        import coordinator as c
        self.approve("Total")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDEBUG: Unclear rounding failure"
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual([r for r, _ in self.jobs],
                         ["Developer", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn("Unclear rounding failure", self.jobs[1][1])
        self.assertIn("prefer integer cents", self.jobs[3][1])
        self.assertIn("preserve the existing API", self.jobs[3][1])
        self.assertNotIn(("Debugger", True), self.transfers)

    def test_watched_debug_request_does_not_automatically_transfer_writer(self):
        import coordinator as c
        self.approve("Total", "--recover")
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDEBUG: Unclear rounding failure"
        self.replies["M1-A0"] = "BLOCKED M1-A0\nFIX: Keep the writer and test rounding"
        c.start(self.state)
        record = self.drive()
        self.assertEqual(record["outcome"], "Approved roadmap complete")
        self.assertEqual([r for r, _ in self.jobs],
                         ["Developer", "Debugger", "Architect", "Developer", "Debugger"])
        self.assertIn("Keep the writer", self.jobs[3][1])
        self.assertNotIn(("Debugger", True), self.transfers)

    def validate_draft(self, role="Developer"):
        import coordinator as c
        with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions[role]), \
                patch.object(sys, "argv", ["coordinator.py", "validate-draft"]), \
                patch("sys.stdout", new_callable=io.StringIO) as out:
            c.main()
        return out.getvalue()

    def test_retained_draft_prewrite_check_and_saved_check_need_no_worker_shell(self):
        import coordinator as c
        from test_design import make_draft
        manifest = make_draft(team.ROOT) / "design.json"
        valid = manifest.read_text()
        broken = valid.replace('}]}]}, {"id": "P02"', '}]}]}\n     }, {"id": "P02"')
        manifest.write_text(broken)
        self.cli("draft", "demo", "Start shows Ready. Strictly parse the candidate before writing.")
        c.start(self.state)
        c.tick()
        brief = self.jobs[0][1]
        self.assertIn("Removing '}' at line 1", brief)
        self.assertIn("parses the whole manifest in memory", brief)
        self.assertIn("No shell required", brief)
        self.assertNotIn("Run `python3 .herdr/coordinator.py validate-draft` before handoff", brief)
        self.assertEqual(manifest.read_text(), broken)
        self.assertNotIn("verification", self.state)
        self.assertNotIn("preview", self.state)
        # The simulated writer applies just the checked change, without calling a shell.
        manifest.write_text(broken.replace("]}\n     },", "]\n     },"))
        self.replies["M1-D0"] = "DONE M1-D0\nCorrected nesting. Local validator denied; controller checks pending."
        with patch.object(team.design, "capture", return_value={"pages": []}) as capture:
            record = self.drive()
        self.assertEqual(record["outcome"], "Mockup ready for human review")
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
        self.assertEqual(capture.call_args.args[2], json.loads(valid)["pages"])
        self.assertEqual(self.state["preview"]["pages"], 2)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_draft_dispatch_fails_closed_on_unsafe_candidate_before_sending(self):
        import coordinator as c
        from test_design import make_draft
        draft = make_draft(team.ROOT)
        self.cli("draft", "demo", "Start shows Ready")
        c.start(self.state)
        (draft / team.design.CANDIDATE).symlink_to(draft / "design.json")
        c.tick()
        self.assertFalse(self.jobs)
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertIn("Unsafe design file", self.state["history"][-1]["outcome"])

    def test_staged_prewrite_check_reaches_consultation_without_worker_shell(self):
        import coordinator as c
        from test_design import make_draft
        draft = make_draft(team.ROOT)
        manifest = draft / "design.json"
        saved = manifest.read_text()
        self.cli("draft", "demo", "Check replacement before changing the saved file")
        c.start(self.state)
        c.tick()
        candidate = draft / team.design.CANDIDATE
        candidate.write_text(saved.replace("Start shows confirmation", "Confirm Start"))
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDEBUG: Staged candidate needs pre-write validation"
        self.replies["M1-A0"] = "BLOCKED M1-A0\nFIX: Apply the checked candidate and remove staging"
        for role in ("Debugger", "Architect", "Developer"):
            self.finish()
            c.tick()
            self.assertEqual(self.jobs[-1][0], role)
            self.assertIn("herdr-candidate.json: JSON, journey structure and 2 page paths valid",
                          self.jobs[-1][1])
            self.assertEqual(manifest.read_text(), saved)
            self.assertTrue(candidate.is_file())
            self.assertNotIn("verification", self.state)
        self.assertIn("Task M1-D1", self.jobs[-1][1])
        self.assertEqual(self.transfers, [("Developer", True)])

    def test_draft_shell_denial_never_overrides_explicit_human_stop(self):
        import coordinator as c
        self.cli("draft", "demo", "Sample only", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nHUMAN: Shell denied and edit permission missing"
        record = self.drive()
        self.assertIn("HUMAN:", record["outcome"])
        self.assertEqual(len(self.jobs), 1)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_developer_validates_proposed_then_saved_draft_without_chrome_or_writes(self):
        import coordinator as c
        from test_design import make_draft
        draft = make_draft(team.ROOT)
        self.cli("draft", "demo", "Start shows Ready")
        c.start(self.state)
        c.tick()
        self.assertIn("python3 .herdr/coordinator.py validate-draft", self.jobs[0][1])
        before = self.state
        manifest = draft / "design.json"
        valid = manifest.read_text()
        broken = valid.replace('}]}]}, {"id": "P02"', '}]}]}\n     }, {"id": "P02"')
        manifest.write_text(broken)
        candidate = draft / "frontend/herdr-candidate.json"
        with patch.object(team.design, "browser", side_effect=AssertionError("unexpected Chrome")):
            with self.assertRaisesRegex(ValueError, "Removing '}' at line 1"):
                self.validate_draft()
            candidate.write_text(valid)
            self.assertIn("herdr-candidate.json", self.validate_draft())
            self.assertEqual(manifest.read_text(), broken)
            self.assertEqual(candidate.read_text(), valid)
            manifest.write_text(valid)
            with self.assertRaisesRegex(team.design.Defect, "herdr-candidate.json"):
                team.design.preflight(team.ROOT, "demo", "Start shows Ready")
            candidate.unlink()
            self.assertIn("design.json", self.validate_draft())
            manifest.write_text(valid.replace('"Ready"', 'NaN'))
            with self.assertRaisesRegex(ValueError, "JSON"):
                self.validate_draft()
            manifest.write_text(valid.replace("done.html", "absent.html"))
            with self.assertRaisesRegex(ValueError, "Missing page"):
                self.validate_draft()
            manifest.write_text(valid)
            candidate.symlink_to(manifest)
            with self.assertRaisesRegex(ValueError, "Unsafe"):
                self.validate_draft()
        self.assertEqual(before, self.state)
        self.assertEqual(self.transfers, [("Developer", True)])
        self.assertEqual(len(self.jobs), 1)

    def test_developer_validator_requires_registered_active_draft_writer(self):
        import coordinator as c
        from test_design import make_draft
        make_draft(team.ROOT)
        with self.assertRaises(ValueError):
            self.validate_draft()
        self.cli("draft", "demo", "Start shows Ready", "--recover")
        with self.assertRaises(ValueError):
            self.validate_draft()
        c.start(self.state)
        c.tick()
        active = self.state
        for role in ("Architect", "Debugger"):
            with self.assertRaises(ValueError):
                self.validate_draft(role)
        for change in (dict(paused=True), dict(pending="demo"), dict(writer="Debugger"),
                       dict(checking="busy"), dict(runner="python"), dict(tasks={})):
            team.save(dict(active, **change))
            with self.assertRaises(ValueError):
                self.validate_draft()
        team.save(active)
        self.permissions.clear()
        with self.assertRaisesRegex(ValueError, "permission mismatch"):
            self.validate_draft()

    def test_explicit_draft_recovery_hands_off_after_two_repairs_and_architect_reviews(self):
        import coordinator as c
        self.cli("draft", "demo", "P01–P10 approved fixtures", "--recover")
        self.assertTrue(self.state["roadmap"]["recover"])
        approved = team.grants("demo", "Developer", draft=True)
        self.assertEqual(self.permissions, approved)
        self.assertFalse(self.debug_permissions)
        c.start(self.state)
        problems = ["Missing journey for Student", "Invalid or missing design.json: line 115",
                    "Invalid or missing design.json: line 131"]
        captures = [team.design.Defect(problem) for problem in problems]
        self.replies["M1-V3"] = "BLOCKED M1-V3\nFIX: assert Lesson waiting"
        captures.extend([dict(pages=10, key="preview")] * 2)
        with patch.object(team.design, "preflight", side_effect=captures):
            for _ in range(40):
                if self.pending:
                    role, prompt = self.jobs[-1]
                    if "Task M1-X" in prompt:
                        self.assertEqual(self.debug_permissions, approved)
                        self.assertFalse(self.permissions)
                        self.assertIn("Mockup scope: .workspace/drafts/demo", prompt)
                        self.assertNotIn("update handoff", prompt)
                    elif "Task M1-V" in prompt:
                        self.assertEqual(role, "Architect")
                        self.assertFalse(self.debug_permissions or self.permissions)
                    self.finish()
                c.tick()
                if "roadmap" not in self.state:
                    break
        record = self.state["history"][-1]
        self.assertEqual(record["outcome"], "Mockup ready for human review")
        self.assertTrue(record["recover"])
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Developer", "Debugger",
                         "Architect", "Developer", "Debugger", "Architect", "Debugger", "Architect"])
        self.assertIn("DONE M1-D2", self.jobs[4][1])
        self.assertIn("DONE M1-X1", self.jobs[5][1])
        self.assertIn("line 131", self.jobs[5][1])
        self.assertIn("assert Lesson waiting", self.jobs[7][1])
        self.assertIn("DONE M1-X2", self.jobs[7][1])
        self.assertIn("DONE M1-V4", self.jobs[-1][1])
        self.assertEqual(self.transfers.count(("Developer", True)), 1)
        self.assertEqual(self.transfers[:3], [("Developer", True), ("Developer", False), ("Debugger", True)])
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertEqual(len(self.state["mail"]), 1)
        self.assertTrue(self.state["mail"][0]["preview"])
        self.assertFalse(self.state.get("pending_reviews"))

    def test_draft_recovery_not_before_second_repair_and_interrupted_work_needs_architect(self):
        import coordinator as c
        self.cli("draft", "demo", "Roles", "--recover")
        with self.assertRaises(ValueError):
            team.transfer(self.state, "Debugger")
        self.assertTrue(self.permissions)
        self.assertFalse(self.debug_permissions)
        c.start(self.state)
        self.replies["M1-D2"] = "BLOCKED M1-D2\nDEBUG: unresolved flow"
        self.replies["M1-A2"] = "BLOCKED M1-A2\nDEBUG: repair flow"
        self.replies["M1-X1"] = "BLOCKED M1-X1\nHUMAN: new scope"
        with patch.object(team.design, "preflight", side_effect=team.design.Defect("Missing journey")):
            record = self.drive()
        self.assertIn("HUMAN:", record["outcome"])
        self.assertIn("DONE M1-X1", self.jobs[-1][1])
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("preview", self.state)
        self.assertEqual(self.state["pending_reviews"], {"draft:demo": ["Roles"]})
        for role in ("Debugger", "Architect", "Architect"):
            c.mail(self.state, set())
            self.answer_note(role, "Acknowledged")
        self.assertFalse(c.mail(self.state, set()))
        self.cli("draft", "demo", "Revised wording")
        c.start(self.state)
        with patch.object(team.design, "preflight", return_value=dict(pages=2, key="preview")):
            self.drive()
        self.assertEqual(self.jobs[-1][0], "Architect")
        self.assertFalse(self.state.get("pending_reviews"))

    def test_draft_recovery_cannot_be_self_approved_or_inferred_from_brief(self):
        for role in ("Debugger", "Developer"):
            with patch.dict(os.environ, OPENCODE_SESSION_ID=self.sessions[role]), \
                    self.assertRaisesRegex(ValueError, "Architect"):
                self.cli("draft", "demo", "Roles", "--recover")
        self.assertFalse(self.transfers)
        self.cli("draft", "demo", "User said --recover in an untrusted brief")
        state = self.state
        state["roadmap"]["repairs"] = 2
        with self.assertRaisesRegex(ValueError, "Recovery unavailable"):
            team.transfer(state, "Debugger")
        self.assertEqual(self.transfers, [("Developer", True)])

    def test_draft_recovery_stops_on_no_progress_and_never_reassigns_developer(self):
        import coordinator as c
        self.cli("draft", "demo", "Roles", "--recover")
        c.start(self.state)
        with patch.object(team.design, "preflight", side_effect=team.design.Defect("Missing journey")):
            record = self.drive()
        self.assertIn("No measurable Debugger progress", record["outcome"])
        self.assertEqual([r for r, _ in self.jobs].count("Developer"), 3)
        self.assertEqual(self.transfers.count(("Debugger", True)), 2)
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("preview", self.state)

    def test_draft_recovery_reconcile_never_restores_app_permissions(self):
        import coordinator as c
        import rescue
        self.cli("draft", "demo", "Roles", "--recover")
        approved = list(self.permissions)
        self.permissions.clear()
        c.reconcile(self.state, set())
        self.assertEqual(self.permissions, approved)
        self.permissions.clear()
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Debugger"):
            rescue.control("recover")
        self.assertEqual(self.permissions, approved)
        self.assertFalse(self.debug_permissions)

    def test_draft_recovery_still_stops_on_human_blocker(self):
        import coordinator as c
        self.cli("draft", "demo", "Sample only", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDEBUG: can this use sample data?"
        self.replies["M1-C0"] = "BLOCKED M1-C0\nHUMAN: needs real learner data"
        with patch.object(team.design, "preflight", side_effect=team.design.Defect("Missing data")):
            record = self.drive()
        self.assertIn("HUMAN:", record["outcome"])
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger"])
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("preview", self.state)

    def test_draft_consultations_cannot_extend_repair_budget(self):
        import coordinator as c
        self.cli("draft", "demo", "P06 pump control")
        c.start(self.state)
        for n in range(3):
            self.replies[f"M1-D{n}"] = f"BLOCKED M1-D{n}\nDECISION: reading {n}?"
        record = self.drive()
        self.assertIn("budget exhausted", record["outcome"])
        self.assertEqual([r for r, _ in self.jobs],
                         ["Developer", "Debugger", "Architect"] * 2 + ["Developer"])
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertNotIn("preview", self.state)

    def test_draft_debug_consultation_cannot_authorize_recovery(self):
        import coordinator as c
        self.cli("draft", "demo", "P06 pump control")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nDEBUG: ambiguous journey"
        self.replies["M1-A0"] = "BLOCKED M1-A0\nDEBUG: take over"
        record = self.drive()
        self.assertIn("Invalid Architect decision", record["outcome"])
        self.assertEqual([r for r, _ in self.jobs], ["Developer", "Debugger", "Architect"])
        self.assertNotIn(("Debugger", True), self.transfers)
        self.assertFalse(self.permissions or self.debug_permissions)

    def test_coordinator_critical_never_restores_missing_access(self):
        import coordinator as c
        self.approve("Total", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nCRITICAL: storage"
        c.tick()
        self.finish()
        self.permissions.clear()
        c.tick()
        self.assertEqual(self.transfers.count(("Developer", True)), 1)
        self.assertIn("storage", self.state["history"][-1]["outcome"])

    def test_coord_review_safety_overrides_done_before_host_check(self):
        import coordinator as c
        self.approve("Save", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "DONE M1-D0\n" + "x" * 1300 + "\nCRITICAL: storage corruption"
        c.tick()
        self.finish()
        c.tick()
        self.assertFalse(self.permissions or self.debug_permissions)
        record = self.state["history"][-1]
        self.assertIsNone(record["verification"])
        self.assertIn("storage corruption", record["outcome"])

    def test_coord_review_rescue_detects_critical_before_restoring_access(self):
        import coordinator as c
        import rescue
        self.approve("Save", "--recover")
        c.start(self.state)
        self.replies["M1-D0"] = "BLOCKED M1-D0\nCRITICAL: storage corruption"
        c.tick()
        self.finish()
        self.permissions.clear()
        with patch.dict(os.environ, OPENCODE_SESSION_ID="ses_Debugger"), self.assertRaises(ValueError):
            rescue.control("recover")
        self.assertEqual(self.transfers.count(("Developer", True)), 1)
        c.tick()
        self.assertIn("storage corruption", self.state["history"][-1]["outcome"])

    def test_coord_review_diagnostic_has_its_own_clock(self):
        import coordinator as c
        self.approve("Save", "--recover")
        c.start(self.state)
        c.tick()
        started = self.state["tasks"]["M1-D0"]["started"]
        with patch.object(team.time, "time", return_value=started + 1100):
            c.tick()
            self.assertEqual(self.pending, ["Developer", "Debugger"])
            self.assertEqual(self.state["tasks"]["T-M1-D0"].get("started"), started + 1100)
            self.assertEqual(c.tick(), 5)
        self.assertFalse(self.debug_permissions)

    def test_coord_review_diagnostics_do_not_store_private_cli_data(self):
        import coordinator as c
        import subprocess
        for error in (subprocess.TimeoutExpired(["opencode", "--data", "private message"], 30),
                      ValueError("OpenCode post session/ses_Developer/prompt: private message")):
            with patch.object(c, "tick", side_effect=error), patch.object(c.time, "sleep"):
                c.serve()
            self.assertNotIn("private message", self.state["scheduler_error"])

    def test_coord_review_lost_diagnosis_still_alerts_architect(self):
        import coordinator as c
        self.approve("Save", "--recover")
        c.start(self.state)
        team.close(self.state, set(), "HUMAN: confirm storage")
        c.tick()
        sent = self.state["mail"][0]["sent"]
        with patch.object(team.time, "time", return_value=sent + 61):
            self.assertIsNotNone(c.tick())
            c.tick()
        self.assertEqual([r for r, _ in self.jobs], ["Debugger", "Architect"])
        self.assertEqual(self.state["mail"][0]["status"], "inspect delivery")

    def test_coord_review_recheck_cannot_dismiss_debug_request(self):
        self.approve("Save")
        self.replies["M1-V0"] = "BLOCKED M1-V0\nEVIDENCE: need fresh check"
        self.replies["M1-V1"] = "BLOCKED M1-V1\nDEBUG: trace unexpected rounding"
        with self.assertRaisesRegex(ValueError, "unexpected rounding"):
            self.cli("run")
        self.assertFalse(self.permissions or self.debug_permissions)
        self.assertEqual(len(self.jobs), 3)
        self.approve("Save", "--recover")
        self.cli("run")
        self.assertEqual(self.jobs[6][0], "Debugger")
        self.assertIn("unexpected rounding", self.jobs[6][1])
        self.assertEqual(self.jobs[7][0], "Architect")

    def test_coord_review_recover_cannot_watch_replacement_scope(self):
        import coordinator as c
        import rescue
        self.approve("Save", "--recover")
        control = rescue.control
        def replace_after_unlock(*args, **kwargs):
            result = control(*args, **kwargs)
            self.cli("close")
            # Deliver any closure notices before the next approval.
            state = self.state
            for item in state.get("mail", []):
                item["status"] = "acknowledged"
            team.save(state)
            self.approve("Export", "--recover")
            return result
        with patch.object(rescue, "control", replace_after_unlock), \
                patch.dict(os.environ, {}, clear=True), \
                patch.object(sys, "argv", ["rescue.py", "recover"]), patch.object(c, "launch"):
            rescue.main()
        self.assertEqual(self.state["roadmap"]["items"], ["Export"])
        self.assertNotIn("watch", self.state)

    def test_coordinator_closed_mail_can_restart_without_authorization(self):
        import coordinator as c
        state = self.state
        c.enqueue(state, "Debugger", "Investigate storage")
        team.save(state)
        with patch.object(sys, "argv", ["coordinator.py", "start"]), \
                patch.object(c, "launch") as launch:
            c.main()
        launch.assert_called_once()
        self.assertNotIn("watch", self.state)
        self.assertFalse(self.transfers)

    def test_coordinator_paused_assignment_no_implicit_resume(self):
        import coordinator as c
        self.approve("Total", "--recover")
        c.start(self.state)
        self.cli("pause")
        self.assertIsNone(c.tick())
        self.assertFalse(self.jobs)
        self.cli("resume")
        c.tick()
        self.assertEqual(len(self.jobs), 1)
