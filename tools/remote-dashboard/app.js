const $ = selector => document.querySelector(selector);
const paths = {
  heim: "M3 11 12 3 21 11V20H3ZM8 12v4m4-6v6m4-4v4",
  home: "M3 10 12 3 21 10V21H15V14H9V21H3Z",
  flask: "M9 3h6m-5 0v7L4 20q0 1 1 1h14q1 0 1-1L14 10V3M8 14h8",
  gear: "M10 2h4l.7 2.5 2 .9 2.5-.7 2 3.6-1.8 1.9v3.6l1.8 1.9-2 3.6-2.5-.7-2 .9L14 22h-4l-.7-2.5-2-.9-2.5.7-2-3.6 1.8-1.9v-3.6L2.8 8.3l2-3.6 2.5.7 2-.9ZM15.5 12a3.5 3.5 0 1 1-7 0 3.5 3.5 0 1 1 7 0",
  logout: "M10 4H4v16h6m-1-8h12m-5-5 5 5-5 5",
  tv: "M4 4h16q2 0 2 2v10q0 2-2 2H4q-2 0-2-2V6q0-2 2-2ZM8 21h8",
  remote: "M10 2h4q3 0 3 3v14q0 3-3 3h-4q-3 0-3-3V5q0-3 3-3ZM14 8a2 2 0 1 1-4 0 2 2 0 1 1 4 0M11 14h2m-2 3h2",
  grid: "M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z",
  layers: "M2 8 12 3 22 8 12 13ZM2 12l10 5 10-5M2 16l10 5 10-5",
  music: "M9 17V6L20 3V15M9 17a3 3 0 1 1-6 0 3 3 0 1 1 6 0M20 15a3 3 0 1 1-6 0 3 3 0 1 1 6 0",
  up: "M6 15l6-6 6 6", down: "M6 9l6 6 6-6", left: "M15 6l-6 6 6 6", right: "M9 6l6 6-6 6",
  plus: "M5 12h14M12 5v14", minus: "M5 12h14", pause: "M9 6v12M15 6v12",
  play: "M6 4v16l13-8Z", back: "M10 4 3 11l7 7M3 11h11q7 0 7 8",
  mute: "M3 9h4l5-4v14l-5-4H3ZM16 10l5 5m0-5-5 5",
  refresh: "M21 5v5h-5M3 19v-5h5M4 9a8.5 8.5 0 0 1 17 1M3 14a8.5 8.5 0 0 0 17 1",
  close: "M6 6l12 12M6 18 18 6", launch: "M5 19 19 5M6 5h13v13",
  games: "M7 6h10q3 0 4 5l1 5q0 5-6 0H8q-6 5-6 0l1-5q1-5 4-5ZM6 11h4m-2-2v4m7-1h.2m2-2h.2",
  film: "M3 4h18v16H3ZM7 4v16m10 0V4M3 9h4m10 0h4M3 15h4m10 0h4",
  bag: "M4 8H20L21 21H3ZM8 10V7a4 4 0 0 1 8 0v3",
};

function icon(name) {
  // Paths are local constants. All TV-provided text goes through textContent.
  return `<svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor"
    stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="${paths[name]}"/></svg>`;
}
document.querySelectorAll("[data-icon]").forEach(el => el.innerHTML = icon(el.dataset.icon));

async function api(route, data) {
  const response = await fetch("/api/" + route, data && {
    method: "POST", headers: {"Content-Type": "application/json"}, body: JSON.stringify(data)
  });
  if (response.status === 401 && route !== "login") {
    if (!$("main").hidden) location.reload();
    $("#login").hidden = false;
    $("#password").focus();
    return;
  }
  if (response.ok && route === "screen") return response.blob();
  const result = await response.json();
  if (!response.ok) throw Error(result.error);
  return result;
}

$("#login").onsubmit = async event => {
  event.preventDefault();
  try {
    await api("login", {password: $("#password").value});
    location.reload();
  } catch (error) {
    $("#login small").textContent = error.message;
  }
};
$("#logout").onclick = async () => {
  await api("logout", {});
  location.reload();
};

let paused = false;
function screenStatus(text) {
  $("#status").textContent = text;
  $("#status").classList.toggle("live", text === "Live");
}
$("#pause").onclick = () => {
  paused = !paused;
  $("#pause").innerHTML = paused ? icon("play") + "Resume" : icon("pause") + "Pause";
  screenStatus(paused ? "Paused" : "Connecting");
};

function nearBlack(image) {
  const canvas = document.createElement("canvas");
  canvas.width = 64;
  canvas.height = 36;
  const ctx = canvas.getContext("2d");
  ctx.drawImage(image, 0, 0, 64, 36);
  const pixels = ctx.getImageData(0, 0, 64, 36).data;
  let dark = 0;
  for (let i = 0; i < pixels.length; i += 4) {
    if (Math.max(pixels[i], pixels[i+1], pixels[i+2]) < 22) dark++;
  }
  return dark > 0.94 * 64 * 36;
}

async function screenLoop() {
  const start = Date.now();
  if (!paused && !document.hidden) {
    const img = $("#frame img");
    try {
      const frame = await api("screen");
      if (!paused && frame) {
        const previous = img.src;
        img.src = URL.createObjectURL(frame);
        URL.revokeObjectURL(previous);
        await img.decode();
        img.hidden = false;
        $("#hint").hidden = !nearBlack(img);
        $("#hint").textContent = "Dark screen · DRM protection can hide video in apps like Netflix.";
        if (!paused) screenStatus("Live");
      }
    } catch {
      if (!paused) screenStatus("Offline");
      $("#hint").hidden = false;
      $("#hint").textContent = "Screen unavailable. Retrying…";
    }
  }
  setTimeout(screenLoop, Math.max(100, 1600 - (Date.now() - start)));
}

async function stateLoop() {
  const start = performance.now();
  if (!document.hidden) {
    try {
      const state = await api("state");
      $("#foreground").textContent = state.foreground || "Unknown";
      $("#playing").textContent = $("#playing").title = state.playing || "Nothing playing";
    } catch {
      $("#foreground").textContent = $("#playing").textContent = "Unavailable";
    }
  }
  setTimeout(stateLoop, Math.max(100, 2000 - (performance.now() - start)));
}

let clearMessage;
async function control(route, data) {
  const output = $("dialog").open ? $("dialog output") : $("#message");
  clearTimeout(clearMessage);
  try {
    const result = await api(route, data);
    output.textContent = result.dryRun ? "Dry run · " + result.command.join(" ") : "Sent to TV";
    return !result.dryRun;
  } catch (error) {
    output.textContent = error.message;
    return false;
  } finally {
    clearMessage = setTimeout(() => output.textContent = "", 3500);
  }
}
document.querySelectorAll("[data-key]").forEach(button => {
  button.onclick = () => control("key", {key: button.dataset.key});
});

// Hold OK for ~500 ms to send long-press Select, the same as the Menu button.
const HOLD_MS = 500;
const ok = $('[data-key="ok"]');
let holdTimer = null, holdFired = false, holdStart = null;
function cancelHold() {
  clearTimeout(holdTimer);
  holdTimer = null;
  holdStart = null;
  ok.classList.remove("holding");
}
ok.addEventListener("pointerdown", event => {
  if (event.button !== 0) return;
  cancelHold();
  holdFired = false;
  holdStart = [event.clientX, event.clientY];
  ok.classList.add("holding");
  holdTimer = setTimeout(() => {
    holdFired = true;
    cancelHold();
    ok.classList.add("held");
    setTimeout(() => ok.classList.remove("held"), 450);
    if (navigator.vibrate) navigator.vibrate(20);
    control("key", {key: "menu"});
  }, HOLD_MS);
});
ok.addEventListener("pointermove", event => {
  if (holdStart && Math.hypot(event.clientX - holdStart[0], event.clientY - holdStart[1]) > 12) cancelHold();
});
for (const type of ["pointerup", "pointercancel", "pointerleave"]) ok.addEventListener(type, cancelHold);
ok.addEventListener("click", event => {
  // The click that ends a long press must not also send a short OK.
  if (!holdFired) return;
  holdFired = false;
  event.stopImmediatePropagation();
}, true);
ok.addEventListener("keydown", event => {
  if (event.key === "Enter" && event.shiftKey) {
    event.preventDefault();
    control("key", {key: "menu"});
  }
});
for (const button of [ok, $("#menu")]) {
  button.addEventListener("contextmenu", event => event.preventDefault());
}

const badges = {
  Heim: ["#275edc", "heim"], Netflix: ["#19191b", "N"], YouTube: ["#f21e27", "play"],
  "YouTube Music": ["#e41237", "music"], "TV Settings": ["#63738d", "gear"],
  "Play Store": ["#159eac", "bag"], "Play Games": ["#159967", "games"],
  "Play Movies & TV": ["#ba1952", "film"], Tailscale: ["#303139", "grid"],
};
async function loadApps() {
  $("#refresh").disabled = true;
  try {
    const apps = Object.entries(await api("apps")).sort((a,b) => a[1].localeCompare(b[1]));
    $("#count").textContent = apps.length;
    $("#apps").replaceChildren();
    for (const [pkg, label] of apps) {
      const button = document.createElement("button");
      const [color, mark] = Object.hasOwn(badges, label) ? badges[label] : ["#66739e", label[0].toUpperCase()];
      button.innerHTML = '<span class="app-icon"></span><span></span>' + icon("launch");
      const badge = button.firstChild;
      badge.style.background = color;
      badge.setAttribute("aria-hidden", "true");
      if (paths[mark]) badge.innerHTML = icon(mark);
      else badge.textContent = mark;
      badge.nextSibling.textContent = label;
      button.title = "Launch " + pkg;
      button.onclick = () => control("launch", {package: pkg});
      $("#apps").append(button);
    }
  } catch (error) {
    $("#apps").textContent = error.message;
  } finally {
    $("#refresh").disabled = false;
  }
}
$("#refresh").onclick = loadApps;

function showStatus(status) {
  $("dl").replaceChildren();
  if (!status) {
    $("dl").textContent = "Heim status unavailable";
    return;
  }
  const uptime = Math.floor(status.uptimeSeconds / 60);
  const rows = {
    Device: status.deviceName, Version: `${status.versionName} (${status.versionCode})`,
    Uptime: `${Math.floor(uptime / 60)}h ${uptime % 60}m`, "Tailscale IP": status.tailscaleIp,
    "Wireless debugging": status.wirelessDebugging, "Legacy ADB (5555)": status.legacyAdb5555,
    "ADB TLS port": status.adbTlsPort,
  };
  for (const [key, value] of Object.entries(rows)) {
    const term = document.createElement("dt");
    const detail = document.createElement("dd");
    term.textContent = key;
    detail.textContent = typeof value === "boolean" ? (value ? "On" : "Off") : value ?? "—";
    $("dl").append(term, detail);
  }
}

$("#close").onclick = () => $("dialog").close();
$("#settings").onclick = async () => {
  $("dialog output").textContent = "";
  $("#options").hidden = true;
  $("#loading").textContent = "Reading settings…";
  $("#loading").hidden = false;
  $("dialog").showModal();
  try {
    const settings = await api("settings");
    showStatus(settings.heim);
    const timeout = $("#timeout");
    timeout.replaceChildren();
    const current = Number(settings.timeout);
    if (!settings.timeouts.includes(current)) timeout.add(new Option("Current · " + settings.timeout + " ms", settings.timeout, true, true));
    for (const ms of settings.timeouts) timeout.add(new Option(ms / 60000 + " min", ms, ms === current, ms === current));
    timeout.onchange = async () => {
      timeout.disabled = true;
      if (!await control("timeout", {ms: Number(timeout.value)})) timeout.value = settings.timeout;
      else settings.timeout = timeout.value;
      timeout.disabled = false;
    };
    const saver = $("#saver");
    saver.checked = settings.screensaver === "1";
    saver.onchange = async () => {
      saver.disabled = true;
      if (!await control("screensaver", {enabled: saver.checked})) saver.checked = !saver.checked;
      saver.disabled = false;
    };
    $("#loading").hidden = true;
    $("#options").hidden = false;
  } catch (error) {
    $("#loading").textContent = error.message;
  }
};
$("#reboot").onclick = () => {
  if (confirm("Reboot the TV? This will interrupt anyone watching.")) control("reboot", {confirm: "reboot"});
};

api("session").then(session => {
  if (!session) return;
  $("main").hidden = $("nav").hidden = false;
  $("#dry").hidden = !session.dryRun;
  screenLoop();
  stateLoop();
  loadApps();
});
