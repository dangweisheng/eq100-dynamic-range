#!/system/bin/sh
# Keep the original launcher-top-bar message-center button hidden.
# Uses a separately named Frida binary so it never collides with the voice hook's
# frida-lingfans process/watchdog.
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
TARGET=com.android.systemui
FRIDA=/data/local/dsh/frida-sysui
HOOK=/data/local/dsh/hide_messagebox_bridged.js
LOG=/data/local/dsh/sysui_hide_watch.log
mkdir -p /data/local/dsh
last=""
echo "$(date) systemui hide watcher start" >> "$LOG"
while true; do
  vp=$(pidof "$TARGET" 2>/dev/null)
  if [ -n "$vp" ]; then
    fp=$(pidof frida-sysui 2>/dev/null)
    if [ "$vp" != "$last" ] || [ -z "$fp" ]; then
      if [ -n "$fp" ]; then
        kill -9 $fp 2>/dev/null
      fi
      echo "$(date) inject systemui_pid=$vp" >> "$LOG"
      "$FRIDA" -p "$vp" -s "$HOOK" >> "$LOG" 2>&1 &
      last="$vp"
    fi
  fi
  sleep 2
done
