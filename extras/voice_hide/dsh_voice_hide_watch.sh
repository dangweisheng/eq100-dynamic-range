#!/system/bin/sh
# Keep the voice_engine "hi xiao qi" wake/speech bubble hidden by re-attaching
# the proven Lyra tips Frida hook whenever the voice engine (re)starts.
# Installed to /system/etc/dsh_voice_hide_watch.sh and launched by
# /system/etc/init/dsh_voice_hide.rc on every boot.
export PATH=/sbin:/system/sbin:/system/bin:/system/xbin
TARGET=com.desay_svautomotive.voice_engine
FRIDA=/data/local/dsh/frida-lingfans
HOOK=/data/local/dsh/lyra_tips_eq100l_hook.js
STATE=/data/local/dsh/voice_engine_hooked_pid
LOG=/data/local/dsh/voice_hide_watch.log
mkdir -p /data/local/dsh
last=""
[ -f "$STATE" ] && last=$(cat "$STATE" 2>/dev/null)
echo "$(date) watcher start" >> "$LOG"
while true; do
  vp=$(pidof "$TARGET" 2>/dev/null)
  if [ -n "$vp" ]; then
    fp=$(pidof frida-lingfans 2>/dev/null)
    if [ "$vp" != "$last" ] || [ -z "$fp" ]; then
      if [ -n "$fp" ]; then
        kill -9 $fp 2>/dev/null
      fi
      echo "$(date) inject voice_pid=$vp" >> "$LOG"
      "$FRIDA" -p "$vp" -s "$HOOK" >> "$LOG" 2>&1 &
      last="$vp"
      echo "$vp" > "$STATE"
    fi
  fi
  sleep 2
done
