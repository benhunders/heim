"""Private, single-user Heim remote. Run with python3 server.py."""

import json
import os
import secrets
import threading
import time
from http.cookies import SimpleCookie, CookieError
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from tv import TV, TVError


ASSETS = {"/": ("index.html", "text/html"), "/style.css": ("style.css", "text/css"),
          "/app.js": ("app.js", "text/javascript")}
SESSION_SECONDS = 12 * 60 * 60


class Dashboard(ThreadingHTTPServer):
    def __init__(self, address, tv, password):
        if not password or len(password) < 12:
            raise ValueError("Set DASHBOARD_PASSWORD to at least 12 characters.")
        self.password = password.encode()
        self.tv = tv
        self.sessions = {}
        self.lock = threading.Lock()
        super().__init__(address, Handler)

    def login(self, password):
        if not isinstance(password, str) or not secrets.compare_digest(password.encode(), self.password):
            return None
        session = secrets.token_hex(32)
        with self.lock:
            if len(self.sessions) >= 32:
                self.sessions.pop(next(iter(self.sessions)))
            self.sessions[session] = time.monotonic() + SESSION_SECONDS
        return session


class Handler(BaseHTTPRequestHandler):
    timeout = 15

    def log_message(self, *args):
        pass  # Don't log request data.

    def reply(self, body, status=200, mime="application/json", cookie=None):
        if mime == "application/json":
            body = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", mime)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Content-Security-Policy", "default-src 'self'; img-src 'self' blob:; "
                         "frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
        if cookie is not None:
            secure = "; Secure" if self.headers.get("Origin", "").startswith("https://") else ""
            age = SESSION_SECONDS if cookie else 0
            self.send_header("Set-Cookie", f"heim={cookie}; Path=/; Max-Age={age}; "
                             f"HttpOnly; SameSite=Strict{secure}")
        self.end_headers()
        self.wfile.write(body)

    def session(self):
        try:
            cookie = SimpleCookie(self.headers.get("Cookie", "")).get("heim")
        except CookieError:
            return None
        if cookie and self.server.sessions.get(cookie.value, 0) > time.monotonic():
            return cookie.value

    def do_GET(self):
        tv = self.server.tv
        if self.path in ASSETS:
            name, mime = ASSETS[self.path]
            return self.reply(Path(__file__).with_name(name).read_bytes(), mime=mime)
        if not self.session():
            return self.reply({"error": "Sign in required."}, 401)
        try:
            if self.path == "/api/session":
                return self.reply({"dryRun": tv.dry_run})
            if self.path == "/api/screen":
                mime, image = tv.screen()
                return self.reply(image, mime=mime)
            reads = {"/api/state": tv.state, "/api/apps": tv.apps, "/api/settings": tv.settings}
            if self.path in reads:
                return self.reply(reads[self.path]())
            self.reply({"error": "Not found."}, 404)
        except TVError as error:
            self.reply({"error": str(error)}, 502)

    def do_POST(self):
        host = self.headers.get("Host")
        origin = self.headers.get("Origin")
        if (not host or origin not in (f"http://{host}", f"https://{host}")
                or self.headers.get("Sec-Fetch-Site", "same-origin") != "same-origin"):
            return self.reply({"error": "Same-origin requests only."}, 403)
        if self.path != "/api/login" and not self.session():
            return self.reply({"error": "Sign in required."}, 401)
        try:
            size = int(self.headers.get("Content-Length", "0"))
            if not 0 < size <= 4096 or self.headers.get_content_type() != "application/json":
                raise ValueError
            data = json.loads(self.rfile.read(size))
            if not isinstance(data, dict):
                raise ValueError
            if self.path == "/api/login":
                session = self.server.login(data.get("password"))
                if not session:
                    return self.reply({"error": "Incorrect password."}, 401)
                return self.reply({}, cookie=session)
            if self.path == "/api/logout":
                with self.server.lock:
                    self.server.sessions.pop(self.session(), None)
                return self.reply({}, cookie="")
            if not self.path.startswith("/api/"):
                raise ValueError
            self.reply(self.server.tv.control(self.path[5:], data))
        except (ValueError, RecursionError):
            self.reply({"error": "Invalid request."}, 400)
        except TVError as error:
            self.reply({"error": str(error)}, 502)


if __name__ == "__main__":
    address = (os.getenv("DASHBOARD_HOST", "127.0.0.1"), int(os.getenv("DASHBOARD_PORT", "8780")))
    tv = TV(dry_run=os.getenv("DRY_RUN") == "1")
    try:
        server = Dashboard(address, tv, os.getenv("DASHBOARD_PASSWORD"))
    except ValueError as error:
        raise SystemExit(str(error))
    print(f"Heim remote on {address[0]}:{address[1]} ({'dry run' if tv.dry_run else 'live controls'})",
          flush=True)
    with server:
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
