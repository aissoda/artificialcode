import importlib.util
import json
import shutil
import sys
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / ".herdr"))
import browser_check


def make_draft(root):
    folder = root / ".workspace/drafts/demo"
    site = folder / "frontend"
    site.mkdir(parents=True)
    (site / "index.html").write_text("""<!doctype html><title>Start</title>
      <main><h1>Welcome</h1><button onclick="document.querySelector('p').hidden=false">Start</button>
      <p hidden>Ready</p></main>""")
    (site / "done.html").write_text("<main><h1>Results</h1></main>")
    manifest = dict(rules="System sans, black on white, 8px grid. Press 120ms; reduce motion.",
        pages=[
            dict(id="P01", title="Start", path="index.html", instructions="Start reveals Ready. Stack on mobile.",
                 regions={"h1": "Welcome", "button": "Start"},
                 flows=[dict(name="Start shows confirmation", steps=[
                     {"click": "button"}, {"visible": "p", "text": "Ready"}])]),
            dict(id="P02", title="Results", path="done.html", instructions="Read-only. Heading first.",
                 regions={"h1": "Results"}, flows=[])],
        milestones=[dict(goal="Connect start and test errors", pages=["P01"]),
                    dict(goal="Load totals on the results screen", pages=["P02"])])
    (folder / "design.json").write_text(json.dumps(manifest))
    return folder


class WebDesign(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory(dir=ROOT)
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.draft = make_draft(self.root)
        self.assertIsNotNone(importlib.util.find_spec("design"), "Missing Herdr design controller")
        import design
        self.d = design

    def test_requires_all_pages_actions_and_safe_relative_files(self):
        path = self.draft / "design.json"
        for change in ("../file.html", "https://elsewhere", "duplicate", "uncovered", "no-result"):
            with self.subTest(change=change):
                data = json.loads(path.read_text())
                if change == "duplicate":
                    data["pages"][1]["id"] = "P01"
                elif change == "uncovered":
                    data["milestones"].pop()
                elif change == "no-result":
                    data["pages"][0]["flows"][0]["steps"].pop()
                else:
                    data["pages"][0]["path"] = change
                with self.assertRaises(ValueError):
                    self.d.validate(data)
        (self.draft / "frontend/link.css").symlink_to(path)
        with self.assertRaises(ValueError):
            self.d.fingerprint(self.draft)

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_approved_source_pdf_and_actual_browser_failures(self):
        d = self.d
        receipt = d.preflight(self.root, "demo", "Start → Ready; Results")
        self.assertFalse((self.root / "output").exists())
        self.assertFalse((self.root / "applications").exists())
        app = self.root / "applications/demo/app"
        app.mkdir(parents=True)
        path = self.draft / "frontend/index.html"
        original = path.read_bytes()
        path.write_text("unreviewed")
        with self.assertRaisesRegex(ValueError, "changed"):
            d.promote(self.root, "demo", receipt)
        path.write_bytes(original)
        pin = d.promote(self.root, "demo", receipt)
        folder = self.root / "output/demo/v001"
        for name in ("P01-Start.pdf", "P02-Results.pdf", "Design-Rules.pdf"):
            pdf = (folder / name).read_bytes()
            self.assertTrue(pdf.startswith(b"%PDF-"))
            self.assertLess(len(pdf), 120000)
        self.assertTrue((folder / "design-manifest.json").exists())
        index = app / "index.html"
        self.assertEqual(index.read_bytes(), original)
        proof = d.verify(self.root, "demo", pin, 1)
        self.assertEqual(len(proof["pages"]), 6)
        self.assertIn("Start shows confirmation", str(proof))
        for edit, reason in ((b"<style>button{margin-left:15px}</style>", "layout"),
                             (b"<style>button{color:red}</style>", "visual"),
                             (b"<script>document.querySelector('button').onclick=null</script>", "Ready")):
            with self.subTest(reason=reason):
                index.write_bytes(original + edit)
                with self.assertRaisesRegex(d.Defect, reason):
                    d.verify(self.root, "demo", pin, 0)
        index.write_bytes(original)
        (app / "done.html").unlink()
        with self.assertRaisesRegex(d.Defect, "done.html"):
            d.verify(self.root, "demo", pin, 1)
        (folder / "design-manifest.json").write_text("{}")
        with self.assertRaisesRegex(ValueError, "changed"):
            d.checked(self.root, "demo", pin)

    def test_no_unapproved_overwrite_or_hidden_files(self):
        (self.draft / "frontend/.env").write_text("test")
        with self.assertRaises(ValueError):
            self.d.fingerprint(self.draft)
        with self.assertRaises(ValueError):
            self.d.directory(self.root, "../demo")
