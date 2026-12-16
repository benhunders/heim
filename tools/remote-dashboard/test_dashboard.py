"""No TV or ADB required. Every TV uses a fake runner."""

import contextlib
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
            return b"""2 activities found:
                Activity #0:
                  com.netflix.ninja/.MainActivity
                Activity #1:
                  org.example.app_2/org.example.App
                bogus;pkg/.Main
            """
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

    def test_launch_requires_valid_and_listed_package(self):
        self.assertEqual(self.tv.apps(), {"com.netflix.ninja": "Netflix", "org.example.app_2": "org.example.app_2"})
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

    def test_dumpsys(self):
        self.assertEqual(foreground(" topResumedActivity=ActivityRecord{abc u0 com.navadeep.kanso.tv/.Main t62}"), "Heim")
        self.assertIsNone(foreground("topResumedActivity=null"))
        paused = "package=com.one\n state=PlaybackState {state=PAUSED(2)}\n metadata: description=Old"
        self.assertIsNone(now_playing(paused))
        playing = "\n package=com.two\n state=PlaybackState {state=PLAYING(3), position=0}\n metadata: size=3, description=Show, null, null"
        self.assertEqual(now_playing(paused + playing), "Show")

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
