"""No TV or ADB required. Every TV uses a fake runner."""

import contextlib
from pathlib import Path
import http.client
import io
import json
import os
import secrets
import threading
import unittest
from unittest.mock import patch

from server import Dashboard
from tv import TV, foreground, now_playing


class FakeADB:
    def __init__(self):
        self.commands = []

    def __call__(self, argv):
        self.commands.append(argv[3:])
        if argv[3:6] == ["shell", "cmd", "package"]:
            return b"""4 activities found:
                Activity #0:
                  ActivityInfo:
                    packageName=com.netflix.ninja
                    labelRes=0x7f0f001e nonLocalizedLabel=null icon=0x0
                Activity #1:
                  ActivityInfo:
                    packageName=org.example.app_2
                    labelRes=0x0 nonLocalizedLabel=null icon=0x0
                Activity #2:
                  ActivityInfo:
                    packageName=org.example.player
                    labelRes=0x0 nonLocalizedLabel=null icon=0x0
                    ApplicationInfo:
                      packageName=org.example.player
                      labelRes=0x0 nonLocalizedLabel=Example Player icon=0x7f0d0000
                Activity #3:
                  ActivityInfo:
                    packageName=bogus;pkg
            """
        if argv[4:6] == ["dumpsys", "activity"]:
            return b"topResumedActivity=ActivityRecord{abc u0 org.example.player/.Main t62}"
        return b""


class TVTests(unittest.TestCase):
    def setUp(self):
        self.adb = FakeADB()
        self.tv = TV(self.adb)

    def test_key_mapping(self):
        expected = dict(up="DPAD_UP", down="DPAD_DOWN", left="DPAD_LEFT", right="DPAD_RIGHT",
                        ok="DPAD_CENTER", back="BACK", home="HOME", louder="VOLUME_UP",
                        quieter="VOLUME_DOWN", mute="VOLUME_MUTE")
        for key, code in expected.items():
            self.tv.control("key", {"key": key})
            self.assertEqual(self.adb.commands[-1], ["shell", "input", "keyevent", "KEYCODE_" + code])
        for bad in ["KEYCODE_POWER", "home; reboot", [], None]:
            with self.assertRaises(ValueError):
                self.tv.control("key", {"key": bad})
        self.assertEqual(len(self.adb.commands), len(expected))

    def test_menu_sends_long_press_select(self):
        self.assertEqual(self.tv.control("key", {"key": "menu"}), {"dryRun": False})
        self.assertEqual(self.adb.commands[-1],
                         ["shell", "input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER"])
        self.tv.control("key", {"key": "ok"})
        self.assertEqual(self.adb.commands[-1], ["shell", "input", "keyevent", "KEYCODE_DPAD_CENTER"])

    def test_menu_dry_run_only_reports_command(self):
        tv = TV(self.adb, dry_run=True)
        before = len(self.adb.commands)
        with contextlib.redirect_stdout(io.StringIO()) as log:
            result = tv.control("key", {"key": "menu"})
        self.assertTrue(result["dryRun"])
        self.assertEqual(result["command"][-4:],
                         ["input", "keyevent", "--longpress", "KEYCODE_DPAD_CENTER"])
        self.assertIn("input keyevent --longpress KEYCODE_DPAD_CENTER", log.getvalue())
        self.assertEqual(len(self.adb.commands), before)

    def test_page_has_menu_button_and_hold_on_ok(self):
        root = Path(__file__).parent
        html = (root / "index.html").read_text()
        self.assertIn('data-key="menu"', html)
        self.assertIn('id="menu"', html)
        script = (root / "app.js").read_text()
        self.assertIn('"pointerdown"', script)
        self.assertIn('{key: "menu"}', script)
        style = (root / "style.css").read_text()
        for rule in ["user-select: none", "-webkit-touch-callout: none", "touch-action: manipulation"]:
            self.assertIn(rule, style)

    def test_launch_requires_valid_and_listed_package(self):
        self.assertEqual(self.tv.apps(), {"com.netflix.ninja": "Netflix", "org.example.app_2": "org.example.app_2",
                                         "org.example.player": "Example Player"})
        for bad in ["bogus;pkg", "com.netflix.ninja\n", "a..b", "org.unlisted", "-p", 123, None]:
            with self.assertRaises(ValueError):
                self.tv.control("launch", {"package": bad})
        self.assertTrue(all(c[1] == "cmd" for c in self.adb.commands))
        self.tv.control("launch", {"package": "org.example.app_2"})
        self.assertEqual(self.adb.commands[-1], ["shell", "monkey", "-p", "org.example.app_2",
                                                "-c", "android.intent.category.LEANBACK_LAUNCHER", "1"])

    def test_invalid_settings_and_reboot(self):
        for action, data in [("timeout", {"ms": -1}), ("timeout", {"ms": "60000"}),
                             ("screensaver", {"enabled": "false"}), ("reboot", {}),
                             ("reboot", {"confirm": True}), ("reboot", {"confirm": "yes"})]:
            with self.assertRaises(ValueError):
                self.tv.control(action, data)
        self.assertFalse(self.adb.commands)
        self.tv.control("reboot", {"confirm": "reboot"})
        self.assertEqual(self.adb.commands, [["reboot"]])

    def test_dry_run_allows_only_reads(self):
        tv = TV(self.adb, dry_run=True)
        for action, data, expected in [
            ("key", {"key": "ok"}, "KEYCODE_DPAD_CENTER"),
            ("launch", {"package": "com.netflix.ninja"}, "monkey"),
            ("timeout", {"ms": 60000}, "screen_off_timeout"),
            ("screensaver", {"enabled": False}, "screensaver_enabled"),
            ("reboot", {"confirm": "reboot"}, "reboot"),
        ]:
            with contextlib.redirect_stdout(io.StringIO()) as log:
                result = tv.control(action, data)
            self.assertTrue(result["dryRun"])
            self.assertIn(expected, result["command"])
            self.assertIn(expected, log.getvalue())
        self.assertEqual(len(self.adb.commands), 1)
        self.assertEqual(self.adb.commands[0][:3], ["shell", "cmd", "package"])
        tv.state()
        self.assertEqual(len(self.adb.commands), 3)

    def test_foreground_labels(self):
        self.assertEqual(foreground(" topResumedActivity=ActivityRecord{abc u0 com.navadeep.kanso.tv/.Main t62}"), "Heim")
        self.assertEqual(foreground("topResumedActivity=ActivityRecord{abc u0 com.android.gallery3d/.Gallery t65}"), "Gallery")
        self.assertIsNone(foreground("topResumedActivity=null"))
        self.assertEqual(self.tv.state()["foreground"], "org.example.player")
        self.tv.apps()
        self.assertEqual(self.tv.state()["foreground"], "Example Player")
        self.assertEqual(sum(cmd[1] == "cmd" for cmd in self.adb.commands), 1)

    def test_idle_media_sessions(self):
        dump = """  Sessions Stack - have 2 sessions:
    BluetoothMediaBrowserService com.google.android.bluetooth/BluetoothMediaBrowserService (userId=0)
      package=com.google.android.bluetooth
      active=false
      state=PlaybackState {state=ERROR(7), position=0, buffered position=0, speed=0.0, updated=24326, actions=0, custom actions=[], active item id=-1, error=Bluetooth audio disconnected}
      metadata: null
      queueTitle=Now Playing, size=0
    Netflix media session com.netflix.ninja/Netflix media session (userId=0)
      package=com.netflix.ninja
      active=false
      state=null
      metadata: null
      queueTitle=null, size=0"""
        self.assertIsNone(now_playing(dump))

    def test_only_active_playing_title(self):
        dump = """  Sessions Stack - have 2 sessions:
    Netflix media session com.netflix.ninja/Netflix media session (userId=0)
      package=com.netflix.ninja
      active=true
      state=PlaybackState {state=PAUSED(2), position=1200, speed=0.0}
      metadata: size=3, description=Old show, null, null
    YouTube com.google.android.youtube.tv/YouTube (userId=0)
      ownerPid=3001, ownerUid=10117, userId=0
      package=com.google.android.youtube.tv
      mediaButtonReceiver=null
      active=true
      flags=3
      state=PlaybackState {state=PLAYING(3), position=8432, buffered position=13000, speed=1.0, updated=52134, actions=519, custom actions=[], active item id=-1, error=null}
      audioAttrs=AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_MOVIE
      volumeType=LOCAL, controlType=ABSOLUTE, max=0, current=0, volumeControlId=null
      metadata: size=6, description=Oslo, Norway, Example Channel, null
      queueTitle=null, size=0"""
        self.assertEqual(now_playing(dump), "Oslo, Norway")
        self.assertIsNone(now_playing(dump.replace("PLAYING(3)", "PAUSED(2)")))
        self.assertIsNone(now_playing(dump.replace("active=true", "active=false")))

    @patch.dict(os.environ, {"HEIM_STATUS_TOKEN": "", "HEIM_STATUS_URL": "http://tv:8765/status"})
    @patch("tv.http.client.HTTPConnection")
    def test_status_uses_token_only_upstream(self, client):
        token = secrets.token_hex()
        tv = TV(lambda argv: token.encode())
        response = client.return_value.getresponse.return_value
        response.status = 200
        response.read.return_value = json.dumps({"deviceName": "TV", "token": token}).encode()
        status = tv.status()
        self.assertEqual(status["deviceName"], "TV")
        self.assertNotIn("token", status)
        headers = client.return_value.request.call_args.kwargs["headers"]
        self.assertTrue(headers["Authorization"] == "Bearer " + token)
        response.status = 401
        self.assertIsNone(tv.status())
        client.return_value.request.side_effect = http.client.RemoteDisconnected()
        self.assertIsNone(tv.status())


class HTTPTests(unittest.TestCase):
    def setUp(self):
        self.password = secrets.token_urlsafe(24)
        self.adb = FakeADB()
        self.server = Dashboard(("127.0.0.1", 0), TV(self.adb), self.password)
        threading.Thread(target=self.server.serve_forever, args=(0.02,), daemon=True).start()
        self.addCleanup(self.server.server_close)
        self.addCleanup(self.server.shutdown)
        self.headers = {"Origin": "http://%s:%d" % self.server.server_address,
                        "Content-Type": "application/json"}

    def request(self, route, data=None, expected=200):
        conn = http.client.HTTPConnection(*self.server.server_address, timeout=2)
        try:
            body = None if data is None else json.dumps(data)
            conn.request("GET" if data is None else "POST", "/api/" + route, body, self.headers)
            response = conn.getresponse()
            response.read()
            self.assertEqual(response.status, expected)
            return response.getheader("Set-Cookie", "")
        finally:
            conn.close()

    def login(self):
        cookie = self.request("login", {"password": self.password})
        self.assertTrue("HttpOnly" in cookie and "SameSite=Strict" in cookie)
        self.headers["Cookie"] = cookie.split(";")[0]

    def test_password_required(self):
        for password in (None, "", "x" * 11):
            with self.assertRaises(ValueError):
                Dashboard(("127.0.0.1", 0), TV(self.adb), password)

    def test_auth_and_logout(self):
        for endpoint in ("state", "screen", "apps", "settings"):
            self.request(endpoint, expected=401)
        self.request("key", {"key": "home"}, 401)
        self.request("login", {"password": "wrong"}, 401)
        self.assertFalse(self.adb.commands)
        self.login()
        self.request("state")
        self.request("logout", {})
        self.request("state", expected=401)

    def test_cross_site_and_confirm(self):
        self.login()
        for overrides in [{"Origin": "http://other.invalid"}, {"Sec-Fetch-Site": "cross-site"},
                          {"Origin": "null"}]:
            with patch.dict(self.headers, overrides):
                self.request("reboot", {"confirm": "reboot"}, 403)
        self.request("reboot", {}, 400)
        self.assertFalse(self.adb.commands)
        self.request("reboot", {"confirm": "reboot"})
        self.assertEqual(self.adb.commands, [["reboot"]])
