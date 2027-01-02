import json
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class Workspace(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(temp.cleanup)
        self.repo = Path(temp.name)
        (self.repo / "applications").mkdir()
        for folder in ("scripts", "templates"):
            if (ROOT / folder).exists():
                shutil.copytree(ROOT / folder, self.repo / folder)

    def cli(self, *args, code=0):
        script, *rest = args
        file = self.repo / "scripts" / (script + ".py")
        self.assertTrue(file.exists(), script)
        result = subprocess.run([sys.executable, file, *rest], cwd=self.repo,
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, code, result.stderr)
        return result.stdout

    def test_exact_apply(self):
        self.cli("new-app", "demo", "--a", code=2)

    def test_bootstrap_exact_apply(self):
        result = subprocess.run([sys.executable, ROOT / ".herdr/bootstrap.py", "--app"],
                                env={"PATH": "/nonexistent", "HOME": str(self.repo)},
                                capture_output=True)
        self.assertEqual(result.returncode, 2)

    def test_safe_creation(self):
        dest = self.repo / "applications/demo"
        self.cli("new-app", "demo")
        self.assertFalse(dest.exists())
        self.cli("new-app", "../escape", "--apply", code=2)
        self.cli("new-app", "demo", "--apply")
        self.assertTrue((dest / "app/tests").is_dir())
        self.assertIn("demo", (dest / "README.md").read_text())
        (dest / "README.md").write_text("mine")
        self.cli("new-app", "demo", "--apply", code=1)
        self.assertEqual((dest / "README.md").read_text(), "mine")
        self.cli("verify", "demo", code=1)

    def test_waktu_failure(self):
        app = self.repo / "applications/waktu/app"
        app.mkdir(parents=True)
        wrapper = app / "gradlew"
        wrapper.write_text('#!/bin/sh\necho "$@" > args\nexit 7\n')
        wrapper.chmod(0o700)
        self.cli("verify", "waktu", code=7)
        self.assertEqual((app / "args").read_text().strip(),
                         "testDebugUnitTest lintDebug assembleDebug")
        self.cli("verify", "waktu", "--fresh-tests", code=7)
        self.assertEqual((app / "args").read_text().strip(),
                         "testDebugUnitTest --rerun lintDebug assembleDebug")

    def test_reconcile(self):
        sys.path.insert(0, str(ROOT / ".herdr"))
        self.addCleanup(sys.path.pop, 0)
        self.assertTrue((ROOT / ".herdr/bootstrap.py").exists())
        from bootstrap import missing, ROLES
        space = dict(name="Artificialcode", folder=str(ROOT), machine="",
                     tabs=[{"name": n} for n in [*ROLES, "Mine", "Git"]])
        self.assertEqual(missing([space])[1], ["Verify", "Runtime"])
        space["tabs"].extend([{"name": "Verify"}, {"name": "Runtime"}])
        self.assertEqual(missing([space])[1], [])
        for conflict in ([space, space], [dict(space, machine="remote")],
                         [dict(space, folder=str(self.repo))]):
            with self.assertRaises(ValueError):
                missing(conflict)

    def test_routing(self):
        config = ROOT / ".opencode/opencode.jsonc"
        self.assertTrue(config.exists())
        data = json.loads(config.read_text())
        self.assertEqual(data["model"], "openai/gpt-6-luna")
        self.assertEqual(set(data["agents"]), {"lead", "developer", "debugger", "architect", "expert"})
        for role in ("architect", "expert", "developer"):
            rules = data["agents"][role]["permissions"]
            self.assertEqual(rules[0], dict(action="*", resource="*", effect="deny"))
            exceptions = [r for r in rules if r["action"] in ("shell", "edit", "subagent")
                          and r["effect"] != "deny"]
            self.assertCountEqual(exceptions, [
                dict(action="shell", resource="python3 .herdr/coordinator.py " + action, effect="allow")
                for action in ("relay", "messages", "validate-draft")
            ] if role == "developer" else [])

    def test_extra_opencode_tab_allowed_with_all_roles(self):
        sys.path.insert(0, str(ROOT / ".herdr"))
        self.addCleanup(sys.path.pop, 0)
        from bootstrap import missing, ROLES
        tabs = [{"name": name} for name in [*ROLES, "Verify", "Git"]]
        tabs.append({"name": "Personal", "terminals": [{"app": "opencode"}]})
        space = dict(name="Artificialcode", folder=str(ROOT), machine=None, tabs=tabs)
        self.assertEqual(missing([space])[1], ["Runtime"])
        tabs.append({"name": "Runtime"})
        self.assertEqual(missing([space])[1], [])

    def test_renamed_developer(self):
        sys.path.insert(0, str(ROOT / ".herdr"))
        self.addCleanup(sys.path.pop, 0)
        from bootstrap import missing, TABS
        tabs = [{"name": name} for name in TABS if name != "Developer"]
        tabs.append({"name": "Work", "terminals": [{"app": "opencode"}]})
        with self.assertRaises(ValueError):
            missing([dict(name="Artificialcode", folder=str(ROOT), machine=None, tabs=tabs)])

    def test_release_checks(self):
        app = self.repo / "applications/waktu/app"
        app.mkdir(parents=True)
        wrapper = app / "gradlew"
        wrapper.write_text('#!/bin/sh\necho "$@"\n')
        wrapper.chmod(0o700)
        self.assertEqual(self.cli("verify", "waktu", "--release").strip(),
                         "testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest")
