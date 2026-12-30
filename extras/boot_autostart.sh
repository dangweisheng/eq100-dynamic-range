#!/system/bin/sh
# Cold boot: wait 30 seconds after boot_completed, then open the split home and
# launch 辅助行车 (left 640px pane) + 导航 (right 1280px pane).
# Also stays resident to restore the split after the head unit sleeps. It
# detects a real sleep either from a large loop-time gap (the watcher is frozen
# while the SoC suspends) or from an observed screen-off >= WAKE_OFF_THRESHOLD s.
# Installed at /system/etc/dsh_boot_autostart.sh and started by
# /system/etc/init/dsh_boot_autostart.rc.
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
LOG=/data/local/dsh/boot_autostart.log
mkdir -p /data/local/dsh
log() { echo "$(date '+%Y-%m-%d %H:%M:%S') $*" >> "$LOG"; }

run_split() {
  want_home="$1"
  curfocus=$(dumpsys window 2>/dev/null | grep mCurrentFocus | head -1)
  case "$curfocus" in
    *com.dji.autoivi*|*com.desaysv.psmap*)
      log "split already visible; skip"
      return 0
      ;;
  esac

  if [ "$want_home" = "home" ]; then
    # After wake the foreground may be an arbitrary app (OTA engineering page,
    # settings, ...). HOME first gets us back to the launcher where the sidebar
    # split button works. Cold boot keeps the original direct-tap behaviour.
    log "home before split"
    input keyevent 3
    sleep 2
  fi

  log "starting split autostart"
  # Do not send HOME: tap the sidebar split-screen button directly.
  log "tapping sidebar split-screen button"
  input tap 45 850
  n=0
  while [ $n -lt 15 ]; do
    sleep 1
    if dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.sgmw.lingos.splitscreen'; then
      break
    fi
    n=$((n+1))
  done
  log "split wait finished n=$n"
  if ! dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.sgmw.lingos.splitscreen'; then
    log "split did not open; abort"
    return 1
  fi

  # First: left pane 辅助行车 tile (left pane, measured ~x450-560 y420-540).
  input tap 500 480
  n=0
  while [ $n -lt 20 ]; do
    sleep 1
    if dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.dji.autoivi'; then
      break
    fi
    n=$((n+1))
  done
  log "assist wait finished n=$n"
  if ! dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.dji.autoivi'; then
    log "assist did not open; abort"
    return 1
  fi

  # Then: right pane 导航 tile (split-screen UI hierarchy bounds [703,120][943,360]).
  input tap 823 240
  n=0
  while [ $n -lt 20 ]; do
    sleep 1
    if dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.desaysv.psmap'; then
      break
    fi
    n=$((n+1))
  done
  log "navigation wait finished n=$n; focus=$(dumpsys window 2>/dev/null | grep mCurrentFocus | head -1)"
  if ! dumpsys window 2>/dev/null | grep mCurrentFocus | grep -q 'com.desaysv.psmap'; then
    log "navigation did not open; abort"
    return 1
  fi
  log "autostart done"
}

if [ "$1" = "runonce" ]; then
  if [ "$2" = "wake" ] || [ "$2" = "home" ]; then
    run_split home
  else
    run_split
  fi
  exit 0
fi

if [ "$1" != "watchonly" ]; then
  while [ "$(getprop sys.boot_completed)" != "1" ]; do
    sleep 1
  done
  log "boot_completed; waiting 30s"
  sleep 30
  run_split
fi

# Wake-from-sleep watcher. A long gap between loop iterations means the watcher
# itself was frozen during system suspend (a real sleep). This is reliable even
# when the watcher never gets to run while the screen is off. The dumpsys
# screen-state branch is only a fallback for screen-off periods that do not
# suspend.
WAKE_OFF_THRESHOLD="${2:-30}"
log "wake watcher started gap>=${WAKE_OFF_THRESHOLD}s"
off_since=""
last_tick=$(cut -d. -f1 /proc/uptime)

# The head unit auto-starts music on boot; the original 30s cold-boot wait was
# for that. Keep the same settle wait after a sleep wake before taking over the
# screen with the split layout.
wake_restore() {
  log "wake settle: waiting 30s for music/startup"
  sleep 30
  if ! dumpsys power 2>/dev/null | grep -q 'mWakefulness=Awake'; then
    log "screen off after settle; skip split"
    last_tick=$(cut -d. -f1 /proc/uptime)
    return 0
  fi
  run_split home
  last_tick=$(cut -d. -f1 /proc/uptime)
}

while true; do
  sleep 2
  now=$(cut -d. -f1 /proc/uptime)
  gap=$((now - last_tick))
  last_tick=$now
  if [ "$gap" -ge "$WAKE_OFF_THRESHOLD" ]; then
    log "loop gap ${gap}s (system slept); schedule auto split after 30s"
    off_since=""
    wake_restore
    continue
  fi
  if dumpsys power 2>/dev/null | grep -q 'mWakefulness=Awake'; then
    if [ -n "$off_since" ]; then
      off_for=$((now - off_since))
      off_since=""
      if [ "$off_for" -ge "$WAKE_OFF_THRESHOLD" ]; then
        log "screen wake after ${off_for}s asleep; schedule auto split after 30s"
        wake_restore
      else
        log "screen wake after ${off_for}s (short; skip)"
      fi
    fi
  else
    if [ -z "$off_since" ]; then
      off_since=$(cut -d. -f1 /proc/uptime)
      log "screen off detected at $off_since"
    fi
  fi
done
