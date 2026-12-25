"""Read TV state and keep all changes behind one dry-run gate."""

import http.client
import io
import json
import os
import re
import shlex
import subprocess
from urllib.parse import urlsplit

try:
    from PIL import Image
except ImportError:
    Image = None


KEYS = {
    "up": "DPAD_UP", "down": "DPAD_DOWN", "left": "DPAD_LEFT", "right": "DPAD_RIGHT",
    "ok": "DPAD_CENTER", "back": "BACK", "home": "HOME",
    "louder": "VOLUME_UP", "quieter": "VOLUME_DOWN", "mute": "VOLUME_MUTE",
}
TIMEOUTS = (60000, 300000, 600000, 900000, 1800000, 3600000)
LEANBACK = "android.intent.category.LEANBACK_LAUNCHER"
PACKAGE = re.compile(r"[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z][A-Za-z0-9_]*)+")
LABELS = {
    "com.navadeep.kanso.tv": "Heim",
    "com.android.gallery3d": "Gallery",
    "com.android.tv.settings": "TV Settings",
    "com.android.vending": "Play Store",
    "com.google.android.apps.tv.launcherx": "Google TV",
    "com.google.android.play.games": "Play Games",
    "com.google.android.videos": "Play Movies & TV",
    "com.google.android.youtube.tv": "YouTube",
    "com.google.android.youtube.tvmusic": "YouTube Music",
    "com.netflix.ninja": "Netflix",
    "com.tailscale.ipn": "Tailscale",
    "no.nrk.tv": "NRK TV",
}
STATUS_FIELDS = ("deviceName", "versionName", "versionCode", "uptimeSeconds",
                 "tailscaleIp", "wirelessDebugging", "legacyAdb5555", "adbTlsPort")


class TVError(Exception):
    pass


def run_adb(command):
    # A full-resolution PNG can take longer to transfer over the tailnet.
    timeout = 25 if command[3] == "exec-out" else 12
    try:
        return subprocess.run(command, capture_output=True, timeout=timeout, check=True).stdout
    except (OSError, subprocess.SubprocessError):
        raise TVError("ADB failed. Check the TV connection.") from None


def foreground(dump, labels=LABELS):
    match = re.search(r"topResumedActivity=.*?[ \t]([\w.]+)/", dump)
    if match:
        package = match[1]
        return labels.get(package, package)


def now_playing(dump, labels=LABELS):
    for session in re.split(r"(?m)^\s*package=", dump)[1:]:
        if re.search(r"(?m)^\s*active=false", session):
            continue
        if not re.search(r"(?m)^\s*state=PlaybackState\s*\{state=(?:PLAYING\(3\)|3\b)", session):
            continue
        description = re.search(r"(?m)^\s*metadata[^\n]*?\s*description=([^\n]+)", session)
        if description:
            # Android renders MediaDescription as title, subtitle, description.
            # Split from the right so a title can itself contain a comma.
            title = description[1].strip().rsplit(", ", 2)[0]
            if title and title != "null":
                return title
        package = session.partition("\n")[0].strip()
        return labels.get(package, package)


class TV:
    def __init__(self, runner=run_adb, *, dry_run=False):
        serial = os.getenv("ADB_SERIAL", "<tv-ip-or-tailnet-host>:5555")
        self.adb = [os.getenv("ADB_BIN", "adb"), "-s", serial]
        host = serial.rsplit(":", 1)[0]
        self.status_url = os.getenv("HEIM_STATUS_URL", f"http://{host}:8765/status")
        self.dry_run = dry_run
        self.run = runner
        self.labels = LABELS

    def shell(self, *args):
        return self.run([*self.adb, "shell", *args]).decode(errors="replace").strip()

    def screen(self):
        png = self.run([*self.adb, "exec-out", "screencap", "-p"])
        if not png.startswith(b"\x89PNG"):
            raise TVError("Screen unavailable.")
        if not Image:
            return "image/png", png
        try:
            with Image.open(io.BytesIO(png)) as image:
                image.thumbnail((1280, 720))
                output = io.BytesIO()
                image.convert("RGB").save(output, "JPEG", quality=83)
                return "image/jpeg", output.getvalue()
        except OSError:
            raise TVError("Incomplete screen capture.") from None

    def state(self):
        return {
            "foreground": foreground(self.shell("dumpsys", "activity", "activities"), self.labels),
            "playing": now_playing(self.shell("dumpsys", "media_session"), self.labels),
            "dryRun": self.dry_run,
        }

    def apps(self):
        output = self.shell("cmd", "package", "query-activities",
                            "-a", "android.intent.action.MAIN", "-c", LEANBACK)
        apps = {}
        for activity in re.split(r"(?m)^\s*Activity #\d+:", output)[1:]:
            match = re.search(r"(?m)^\s*packageName=(\S+)", activity)
            if not match or not PACKAGE.fullmatch(match[1]):
                continue
            package = match[1]
            # The activity or its ApplicationInfo may supply a literal label.
            names = re.findall(r"(?m)\bnonLocalizedLabel=(.*?)(?: icon=|$)", activity)
            name = next((n for n in names if n and n != "null"), package)
            apps[package] = LABELS.get(package, name)
        # Publish one snapshot for state polls. Launch still checks a fresh list.
        self.labels = {**LABELS, **apps}
        return apps

    def status(self):
        # Never forward credentials through a redirect or an HTTP proxy.
        try:
            url = urlsplit(self.status_url)
            token = os.getenv("HEIM_STATUS_TOKEN") or self.shell(
                "settings", "get", "secure", "heim_support_token")
            if not token or token == "null" or not url.hostname or url.scheme not in ("http", "https"):
                return None
            client = http.client.HTTPSConnection if url.scheme == "https" else http.client.HTTPConnection
            connection = client(url.hostname, url.port, timeout=6)
            try:
                connection.request("GET", url.path or "/", headers={"Authorization": f"Bearer {token}"})
                response = connection.getresponse()
                if response.status == 200:
                    data = json.loads(response.read(16384))
                    if isinstance(data, dict):
                        return {key: data.get(key) for key in STATUS_FIELDS}
            finally:
                connection.close()
        except (TVError, OSError, http.client.HTTPException, ValueError):
            return None

    def settings(self):
        return {
            "timeout": self.shell("settings", "get", "system", "screen_off_timeout"),
            "timeouts": TIMEOUTS,
            "screensaver": self.shell("settings", "get", "secure", "screensaver_enabled"),
            "heim": self.status(),
        }

    def control(self, action, data):
        if action == "key":
            key = data.get("key")
            if key == "menu":
                # Long-press Select opens the focused tile's menu in Heim.
                args = ["shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER"]
            elif isinstance(key, str) and key in KEYS:
                args = ["shell", "input", "keyevent", "KEYCODE_" + KEYS[key]]
            else:
                raise ValueError
        elif action == "launch":
            package = data.get("package")
            if not isinstance(package, str) or not PACKAGE.fullmatch(package) or package not in self.apps():
                raise ValueError
            args = ["shell", "monkey", "-p", package, "-c", LEANBACK, "1"]
        elif action == "timeout":
            value = data.get("ms")
            if type(value) is not int or value not in TIMEOUTS:
                raise ValueError
            args = ["shell", "settings", "put", "system", "screen_off_timeout", str(value)]
        elif action == "screensaver":
            enabled = data.get("enabled")
            if not isinstance(enabled, bool):
                raise ValueError
            args = ["shell", "settings", "put", "secure", "screensaver_enabled", "1" if enabled else "0"]
        elif action == "reboot" and data.get("confirm") == "reboot":
            args = ["reboot"]
        else:
            raise ValueError

        command = self.adb + args
        if self.dry_run:
            print("DRY RUN", shlex.join(command), flush=True)
            return {"dryRun": True, "command": command}
        self.run(command)
        return {"dryRun": False}
