"""Local, versioned web approvals. Only the controller can publish a reference."""
import hashlib
import html
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import uuid
from contextlib import contextmanager
from http.server import ThreadingHTTPServer
from pathlib import Path

import browser_check

WIDTHS = [375, 768, 1440]
ASSETS = {".html", ".css", ".js", ".mjs", ".json", ".png", ".webp", ".jpeg", ".jpg",
          ".gif", ".woff", ".woff2", ".svg", ".ico", ".avif", ".ttf", ".webmanifest"}


class Defect(ValueError):
    """Reproducible design or interaction failure, eligible for repair."""


def safe(path):
    if path.resolve() != path:
        raise ValueError("Unsafe design path")
    return path


def directory(root, app):
    if not re.fullmatch(r"[a-z][a-z0-9]*(-[a-z0-9]+)*", app):
        raise ValueError("Expected a local application slug")
    return safe(root / ".workspace/drafts" / app)


def files(folder):
    safe(folder)
    if not folder.is_dir():
        raise Defect(f"Missing {folder.name} directory")
    for path in sorted(folder.rglob("*")):
        if path.is_symlink() or path.name.startswith(".") or ".env" in path.name.lower():
            raise ValueError("Unsafe design file")
        if path.is_dir():
            continue
        if not path.is_file() or path.stat().st_nlink != 1 or path.suffix.lower() in (
                ".pem", ".jks", ".key", ".keystore"):
            raise ValueError("Unexpected design file")
        yield path


def digest(path):
    result = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(65536), b""):
            result.update(chunk)
    return result.hexdigest()


def fingerprint(folder):
    rows = [(str(p.relative_to(folder)), digest(p)) for p in files(folder)]
    return hashlib.sha256(json.dumps(rows).encode()).hexdigest()


def validate(data):
    def text(value):
        return isinstance(value, str) and bool(value.strip())

    if not (isinstance(data, dict) and text(data.get("rules"))
            and isinstance(data.get("pages"), list) and data["pages"]
            and isinstance(data.get("milestones"), list) and data["milestones"]):
        raise Defect("design.json needs rules, pages and milestones")
    ids, covered = set(), set()
    for page in data["pages"]:
        if (not isinstance(page, dict) or not all(text(page.get(k)) for k in
                ("id", "title", "path", "instructions"))
                or not re.fullmatch(r"P[0-9]{2,4}", page["id"]) or page["id"] in ids
                or not re.fullmatch(r"(?:[\w-]+/)*[\w.-]+\.html(?:[?#][\w./=?&#-]+)?", page["path"])
                or not page.get("regions") or not isinstance(page["regions"], dict)
                or not all(text(k) and text(v) for k, v in page["regions"].items())
                or not isinstance(page.get("flows"), list)):
            raise Defect("Each page needs a unique Pnn id, local HTML path, title, regions, instructions and flows")
        ids.add(page["id"])
        for flow in page["flows"]:
            if not (isinstance(flow, dict) and text(flow.get("name"))
                    and isinstance(flow.get("steps"), list) and len(flow["steps"]) >= 2):
                raise Defect("Each flow needs a name and steps")
            widths = flow.get("widths", WIDTHS)
            if not isinstance(widths, list) or not widths or any(w not in WIDTHS for w in widths):
                raise Defect("Journey widths must be a nonempty subset of 375, 768 and 1440")
            for step in flow["steps"]:
                if (not isinstance(step, dict) or len(set(step) & {"click", "fill", "press", "visible", "hidden"}) != 1
                        or not all(text(v) for v in step.values()) or ("fill" in step and "value" not in step)
                        or set(step) - {"click", "fill", "value", "press", "visible", "hidden", "text"}):
                    raise Defect("Use click, fill + value, press, visible [+ text] or hidden steps")
            if not (set(flow["steps"][-1]) & {"visible", "hidden"}
                    and any(set(s) & {"click", "fill", "press"} for s in flow["steps"])):
                raise Defect("Each journey needs an action and a final observable result")
    for item in data["milestones"]:
        if (not isinstance(item, dict) or not text(item.get("goal")) or not item.get("pages")
                or not isinstance(item["pages"], list) or not all(text(i) and i in ids for i in item["pages"])):
            raise Defect("Every milestone needs a goal and valid page IDs")
        covered.update(item["pages"])
    if covered != ids:
        raise Defect("Unscheduled pages: " + ", ".join(sorted(ids - covered)))
    return data


def server(site, token):
    class Static(browser_check.handler(site, None, token)):
        def end_headers(self):
            self.send_header("Content-Security-Policy",
                             "default-src 'self' data:; script-src 'self' 'unsafe-inline'; "
                             "style-src 'self' 'unsafe-inline'; connect-src 'self'; object-src 'none'; "
                             "frame-src 'none'; worker-src 'none'; form-action 'self'; base-uri 'none'")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("Cache-Control", "no-store")
            super().end_headers()
    return ThreadingHTTPServer(("127.0.0.1", 0), Static)


@contextmanager
def serving(site):
    token = uuid.uuid4().hex
    with server(site, token) as http:
        thread = threading.Thread(target=http.serve_forever, daemon=True)
        thread.start()
        try:
            yield f"http://127.0.0.1:{http.server_port}/{token}/"
        finally:
            http.shutdown()
            thread.join()


def browser(root, **request):
    chrome = browser_check.chrome()
    if not chrome or not shutil.which("node"):
        raise ValueError("Local Chrome and Node are required")
    with tempfile.TemporaryDirectory(dir=root / ".workspace") as profile:
        command = ["node", str(Path(__file__).with_name("capture.mjs"))]
        result = subprocess.run(command, input=json.dumps(dict(request, chrome=chrome, profile=profile)),
                                capture_output=True, text=True, timeout=300)
        if result.returncode:
            raise ValueError("Chrome driver failed: " + result.stderr[:250])
        report = json.loads(result.stdout)
        if "failure" in report:
            raise Defect(report["failure"])
        return report


def capture(root, site, pages, target):
    for page in pages:
        path = safe(site / re.split("[?#]", page["path"])[0])
        if not path.is_file():
            raise Defect("Missing page " + page["path"])
    with serving(site) as url:
        return browser(root, url=url, pages=pages, widths=WIDTHS, target=str(target))


def read(folder):
    try:
        return validate(json.loads((folder / "design.json").read_text()))
    except (KeyError, TypeError, FileNotFoundError, json.JSONDecodeError) as error:
        raise Defect(f"Invalid or missing design.json: {error}") from error


def destinations(root, app, site):
    target = safe(root / "applications" / app / "app")
    result = {}
    for path in files(site):
        name = path.relative_to(site)
        if (name.parts[0] in ("tests", "config", "docs", "node_modules")
                or path.name in ("package.json", "package-lock.json", "opencode.json")
                or path.suffix.lower() not in ASSETS):
            raise Defect(f"Expected a static frontend asset: {name}")
        dest = safe(target / name)
        if dest.exists() and (not dest.is_file() or dest.stat().st_nlink != 1):
            raise ValueError(f"Unsafe destination {name}")
        result[str(name)] = digest(dest) if dest.exists() else None
    return result


def preflight(root, app, wireframe):
    folder = directory(root, app)
    stamp = fingerprint(folder)
    data = read(folder)
    site = folder / "frontend"
    targets = destinations(root, app, site)
    key = uuid.uuid4().hex
    store = safe(root / ".workspace/previews" / app / key)
    store.mkdir(parents=True, mode=0o700)
    shutil.copytree(site, store / "frontend")
    proof = capture(root, store / "frontend", data["pages"], store)
    if stamp != fingerprint(folder) or fingerprint(site) != fingerprint(store / "frontend"):
        raise ValueError("Draft changed during preflight")
    record = dict(data, wireframe=wireframe, targets=targets, source=stamp, proof=proof)
    (store / "design-manifest.json").write_text(json.dumps(record, ensure_ascii=False, indent=2))
    return dict(key=key, digest=fingerprint(store), source=stamp, pages=len(data["pages"]),
                replace=[name for name, old in targets.items() if old is not None])


def preview(root, app, receipt):
    draft = directory(root, app)
    if not re.fullmatch("[a-f0-9]{32}", receipt["key"]):
        raise ValueError("Invalid preview")
    folder = safe(root / ".workspace/previews" / app / receipt["key"])
    if fingerprint(folder) != receipt["digest"] or fingerprint(draft) != receipt["source"]:
        raise ValueError("Reviewed preview changed; repeat mockup review")
    return folder


def documents(record):
    esc = html.escape
    style = """<meta charset=utf-8><style>@page{size:A4;margin:16mm}
      body{font:14px/1.45 system-ui;color:#222;overflow-wrap:anywhere}h1{font-size:22px}
      p{white-space:pre-wrap}svg{width:100%;max-height:320px;border:1px solid #aaa}
      li{margin-bottom:6px}</style>"""
    yield "Design-Rules.pdf", style + "<h1>Shared design rules</h1><p>" + esc(record["rules"]) + "</p>"
    for page in record["pages"]:
        name = page["id"] + "-" + (re.sub(r"[^\w]+", "-", page["title"]).strip("-")[:60] or "Page")
        view = next(p for p in record["proof"]["pages"] if p["id"] == page["id"] and p["width"] == 1440)
        boxes = []
        for number, (x, y, w, h) in enumerate(view["regions"], 1):
            boxes.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="none" stroke="#555" '
                         f'stroke-width="2"/><text x="{x+3}" y="{y+20}" font-size="22">{number}</text>')
        skeleton = f'<svg viewBox="0 0 1440 {view["height"]}">' + "".join(boxes) + "</svg>"
        labels = "".join("<li>" + esc(label) + "</li>" for label in page["regions"].values())
        actions = "".join("<li>" + esc(f["name"]) + "</li>" for f in page["flows"])
        yield name + ".pdf", (style + f"<h1>{esc(page['id'])} · {esc(page['title'])}</h1>"
                              + skeleton + f"<ol>{labels}</ol><p>{esc(page['instructions'])}</p><ul>{actions}</ul>")


def promote(root, app, receipt):
    store = preview(root, app, receipt)
    site = store / "frontend"
    record = json.loads((store / "design-manifest.json").read_text())
    parent = safe(root / "output" / app)
    parent.mkdir(parents=True, exist_ok=True)
    number = 1 + max((int(p.name[1:]) for p in parent.iterdir() if re.fullmatch("v[0-9]+", p.name)), default=0)
    folder = safe(parent / f"v{number:03d}")
    with tempfile.TemporaryDirectory(dir=parent) as temp:
        stage = Path(temp) / "release"
        shutil.copytree(store, stage)
        browser(root, documents=dict(documents(record)), target=str(stage))
        if (destinations(root, app, site) != record["targets"] or preview(root, app, receipt) != store
                or fingerprint(stage / "frontend") != fingerprint(site)):
            raise ValueError("Approved files or destinations changed")
        # Keep a local copy of every overwritten file, separate from published references.
        backup = safe(root / ".workspace/backups" / app / folder.name)
        targets = [(site / name, safe(root / "applications" / app / "app" / name))
                   for name in record["targets"]]
        for name, (_, dest) in zip(record["targets"], targets):
            if dest.exists():
                saved = safe(backup / name)
                saved.parent.mkdir(parents=True, exist_ok=True)
                with saved.open("xb") as stream:
                    stream.write(dest.read_bytes())
        stage.rename(folder)
        for src, dest in targets:
            dest.parent.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(dir=dest.parent, delete=False) as f:
                f.write(src.read_bytes())
            os.replace(f.name, dest)
    return dict(version=folder.name, digest=fingerprint(folder))


def checked(root, app, pin):
    directory(root, app)
    if not re.fullmatch("v[0-9]{3,}", pin["version"]):
        raise ValueError("Invalid reference version")
    folder = safe(root / "output" / app / pin["version"])
    if fingerprint(folder) != pin["digest"]:
        raise ValueError("Approved design changed; inspect reference")
    return json.loads((folder / "design-manifest.json").read_text())


def verify(root, app, pin, index):
    record = checked(root, app, pin)
    ids = record["milestones"][index]["pages"]
    final = index + 1 == len(record["milestones"])
    pages = [p for p in record["pages"] if final or p["id"] in ids]
    reference = {(p["id"], p["width"]): p for p in record["proof"]["pages"]}
    results = safe(root / ".workspace/comparisons" / app / uuid.uuid4().hex)
    results.mkdir(parents=True)
    report = capture(root, root / "applications" / app / "app", pages, results)
    if report["browser"] != record["proof"]["browser"]:
        raise ValueError("Chrome version changed; verify environment before comparing")
    if len(report["pages"]) != len(pages) * len(WIDTHS):
        raise ValueError("Incomplete Chrome evidence")
    for page in report["pages"]:
        expected = reference[page["id"], page["width"]]
        if expected != page:
            reason = "layout" if page["regions"] != expected["regions"] else "visual"
            raise Defect(f"{page['id']} {page['width']}px {reason} mismatch; compare {results.relative_to(root)}")
    shutil.rmtree(results)
    return report


def open_preview(root, app, receipt):
    """Serve the frozen sample site only. The child exits after thirty minutes."""
    folder = preview(root, app, receipt)
    child = subprocess.Popen([sys.executable, "-B", __file__, str(folder / "frontend")],
                             cwd=root, start_new_session=True, stdin=subprocess.DEVNULL,
                             stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
    with child.stdout:
        url = child.stdout.readline().strip()
    if not url.startswith("http://127.0.0.1:"):
        raise ValueError("Could not start local preview")
    return url


if __name__ == "__main__":
    base = Path(__file__).resolve().parents[1] / ".workspace/previews"
    site = safe(Path(sys.argv[1]))
    if not site.is_relative_to(base) or site.name != "frontend" or not site.is_dir():
        raise SystemExit("Expected an isolated preview")
    with serving(site) as address:
        print(address, flush=True)
        time.sleep(1800)
