#!/usr/bin/env bash
# Install the Edition APK on a plugged-in foldable, connect it to a throwaway
# demo server over USB, and record what each display shows.
#
#   scripts/fold8-device-check.sh [-s SERIAL] [--apk FILE] [--out DIR] [--fresh]
#
# The phone needs USB debugging switched on and this computer allowed. Nothing
# is published: the server listens on 127.0.0.1 and reaches the phone through
# `adb reverse`. --fresh clears this app's data first, to test a first launch.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
adb="$(command -v adb || true)"
[ -n "$adb" ] || adb="${ANDROID_HOME:-/opt/homebrew/share/android-commandlinetools}/platform-tools/adb"
[ -x "$adb" ] || { echo "adb not found. Install Android platform-tools or set ANDROID_HOME." >&2; exit 1; }

serial="" apk="$root/artifacts/Edition-Fold8.apk" fresh=0
out="$root/artifacts/device-check-$(date +%Y%m%d-%H%M%S)"
while [ $# -gt 0 ]; do
  case "$1" in
    -s) serial="$2"; shift 2 ;;
    --apk) apk="$2"; shift 2 ;;
    --out) out="$2"; shift 2 ;;
    --fresh) fresh=1; shift ;;
    *) sed -n '2,10p' "$0"; exit 2 ;;
  esac
done
[ -f "$apk" ] || { echo "No APK at $apk. Run: make android-apk" >&2; exit 1; }

pkg=ai.twolab.edition port=18080
mkdir -p "$out"
log() { printf '%s\n' "$*" | tee -a "$out/summary.txt"; }

if [ -z "$serial" ]; then
  echo "Waiting for a phone on USB (up to 5 minutes)..."
  for _ in $(seq 1 150); do
    serial="$("$adb" devices | awk '$2=="device" && $1 !~ /^emulator-/ {print $1}')"
    [ -n "$serial" ] && break
    if "$adb" devices | grep -q unauthorized; then echo "Unlock the phone and allow USB debugging."; fi
    sleep 2
  done
  [ -n "$serial" ] || { echo "No phone found." >&2; exit 1; }
  [ "$(wc -l <<<"$serial")" -eq 1 ] || { echo "More than one phone. Pick one with -s: $serial" >&2; exit 1; }
fi
a() { "$adb" -s "$serial" "$@"; }
sh_() { a shell "$@" | tr -d '\r'; }

tmp="$(mktemp -d)" server_pid=""
rotate="$(sh_ settings get system accelerometer_rotation)"
user_rotation="$(sh_ settings get system user_rotation)"
cleanup() {
  [ -n "$server_pid" ] && kill "$server_pid" 2>/dev/null || true
  a reverse --remove "tcp:$port" 2>/dev/null || true
  a shell settings put system user_rotation "${user_rotation/null/0}" 2>/dev/null || true
  a shell settings put system accelerometer_rotation "${rotate/null/1}" 2>/dev/null || true
  rm -rf "$tmp"
}
trap cleanup EXIT

start_server() {
  EDITION_DB_PATH="$tmp/demo.db" EDITION_ADDR="127.0.0.1:$port" EDITION_AUTH_DISABLED=true \
    "$tmp/edition" serve >>"$out/server.log" 2>&1 &
  server_pid=$!
  for _ in $(seq 1 40); do curl -fs "http://127.0.0.1:$port/api/health" >/dev/null && return; sleep 0.5; done
  echo "Demo server did not start, see $out/server.log" >&2; exit 1
}

# Wait until the screen holds a text. WebView content shows up here too.
see() {
  for _ in $(seq 1 "${2:-20}"); do
    # Remove the old file first: a failed dump would leave the last screen in place.
    a shell 'rm -f /sdcard/edition-ui.xml; uiautomator dump /sdcard/edition-ui.xml' >/dev/null 2>&1 || true
    if a shell cat /sdcard/edition-ui.xml 2>/dev/null | grep -qE "$1"; then return 0; fi
    sleep 1
  done
  return 1
}
size() { sh_ dumpsys window displays | grep -m1 -oE 'cur=[0-9]+x[0-9]+' | cut -d= -f2; }
density() { sh_ wm density | awk '/Override/{o=$3} /Physical/{p=$3} END{print o ? o : p}'; }
record() { # name
  local px d; px="$(size)"; d="$(density)"
  a exec-out screencap -p >"$out/$1.png"
  log "$1: ${px} px, density $d, $(awk -v p="$px" -v d="$d" 'BEGIN{split(p,s,"x"); printf "%d x %d CSS px", s[1]*160/d, s[2]*160/d}')"
}
both_ways() { # display name
  a shell settings put system accelerometer_rotation 0
  for r in 0 1; do
    a shell settings put system user_rotation "$r"; sleep 4
    record "$1-rotation$r"
  done
  a shell settings put system user_rotation 0; sleep 2
}

log "device: $(sh_ getprop ro.product.model), Android $(sh_ getprop ro.build.version.release), WebView $(sh_ dumpsys webviewupdate | grep -m1 -oE '[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+' || echo '?')"
log "apk: $(shasum -a 256 "$apk" | cut -c1-64)"

[ -d "$root/web/dist/assets" ] || npm --prefix "$root/web" run build
(cd "$root" && CGO_ENABLED=0 go build -tags embed -o "$tmp/edition" ./cmd/edition)
start_server
sqlite3 -bail "$tmp/demo.db" <"$root/docs/demo/seed.sql"

if ! msg="$(a install -r "$apk" 2>&1)"; then
  log "install: FAILED"; echo "$msg" >&2
  grep -q UPDATE_INCOMPATIBLE <<<"$msg" && echo "Installed copy has another signing key. Remove it first: adb -s $serial uninstall $pkg" >&2
  exit 1
fi
log "install: ok, $(sh_ dumpsys package $pkg | grep -m1 -oE 'versionName=[^ ]+')"
a reverse "tcp:$port" "tcp:$port" >/dev/null
[ "$fresh" = 1 ] && a shell pm clear "$pkg" >/dev/null
a shell am force-stop "$pkg"
a shell am start -n "$pkg/.MainActivity" >/dev/null

if see 'EditText|FRONT PAGE|Front Page' 30 && a shell cat /sdcard/edition-ui.xml | grep -q 'EditText'; then
  record first-launch
  xy="$(a shell cat /sdcard/edition-ui.xml | grep -oE 'class="android.widget.EditText"[^>]*bounds="[^"]+"' | grep -oE '\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]' | head -1 | tr -c '0-9\n' ' ' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}')"
  # shellcheck disable=SC2086
  a shell input tap $xy; sleep 1
  a shell input keyevent KEYCODE_MOVE_END
  # shellcheck disable=SC2046
  a shell input keyevent $(printf 'KEYCODE_DEL %.0s' $(seq 1 80))
  a shell input text "http://localhost:$port"; a shell input keyevent KEYCODE_ENTER
fi
if see 'Technology' 40; then log "front page: loaded"; else log "front page: NOT loaded"; record failed; exit 1; fi

first="$(size)"
both_ways display-1
echo "Now fold or unfold the phone and keep it awake (waiting up to 3 minutes)..."
second=""
for _ in $(seq 1 90); do
  now="$(size)"
  if [ -n "$now" ] && [ "$now" != "$first" ]; then second="$now"; break; fi
  sleep 2
done
if [ -n "$second" ]; then sleep 3; both_ways display-2; else log "display-2: NOT checked, the display never changed"; fi

echo "Cutting the connection to test offline reading..."
kill "$server_pid" 2>/dev/null || true; server_pid=""
a reverse --remove "tcp:$port" || true
a shell am force-stop "$pkg"; a shell am start -n "$pkg/.MainActivity" >/dev/null
if see 'Technology' 40; then log "offline relaunch: cached front page shown"; else log "offline relaunch: NOT shown"; fi
record offline

start_server; a reverse "tcp:$port" "tcp:$port" >/dev/null
echo
echo "Receipts: $out"
echo "The app is connected again. Try by hand, on both displays:"
echo "  1. every bottom tab, and Library: open it, pick a topic, tap outside to close"
echo "  2. fold and unfold while reading an article: same place, no reload"
echo "  3. rotate, scroll, dark mode, large text"
echo "  4. Settings, Import OPML: the file picker opens. An article link opens the browser"
if [ -t 0 ]; then read -r -p "Press Enter when done. The demo server stops then. "; fi
