#!/usr/bin/env bash
# Captures d'écran du 2048 sur un émulateur.
# Lancé par GitHub Actions : bash .github/captures.sh 2048.apk captures
set -u
APK=${1:-2048.apk}
OUT=${2:-captures}
PKG=com.thomas.jeu2048
mkdir -p "$OUT"

adb wait-for-device
adb install -r "$APK"
adb shell svc power stayon true
adb shell wm dismiss-keyguard || true
adb shell settings put secure anr_show_background 0 || true
adb shell settings put global hide_error_dialogs 1 || true
sleep 20

W=1080; H=2400

act() {
  local screen=$1
  shift
  case $screen in
    MainActivity) adb shell am start -S -W -n "$PKG/.MainActivity" "$@" > /dev/null ;;
    GameActivity) adb shell am start -S -W -n "$PKG/.MainActivity" --es open game "$@" > /dev/null ;;
    CalendarActivity) adb shell am start -S -W -n "$PKG/.MainActivity" --es open calendar > /dev/null ;;
    TrophiesActivity) adb shell am start -S -W -n "$PKG/.MainActivity" --es open trophies > /dev/null ;;
    ScoresActivity) adb shell am start -S -W -n "$PKG/.MainActivity" --es open scores > /dev/null ;;
  esac
}
snap() { sleep "${2:-2}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "capture : $1"; }
# Glisse le doigt sur la grille (au milieu de l'écran, un peu plus bas).
swipe() {
  local cx=$((W / 2)) cy=$((H * 56 / 100)) d=$((W / 4))
  case $1 in
    left) adb shell input swipe $((cx + d)) $cy $((cx - d)) $cy 120 ;;
    right) adb shell input swipe $((cx - d)) $cy $((cx + d)) $cy 120 ;;
    up) adb shell input swipe $cx $((cy + d)) $cx $((cy - d)) 120 ;;
    down) adb shell input swipe $cx $((cy - d)) $cx $((cy + d)) 120 ;;
  esac
}

screens() {
  local p=$1
  act MainActivity; snap "${p}01-accueil" 4
  act GameActivity --ez new true; snap "${p}02-partie-nouvelle" 3
  for m in left down right down left down up left down right; do swipe $m; sleep 0.6; done
  snap "${p}03-partie-apres-10-coups" 1
  adb shell input keyevent BACK; snap "${p}04-accueil-partie-en-cours" 3
  act GameActivity --es demo merge; snap "${p}05-avant-2048" 3
  swipe left; snap "${p}06-fusion-2048" 0.3
  snap "${p}07-bravo-2048" 2
  act GameActivity --es demo big; snap "${p}08-grandes-tuiles" 3
  act GameActivity --es demo up; sleep 3; swipe left; snap "${p}09-bandeau-8192" 0.6
  act GameActivity --es day "$(date +%F)"; snap "${p}10-defi-du-jour" 3
  for m in left down right down left down; do swipe $m; sleep 0.6; done
  snap "${p}11-defi-apres-6-coups" 1
  act CalendarActivity; snap "${p}12-calendrier" 3
  act TrophiesActivity; snap "${p}13-trophees" 3
  act ScoresActivity; snap "${p}14-scores" 3
}

screens ""

# Petit téléphone.
adb shell wm size 720x1280
adb shell wm density 300
W=720; H=1280
screens "petit-"
adb shell wm size reset
adb shell wm density reset
