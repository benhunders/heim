# Heim TV remote

Run this dashboard on a **trusted machine on the same tailnet as the TV**. The host needs Python 3.9+ and an already authorized, connected ADB device. Check that the configured serial appears as `device` in the output of `adb devices`. Pillow is optional. With it, the server sends JPEGs up to 1280 × 720. Otherwise it sends the original PNGs.

## Start in dry-run mode

**Live controls are the default when `DRY_RUN` is unset.** Start with `DRY_RUN=1` first so you can check the dashboard without interrupting anyone watching. From the repository root in Bash, enter a strong, unique password at the prompt.

```bash
cd tools/remote-dashboard
read -rsp 'Dashboard password: ' DASHBOARD_PASSWORD
echo
export DASHBOARD_PASSWORD
export ADB_SERIAL='<tv-ip-or-tailnet-host>:5555'   # your TV's address, e.g. 192.168.1.50:5555
DRY_RUN=1 python3 server.py
```

Open [the local dashboard](http://127.0.0.1:8780) and sign in. Check for the **Dry run** badge. Screen captures, app discovery, settings reads and status requests still use the real TV. Every key, launch, settings change and confirmed reboot instead prints the proposed command to the server console and returns it to the browser. The settings controls revert to their actual values.

Stop with Ctrl+C. To enable **live controls**, run `DRY_RUN=0 python3 server.py`. Changes take effect immediately. Reboot also requires a confirmation dialog and the server checks for `{"confirm":"reboot"}`.

## Configuration

| Environment variable | Default | Purpose |
| --- | --- | --- |
| `DASHBOARD_PASSWORD` | Required | Startup fails below 12 characters. |
| `DASHBOARD_HOST` | `127.0.0.1` | Listen address on the dashboard host. |
| `DASHBOARD_PORT` | `8780` | HTTP port. |
| `DRY_RUN` | `0` | Set exactly `1` to simulate all controls. |
| `ADB_BIN` | `adb` | ADB executable. Defaults to `adb` on PATH; set a full path if needed. |
| `ADB_SERIAL` | `<tv-ip-or-tailnet-host>:5555` | Target passed to `adb -s`. Set it to your TV's address, for example `192.168.1.50:5555` or `my-tv.example-tailnet.ts.net:5555`. |
| `HEIM_STATUS_URL` | `http://<host from ADB_SERIAL>:8765/status` | Set to the TV's Tailscale IP URL if needed. Only use a trusted Heim endpoint. |
| `HEIM_STATUS_TOKEN` | Read on demand via ADB | Bearer token for Heim. If unset, the server reads `settings get secure heim_support_token`. |

## Private access

Keep this off the public internet. Anyone with access and the password can see the screen and control the TV. Keep passwords and tokens out of files, shell history and logs.

- For phone access, keep the loopback binding and optionally use `tailscale serve` on the **dashboard host** to serve the local port over private HTTPS. Open that host's Serve URL from the phone on the tailnet. Preserve the browser's Host header when reverse proxying.
- Alternatively, bind `DASHBOARD_HOST` to the host's Tailscale IPv4 address and visit `http://<dashboard-host-tailnet-ip>:8780` over the tailnet. Restrict access to trusted devices. The Python server itself uses plain HTTP.
- Sessions expire after 12 hours or on server restart. Sign out on shared devices. The browser uses an HttpOnly, SameSite=Strict cookie. JSON POSTs require an Origin matching the request host and reject cross-site fetches. The Heim token stays on the server.

## What to expect

The screen refreshes about every 1.6 seconds. Foreground and playback information refresh independently about every 2 seconds. Each poll waits for its previous request to finish on slower links. Pause stops new screen requests. Some apps omit media titles. **DRM-protected video**, including Netflix, can appear black in ADB captures while playing normally on the TV. The dark-screen hint is a heuristic.

Settings shows Heim status separately from Android's screen timeout and screensaver. If status is unavailable, check the TV's tailnet address, port and token. ADB controls and settings can still work independently.

Run `python3 -m unittest -v` in this directory. Tests use a fake ADB runner and mock Heim responses, so they require no TV or credentials.
