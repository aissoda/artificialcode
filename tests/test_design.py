import importlib.util
import json
import shutil
import sys
import tempfile
import threading
import unittest
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest.mock import patch
from urllib.parse import urlsplit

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

    def test_manifest_error_points_to_redundant_page_closure_without_rewriting(self):
        path = self.draft / "design.json"
        original = path.read_text()
        broken = original.replace('}]}]}, {"id": "P02"', '}]}]}\n     }, {"id": "P02"')
        self.assertNotEqual(broken, original)
        path.write_text(broken)
        with self.assertRaises(self.d.Defect) as failure:
            self.d.read(self.draft)
        self.assertIn("line 2 column 6", str(failure.exception))
        self.assertIn("Removing '}' at line 1", str(failure.exception))
        self.assertIn("parses", str(failure.exception))
        self.assertEqual(path.read_text(), broken)
        path.write_text(broken + "}")
        with self.assertRaises(self.d.Defect) as failure:
            self.d.read(self.draft)
        self.assertNotIn("Removing", str(failure.exception))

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

    def test_asset_destination_checks_every_parent_before_publication(self):
        site = self.draft / "frontend"
        (site / "static/nested").mkdir(parents=True)
        (site / "static/nested/site.css").write_text("body {}")
        app = self.root / "applications/demo/app"
        app.mkdir(parents=True)
        (app / "static").write_text("user file")
        with self.assertRaisesRegex(ValueError, "destination"):
            self.d.destinations(self.root, "demo", site)

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_failed_promotion_restores_existing_and_new_files_and_allows_retry(self):
        d = self.d
        site = self.draft / "frontend"
        (site / "assets").mkdir()
        (site / "assets/style.css").write_text("button {}")
        app = self.root / "applications/demo/app"
        app.mkdir(parents=True)
        (app / "done.html").write_text("original")
        (app / "done.html").chmod(0o640)
        receipt = d.preflight(self.root, "demo", "Start → Ready; Results")
        replace = d.os.replace
        def interrupted(src, dest):
            if Path(dest) == app / "index.html":
                raise OSError("interrupted final file")
            replace(src, dest)
        with patch.object(d.os, "replace", interrupted), self.assertRaisesRegex(OSError, "interrupted"):
            d.promote(self.root, "demo", receipt)
        self.assertEqual((app / "done.html").read_text(), "original")
        self.assertEqual((app / "done.html").stat().st_mode & 0o777, 0o640)
        self.assertEqual(list(app.iterdir()), [app / "done.html"])
        self.assertFalse((self.root / "output/demo/v001").exists())
        pin = d.promote(self.root, "demo", receipt)
        self.assertEqual(pin["version"], "v001")
        self.assertEqual((app / "assets/style.css").read_text(), "button {}")
        self.assertEqual((self.root / ".workspace/backups/demo/v001/done.html").read_text(), "original")

    def test_fingerprints_work_on_python_without_file_digest(self):
        import hashlib
        path = self.draft / "design.json"
        with patch.object(hashlib, "file_digest", None, create=True):
            self.assertEqual(self.d.digest(path), hashlib.sha256(path.read_bytes()).hexdigest())

    def run_journeys(self, markup, steps):
        site = self.draft / "frontend"
        (site / "index.html").write_text("<main>" + markup + "</main>")
        data = self.d.read(self.draft)
        page = data["pages"][0]
        page.update(regions={"main": "Main"}, flows=[dict(name="Journey", steps=steps)])
        self.d.validate(data)
        with self.d.serving(site) as url:
            return self.d.browser(self.root, url=url, pages=[page], widths=[375], target=str(self.root))

    def test_preview_denies_proxy_tunnels_without_an_error_document(self):
        with self.d.serving(self.draft / "frontend") as url:
            client = HTTPConnection(urlsplit(url).netloc, timeout=2)
            self.addCleanup(client.close)
            client.request("CONNECT", "example.invalid:443")
            response = client.getresponse()
            self.assertEqual((response.status, response.read()), (403, b""))

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_uncovered_controls_at_initial_intermediate_and_final_states_fail(self):
        steps = [{"click": "#show"}, {"visible": "#ready"}, {"click": "#hide"}, {"hidden": "#ready"}]
        for name, control, position in (("food", "<select id=food></select>", "before"),
                                         ("notes", "<textarea id=notes></textarea>", "before"),
                                         ("save", "<button id=save>Save</button>", "during"),
                                         ("share", "<button id=share>Share</button>", "after")):
            with self.subTest(name=name), self.assertRaisesRegex(self.d.Defect, f"Missing journey for {name}"):
                self.run_journeys(f"""
                    {control if position == 'before' else ''}
                    <button id=show onclick="ready.hidden=false">Show</button>
                    <section hidden id=ready>
                      {control if position == 'during' else ''}
                      <button id=hide onclick="ready.hidden=true;end.hidden=false">Close</button>
                    </section>
                    <section hidden id=end>{control if position == 'after' else ''}</section>""", steps)

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_missing_journeys_report_siblings_and_widths_together(self):
        path = self.draft / "frontend/index.html"
        path.write_text(path.read_text() + """
            <button id="role-lecturer">Lecturer</button>
            <button id="role-student">Student</button>""")
        manifest = self.draft / "design.json"
        data = json.loads(manifest.read_text())
        data["pages"][0]["flows"].append(dict(name="Phone lecturer", widths=[375],
            steps=[{"click": "#role-lecturer"}, {"visible": "#role-student"}]))
        manifest.write_text(json.dumps(data))
        with self.assertRaises(self.d.Defect) as failed:
            self.d.preflight(self.root, "demo", "Both roles")
        message = str(failed.exception)
        for width in (375, 768, 1440):
            self.assertIn(f"role-student on index.html at {width}px", message)
        for width in (768, 1440):
            self.assertIn(f"role-lecturer on index.html at {width}px", message)
        self.assertNotIn("role-lecturer on index.html at 375px", message)
        self.assertNotIn("Start on index.html", message)

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_long_journey_failure_keeps_full_local_list_in_failed_capture(self):
        path = self.draft / "frontend/index.html"
        path.write_text(path.read_text() + "".join(
            f'<button id="control-{i}">Action</button>' for i in range(30)))
        with self.assertRaises(self.d.Defect) as failed:
            self.d.preflight(self.root, "demo", "All actions")
        message = str(failed.exception)
        self.assertLessEqual(len(message), 600)
        self.assertIn("control-0 on index.html at 375px", message)
        self.assertIn(".workspace/previews/demo/", message)
        report = self.root / message.split("Full report: ")[-1]
        self.assertEqual(report.name, "failure.txt")
        self.assertIn("control-29 on index.html at 1440px", report.read_text())
        self.assertFalse((report.parent / "design-manifest.json").exists())

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_exercise_revealed_controls_and_select_value(self):
        markup = """
          <button id=show onclick="panel.hidden=false">Show</button>
          <section id=panel hidden><textarea id=notes></textarea>
          <select id=color onchange="save.disabled=false"><option>Red<option>Blue</select>
          <button disabled id=save onclick="result.textContent=notes.value+color.value">Save</button>
          <p id=result></p></section>"""
        steps = [{"click": "#show"}, {"fill": "#notes", "value": "Choose "},
                 {"select": "#color", "value": "Blue"}, {"click": "#save"},
                 {"visible": "#result", "text": "Choose Blue"}]
        self.assertEqual(len(self.run_journeys(markup, steps)["pages"][0]["states"]), 2)

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_navigation_and_popups_cannot_contact_even_another_loopback_server(self):
        hits = []
        class Other(BaseHTTPRequestHandler):
            def do_GET(self):
                hits.append(self.path)
                self.send_response(200)
                self.end_headers()
                self.wfile.write(b"<p>Ready</p>")

            def log_message(self, *args):
                pass

        with ThreadingHTTPServer(("127.0.0.1", 0), Other) as http:
            thread = threading.Thread(target=http.serve_forever, daemon=True)
            thread.start()
            try:
                url = f"http://127.0.0.1:{http.server_port}/leave"
                for action in (f"window.open('{url}')", f"location.href='{url}'"):
                    with self.subTest(action=action):
                        hits.clear()
                        with self.assertRaisesRegex(self.d.Defect, "outside|popup"):
                            self.run_journeys(f"""<button onclick="{action}">Start</button><p>Ready</p>""",
                                              [{"click": "button"}, {"visible": "p", "text": "Ready"}])
                        self.assertEqual(hits, [])
            finally:
                http.shutdown()
                thread.join()

    @unittest.skipUnless(browser_check.chrome() and shutil.which("node"), "Needs local Chrome and Node")
    def test_mobile_navigation_and_desktop_link_reach_the_same_second_page(self):
        (self.draft / "frontend/index.html").write_text("""
          <style>@media(min-width:700px){button{display:none}}
          @media(max-width:699px){a:not(.open){display:none}}</style>
          <main><button onclick="document.querySelector('a').className='open'">Menu</button>
          <a href="done.html">Results</a></main>""")
        manifest = self.draft / "design.json"
        data = json.loads(manifest.read_text())
        destination = [{"click": "a"}, {"visible": "h1", "text": "Results"}]
        data["pages"][0].update(regions={"main": "Navigation"}, flows=[
            dict(name="Phone menu", widths=[375], steps=[{"click": "button"}] + destination),
            dict(name="Wide navigation", widths=[768, 1440], steps=destination)])
        manifest.write_text(json.dumps(data))
        receipt = self.d.preflight(self.root, "demo", "Open results")
        preview = self.d.preview(self.root, "demo", receipt)
        proof = json.loads((preview / "design-manifest.json").read_text())["proof"]
        self.assertEqual([[s["name"] for s in p["states"]] for p in proof["pages"] if p["id"] == "P01"],
                         [["initial", "Phone menu"], ["initial", "Wide navigation"], ["initial", "Wide navigation"]])
        data["pages"][0]["flows"][0]["widths"] = [500]
        with self.assertRaisesRegex(self.d.Defect, "widths"):
            self.d.validate(data)
