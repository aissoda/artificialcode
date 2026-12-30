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


class Recovery(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.state = dict(sessions={r: "ses_" + r for r in team.ROLES if r != "Debugger"},
                          paused=False, tasks={})
        for p in (patch.object(team, "ROOT", self.root),
                  patch.object(team, "STATE", self.root / "team.json")):
            p.start()
            self.addCleanup(p.stop)
        team.save(self.state)

    def test_adopt_only_idle_local_top_level_without_grants(self):
        info = dict(id="ses_idle", location=dict(directory=str(self.root)), agent="build",
                    permissions=[], model={"id": "selected"})
        active = []
        def request(method, path, body=None):
            if path == "session/active":
                return active
            if path.endswith("/agent"):
                info.update(body)
            return info
        with patch.object(team, "api", request):
            active.append("ses_idle")
            with self.assertRaises(ValueError):
                team.adopt_debugger("ses_idle")
            active.clear()
            for bad in (dict(parentID="child"), dict(permissions=[{}]), dict(agent="lead"),
                        dict(location=dict(directory="/"))):
                with patch.dict(info, bad), self.assertRaises(ValueError):
                    team.adopt_debugger("ses_idle")
            team.adopt_debugger("ses_idle")
            self.assertEqual(json.loads(team.STATE.read_text())["sessions"]["Debugger"], info["id"])
            self.assertEqual(info["agent"], "debugger")
            self.assertEqual(info["model"], {"id": "selected"})

    def test_debugger_not_permanently_privileged(self):
        data = json.loads((ROOT / ".opencode/opencode.jsonc").read_text())
        rules = data["agents"]["debugger"]["permissions"]
        self.assertEqual(rules[0], dict(action="*", resource="*", effect="deny"))
        for rule in rules:
            if rule["effect"] == "allow":
                self.assertNotIn(rule["action"], ("edit", "subagent"))
                if rule["action"] == "shell":
                    self.assertNotIn("*", rule["resource"])
                    self.assertNotIn("approve", rule["resource"])
        for cmd in ("debug", "debug-herdr", "debug-project", "debug-status", "recover"):
            self.assertTrue((ROOT / ".opencode/commands" / (cmd + ".md")).exists())

    def test_direct_herdr_repairs_use_project_scoped_approval(self):
        import fnmatch
        data = json.loads((ROOT / ".opencode/opencode.jsonc").read_text())
        rules = data["permissions"] + data["agents"]["debugger"]["permissions"]

        def effect(action, value):
            return next(r["effect"] for r in reversed(rules)
                        if r["action"] in (action, "*") and fnmatch.fnmatchcase(value, r["resource"]))

        for path in (".herdr/orchestrator.py", ".herdr/rescue.py", ".herdr/coordinator.py",
                     ".herdr/workspace.json", ".herdr/README.md", ".opencode/opencode.jsonc",
                     ".opencode/agents/lead.md", ".opencode/agents/debugger.md",
                     ".opencode/commands/fix-herdr.md", "tests/test_roadmap.py", "commands.md"):
            self.assertEqual(effect("edit", path), "ask", path)
        for path in (".workspace/sessions/team.json", "applications/demo/app/main.py",
                     ".git/config", ".herdr/.env.py", ".opencode/plugins/local.ts",
                     "/other/.opencode/opencode.jsonc", "tests/key.pem"):
            self.assertEqual(effect("edit", path), "deny", path)
        self.assertEqual(effect("shell", "python3 -B -m unittest discover -s tests"), "ask")
        for cmd in ("python3 .herdr/orchestrator.py approve demo node", "git push", "sh"):
            self.assertEqual(effect("shell", cmd), "deny", cmd)
        self.assertTrue((ROOT / ".opencode/commands/fix-herdr.md").is_file())

    def test_browser_paths(self):
        import browser_check as browser
        for name in ("../secret.html", "tests/../index.html", "/tmp/index.html", "tests/test.js"):
            with self.assertRaises(ValueError):
                browser.validate(name)
        (self.root / "tests").mkdir()
        (self.root / "tests/page.html").symlink_to(self.root / "outside.html")
        with self.assertRaises(ValueError):
            browser.run(self.root, "tests/page.html")

    def test_headless_browser_executes_and_rejects_failed_or_absent_evidence(self):
        import browser_check as browser
        if not browser.chrome():
            self.skipTest("Chrome unavailable")
        (self.root / "tests").mkdir()
        page = self.root / "tests/page.html"
        for result in ("PASS: clicked", "FAIL: broken", "Not run"):
            page.write_text('<button id="run">run</button><pre id="output">Not run</pre>'
                            '<script>document.querySelector("#run").onclick=()=>{'
                            f'document.querySelector("#output").textContent="{result}"'
                            '}</script>')
            if result.startswith("PASS"):
                self.assertEqual(browser.run(self.root, "tests/page.html"), result)
            else:
                with self.assertRaises(browser.BrowserFailure):
                    browser.run(self.root, "tests/page.html")

    def test_browser_requires_click_and_completed_handler(self):
        import browser_check as browser
        if not browser.chrome():
            self.skipTest("Chrome unavailable")
        (self.root / "tests").mkdir()
        page = self.root / "tests/page.html"
        for control in ("", "<button disabled id=run>go</button>", "<button id=run>go</button>"):
            page.write_text(control + '<pre id=output></pre><script>'
                            'setTimeout(()=>output.textContent="PASS: initialization", 20)</script>')
            with self.subTest(control=control), self.assertRaises(browser.BrowserFailure):
                browser.run(self.root, "tests/page.html")
        page.write_text('<button id=run>go</button><pre id=output></pre><script type=module>'
                        'document.querySelector("#run").addEventListener("click", async () => {'
                        'await new Promise(resolve=>setTimeout(resolve, 10));'
                        'document.querySelector("#output").textContent="PASS: async check";'
                        '});</script>')
        self.assertEqual(browser.run(self.root, "tests/page.html"), "PASS: async check")
