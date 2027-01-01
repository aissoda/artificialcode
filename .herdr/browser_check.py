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

REPORT_LIMIT = 1200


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


# Observe completion of the harness's direct click handler, including a returned
# promise. A DOM observer alone also sees unrelated initialization messages.
DRIVER = b"""<script>
(() => {
  const proto = HTMLButtonElement.prototype;
  const add = proto.addEventListener;
  let running = false;
  const calls = [];
  function track(fn) {
    return function(event) {
      if (!running || this.id !== 'run') return fn.call(this, event);
      try {
        const result = fn.call(this, event);
        calls.push(Promise.resolve(result));
        return result;
      } catch (error) {
        calls.push(Promise.reject(error));
      }
    };
  }
  proto.addEventListener = function(type, fn, options) {
    if (type === 'click' && this.id === 'run' && typeof fn === 'function') fn = track(fn);
    return add.call(this, type, fn, options);
  };
  window.addEventListener('load', async () => {
    delete proto.addEventListener;
    const button = document.querySelector('button#run:enabled');
    const out = document.querySelector('#output');
    if (!button || !out) return;
    if (button.onclick) button.onclick = track(button.onclick);
    out.textContent = '';
    running = true;
    button.click();
    running = false;
    if (calls.length !== 1) return;
    await calls[0];
    document.documentElement.setAttribute('data-result-TOKEN', encodeURIComponent(out.textContent.trim()));
  }, {once:true});
})();
</script>"""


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
                data = re.sub(rb"(?i)(?=<script\b)", lambda _: DRIVER.replace(b"TOKEN", token.encode()),
                              data, count=1)
            self.send_response(200)
            self.send_header("Content-Type", mimetypes.guess_type(name)[0] or "application/octet-stream")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

    return Files


def run(root, page, *, evidence=None):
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
    report = unquote(match[1])
    if evidence is not None:
        evidence["browser"] = report
    return browser_report(report)


def browser_report(text):
    """Validate every line before shortening successful evidence for review."""
    report = text.strip()
    lines = report.splitlines()
    for index, line in enumerate(lines):
        if line.lstrip().upper().startswith("FAIL:"):
            raise BrowserFailure("\n".join(lines[index:])[:1000], defect=True)
    if not lines or not all(re.fullmatch(r"PASS:\s*\S.*", line) for line in lines):
        raise BrowserFailure(f"Expected PASS lines in #output: {report[:200]}")
    if len(report) <= REPORT_LIMIT:
        return report

    # Keep both initial and final checks visible, with room for each label.
    sample = lines if len(lines) <= 40 else lines[:20] + lines[-20:]
    notice = f"PASS: {len(lines)} lines reported [shortened; showing {len(sample)}]"
    width = (REPORT_LIMIT - len(notice)) // len(sample) - 1
    summary = [notice]
    for line in sample:
        line = "PASS: " + line[5:].strip()
        summary.append(line if len(line) <= width else line[:width-1] + "…")
    return "\n".join(summary)
