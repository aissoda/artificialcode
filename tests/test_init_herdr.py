import importlib.util
import subprocess
import unittest
from pathlib import Path
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[1]
SPEC = importlib.util.spec_from_file_location("init_herdr", ROOT / "scripts/init-herdr.py")
init_herdr = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(init_herdr)


class InitHerdr(unittest.TestCase):
    def test_initializes_a_fresh_clone_without_mutating_existing_spaces(self):
        calls = []

        def run(command, **kwargs):
            calls.append(command)
            if command[-1:] == ["ls"]:
                return subprocess.CompletedProcess(command, 0, '{"spaces":[]}', "")
            return subprocess.CompletedProcess(command, 0, "ready", "")

        with patch.object(init_herdr, "which", side_effect=lambda name: f"/bin/{name}"), \
                patch.object(init_herdr.subprocess, "Popen"), \
                patch.object(init_herdr.subprocess, "run", side_effect=run), \
                patch.object(init_herdr.time, "monotonic", side_effect=[0, 0, 0, 1]):
            result = init_herdr.initialize(ROOT, timeout=2)

        self.assertEqual(result, "Herdr V3 initialized")
        self.assertEqual(calls[0], ["/bin/herdr-app", "ls"])
        self.assertEqual(calls[1], ["/bin/herdr-app", "ls"])
        self.assertEqual(calls[2], [init_herdr.sys.executable, ".herdr/bootstrap.py", "--apply"])
        self.assertEqual(calls[3], [init_herdr.sys.executable, "scripts/doctor.py"])

    def test_refuses_to_initialize_when_artificialcode_space_exists_elsewhere(self):
        with patch.object(init_herdr, "which", side_effect=lambda name: f"/bin/{name}"), \
                patch.object(init_herdr.subprocess, "Popen"), \
                patch.object(init_herdr.subprocess, "run", return_value=subprocess.CompletedProcess(
                    ["herdr-app", "ls"], 0,
                    '{"spaces":[{"name":"Artificialcode","folder":"/tmp/other","machine":null}]}', "")):
            with self.assertRaisesRegex(RuntimeError, "already exists"):
                init_herdr.initialize(ROOT, timeout=1)
