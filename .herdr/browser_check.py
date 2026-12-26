"""Run one approved static browser harness with a fresh profile and loopback origin."""
import mimetypes
import re
import shutil
import subprocess
import tempfile
import threading
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import unquote


class BrowserFailure(ValueError):
    def __init__(self, message, *, defect=False):
        super().__init__(message)
        self.defect = defect


def chrome():
    mac = Path("/Applications/Google Chrome.app/Contents/MacOS/Google Chrome")
    return shutil.which("google-chrome") or shutil.which("chromium") or (str(mac) if mac.is_file() else None)


def validate(name):
    if not re.fullmatch(r"tests/(?:[\w-]+/)*[\w-]+(?:\.[\w-]+)*\.html", name):
        raise ValueError("Expected tests/PAGE.html relative to app/")


def handler(root, page, token):
    prefix = "/" + token + "/"

    class Files(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_GET(self):
            url = unquote(self.path.partition("?")[0])
            if not url.startswith(prefix) or self.headers.get("Host") != f"127.0.0.1:{self.server.server_port}":
                return self.send_error(404)
            name = url[len(prefix):]
            path = root / name
            if (any(not part or part.startswith(".") for part in name.split("/"))
                    or path.resolve() != path or not path.is_file()
                    or ".env" in name or path.suffix.lower() in (".pem", ".jks", ".keystore")):
                return self.send_error(404)
            data = path.read_bytes()
            if name == page:
                # Record only the final output element, never text from scripts or the app.
                data += ("""<script>
                window.addEventListener('load', () => {
                  const out = document.querySelector('#output');
                  if (!out) return;
                  const record = () => document.documentElement.setAttribute(
                    'data-result-TOKEN', encodeURIComponent(out.textContent.trim()));
                  new MutationObserver(record).observe(out, {childList:true, subtree:true, characterData:true});
                  const button = document.querySelector('#run');
                  if (button) button.click();
                });
                </script>""".replace("TOKEN", token)).encode()
            self.send_response(200)
            self.send_header("Content-Type", mimetypes.guess_type(name)[0] or "application/octet-stream")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

    return Files


def run(root, page):
    validate(page)
    path = root / page
    if path.resolve() != path or not path.is_file():
        raise BrowserFailure(f"Missing or unsafe harness: {page}")
    executable = chrome()
    if not executable:
        raise BrowserFailure("Chrome or Chromium required")
    token = uuid.uuid4().hex
    try:
        with tempfile.TemporaryDirectory() as profile, ThreadingHTTPServer(
                ("127.0.0.1", 0), handler(root, page, token)) as server:
            thread = threading.Thread(target=server.serve_forever, daemon=True)
            thread.start()
            try:
                result = subprocess.run([
                    executable, "--headless", "--no-first-run", "--disable-background-networking",
                    "--disable-sync", f"--user-data-dir={profile}", "--virtual-time-budget=30000",
                    "--dump-dom", f"http://127.0.0.1:{server.server_port}/{token}/{page}"],
                    capture_output=True, text=True, errors="replace", timeout=90)
            finally:
                server.shutdown()
                thread.join()
    except (OSError, subprocess.TimeoutExpired) as error:
        raise BrowserFailure(f"Chrome could not complete: {type(error).__name__}") from error
    match = re.search(fr'data-result-{token}="([^"]*)"', result.stdout)
    if result.returncode or not match:
        raise BrowserFailure(f"{page} produced no browser result (exit {result.returncode})")
    report = unquote(match[1]).strip()
    if re.search(r"(?im)^\s*FAIL:", report):
        raise BrowserFailure(report[:1000], defect=True)
    if not report or len(report) > 1200 or not all(
            re.fullmatch(r"PASS:\s*\S.*", line) for line in report.splitlines()):
        raise BrowserFailure(f"Expected concise PASS lines in #output: {report[:200]}")
    return report
