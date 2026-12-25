"""Preview or create an application without replacing existing files."""
import argparse
import re
import shutil
from pathlib import Path

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
parser.add_argument("name")
parser.add_argument("--apply", action="store_true")
args = parser.parse_args()
if not re.fullmatch(r"[a-z][a-z0-9]*(?:-[a-z0-9]+)*", args.name):
    parser.error("Use a lowercase slug starting with a letter")
dest = root / "applications" / args.name
source = root / "templates/application"
if dest.parent.is_symlink() or dest.exists() or dest.is_symlink():
    raise SystemExit(f"Unsafe or occupied destination: {dest}")
if not source.is_dir() or source.is_symlink() or any(p.is_symlink() for p in source.rglob("*")):
    raise SystemExit("Missing template or unsafe template symlink")
if not args.apply:
    print(f"Would create {dest} (use --apply)")
else:
    shutil.copytree(source, dest)
    for file in dest.rglob("*.md"):
        file.write_text(file.read_text().replace("{{name}}", args.name))
    print(f"Created {dest}")
