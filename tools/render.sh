#!/usr/bin/env bash
# Draws the app's screens to PNG on this PC: no phone, no emulator, no network.
#
#   tools/render.sh                          every screen, both editions
#   tools/render.sh play                     one edition: play (Harkway) or lab (Sentinel R8)
#   tools/render.sh play hud__alert          only names containing this; repeat or comma-separate for more
#   tools/render.sh lab 'hud__*__small'      * stands for anything
#   tools/render.sh play hud --full          on all ten phone / orientation / font-size combinations
#   tools/render.sh play motion --frames 16  more frames of the animations
#   tools/render.sh play --verify            compare with the pictures already there; fails on a difference
#   tools/render.sh play --compare           the same without failing
#
# Pictures: app/build/outputs/roborazzi/<edition>/<screen>__<state>__<config>.png
# --verify and --compare add <name>_compare.png (before, difference, after) beside a picture that changed.
#
# Set GRADLE to use another command than ./gradlew, and RENDER_FORKS for more or fewer test processes
# (default 2, about 2 GB each). More: docs/design/discovery/rendering.md
set -euo pipefail
cd "$(dirname "$0")/.."

editions=() shots="" mode=record options=()
while (($#)); do
  case "$1" in
    play|lab) editions+=("$1") ;;
    both) editions+=(lab play) ;;
    --full) options+=(-Pmatrix=full) ;;
    --frames) options+=("-Pframes=${2:?--frames needs a number}"); shift ;;
    --verify) mode=verify ;;
    --compare) mode=compare ;;
    -h|--help) sed -n '2,/^set /{/^set /d;s/^# \{0,1\}//;p}' "$0"; exit 0 ;;
    -*) echo "Unknown option $1 (see --help)" >&2; exit 2 ;;
    *) shots="${shots:+$shots,}$1" ;;
  esac
  shift
done
((${#editions[@]})) || editions=(lab play)
[[ -n "$shots" ]] && options+=("-Pshots=$shots")
[[ -n "${RENDER_FORKS:-}" ]] && options+=("-PrenderForks=$RENDER_FORKS")

status=0
# One edition after the other: together they take as long and need twice the memory.
for edition in "${editions[@]}"; do
  dir="app/build/outputs/roborazzi/$edition"
  # Everything is drawn again, so pictures of states that no longer exist must not stay behind.
  if [[ "$mode" == record && -z "$shots" ]]; then rm -rf "$dir"; fi
  find "$dir" \( -name '*_compare.png' -o -name '*_actual.png' \) -delete 2>/dev/null || true
  ${GRADLE:-./gradlew} ":app:test${edition^}DebugUnitTest" "-Pscreenshots=$mode" --continue ${options[@]+"${options[@]}"} || status=$?
  if [[ -d "$dir" ]]; then
    echo "$dir: $(find "$dir" -name '*.png' ! -name '*_compare.png' ! -name '*_actual.png' | wc -l | tr -d ' ') pictures," \
      "$(find "$dir" -name '*_compare.png' | wc -l | tr -d ' ') differ"
  fi
done
exit "$status"
