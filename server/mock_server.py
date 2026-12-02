"""Tiny REST backend for the Bug Tracker app (standard library only).

Run on your computer:   python server/mock_server.py
Simulate flaky network: python server/mock_server.py --fail-rate 0.5

The Android emulator reaches it at http://10.0.2.2:8080/

Endpoints
  GET    /issues?since=N   issues (incl. deleted tombstones) with revision > N
  PUT    /issues/{id}      create or update an issue (idempotent)
  DELETE /issues/{id}      delete an issue (404 if unknown)
"""
import argparse
import json
import random
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import parse_qs, urlparse

DATA_FILE = Path(__file__).with_name("issues.json")
lock = threading.Lock()
state = {"revision": 0, "issues": {}}
FAIL_RATE = 0.0


def load():
    if DATA_FILE.exists():
        state.update(json.loads(DATA_FILE.read_text()))


def save():
    DATA_FILE.write_text(json.dumps(state, indent=2))


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, body=None):
        payload = b"" if body is None else json.dumps(body).encode()
        self.send_response(code)
        if body is not None:
            self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def _flaky(self):
        if random.random() < FAIL_RATE:
            self._send(503, {"error": "simulated outage"})
            return True
        return False

    def _issue_id(self):
        parts = urlparse(self.path).path.strip("/").split("/")
        return parts[1] if len(parts) == 2 and parts[0] == "issues" else None

    def do_GET(self):
        url = urlparse(self.path)
        if url.path.rstrip("/") != "/issues":
            return self._send(404, {"error": "not found"})
        if self._flaky():
            return
        since = int(parse_qs(url.query).get("since", ["0"])[0])
        with lock:
            changed = [i for i in state["issues"].values() if i["revision"] > since]
        self._send(200, sorted(changed, key=lambda i: i["revision"]))

    def do_PUT(self):
        issue_id = self._issue_id()
        if issue_id is None:
            return self._send(404, {"error": "not found"})
        if self._flaky():
            return
        try:
            body = json.loads(self.rfile.read(int(self.headers.get("Content-Length", 0))))
        except json.JSONDecodeError:
            return self._send(400, {"error": "invalid JSON"})
        if not str(body.get("title", "")).strip():
            return self._send(400, {"error": "title is required"})
        with lock:
            state["revision"] += 1
            body.update(id=issue_id, revision=state["revision"], deleted=False)
            state["issues"][issue_id] = body
            save()
        self._send(200, body)

    def do_DELETE(self):
        issue_id = self._issue_id()
        if self._flaky():
            return
        with lock:
            issue = state["issues"].get(issue_id)
            if issue is None or issue.get("deleted"):
                return self._send(404, {"error": "not found"})
            state["revision"] += 1
            issue.update(deleted=True, revision=state["revision"])  # keep a tombstone for other devices
            save()
        self._send(204)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--fail-rate", type=float, default=0.0, help="fraction of requests answered with 503")
    args = parser.parse_args()
    FAIL_RATE = args.fail_rate
    load()
    print(f"Bug Tracker mock API on http://0.0.0.0:{args.port}  (fail rate {FAIL_RATE:.0%})")
    ThreadingHTTPServer(("0.0.0.0", args.port), Handler).serve_forever()
