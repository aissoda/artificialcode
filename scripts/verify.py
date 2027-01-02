"""Run repository tests or the selected application's registered checks."""
import argparse
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
parser.add_argument("name", nargs="?")
parser.add_argument("--release", action="store_true")
parser.add_argument("--fresh-tests", action="store_true", help="Force fresh Waktu unit test results")
args = parser.parse_args()
if args.name is None and not args.release and not args.fresh_tests:
    cmd = [sys.executable, "-B", "-m", "unittest", "discover", "-s", "tests"]
    cwd = root
elif args.name == "waktu":
    cwd = root / "applications/waktu/app"
    if (cwd / "gradlew").resolve() != cwd / "gradlew":
        raise SystemExit("Unexpected Gradle wrapper path")
    cmd = ["./gradlew", "testDebugUnitTest", "lintDebug", "assembleDebug"]
    if args.fresh_tests:
        cmd.insert(2, "--rerun")
    if args.release:
        cmd.extend(["assembleRelease", "assembleDebugAndroidTest"])
else:
    raise SystemExit("No registered checks for this selection; consult the app README")
try:
    sys.exit(subprocess.call(cmd, cwd=cwd))
except OSError as error:
    raise SystemExit(str(error))
